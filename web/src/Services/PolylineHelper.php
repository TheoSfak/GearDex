<?php
declare(strict_types=1);

namespace GearDex\Services;

final class PolylineHelper
{
    public const VALID_VEHICLE_TYPES = ['car', 'motorcycle', 'atv', 'any'];
    public const VALID_DIFFICULTIES = ['easy', 'medium', 'hard'];
    public const VALID_ROUTING_MODES = ['road', 'offroad'];
    public const VALID_VISIBILITIES = ['public', 'unlisted', 'private'];
    public const VALID_WAYPOINT_KINDS = ['start', 'via', 'fuel', 'food', 'viewpoint', 'end'];

    public static function isValidCoord(float $lat, float $lng): bool
    {
        return is_finite($lat) && is_finite($lng)
            && $lat >= -90.0 && $lat <= 90.0
            && $lng >= -180.0 && $lng <= 180.0;
    }

    /**
     * Validates a GeoJSON LineString coordinate array [[lng, lat], ...].
     *
     * @param mixed $raw
     * @return array<int, array{0: float, 1: float}>
     */
    public static function normalizePolyline($raw): array
    {
        if (!is_array($raw)) {
            return [];
        }
        $out = [];
        foreach ($raw as $pt) {
            if (!is_array($pt) || count($pt) < 2) {
                continue;
            }
            $lng = (float)$pt[0];
            $lat = (float)$pt[1];
            if (!self::isValidCoord($lat, $lng)) {
                continue;
            }
            $out[] = [round($lng, 6), round($lat, 6)];
        }
        return array_slice($out, 0, 20000);
    }

    /**
     * Computes bounding box [minLat, minLng, maxLat, maxLng] from [[lng, lat], ...].
     *
     * @param array<int, array{0: float, 1: float}> $coords
     * @return array{min_lat: float, min_lng: float, max_lat: float, max_lng: float}
     */
    public static function boundingBox(array $coords): array
    {
        $minLat = 90.0;
        $maxLat = -90.0;
        $minLng = 180.0;
        $maxLng = -180.0;

        foreach ($coords as [$lng, $lat]) {
            if ($lat < $minLat) $minLat = $lat;
            if ($lat > $maxLat) $maxLat = $lat;
            if ($lng < $minLng) $minLng = $lng;
            if ($lng > $maxLng) $maxLng = $lng;
        }

        return [
            'min_lat' => $minLat,
            'min_lng' => $minLng,
            'max_lat' => $maxLat,
            'max_lng' => $maxLng,
        ];
    }

    /**
     * Total distance in meters along [[lng, lat], ...].
     *
     * @param array<int, array{0: float, 1: float}> $coords
     */
    public static function totalDistanceMeters(array $coords): int
    {
        $sum = 0.0;
        $count = count($coords);
        for ($i = 1; $i < $count; $i++) {
            $sum += self::haversineMeters(
                $coords[$i - 1][1],
                $coords[$i - 1][0],
                $coords[$i][1],
                $coords[$i][0]
            );
        }
        return (int)round($sum);
    }

    public static function haversineMeters(float $lat1, float $lng1, float $lat2, float $lng2): float
    {
        $r = 6371000.0;
        $dLat = deg2rad($lat2 - $lat1);
        $dLng = deg2rad($lng2 - $lng1);
        $a = sin($dLat / 2) ** 2
            + cos(deg2rad($lat1)) * cos(deg2rad($lat2)) * sin($dLng / 2) ** 2;
        return $r * 2 * atan2(sqrt($a), sqrt(max(0.0, 1.0 - $a)));
    }
}
