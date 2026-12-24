<?php
declare(strict_types=1);

namespace GearDex\Controllers;

use GearDex\Auth;
use GearDex\Config;
use GearDex\Database;
use GearDex\Http;
use GearDex\RateLimiter;
use GearDex\Services\GpxExporter;
use GearDex\Services\PolylineHelper;
use GearDex\Services\ShortCode;
use PDO;

final class RouteController
{
    public function list(): never
    {
        $pdo = Database::pdo();
        $user = Auth::currentUser();

        $mine = (string)($_GET['mine'] ?? '0') === '1';
        $q = trim((string)($_GET['q'] ?? ''));
        $vehicle = trim((string)($_GET['vehicle_type'] ?? ''));
        $difficulty = trim((string)($_GET['difficulty'] ?? ''));
        $page = max(1, (int)($_GET['page'] ?? 1));
        $limit = min(50, max(1, (int)($_GET['limit'] ?? 20)));
        $offset = ($page - 1) * $limit;

        $where = [];
        $params = [];

        if ($mine) {
            if ($user === null) {
                Http::error('UNAUTHORIZED', 'Login required to view your routes.', 401);
            }
            $where[] = 'r.owner_id = :owner_id';
            $params[':owner_id'] = (int)$user['id'];
        } else {
            $where[] = "r.visibility = 'public'";
        }

        if ($q !== '') {
            $where[] = '(r.title LIKE :q1 OR r.region LIKE :q2 OR r.description LIKE :q3)';
            $like = '%' . $q . '%';
            $params[':q1'] = $like;
            $params[':q2'] = $like;
            $params[':q3'] = $like;
        }
        if (in_array($vehicle, PolylineHelper::VALID_VEHICLE_TYPES, true)) {
            $where[] = 'r.vehicle_type = :vehicle';
            $params[':vehicle'] = $vehicle;
        }
        if (in_array($difficulty, PolylineHelper::VALID_DIFFICULTIES, true)) {
            $where[] = 'r.difficulty = :difficulty';
            $params[':difficulty'] = $difficulty;
        }

        $whereSql = implode(' AND ', $where);
        $sql = "SELECT r.short_code, r.title, r.description, r.region, r.vehicle_type,
                       r.difficulty, r.routing_mode, r.visibility, r.distance_m,
                       r.duration_s, r.elevation_gain_m, r.bbox_min_lat, r.bbox_min_lng,
                       r.bbox_max_lat, r.bbox_max_lng, r.views_count, r.likes_count,
                       r.created_at, u.display_name AS owner_name
                FROM routes r
                INNER JOIN users u ON u.id = r.owner_id
                WHERE {$whereSql}
                ORDER BY r.created_at DESC
                LIMIT :limit OFFSET :offset";

        $stmt = $pdo->prepare($sql);
        foreach ($params as $k => $v) {
            $stmt->bindValue($k, $v);
        }
        $stmt->bindValue(':limit', $limit, PDO::PARAM_INT);
        $stmt->bindValue(':offset', $offset, PDO::PARAM_INT);
        $stmt->execute();
        $rows = $stmt->fetchAll(PDO::FETCH_ASSOC);

        $baseUrl = Config::baseUrl();
        $items = array_map(static function (array $r) use ($baseUrl): array {
            return [
                'code' => $r['short_code'],
                'title' => $r['title'],
                'description' => $r['description'],
                'region' => $r['region'],
                'vehicle_type' => $r['vehicle_type'],
                'difficulty' => $r['difficulty'],
                'routing_mode' => $r['routing_mode'],
                'visibility' => $r['visibility'],
                'distance_m' => (int)$r['distance_m'],
                'duration_s' => (int)$r['duration_s'],
                'elevation_gain_m' => $r['elevation_gain_m'] !== null ? (int)$r['elevation_gain_m'] : null,
                'views_count' => (int)$r['views_count'],
                'likes_count' => (int)$r['likes_count'],
                'owner_name' => $r['owner_name'],
                'created_at' => $r['created_at'],
                'share_url' => $baseUrl . '/r/' . $r['short_code'],
                'bbox' => [
                    'min_lat' => (float)$r['bbox_min_lat'],
                    'min_lng' => (float)$r['bbox_min_lng'],
                    'max_lat' => (float)$r['bbox_max_lat'],
                    'max_lng' => (float)$r['bbox_max_lng'],
                ],
            ];
        }, $rows);

        Http::ok(['items' => $items, 'page' => $page, 'limit' => $limit]);
    }

    public function get(string $code): never
    {
        $record = self::fetchByCode($code, Auth::currentUser());
        if ($record === null) {
            Http::error('NOT_FOUND', 'Route not found.', 404);
        }

        Database::pdo()->prepare('UPDATE routes SET views_count = views_count + 1 WHERE id = :id')
            ->execute([':id' => (int)$record['id']]);

        Http::ok(self::formatDetail($record));
    }

    public function create(): never
    {
        Auth::verifyCsrfIfCookieAuth();
        $user = Auth::requireUser();
        RateLimiter::enforce('route_create:' . $user['id'], 20, 3600);

        $body = Http::jsonBody();
        $validated = $this->validateRoutePayload($body);

        $pdo = Database::pdo();
        $code = ShortCode::generateUnique('routes', 'short_code', 7);
        $bbox = PolylineHelper::boundingBox($validated['polyline']);
        $distanceM = $validated['distance_m'] > 0
            ? $validated['distance_m']
            : PolylineHelper::totalDistanceMeters($validated['polyline']);

        $pdo->beginTransaction();
        try {
            $stmt = $pdo->prepare(
                'INSERT INTO routes (
                    short_code, owner_id, title, description, region,
                    vehicle_type, difficulty, routing_mode, visibility,
                    distance_m, duration_s, elevation_gain_m,
                    bbox_min_lat, bbox_min_lng, bbox_max_lat, bbox_max_lng,
                    polyline_geojson
                 ) VALUES (
                    :code, :owner_id, :title, :description, :region,
                    :vehicle_type, :difficulty, :routing_mode, :visibility,
                    :distance_m, :duration_s, :elevation_gain_m,
                    :min_lat, :min_lng, :max_lat, :max_lng,
                    :polyline
                 )'
            );
            $stmt->execute([
                ':code' => $code,
                ':owner_id' => (int)$user['id'],
                ':title' => $validated['title'],
                ':description' => $validated['description'],
                ':region' => $validated['region'],
                ':vehicle_type' => $validated['vehicle_type'],
                ':difficulty' => $validated['difficulty'],
                ':routing_mode' => $validated['routing_mode'],
                ':visibility' => $validated['visibility'],
                ':distance_m' => $distanceM,
                ':duration_s' => $validated['duration_s'],
                ':elevation_gain_m' => $validated['elevation_gain_m'],
                ':min_lat' => $bbox['min_lat'],
                ':min_lng' => $bbox['min_lng'],
                ':max_lat' => $bbox['max_lat'],
                ':max_lng' => $bbox['max_lng'],
                ':polyline' => json_encode($validated['polyline']),
            ]);
            $routeId = (int)$pdo->lastInsertId();

            $this->replaceWaypoints($pdo, $routeId, $validated['waypoints']);
            $pdo->commit();
        } catch (\Throwable $e) {
            if ($pdo->inTransaction()) {
                $pdo->rollBack();
            }
            Http::error('DB_ERROR', 'Failed to save route.', 500);
        }

        $record = self::fetchByCode($code, $user);
        Http::ok(self::formatDetail($record ?? []), 201);
    }

    public function update(string $code): never
    {
        Auth::verifyCsrfIfCookieAuth();
        $user = Auth::requireUser();
        $record = self::fetchByCode($code, $user);
        if ($record === null) {
            Http::error('NOT_FOUND', 'Route not found.', 404);
        }
        if ((int)$record['owner_id'] !== (int)$user['id']) {
            Http::error('FORBIDDEN', 'Only the route owner can edit this route.', 403);
        }

        $validated = $this->validateRoutePayload(Http::jsonBody());
        $bbox = PolylineHelper::boundingBox($validated['polyline']);
        $distanceM = $validated['distance_m'] > 0
            ? $validated['distance_m']
            : PolylineHelper::totalDistanceMeters($validated['polyline']);

        $pdo = Database::pdo();
        $pdo->beginTransaction();
        try {
            $stmt = $pdo->prepare(
                'UPDATE routes SET
                    title = :title, description = :description, region = :region,
                    vehicle_type = :vehicle_type, difficulty = :difficulty,
                    routing_mode = :routing_mode, visibility = :visibility,
                    distance_m = :distance_m, duration_s = :duration_s,
                    elevation_gain_m = :elevation_gain_m,
                    bbox_min_lat = :min_lat, bbox_min_lng = :min_lng,
                    bbox_max_lat = :max_lat, bbox_max_lng = :max_lng,
                    polyline_geojson = :polyline
                 WHERE id = :id'
            );
            $stmt->execute([
                ':title' => $validated['title'],
                ':description' => $validated['description'],
                ':region' => $validated['region'],
                ':vehicle_type' => $validated['vehicle_type'],
                ':difficulty' => $validated['difficulty'],
                ':routing_mode' => $validated['routing_mode'],
                ':visibility' => $validated['visibility'],
                ':distance_m' => $distanceM,
                ':duration_s' => $validated['duration_s'],
                ':elevation_gain_m' => $validated['elevation_gain_m'],
                ':min_lat' => $bbox['min_lat'],
                ':min_lng' => $bbox['min_lng'],
                ':max_lat' => $bbox['max_lat'],
                ':max_lng' => $bbox['max_lng'],
                ':polyline' => json_encode($validated['polyline']),
                ':id' => (int)$record['id'],
            ]);
            $this->replaceWaypoints($pdo, (int)$record['id'], $validated['waypoints']);
            $pdo->commit();
        } catch (\Throwable $e) {
            if ($pdo->inTransaction()) {
                $pdo->rollBack();
            }
            Http::error('DB_ERROR', 'Failed to update route.', 500);
        }

        $updated = self::fetchByCode($code, $user);
        Http::ok(self::formatDetail($updated ?? []));
    }

    public function delete(string $code): never
    {
        Auth::verifyCsrfIfCookieAuth();
        $user = Auth::requireUser();
        $record = self::fetchByCode($code, $user);
        if ($record === null) {
            Http::error('NOT_FOUND', 'Route not found.', 404);
        }
        if ((int)$record['owner_id'] !== (int)$user['id']) {
            Http::error('FORBIDDEN', 'Only the route owner can delete this route.', 403);
        }

        Database::pdo()->prepare('DELETE FROM routes WHERE id = :id')
            ->execute([':id' => (int)$record['id']]);
        Http::ok(['deleted' => true]);
    }

    public function toggleLike(string $code): never
    {
        Auth::verifyCsrfIfCookieAuth();
        $user = Auth::requireUser();
        $record = self::fetchByCode($code, $user);
        if ($record === null) {
            Http::error('NOT_FOUND', 'Route not found.', 404);
        }

        $pdo = Database::pdo();
        $routeId = (int)$record['id'];
        $userId = (int)$user['id'];

        $check = $pdo->prepare('SELECT 1 FROM route_likes WHERE route_id = :r AND user_id = :u');
        $check->execute([':r' => $routeId, ':u' => $userId]);
        if ($check->fetchColumn() !== false) {
            $pdo->prepare('DELETE FROM route_likes WHERE route_id = :r AND user_id = :u')
                ->execute([':r' => $routeId, ':u' => $userId]);
            $liked = false;
        } else {
            $pdo->prepare('INSERT INTO route_likes (route_id, user_id) VALUES (:r, :u)')
                ->execute([':r' => $routeId, ':u' => $userId]);
            $liked = true;
        }

        $cntStmt = $pdo->prepare('SELECT COUNT(*) FROM route_likes WHERE route_id = :r');
        $cntStmt->execute([':r' => $routeId]);
        $likesCount = (int)$cntStmt->fetchColumn();
        $pdo->prepare('UPDATE routes SET likes_count = :c WHERE id = :r')
            ->execute([':c' => $likesCount, ':r' => $routeId]);

        Http::ok(['liked' => $liked, 'likes_count' => $likesCount]);
    }

    public function exportGpx(string $code): never
    {
        $record = self::fetchByCode($code, Auth::currentUser());
        if ($record === null) {
            Http::error('NOT_FOUND', 'Route not found.', 404);
        }
        $polyline = json_decode((string)$record['polyline_geojson'], true) ?: [];
        $gpx = GpxExporter::build($record, $record['waypoints'], $polyline);

        header('Content-Type: application/gpx+xml; charset=utf-8');
        header('Content-Disposition: attachment; filename="geardex-' . preg_replace('/[^a-zA-Z0-9_-]/', '', $code) . '.gpx"');
        echo $gpx;
        exit;
    }

    public function exportGeoJson(string $code): never
    {
        $record = self::fetchByCode($code, Auth::currentUser());
        if ($record === null) {
            Http::error('NOT_FOUND', 'Route not found.', 404);
        }
        $polyline = json_decode((string)$record['polyline_geojson'], true) ?: [];
        $geojson = [
            'type' => 'FeatureCollection',
            'features' => [
                [
                    'type' => 'Feature',
                    'properties' => [
                        'code' => $record['short_code'],
                        'title' => $record['title'],
                        'distance_m' => (int)$record['distance_m'],
                        'vehicle_type' => $record['vehicle_type'],
                    ],
                    'geometry' => [
                        'type' => 'LineString',
                        'coordinates' => $polyline,
                    ],
                ],
            ],
        ];
        foreach ($record['waypoints'] as $wp) {
            $geojson['features'][] = [
                'type' => 'Feature',
                'properties' => [
                    'kind' => $wp['kind'],
                    'label' => $wp['label'],
                    'seq_order' => (int)$wp['seq_order'],
                ],
                'geometry' => [
                    'type' => 'Point',
                    'coordinates' => [(float)$wp['lng'], (float)$wp['lat']],
                ],
            ];
        }

        header('Content-Type: application/geo+json; charset=utf-8');
        header('Content-Disposition: attachment; filename="geardex-' . preg_replace('/[^a-zA-Z0-9_-]/', '', $code) . '.geojson"');
        echo json_encode($geojson, JSON_UNESCAPED_UNICODE | JSON_UNESCAPED_SLASHES);
        exit;
    }

    /**
     * @param array<string, mixed>|null $user
     * @return array<string, mixed>|null
     */
    public static function fetchByCode(string $code, ?array $user = null): ?array
    {
        $pdo = Database::pdo();
        $stmt = $pdo->prepare(
            'SELECT r.*, u.display_name AS owner_name
             FROM routes r
             INNER JOIN users u ON u.id = r.owner_id
             WHERE r.short_code = :code
             LIMIT 1'
        );
        $stmt->execute([':code' => $code]);
        $row = $stmt->fetch(PDO::FETCH_ASSOC);
        if ($row === false) {
            return null;
        }
        if ($row['visibility'] === 'private' && ($user === null || (int)$user['id'] !== (int)$row['owner_id'])) {
            return null;
        }

        $wpStmt = $pdo->prepare(
            'SELECT seq_order, lat, lng, label, kind
             FROM route_waypoints
             WHERE route_id = :route_id
             ORDER BY seq_order ASC'
        );
        $wpStmt->execute([':route_id' => (int)$row['id']]);
        $row['waypoints'] = $wpStmt->fetchAll(PDO::FETCH_ASSOC);
        return $row;
    }

    /**
     * @param array<string, mixed> $r
     * @return array<string, mixed>
     */
    public static function formatDetail(array $r): array
    {
        $polyline = json_decode((string)($r['polyline_geojson'] ?? '[]'), true);
        if (!is_array($polyline)) {
            $polyline = [];
        }
        $waypoints = array_map(static function (array $wp): array {
            return [
                'seq_order' => (int)$wp['seq_order'],
                'lat' => (float)$wp['lat'],
                'lng' => (float)$wp['lng'],
                'label' => $wp['label'],
                'kind' => $wp['kind'],
            ];
        }, $r['waypoints'] ?? []);

        return [
            'code' => $r['short_code'],
            'title' => $r['title'],
            'description' => $r['description'],
            'region' => $r['region'],
            'vehicle_type' => $r['vehicle_type'],
            'difficulty' => $r['difficulty'],
            'routing_mode' => $r['routing_mode'],
            'visibility' => $r['visibility'],
            'distance_m' => (int)$r['distance_m'],
            'duration_s' => (int)$r['duration_s'],
            'elevation_gain_m' => $r['elevation_gain_m'] !== null ? (int)$r['elevation_gain_m'] : null,
            'views_count' => (int)$r['views_count'],
            'likes_count' => (int)$r['likes_count'],
            'owner_id' => (int)$r['owner_id'],
            'owner_name' => $r['owner_name'] ?? '',
            'created_at' => $r['created_at'],
            'updated_at' => $r['updated_at'],
            'share_url' => Config::baseUrl() . '/r/' . $r['short_code'],
            'waypoints' => $waypoints,
            'polyline' => $polyline,
        ];
    }

    /**
     * @param array<string, mixed> $body
     * @return array<string, mixed>
     */
    private function validateRoutePayload(array $body): array
    {
        $title = trim((string)($body['title'] ?? ''));
        if ($title === '') {
            Http::error('INVALID_TITLE', 'Route title is required.', 422);
        }
        $title = mb_substr($title, 0, 120);
        $description = isset($body['description']) ? mb_substr(trim((string)$body['description']), 0, 2000) : null;
        $region = isset($body['region']) ? mb_substr(trim((string)$body['region']), 0, 80) : null;

        $vehicle = (string)($body['vehicle_type'] ?? 'any');
        if (!in_array($vehicle, PolylineHelper::VALID_VEHICLE_TYPES, true)) {
            $vehicle = 'any';
        }
        $difficulty = (string)($body['difficulty'] ?? 'easy');
        if (!in_array($difficulty, PolylineHelper::VALID_DIFFICULTIES, true)) {
            $difficulty = 'easy';
        }
        $routingMode = (string)($body['routing_mode'] ?? 'road');
        if (!in_array($routingMode, PolylineHelper::VALID_ROUTING_MODES, true)) {
            $routingMode = 'road';
        }
        $visibility = (string)($body['visibility'] ?? 'unlisted');
        if (!in_array($visibility, PolylineHelper::VALID_VISIBILITIES, true)) {
            $visibility = 'unlisted';
        }

        $rawWaypoints = $body['waypoints'] ?? [];
        if (!is_array($rawWaypoints) || count($rawWaypoints) < 2) {
            Http::error('INVALID_WAYPOINTS', 'At least 2 waypoints are required.', 422);
        }
        if (count($rawWaypoints) > 100) {
            Http::error('TOO_MANY_WAYPOINTS', 'Maximum 100 waypoints allowed.', 422);
        }

        $waypoints = [];
        foreach ($rawWaypoints as $idx => $wp) {
            if (!is_array($wp) || !isset($wp['lat'], $wp['lng'])) {
                Http::error('INVALID_WAYPOINT', 'Each waypoint must include lat and lng.', 422);
            }
            $lat = (float)$wp['lat'];
            $lng = (float)$wp['lng'];
            if (!PolylineHelper::isValidCoord($lat, $lng)) {
                Http::error('INVALID_COORD', 'Waypoint coordinates out of range.', 422);
            }
            $kind = (string)($wp['kind'] ?? ($idx === 0 ? 'start' : 'via'));
            if (!in_array($kind, PolylineHelper::VALID_WAYPOINT_KINDS, true)) {
                $kind = 'via';
            }
            $label = isset($wp['label']) ? mb_substr(trim((string)$wp['label']), 0, 100) : null;
            $waypoints[] = [
                'seq_order' => count($waypoints),
                'lat' => round($lat, 6),
                'lng' => round($lng, 6),
                'label' => $label !== '' ? $label : null,
                'kind' => $kind,
            ];
        }

        $polyline = PolylineHelper::normalizePolyline($body['polyline'] ?? []);
        if (count($polyline) < 2) {
            // Fall back to connecting waypoints directly.
            $polyline = array_map(static fn (array $w): array => [$w['lng'], $w['lat']], $waypoints);
        }

        return [
            'title' => $title,
            'description' => $description !== '' ? $description : null,
            'region' => $region !== '' ? $region : null,
            'vehicle_type' => $vehicle,
            'difficulty' => $difficulty,
            'routing_mode' => $routingMode,
            'visibility' => $visibility,
            'distance_m' => max(0, (int)($body['distance_m'] ?? 0)),
            'duration_s' => max(0, (int)($body['duration_s'] ?? 0)),
            'elevation_gain_m' => isset($body['elevation_gain_m']) ? max(0, (int)$body['elevation_gain_m']) : null,
            'waypoints' => $waypoints,
            'polyline' => $polyline,
        ];
    }

    /** @param array<int, array<string, mixed>> $waypoints */
    private function replaceWaypoints(PDO $pdo, int $routeId, array $waypoints): void
    {
        $pdo->prepare('DELETE FROM route_waypoints WHERE route_id = :id')
            ->execute([':id' => $routeId]);

        $ins = $pdo->prepare(
            'INSERT INTO route_waypoints (route_id, seq_order, lat, lng, label, kind)
             VALUES (:route_id, :seq_order, :lat, :lng, :label, :kind)'
        );
        foreach ($waypoints as $wp) {
            $ins->execute([
                ':route_id' => $routeId,
                ':seq_order' => $wp['seq_order'],
                ':lat' => $wp['lat'],
                ':lng' => $wp['lng'],
                ':label' => $wp['label'],
                ':kind' => $wp['kind'],
            ]);
        }
    }
}
