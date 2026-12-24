document.addEventListener('DOMContentLoaded', () => {
    const route = window.GEARDEX_ROUTE;
    if (!route) return;

    const map = L.map('viewer-map').setView([37.9838, 23.7275], 11);
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
        maxZoom: 19,
        attribution: '&copy; OpenStreetMap contributors'
    }).addTo(map);

    const latLngs = (route.polyline || []).map(([lng, lat]) => [lat, lng]);
    if (latLngs.length >= 2) {
        L.polyline(latLngs, { color: '#FFFFFF', weight: 9, opacity: 0.9 }).addTo(map);
        const line = L.polyline(latLngs, { color: '#1976D2', weight: 5, opacity: 0.95 }).addTo(map);
        map.fitBounds(line.getBounds(), { padding: [36, 36] });
    }

    (route.waypoints || []).forEach((wp) => {
        L.marker([wp.lat, wp.lng])
            .addTo(map)
            .bindPopup(`<strong>${wp.kind.toUpperCase()}</strong><br>${wp.label || ''}`);
    });

    // Live GPS overlay
    let watchId = null;
    let userDot = null;
    let accCircle = null;
    const followBtn = document.getElementById('btn-follow-gps');
    const hud = document.getElementById('live-hud');
    const hudSpeed = document.getElementById('hud-speed');
    const hudRem = document.getElementById('hud-remaining');
    const hudOff = document.getElementById('hud-offroute');

    const haversine = (lat1, lng1, lat2, lng2) => {
        const R = 6371000;
        const toRad = (d) => (d * Math.PI) / 180;
        const dLat = toRad(lat2 - lat1);
        const dLng = toRad(lng2 - lng1);
        const a = Math.sin(dLat / 2) ** 2 + Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLng / 2) ** 2;
        return R * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(Math.max(0, 1 - a)));
    };

    const minDistToRoute = (lat, lng) => {
        let best = Infinity;
        for (const [pLat, pLng] of latLngs) {
            const d = haversine(lat, lng, pLat, pLng);
            if (d < best) best = d;
        }
        return best;
    };

    followBtn?.addEventListener('click', () => {
        if (watchId !== null) {
            navigator.geolocation.clearWatch(watchId);
            watchId = null;
            followBtn.textContent = window.t('btn_follow_gps');
            hud?.classList.add('hidden');
            return;
        }
        if (!navigator.geolocation) {
            alert('Geolocation is not supported by this browser.');
            return;
        }
        followBtn.textContent = window.t('btn_stop_gps');
        hud?.classList.remove('hidden');

        watchId = navigator.geolocation.watchPosition((pos) => {
            const { latitude: lat, longitude: lng, accuracy, speed } = pos.coords;
            const ll = [lat, lng];
            if (!userDot) {
                userDot = L.circleMarker(ll, {
                    radius: 8, fillColor: '#1976D2', color: '#FFFFFF', weight: 3, fillOpacity: 1
                }).addTo(map);
                accCircle = L.circle(ll, {
                    radius: accuracy || 20, color: '#1976D2', weight: 1, fillOpacity: 0.14
                }).addTo(map);
            } else {
                userDot.setLatLng(ll);
                accCircle.setLatLng(ll).setRadius(accuracy || 20);
            }
            map.panTo(ll, { animate: true });

            const speedKmh = speed !== null && speed >= 0 ? (speed * 3.6).toFixed(0) : '0';
            hudSpeed.textContent = speedKmh + ' km/h';

            if (latLngs.length >= 2) {
                const end = latLngs[latLngs.length - 1];
                const remKm = (haversine(lat, lng, end[0], end[1]) / 1000).toFixed(1);
                hudRem.textContent = remKm + ' km';
                const offDist = minDistToRoute(lat, lng);
                hudOff?.classList.toggle('hidden', offDist <= 80);
            }
        }, (err) => {
            console.warn('GPS error', err);
        }, { enableHighAccuracy: true, maximumAge: 2000, timeout: 10000 });
    });

    document.getElementById('btn-share-link')?.addEventListener('click', async (e) => {
        const url = location.href;
        try {
            await navigator.clipboard.writeText(url);
            e.currentTarget.textContent = window.t('btn_copied');
            setTimeout(() => { e.currentTarget.textContent = window.t('btn_copy_link'); }, 1800);
        } catch {
            prompt('Copy link:', url);
        }
    });

    document.getElementById('btn-start-group')?.addEventListener('click', async () => {
        if (!window.GEARDEX_CONFIG.user) {
            document.getElementById('btn-open-auth')?.click();
            return;
        }
        const res = await fetch('/api/v1/live/sessions', {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json',
                'X-CSRF-Token': window.GEARDEX_CONFIG.csrfToken
            },
            body: JSON.stringify({ route_code: route.code, title: route.title })
        });
        const json = await res.json();
        if (json.ok) {
            location.href = '/live/' + encodeURIComponent(json.data.session_code);
        } else {
            alert(json.error?.message || 'Could not start live session.');
        }
    });
});
