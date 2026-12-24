<div class="planner-layout">
    <aside class="planner-sidebar">
        <h2 data-i18n="planner_title">Plan Your Route</h2>
        <p class="hint" data-i18n="planner_hint">Click on the map to add Start, Via, and End points. Drag markers to re-route.</p>

        <div class="stats-row">
            <div class="stat-box">
                <span class="stat-label" data-i18n="stat_distance">Distance</span>
                <strong id="stat-distance">0.0 km</strong>
            </div>
            <div class="stat-box">
                <span class="stat-label" data-i18n="stat_duration">Est. Time</span>
                <strong id="stat-duration">0 min</strong>
            </div>
        </div>

        <div class="btn-row">
            <button type="button" id="btn-mode-road" class="btn-chip active" data-i18n="mode_road">Snap to Road</button>
            <button type="button" id="btn-mode-offroad" class="btn-chip" data-i18n="mode_offroad">Off-Road Line</button>
        </div>

        <div class="btn-row">
            <button type="button" id="btn-undo" class="btn-ghost-sm" data-i18n="btn_undo">Undo</button>
            <button type="button" id="btn-clear" class="btn-ghost-sm" data-i18n="btn_clear">Clear</button>
            <button type="button" id="btn-locate-me" class="btn-ghost-sm" data-i18n="btn_my_loc">My GPS</button>
        </div>

        <ul id="waypoint-list" class="waypoint-list"></ul>

        <form id="save-route-form">
            <div class="field">
                <label for="route-title" data-i18n="label_title">Title</label>
                <input id="route-title" type="text" required maxlength="120" placeholder="Athens – Sounio">
            </div>
            <div class="field">
                <label for="route-region" data-i18n="label_region">Region (optional)</label>
                <input id="route-region" type="text" maxlength="80" placeholder="Attica">
            </div>
            <div class="field">
                <label for="route-desc" data-i18n="label_desc">Notes</label>
                <textarea id="route-desc" rows="2" maxlength="2000"></textarea>
            </div>
            <div class="field-row">
                <div class="field">
                    <label for="route-vehicle" data-i18n="label_vehicle">Vehicle</label>
                    <select id="route-vehicle">
                        <option value="motorcycle" data-i18n="vehicle_motorcycle">Motorcycle</option>
                        <option value="car" data-i18n="vehicle_car">Car</option>
                        <option value="atv" data-i18n="vehicle_atv">ATV</option>
                        <option value="any" data-i18n="vehicle_any">Any</option>
                    </select>
                </div>
                <div class="field">
                    <label for="route-difficulty" data-i18n="label_difficulty">Difficulty</label>
                    <select id="route-difficulty">
                        <option value="easy" data-i18n="diff_easy">Easy</option>
                        <option value="medium" data-i18n="diff_medium">Medium</option>
                        <option value="hard" data-i18n="diff_hard">Hard</option>
                    </select>
                </div>
            </div>
            <div class="field">
                <label for="route-visibility" data-i18n="label_visibility">Visibility</label>
                <select id="route-visibility">
                    <option value="public" data-i18n="vis_public">Public (listed on Explore)</option>
                    <option value="unlisted" data-i18n="vis_unlisted" selected>Unlisted (share link only)</option>
                    <option value="private" data-i18n="vis_private">Private (only me)</option>
                </select>
            </div>
            <div id="planner-error" class="form-error hidden"></div>
            <button type="submit" class="btn-primary w-full" id="btn-save-route" data-i18n="btn_save_share">Save &amp; Get Share Link</button>
        </form>
    </aside>
    <div id="planner-map" class="map-canvas"></div>
</div>

<script src="/assets/js/planner.js"></script>
