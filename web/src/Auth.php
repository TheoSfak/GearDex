<?php
declare(strict_types=1);

namespace GearDex;

use PDO;

final class Auth
{
    public static function startSessionIfNeeded(): void
    {
        if (session_status() === PHP_SESSION_ACTIVE) {
            return;
        }
        $name = Config::get('SESSION_NAME', 'geardex_routes_sid');
        session_name($name);
        session_set_cookie_params([
            'lifetime' => 86400 * 14,
            'path' => '/',
            'secure' => Config::isProd(),
            'httponly' => true,
            'samesite' => 'Lax',
        ]);
        session_start();
    }

    public static function csrfToken(): string
    {
        self::startSessionIfNeeded();
        if (empty($_SESSION['csrf_token'])) {
            $_SESSION['csrf_token'] = bin2hex(random_bytes(32));
        }
        return (string)$_SESSION['csrf_token'];
    }

    public static function verifyCsrfIfCookieAuth(): void
    {
        // Bearer-authenticated API calls are immune to CSRF.
        if (Http::bearerToken() !== null) {
            return;
        }
        self::startSessionIfNeeded();
        if (empty($_SESSION['user_id'])) {
            return;
        }
        $provided = $_SERVER['HTTP_X_CSRF_TOKEN'] ?? '';
        $expected = $_SESSION['csrf_token'] ?? '';
        if ($expected === '' || !hash_equals((string)$expected, (string)$provided)) {
            Http::error('INVALID_CSRF', 'Invalid or missing CSRF token.', 403);
        }
    }

    /** @return array<string, mixed>|null */
    public static function currentUser(): ?array
    {
        $token = Http::bearerToken();
        if ($token !== null && $token !== '') {
            $hash = hash('sha256', $token);
            $stmt = Database::pdo()->prepare(
                'SELECT u.id, u.auth_provider, u.email, u.display_name, u.created_at
                 FROM api_tokens t
                 INNER JOIN users u ON u.id = t.user_id
                 WHERE t.token_hash = :hash AND t.expires_at > UTC_TIMESTAMP()
                 LIMIT 1'
            );
            $stmt->execute([':hash' => $hash]);
            $user = $stmt->fetch(PDO::FETCH_ASSOC);
            if ($user !== false) {
                return $user;
            }
        }

        if (isset($_COOKIE[Config::get('SESSION_NAME', 'geardex_routes_sid')])) {
            self::startSessionIfNeeded();
            if (!empty($_SESSION['user_id'])) {
                $stmt = Database::pdo()->prepare(
                    'SELECT id, auth_provider, email, display_name, created_at
                     FROM users WHERE id = :id LIMIT 1'
                );
                $stmt->execute([':id' => (int)$_SESSION['user_id']]);
                $user = $stmt->fetch(PDO::FETCH_ASSOC);
                if ($user !== false) {
                    return $user;
                }
            }
        }

        return null;
    }

    /** @return array<string, mixed> */
    public static function requireUser(): array
    {
        $user = self::currentUser();
        if ($user === null) {
            Http::error('UNAUTHORIZED', 'Authentication required.', 401);
        }
        return $user;
    }

    public static function issueToken(int $userId, ?string $deviceLabel = null): string
    {
        $rawToken = bin2hex(random_bytes(32));
        $hash = hash('sha256', $rawToken);
        $ttlDays = max(1, Config::getInt('TOKEN_TTL_DAYS', 30));

        $stmt = Database::pdo()->prepare(
            'INSERT INTO api_tokens (user_id, token_hash, device_label, expires_at)
             VALUES (:user_id, :hash, :device, DATE_ADD(UTC_TIMESTAMP(), INTERVAL :days DAY))'
        );
        $stmt->execute([
            ':user_id' => $userId,
            ':hash' => $hash,
            ':device' => $deviceLabel !== null ? mb_substr($deviceLabel, 0, 80) : null,
            ':days' => $ttlDays,
        ]);

        return $rawToken;
    }

    public static function revokeBearerToken(): void
    {
        $token = Http::bearerToken();
        if ($token !== null && $token !== '') {
            $stmt = Database::pdo()->prepare('DELETE FROM api_tokens WHERE token_hash = :hash');
            $stmt->execute([':hash' => hash('sha256', $token)]);
        }
    }

    /**
     * Minimal RS256 Firebase ID token verification using Google's public x509 certs.
     * Requires OpenSSL extension and FIREBASE_PROJECT_ID in .env.
     *
     * @return array<string, mixed>|null
     */
    public static function verifyFirebaseIdToken(string $jwt): ?array
    {
        $projectId = Config::get('FIREBASE_PROJECT_ID', '');
        if ($projectId === '' || !function_exists('openssl_verify')) {
            return null;
        }
        $parts = explode('.', $jwt);
        if (count($parts) !== 3) {
            return null;
        }
        [$headerB64, $payloadB64, $sigB64] = $parts;
        $header = json_decode(self::b64UrlDecode($headerB64), true);
        $payload = json_decode(self::b64UrlDecode($payloadB64), true);
        $signature = self::b64UrlDecode($sigB64);

        if (!is_array($header) || !is_array($payload)) {
            return null;
        }
        if (($header['alg'] ?? '') !== 'RS256' || empty($header['kid'])) {
            return null;
        }

        $now = time();
        if (
            ($payload['aud'] ?? '') !== $projectId ||
            ($payload['iss'] ?? '') !== 'https://securetoken.google.com/' . $projectId ||
            empty($payload['sub']) ||
            (int)($payload['exp'] ?? 0) < $now ||
            (int)($payload['iat'] ?? 0) > $now + 60
        ) {
            return null;
        }

        $certsJson = @file_get_contents('https://www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com');
        if ($certsJson === false) {
            return null;
        }
        $certs = json_decode($certsJson, true);
        $kid = (string)$header['kid'];
        if (!is_array($certs) || empty($certs[$kid])) {
            return null;
        }

        $pubKey = openssl_pkey_get_public((string)$certs[$kid]);
        if ($pubKey === false) {
            return null;
        }
        $ok = openssl_verify($headerB64 . '.' . $payloadB64, $signature, $pubKey, OPENSSL_ALGO_SHA256);
        return $ok === 1 ? $payload : null;
    }

    private static function b64UrlDecode(string $input): string
    {
        $pad = strlen($input) % 4;
        if ($pad > 0) {
            $input .= str_repeat('=', 4 - $pad);
        }
        $decoded = base64_decode(strtr($input, '-_', '+/'), true);
        return $decoded === false ? '' : $decoded;
    }
}
