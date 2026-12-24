<section class="container">
    <div class="hero">
        <div>
            <h1 data-i18n="explore_title">Discover & Share Driving Routes</h1>
            <p data-i18n="explore_subtitle">Plot car, motorcycle, and ATV routes, share a link, and follow them live with GPS.</p>
        </div>
        <a href="/plan" class="btn-primary" data-i18n="nav_plan">+ Plan Route</a>
    </div>

    <div class="filters-bar">
        <input id="filter-q" type="search" data-i18n-placeholder="explore_search" placeholder="Search routes or region...">
        <select id="filter-vehicle">
            <option value="" data-i18n="filter_all_vehicles">All vehicles</option>
            <option value="car" data-i18n="vehicle_car">Car</option>
            <option value="motorcycle" data-i18n="vehicle_motorcycle">Motorcycle</option>
            <option value="atv" data-i18n="vehicle_atv">ATV / Off-road</option>
        </select>
        <select id="filter-difficulty">
            <option value="" data-i18n="filter_all_diff">All difficulties</option>
            <option value="easy" data-i18n="diff_easy">Easy</option>
            <option value="medium" data-i18n="diff_medium">Medium</option>
            <option value="hard" data-i18n="diff_hard">Hard</option>
        </select>
        <button type="button" id="btn-filter-mine" class="btn-ghost-sm" data-i18n="filter_mine">My routes</button>
    </div>

    <div id="routes-grid" class="routes-grid"></div>
    <p id="routes-empty" class="empty-state hidden" data-i18n="explore_empty">No routes found yet. Plan the first one!</p>
</section>

<script>
document.addEventListener('DOMContentLoaded', () => {
    const grid = document.getElementById('routes-grid');
    const empty = document.getElementById('routes-empty');
    const qInput = document.getElementById('filter-q');
    const vehicleSel = document.getElementById('filter-vehicle');
    const diffSel = document.getElementById('filter-difficulty');
    const mineBtn = document.getElementById('btn-filter-mine');
    let mineOnly = false;

    const load = async () => {
        const params = new URLSearchParams();
        if (qInput.value.trim()) params.set('q', qInput.value.trim());
        if (vehicleSel.value) params.set('vehicle_type', vehicleSel.value);
        if (diffSel.value) params.set('difficulty', diffSel.value);
        if (mineOnly) params.set('mine', '1');

        const res = await fetch('/api/v1/routes?' + params.toString());
        const json = await res.json();
        grid.innerHTML = '';

        if (!json.ok || !json.data.items.length) {
            empty.classList.remove('hidden');
            return;
        }
        empty.classList.add('hidden');
        for (const r of json.data.items) {
            const card = document.createElement('a');
            card.className = 'route-card';
            card.href = '/r/' + encodeURIComponent(r.code);
            const km = (r.distance_m / 1000).toFixed(1);
            const mins = Math.round(r.duration_s / 60);
            card.innerHTML = `
                <div class="route-card-top">
                    <span class="badge">${escapeHtml(r.vehicle_type.toUpperCase())}</span>
                    <span class="badge badge-muted">${escapeHtml(r.difficulty.toUpperCase())}</span>
                </div>
                <h3>${escapeHtml(r.title)}</h3>
                <p class="route-meta">${km} km · ${mins} min ${r.region ? '· ' + escapeHtml(r.region) : ''}</p>
                <div class="route-card-footer">
                    <span>by ${escapeHtml(r.owner_name || 'Rider')}</span>
                    <span>&#9829; ${r.likes_count}</span>
                </div>`;
            grid.appendChild(card);
        }
    };

    const escapeHtml = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({
        '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
    }[c]));

    qInput.addEventListener('input', () => { clearTimeout(window._qT); window._qT = setTimeout(load, 250); });
    vehicleSel.addEventListener('change', load);
    diffSel.addEventListener('change', load);
    mineBtn.addEventListener('click', () => {
        if (!window.GEARDEX_CONFIG.user) {
            document.getElementById('btn-open-auth')?.click();
            return;
        }
        mineOnly = !mineOnly;
        mineBtn.classList.toggle('active', mineOnly);
        load();
    });
    load();
});
</script>
