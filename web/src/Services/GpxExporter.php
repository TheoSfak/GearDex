<?php
declare(strict_types=1);

namespace GearDex\Services;

final class GpxExporter
{
    /**
     * @param array<string, mixed> $route
     * @param array<int, array<string, mixed>> $waypoints
     * @param array<int, array{0: float, 1: float}> $polyline
     */
    public static function build(array $route, array $waypoints, array $polyline): string
    {
        $esc = static fn (string $v): string => htmlspecialchars($v, ENT_XML1 | ENT_COMPAT, 'UTF-8');
        $title = $esc((string)($route['title'] ?? 'GearDex Route'));
        $desc = $esc((string)($route['description'] ?? ''));

        $lines = [
            '<?xml version="1.0" encoding="UTF-8"?>',
            '<gpx version="1.1" creator="GearDex Routes" xmlns="http://www.topografix.com/GPX/1/1">',
            '  <metadata>',
            '    <name>' . $title . '</name>',
            '    <desc>' . $desc . '</desc>',
            '  </metadata>',
        ];

        foreach ($waypoints as $wp) {
            $lat = number_format((float)$wp['lat'], 6, '.', '');
            $lng = number_format((float)$wp['lng'], 6, '.', '');
            $name = $esc((string)($wp['label'] ?: ucfirst((string)$wp['kind'])));
            $sym = $esc((string)$wp['kind']);
            $lines[] = "  <wpt lat=\"{$lat}\" lon=\"{$lng}\"><name>{$name}</name><sym>{$sym}</sym></wpt>";
        }

        $lines[] = '  <trk>';
        $lines[] = '    <name>' . $title . '</name>';
        $lines[] = '    <trkseg>';
        foreach ($polyline as [$lng, $lat]) {
            $latS = number_format((float)$lat, 6, '.', '');
            $lngS = number_format((float)$lng, 6, '.', '');
            $lines[] = "      <trkpt lat=\"{$latS}\" lon=\"{$lngS}\" />";
        }
        $lines[] = '    </trkseg>';
        $lines[] = '  </trk>';
        $lines[] = '</gpx>';

        return implode("\n", $lines) . "\n";
    }
}
