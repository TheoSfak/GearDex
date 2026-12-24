<?php
declare(strict_types=1);

namespace GearDex\Controllers;

use GearDex\Config;
use GearDex\Database;
use GearDex\Http;
use GearDex\RateLimiter;
use GearDex\Services\PolylineHelper;
use PDO;

final class RoutingController
{
    public function snap(): never
    {
        RateLimiter::enforce('routing_snap:' . Http::clientIp(), 60, 60);
        $body = Http::jsonBody();

        $mode = (string)($body['mode'] ?? 'road');
        $rawWps = $body['waypoints'] ?? [];
        if (!is_array($rawWps) || count($rawWps) < 2) {
            Http::error('INVALID_WAYPOINTS', 'At least 2 waypoints are required.', 422);
        }
        if (count($rawWps) > 50) {
            Http::error('TOO_MANY_WAYPOINTS', 'Maximum 50 waypoints for routing.', 422);
        }

        $coords = [];
        foreach ($rawWps as $wp) {
            if (!is_array($wp) || !isset($wp['lat'], $wp['lng'])) {
                Http::error('INVALID_WAYPOINT', 'Waypoint requires lat and lng.', 422);
            }
            $lat = (float)$wp['lat'];
            $lng = (float)$wp['lng'];
            if (!PolylineHelper::isValidCoord($lat, $lng)) {
                Http::error('INVALID_COORD', 'Coordinate out of range.', 422);
            }
            $coords[] = [round($lng, 6), round($lat, 6)];
        }

        if ($mode === 'offroad') {
            $dist = PolylineHelper::totalDistanceMeters($coords);
            Http::ok([
                'polyline' => $coords,
                'distance_m' => $dist,
                'duration_s' => (int)round($dist / 8.33), // ~30 km/h off-road estimate
                'provider' => 'direct',
            ]);
        }

        $cacheKey = hash('sha256', $mode . '|' . json_encode($coords));
        $pdo = Database::pdo();
        $cached = $pdo->prepare('SELECT response_json FROM routing_cache WHERE cache_key = :k LIMIT 1');
        $cached->execute([':k' => $cacheKey]);
        $row = $cached->fetch(PDO::FETCH_ASSOC);
        if ($row !== false) {
            $data = json_decode((string)$row['response_json'], true);
            if (is_array($data)) {
                Http::ok($data);
            }
        }

        $provider = strtolower(Config::get('ROUTING_PROVIDER', 'osrm'));
        $result = $provider === 'ors'
            ? $this->callOrs($coords)
            : $this->callOsrm($coords);

        if ($result === null) {
            // Graceful fallback to straight lines if upstream router is unavailable.
            $dist = PolylineHelper::totalDistanceMeters($coords);
            Http::ok([
                'polyline' => $coords,
                'distance_m' => $dist,
                'duration_s' => (int)round($dist / 13.89),
                'provider' => 'fallback_direct',
            ]);
        }

        $save = $pdo->prepare(
            'INSERT INTO routing_cache (cache_key, response_json)
             VALUES (:k, :j)
             ON DUPLICATE KEY UPDATE response_json = :j2, created_at = UTC_TIMESTAMP()'
        );
        $json = json_encode($result);
        $save->execute([':k' => $cacheKey, ':j' => $json, ':j2' => $json]);

        Http::ok($result);
    }

    /**
     * @param array<int, array{0: float, 1: float}> $coords
     * @return array<string, mixed>|null
     */
    private function callOsrm(array $coords): ?array
    {
        $base = rtrim(Config::get('OSRM_BASE_URL', 'https://router.project-osrm.org'), '/');
        $joined = implode(';', array_map(static fn (array $c): string => $c[0] . ',' . $c[1], $coords));
        $url = "{$base}/route/v1/driving/{$joined}?overview=full&geometries=geojson";

        $ctx = stream_context_create([
            'http' => [
                'method' => 'GET',
                'timeout' => 8,
                'header' => "User-Agent: GearDexRoutes/1.0\r\n",
            ],
        ]);
        $raw = @file_get_contents($url, false, $ctx);
        if ($raw === false) {
            return null;
        }
        $json = json_decode($raw, true);
        if (!is_array($json) || empty($json['routes'][0]['geometry']['coordinates'])) {
            return null;
        }
        $route = $json['routes'][0];
        return [
            'polyline' => PolylineHelper::normalizePolyline($route['geometry']['coordinates']),
            'distance_m' => (int)round((float)($route['distance'] ?? 0)),
            'duration_s' => (int)round((float)($route['duration'] ?? 0)),
            'provider' => 'osrm',
        ];
    }

    /**
     * @param array<int, array{0: float, 1: float}> $coords
     * @return array<string, mixed>|null
     */
    private function callOrs(array $coords): ?array
    {
        $apiKey = Config::get('ORS_API_KEY', '');
        if ($apiKey === '') {
            return $this->callOsrm($coords);
        }

        $payload = json_encode(['coordinates' => $coords]);
        $ctx = stream_context_create([
            'http' => [
                'method' => 'POST',
                'timeout' => 8,
                'header' => implode("\r\n", [
                    'Content-Type: application/json',
                    'Authorization: ' . $apiKey,
                    'User-Agent: GearDexRoutes/1.0',
                ]) . "\r\n",
                'content' => $payload,
            ],
        ]);
        $raw = @file_get_contents('https://api.openrouteservice.org/v2/directions/driving-car/geojson', false, $ctx);
        if ($raw === false) {
            return null;
        }
        $json = json_decode($raw, true);
        $feat = $json['features'][0] ?? null;
        if (!is_array($feat) || empty($feat['geometry']['coordinates'])) {
            return null;
        }
        $summary = $feat['properties']['summary'] ?? [];
        return [
            'polyline' => PolylineHelper::normalizePolyline($feat['geometry']['coordinates']),
            'distance_m' => (int)round((float)($summary['distance'] ?? 0)),
            'duration_s' => (int)round((float)($summary['duration'] ?? 0)),
            'provider' => 'ors',
        ];
    }
}
