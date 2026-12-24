<?php
/** @var string $sessionCode */
use GearDex\Http;
?>
<div class="viewer-layout">
    <aside class="viewer-sidebar">
        <div class="route-card-top">
            <span class="badge badge-live">LIVE</span>
            <span class="badge badge-muted" id="live-status">CONNECTING...</span>
        </div>
        <h1 id="live-title">Live Ride</h1>
        <p class="route-meta">Code: <strong><?= Http::e($sessionCode) ?></strong></p>

        <div class="action-stack">
            <button type="button" id="btn-live-ping-toggle" class="btn-primary w-full" data-i18n="btn_share_my_gps">Share My Live GPS</button>
            <button type="button" id="btn-copy-live-link" class="btn-secondary w-full" data-i18n="btn_copy_link">Copy Share Link</button>
            <a id="live-route-link" href="/" class="btn-ghost-sm w-full text-center" data-i18n="btn_view_route">View Route</a>
        </div>

        <h3 class="section-sub" data-i18n="label_riders">Active Riders</h3>
        <ul id="riders-list" class="waypoint-list"></ul>
    </aside>
    <div id="live-map" class="map-canvas"></div>
</div>

<script>
    window.GEARDEX_LIVE_CODE = <?= json_encode($sessionCode, JSON_HEX_TAG | JSON_HEX_APOS | JSON_HEX_QUOT | JSON_HEX_AMP) ?>;
</script>
<script src="/assets/js/live.js"></script>
