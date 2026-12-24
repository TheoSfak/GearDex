<?php
declare(strict_types=1);

namespace GearDex\Controllers;

use GearDex\Auth;
use GearDex\Database;
use GearDex\Http;
use GearDex\RateLimiter;
use PDO;

final class AuthController
{
    public function register(): never
    {
        RateLimiter::enforce('auth_reg:' . Http::clientIp(), 10, 600);
        $body = Http::jsonBody();

        $email = strtolower(trim((string)($body['email'] ?? '')));
        $password = (string)($body['password'] ?? '');
        $displayName = trim((string)($body['display_name'] ?? ''));

        if (!filter_var($email, FILTER_VALIDATE_EMAIL)) {
            Http::error('INVALID_EMAIL', 'Please provide a valid email address.', 422);
        }
        if (strlen($password) < 8) {
            Http::error('WEAK_PASSWORD', 'Password must be at least 8 characters.', 422);
        }
        if ($displayName === '') {
            $displayName = explode('@', $email)[0];
        }
        $displayName = mb_substr($displayName, 0, 80);

        $pdo = Database::pdo();
        $check = $pdo->prepare('SELECT id FROM users WHERE email = :email LIMIT 1');
        $check->execute([':email' => $email]);
        if ($check->fetchColumn() !== false) {
            Http::error('EMAIL_TAKEN', 'An account with this email already exists.', 409);
        }

        $algo = defined('PASSWORD_ARGON2ID') ? PASSWORD_ARGON2ID : PASSWORD_BCRYPT;
        $hash = password_hash($password, $algo);

        $stmt = $pdo->prepare(
            "INSERT INTO users (auth_provider, email, password_hash, display_name)
             VALUES ('local', :email, :hash, :name)"
        );
        $stmt->execute([
            ':email' => $email,
            ':hash' => $hash,
            ':name' => $displayName,
        ]);
        $userId = (int)$pdo->lastInsertId();

        $token = Auth::issueToken($userId, (string)($body['device_label'] ?? 'web'));
        Auth::startSessionIfNeeded();
        $_SESSION['user_id'] = $userId;

        Http::ok([
            'token' => $token,
            'user' => [
                'id' => $userId,
                'email' => $email,
                'display_name' => $displayName,
                'auth_provider' => 'local',
            ],
        ], 201);
    }

    public function login(): never
    {
        RateLimiter::enforce('auth_login:' . Http::clientIp(), 20, 600);
        $body = Http::jsonBody();

        $email = strtolower(trim((string)($body['email'] ?? '')));
        $password = (string)($body['password'] ?? '');

        $stmt = Database::pdo()->prepare(
            "SELECT id, email, password_hash, display_name, auth_provider
             FROM users WHERE email = :email AND auth_provider = 'local' LIMIT 1"
        );
        $stmt->execute([':email' => $email]);
        $user = $stmt->fetch(PDO::FETCH_ASSOC);

        if ($user === false || !password_verify($password, (string)$user['password_hash'])) {
            Http::error('INVALID_CREDENTIALS', 'Invalid email or password.', 401);
        }

        $userId = (int)$user['id'];
        $token = Auth::issueToken($userId, (string)($body['device_label'] ?? 'web'));
        Auth::startSessionIfNeeded();
        $_SESSION['user_id'] = $userId;

        Http::ok([
            'token' => $token,
            'user' => [
                'id' => $userId,
                'email' => $user['email'],
                'display_name' => $user['display_name'],
                'auth_provider' => $user['auth_provider'],
            ],
        ]);
    }

    public function firebase(): never
    {
        RateLimiter::enforce('auth_fb:' . Http::clientIp(), 30, 600);
        $body = Http::jsonBody();
        $idToken = trim((string)($body['id_token'] ?? ''));

        if ($idToken === '') {
            Http::error('MISSING_TOKEN', 'Firebase id_token is required.', 422);
        }

        $claims = Auth::verifyFirebaseIdToken($idToken);
        if ($claims === null) {
            Http::error('INVALID_FIREBASE_TOKEN', 'Firebase token verification failed or is not configured.', 401);
        }

        $uid = (string)$claims['sub'];
        $email = isset($claims['email']) ? strtolower((string)$claims['email']) : null;
        $displayName = trim((string)($body['display_name'] ?? $claims['name'] ?? ($email ? explode('@', $email)[0] : 'Rider')));
        $displayName = mb_substr($displayName, 0, 80);

        $pdo = Database::pdo();
        $stmt = $pdo->prepare('SELECT id, email, display_name FROM users WHERE external_uid = :uid LIMIT 1');
        $stmt->execute([':uid' => $uid]);
        $existing = $stmt->fetch(PDO::FETCH_ASSOC);

        if ($existing !== false) {
            $userId = (int)$existing['id'];
        } else {
            $ins = $pdo->prepare(
                "INSERT INTO users (auth_provider, external_uid, email, display_name)
                 VALUES ('firebase', :uid, :email, :name)"
            );
            $ins->execute([
                ':uid' => $uid,
                ':email' => $email,
                ':name' => $displayName,
            ]);
            $userId = (int)$pdo->lastInsertId();
        }

        $token = Auth::issueToken($userId, (string)($body['device_label'] ?? 'android'));
        Http::ok([
            'token' => $token,
            'user' => [
                'id' => $userId,
                'email' => $email,
                'display_name' => $displayName,
                'auth_provider' => 'firebase',
            ],
        ]);
    }

    public function me(): never
    {
        $user = Auth::requireUser();
        Http::ok(['user' => $user]);
    }

    public function logout(): never
    {
        Auth::revokeBearerToken();
        if (session_status() === PHP_SESSION_ACTIVE) {
            $_SESSION = [];
            session_destroy();
        }
        Http::ok(['logged_out' => true]);
    }
}
