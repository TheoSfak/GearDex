document.addEventListener('DOMContentLoaded', () => {
    const map = L.map('planner-map').setView([37.9838, 23.7275], 10);
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
        maxZoom: 19,
        attribution: '&copy; OpenStreetMap contributors'
    }).addTo(map);

    let waypoints = [];
    let markers = [];
    let routeLine = null;
    let routingMode = 'road';
    let lastPolyline = [];
    let lastDistanceM = 0;
    let lastDurationS = 0;
    let myLocMarker = null;

    const distEl = document.getElementById('stat-distance');
    const durEl = document.getElementById('stat-duration');
    const wpListEl = document.getElementById('waypoint-list');
    const errEl = document.getElementById('planner-error');

    const syncKinds = () => {
        waypoints.forEach((wp, i) => {
            if (wp.customKind) return;
            wp.kind = i === 0 ? 'start' : (i === waypoints.length - 1 ? 'end' : 'via');
        });
    };

    const renderList = () => {
        syncKinds();
        wpListEl.innerHTML = '';
        waypoints.forEach((wp, i) => {
            const li = document.createElement('li');
            li.innerHTML = `
                <span><span class="wp-kind">${wp.kind.toUpperCase()}</span> #${i + 1} (${wp.lat.toFixed(4)}, ${wp.lng.toFixed(4)})</span>
                <button type="button" class="btn-ghost-sm" data-idx="${i}">&times;</button>`;
            li.querySelector('button').addEventListener('click', () => {
                waypoints.splice(i, 1);
                refreshAll();
            });
            wpListEl.appendChild(li);
        });
    };

    const renderMarkers = () => {
        markers.forEach((m) => map.removeLayer(m));
        markers = [];
        waypoints.forEach((wp, i) => {
            const marker = L.marker([wp.lat, wp.lng], { draggable: true }).addTo(map);
            marker.bindTooltip(`${i + 1}: ${wp.kind.toUpperCase()}`);
            marker.on('dragend', () => {
                const pos = marker.getLatLng();
                waypoints[i].lat = pos.lat;
                waypoints[i].lng = pos.lng;
                refreshAll();
            });
            markers.push(marker);
        });
    };

    const drawPolyline = (coords) => {
        if (routeLine) map.removeLayer(routeLine);
        if (!coords || coords.length < 2) {
            routeLine = null;
            return;
        }
        const latLngs = coords.map(([lng, lat]) => [lat, lng]);
        routeLine = L.polyline(latLngs, { color: '#1976D2', weight: 5, opacity: 0.9 }).addTo(map);
    };

    const computeRoute = async () => {
        if (waypoints.length < 2) {
            lastPolyline = [];
            lastDistanceM = 0;
            lastDurationS = 0;
            drawPolyline([]);
            distEl.textContent = '0.0 km';
            durEl.textContent = '0 min';
            return;
        }
        try {
            const res = await fetch('/api/v1/routing/snap', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({
                    mode: routingMode,
                    waypoints: waypoints.map((w) => ({ lat: w.lat, lng: w.lng }))
                })
            });
            const json = await res.json();
            if (json.ok) {
                lastPolyline = json.data.polyline;
                lastDistanceM = json.data.distance_m;
                lastDurationS = json.data.duration_s;
                drawPolyline(lastPolyline);
                distEl.textContent = (lastDistanceM / 1000).toFixed(1) + ' km';
                durEl.textContent = Math.round(lastDurationS / 60) + ' min';
            }
        } catch (err) {
            console.error(err);
        }
    };

    const refreshAll = () => {
        renderList();
        renderMarkers();
        computeRoute();
    };

    map.on('click', (e) => {
        waypoints.push({ lat: e.latlng.lat, lng: e.latlng.lng, kind: 'via', customKind: false });
        refreshAll();
    });

    document.getElementById('btn-undo').addEventListener('click', () => {
        waypoints.pop();
        refreshAll();
    });
    document.getElementById('btn-clear').addEventListener('click', () => {
        waypoints = [];
        refreshAll();
    });
    document.getElementById('btn-mode-road').addEventListener('click', (e) => {
        routingMode = 'road';
        e.currentTarget.classList.add('active');
        document.getElementById('btn-mode-offroad').classList.remove('active');
        computeRoute();
    });
    document.getElementById('btn-mode-offroad').addEventListener('click', (e) => {
        routingMode = 'offroad';
        e.currentTarget.classList.add('active');
        document.getElementById('btn-mode-road').classList.remove('active');
        computeRoute();
    });
    document.getElementById('btn-locate-me').addEventListener('click', () => {
        navigator.geolocation?.getCurrentPosition((pos) => {
            const latlng = [pos.coords.latitude, pos.coords.longitude];
            if (myLocMarker) map.removeLayer(myLocMarker);
            myLocMarker = L.circleMarker(latlng, {
                radius: 8, fillColor: '#1976D2', color: '#fff', weight: 2, fillOpacity: 1
            }).addTo(map);
            map.setView(latlng, 13);
        });
    });

    document.getElementById('save-route-form').addEventListener('submit', async (e) => {
        e.preventDefault();
        errEl.classList.add('hidden');
        if (!window.GEARDEX_CONFIG.user) {
            document.getElementById('btn-open-auth')?.click();
            return;
        }
        if (waypoints.length < 2) {
            errEl.textContent = 'Add at least 2 points on the map.';
            errEl.classList.remove('hidden');
            return;
        }
        const payload = {
            title: document.getElementById('route-title').value.trim(),
            region: document.getElementById('route-region').value.trim(),
            description: document.getElementById('route-desc').value.trim(),
            vehicle_type: document.getElementById('route-vehicle').value,
            difficulty: document.getElementById('route-difficulty').value,
            visibility: document.getElementById('route-visibility').value,
            routing_mode: routingMode,
            distance_m: lastDistanceM,
            duration_s: lastDurationS,
            waypoints: waypoints.map((w) => ({ lat: w.lat, lng: w.lng, kind: w.kind })),
            polyline: lastPolyline
        };

        const res = await fetch('/api/v1/routes', {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json',
                'X-CSRF-Token': window.GEARDEX_CONFIG.csrfToken
            },
            body: JSON.stringify(payload)
        });
        const json = await res.json();
        if (!json.ok) {
            errEl.textContent = json.error?.message || 'Could not save route.';
            errEl.classList.remove('hidden');
            return;
        }
        location.href = '/r/' + encodeURIComponent(json.data.code);
    });
});
