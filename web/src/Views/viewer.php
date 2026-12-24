<?php
/** @var array<string, mixed> $route */
use GearDex\Http;
$distKm = number_format(((int)$route['distance_m']) / 1000, 1);
$durMin = (int)round(((int)$route['duration_s']) / 60);
?>
<div class="viewer-layout">
    <aside class="viewer-sidebar">
        <div class="route-card-top">
            <span class="badge"><?= Http::e(strtoupper((string)$route['vehicle_type'])) ?></span>
            <span class="badge badge-muted"><?= Http::e(strtoupper((string)$route['difficulty'])) ?></span>
            <span class="badge badge-muted"><?= Http::e(strtoupper((string)$route['routing_mode'])) ?></span>
        </div>
        <h1><?= Http::e((string)$route['title']) ?></h1>
        <?php if (!empty($route['description'])): ?>
            <p class="route-desc"><?= nl2br(Http::e((string)$route['description'])) ?></p>
        <?php endif; ?>
        <p class="route-meta">
            <?= Http::e((string)$route['owner_name']) ?>
            <?php if (!empty($route['region'])): ?> · <?= Http::e((string)$route['region']) ?><?php endif; ?>
        </p>

        <div class="stats-row">
            <div class="stat-box">
                <span class="stat-label" data-i18n="stat_distance">Distance</span>
                <strong><?= $distKm ?> km</strong>
            </div>
            <div class="stat-box">
                <span class="stat-label" data-i18n="stat_duration">Est. Time</span>
                <strong><?= $durMin ?> min</strong>
            </div>
        </div>

        <div class="live-hud hidden" id="live-hud">
            <div><strong id="hud-speed">0 km/h</strong> · <span id="hud-remaining">-- km</span></div>
            <span id="hud-offroute" class="badge badge-warn hidden" data-i18n="off_route">Off route</span>
        </div>

        <div class="action-stack">
            <button type="button" id="btn-follow-gps" class="btn-primary w-full" data-i18n="btn_follow_gps">Start Live GPS</button>
            <button type="button" id="btn-share-link" class="btn-secondary w-full" data-i18n="btn_copy_link">Copy Share Link</button>
            <a href="/api/v1/routes/<?= Http::e((string)$route['code']) ?>/gpx" class="btn-secondary w-full text-center" data-i18n="btn_download_gpx">Download GPX</a>
            <button type="button" id="btn-start-group" class="btn-ghost-sm w-full" data-i18n="btn_start_group">Start Group Live Ride</button>
            <a href="geardex://routes/<?= Http::e((string)$route['code']) ?>" class="btn-ghost-sm w-full text-center" data-i18n="btn_open_app">Open in GearDex App</a>
        </div>

        <h3 class="section-sub" data-i18n="label_waypoints">Waypoints</h3>
        <ul class="waypoint-list">
            <?php foreach ($route['waypoints'] as $wp): ?>
                <li>
                    <span class="wp-kind"><?= Http::e(strtoupper((string)$wp['kind'])) ?></span>
                    <span><?= Http::e((string)($wp['label'] ?: ($wp['lat'] . ', ' . $wp['lng']))) ?></span>
                </li>
            <?php endforeach; ?>
        </ul>
    </aside>
    <div id="viewer-map" class="map-canvas"></div>
</div>

<script>
    window.GEARDEX_ROUTE = <?= json_encode($route, JSON_HEX_TAG | JSON_HEX_APOS | JSON_HEX_QUOT | JSON_HEX_AMP) ?>;
</script>
<script src="/assets/js/viewer.js"></script>
