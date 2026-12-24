document.addEventListener('DOMContentLoaded', () => {
    const code = window.GEARDEX_LIVE_CODE;
    if (!code) return;

    const map = L.map('live-map').setView([37.9838, 23.7275], 11);
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
        maxZoom: 19,
        attribution: '&copy; OpenStreetMap contributors'
    }).addTo(map);

    const statusEl = document.getElementById('live-status');
    const titleEl = document.getElementById('live-title');
    const routeLinkEl = document.getElementById('live-route-link');
    const ridersListEl = document.getElementById('riders-list');
    const shareBtn = document.getElementById('btn-live-ping-toggle');

    let routeLoaded = false;
    let riderMarkers = new Map();
    let watchId = null;
    let lastPingMs = 0;

    const escapeHtml = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({
        '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
    }[c]));

    const loadRouteOverlay = async (routeCode) => {
        if (routeLoaded) return;
        routeLoaded = true;
        routeLinkEl.href = '/r/' + encodeURIComponent(routeCode);
        const res = await fetch('/api/v1/routes/' + encodeURIComponent(routeCode));
        const json = await res.json();
        if (!json.ok) return;
        const pts = (json.data.polyline || []).map(([lng, lat]) => [lat, lng]);
        if (pts.length >= 2) {
            const line = L.polyline(pts, { color: '#1976D2', weight: 5, opacity: 0.9 }).addTo(map);
            map.fitBounds(line.getBounds(), { padding: [36, 36] });
        }
    };

    const poll = async () => {
        try {
            const res = await fetch('/api/v1/live/sessions/' + encodeURIComponent(code));
            const json = await res.json();
            if (!json.ok) {
                statusEl.textContent = 'ENDED';
                return;
            }
            const s = json.data;
            titleEl.textContent = s.title || s.route_title || 'Live Ride';
            statusEl.textContent = s.status.toUpperCase();
            await loadRouteOverlay(s.route_code);

            ridersListEl.innerHTML = '';
            const activeIds = new Set();
            for (const r of s.riders) {
                activeIds.add(r.user_id);
                const ll = [r.lat, r.lng];
                if (!riderMarkers.has(r.user_id)) {
                    const m = L.circleMarker(ll, {
                        radius: 8, fillColor: '#D32F2F', color: '#FFFFFF', weight: 2.5, fillOpacity: 1
                    }).addTo(map).bindTooltip(r.display_name, { permanent: true, direction: 'top' });
                    riderMarkers.set(r.user_id, m);
                } else {
                    riderMarkers.get(r.user_id).setLatLng(ll);
                }
                const li = document.createElement('li');
                const spd = r.speed_kmh !== null ? `${Math.round(r.speed_kmh)} km/h` : '—';
                li.innerHTML = `<span>${escapeHtml(r.display_name)}</span><strong>${spd}</strong>`;
                ridersListEl.appendChild(li);
            }
            for (const [uid, marker] of riderMarkers.entries()) {
                if (!activeIds.has(uid)) {
                    map.removeLayer(marker);
                    riderMarkers.delete(uid);
                }
            }
        } catch (err) {
            console.warn(err);
        }
    };

    shareBtn?.addEventListener('click', () => {
        if (!window.GEARDEX_CONFIG.user) {
            document.getElementById('btn-open-auth')?.click();
            return;
        }
        if (watchId !== null) {
            navigator.geolocation.clearWatch(watchId);
            watchId = null;
            shareBtn.textContent = window.t('btn_share_my_gps');
            return;
        }
        shareBtn.textContent = window.t('btn_stop_sharing');
        watchId = navigator.geolocation.watchPosition((pos) => {
            const now = Date.now();
            if (now - lastPingMs < 4000) return;
            lastPingMs = now;
            fetch('/api/v1/live/sessions/' + encodeURIComponent(code) + '/ping', {
                method: 'POST',
                headers: {
                    'Content-Type': 'application/json',
                    'X-CSRF-Token': window.GEARDEX_CONFIG.csrfToken
                },
                body: JSON.stringify({
                    lat: pos.coords.latitude,
                    lng: pos.coords.longitude,
                    heading: pos.coords.heading ?? null,
                    speed_kmh: pos.coords.speed !== null && pos.coords.speed >= 0 ? pos.coords.speed * 3.6 : null,
                    accuracy_m: pos.coords.accuracy ?? null
                })
            }).then(() => poll()).catch(() => {});
        }, () => {}, { enableHighAccuracy: true, maximumAge: 2000 });
    });

    document.getElementById('btn-copy-live-link')?.addEventListener('click', async (e) => {
        try {
            await navigator.clipboard.writeText(location.href);
            e.currentTarget.textContent = window.t('btn_copied');
            setTimeout(() => { e.currentTarget.textContent = window.t('btn_copy_link'); }, 1800);
        } catch {
            prompt('Copy link:', location.href);
        }
    });

    poll();
    setInterval(poll, 5000);
});
