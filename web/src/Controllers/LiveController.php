<?php
declare(strict_types=1);

namespace GearDex\Controllers;

use GearDex\Auth;
use GearDex\Config;
use GearDex\Database;
use GearDex\Http;
use GearDex\RateLimiter;
use GearDex\Services\PolylineHelper;
use GearDex\Services\ShortCode;
use PDO;

final class LiveController
{
    public function createSession(): never
    {
        Auth::verifyCsrfIfCookieAuth();
        $user = Auth::requireUser();
        RateLimiter::enforce('live_create:' . $user['id'], 10, 3600);

        $body = Http::jsonBody();
        $routeCode = trim((string)($body['route_code'] ?? ''));
        $route = RouteController::fetchByCode($routeCode, $user);
        if ($route === null) {
            Http::error('NOT_FOUND', 'Route not found.', 404);
        }

        $ttlHours = min(24, max(1, (int)($body['ttl_hours'] ?? Config::getInt('LIVE_DEFAULT_TTL_HOURS', 6))));
        $title = isset($body['title']) ? mb_substr(trim((string)$body['title']), 0, 120) : null;
        $sessionCode = ShortCode::generateUnique('route_live_sessions', 'session_code', 7);

        $pdo = Database::pdo();
        $stmt = $pdo->prepare(
            "INSERT INTO route_live_sessions (route_id, host_user_id, session_code, title, status, expires_at)
             VALUES (:route_id, :host_id, :code, :title, 'active', DATE_ADD(UTC_TIMESTAMP(), INTERVAL :hours HOUR))"
        );
        $stmt->execute([
            ':route_id' => (int)$route['id'],
            ':host_id' => (int)$user['id'],
            ':code' => $sessionCode,
            ':title' => $title !== '' ? $title : null,
            ':hours' => $ttlHours,
        ]);

        Http::ok([
            'session_code' => $sessionCode,
            'route_code' => $route['short_code'],
            'join_url' => Config::baseUrl() . '/live/' . $sessionCode,
            'expires_in_hours' => $ttlHours,
        ], 201);
    }

    public function getSession(string $sessionCode): never
    {
        $pdo = Database::pdo();
        $stmt = $pdo->prepare(
            'SELECT s.id, s.session_code, s.title, s.status, s.expires_at, s.host_user_id,
                    r.short_code AS route_code, r.title AS route_title
             FROM route_live_sessions s
             INNER JOIN routes r ON r.id = s.route_id
             WHERE s.session_code = :code
             LIMIT 1'
        );
        $stmt->execute([':code' => $sessionCode]);
        $session = $stmt->fetch(PDO::FETCH_ASSOC);
        if ($session === false) {
            Http::error('NOT_FOUND', 'Live session not found.', 404);
        }

        $ridersStmt = $pdo->prepare(
            'SELECT user_id, display_name, lat, lng, heading, speed_kmh, accuracy_m, updated_at
             FROM route_live_positions
             WHERE session_id = :sid AND updated_at > DATE_SUB(UTC_TIMESTAMP(), INTERVAL 5 MINUTE)
             ORDER BY updated_at DESC'
        );
        $ridersStmt->execute([':sid' => (int)$session['id']]);
        $riders = array_map(static function (array $row): array {
            return [
                'user_id' => (int)$row['user_id'],
                'display_name' => $row['display_name'],
                'lat' => (float)$row['lat'],
                'lng' => (float)$row['lng'],
                'heading' => $row['heading'] !== null ? (int)$row['heading'] : null,
                'speed_kmh' => $row['speed_kmh'] !== null ? (float)$row['speed_kmh'] : null,
                'accuracy_m' => $row['accuracy_m'] !== null ? (float)$row['accuracy_m'] : null,
                'updated_at' => $row['updated_at'],
            ];
        }, $ridersStmt->fetchAll(PDO::FETCH_ASSOC));

        Http::ok([
            'session_code' => $session['session_code'],
            'title' => $session['title'],
            'status' => $session['status'],
            'expires_at' => $session['expires_at'],
            'route_code' => $session['route_code'],
            'route_title' => $session['route_title'],
            'riders' => $riders,
        ]);
    }

    public function ping(string $sessionCode): never
    {
        Auth::verifyCsrfIfCookieAuth();
        $user = Auth::requireUser();
        RateLimiter::enforce('live_ping:' . $user['id'] . ':' . $sessionCode, 20, 60);

        $pdo = Database::pdo();
        $stmt = $pdo->prepare(
            "SELECT id FROM route_live_sessions
             WHERE session_code = :code AND status = 'active' AND expires_at > UTC_TIMESTAMP()
             LIMIT 1"
        );
        $stmt->execute([':code' => $sessionCode]);
        $sessionId = $stmt->fetchColumn();
        if ($sessionId === false) {
            Http::error('SESSION_INACTIVE', 'Live session is not active.', 410);
        }

        $body = Http::jsonBody();
        if (!isset($body['lat'], $body['lng'])) {
            Http::error('INVALID_COORD', 'lat and lng are required.', 422);
        }
        $lat = (float)$body['lat'];
        $lng = (float)$body['lng'];
        if (!PolylineHelper::isValidCoord($lat, $lng)) {
            Http::error('INVALID_COORD', 'Coordinates out of range.', 422);
        }

        $heading = isset($body['heading']) ? (((int)round((float)$body['heading']) % 360) + 360) % 360 : null;
        $speed = isset($body['speed_kmh']) ? max(0.0, min(400.0, round((float)$body['speed_kmh'], 1))) : null;
        $accuracy = isset($body['accuracy_m']) ? max(0.0, min(5000.0, round((float)$body['accuracy_m'], 1))) : null;

        $upsert = $pdo->prepare(
            'INSERT INTO route_live_positions
                (session_id, user_id, display_name, lat, lng, heading, speed_kmh, accuracy_m, updated_at)
             VALUES
                (:sid, :uid, :name, :lat, :lng, :heading, :speed, :acc, UTC_TIMESTAMP())
             ON DUPLICATE KEY UPDATE
                display_name = VALUES(display_name),
                lat = VALUES(lat),
                lng = VALUES(lng),
                heading = VALUES(heading),
                speed_kmh = VALUES(speed_kmh),
                accuracy_m = VALUES(accuracy_m),
                updated_at = UTC_TIMESTAMP()'
        );
        $upsert->execute([
            ':sid' => (int)$sessionId,
            ':uid' => (int)$user['id'],
            ':name' => mb_substr((string)$user['display_name'], 0, 80),
            ':lat' => round($lat, 6),
            ':lng' => round($lng, 6),
            ':heading' => $heading,
            ':speed' => $speed,
            ':acc' => $accuracy,
        ]);

        Http::ok(['updated' => true]);
    }

    public function endSession(string $sessionCode): never
    {
        Auth::verifyCsrfIfCookieAuth();
        $user = Auth::requireUser();

        $pdo = Database::pdo();
        $stmt = $pdo->prepare('SELECT id, host_user_id FROM route_live_sessions WHERE session_code = :code LIMIT 1');
        $stmt->execute([':code' => $sessionCode]);
        $session = $stmt->fetch(PDO::FETCH_ASSOC);
        if ($session === false) {
            Http::error('NOT_FOUND', 'Live session not found.', 404);
        }
        if ((int)$session['host_user_id'] !== (int)$user['id']) {
            Http::error('FORBIDDEN', 'Only the host can end this session.', 403);
        }

        $pdo->prepare("UPDATE route_live_sessions SET status = 'ended' WHERE id = :id")
            ->execute([':id' => (int)$session['id']]);
        $pdo->prepare('DELETE FROM route_live_positions WHERE session_id = :id')
            ->execute([':id' => (int)$session['id']]);

        Http::ok(['ended' => true]);
    }
}
