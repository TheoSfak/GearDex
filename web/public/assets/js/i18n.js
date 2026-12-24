(() => {
    const DICT = {
        en: {
            nav_explore: 'Explore',
            nav_plan: '+ Plan Route',
            nav_login: 'Sign in',
            nav_logout: 'Logout',
            auth_login: 'Sign in',
            auth_register: 'Create account',
            auth_name: 'Display name',
            auth_email: 'Email',
            auth_password: 'Password',
            explore_title: 'Discover & Share Driving Routes',
            explore_subtitle: 'Plot car, motorcycle, and ATV routes, share a link, and follow them live with GPS.',
            explore_search: 'Search routes or region...',
            filter_all_vehicles: 'All vehicles',
            filter_all_diff: 'All difficulties',
            filter_mine: 'My routes',
            explore_empty: 'No routes found yet. Plan the first one!',
            vehicle_car: 'Car',
            vehicle_motorcycle: 'Motorcycle',
            vehicle_atv: 'ATV / Off-road',
            vehicle_any: 'Any',
            diff_easy: 'Easy',
            diff_medium: 'Medium',
            diff_hard: 'Hard',
            planner_title: 'Plan Your Route',
            planner_hint: 'Click on the map to add Start, Via, and End points. Drag markers to re-route.',
            stat_distance: 'Distance',
            stat_duration: 'Est. Time',
            mode_road: 'Snap to Road',
            mode_offroad: 'Off-Road Line',
            btn_undo: 'Undo',
            btn_clear: 'Clear',
            btn_my_loc: 'My GPS',
            label_title: 'Title',
            label_region: 'Region (optional)',
            label_desc: 'Notes',
            label_vehicle: 'Vehicle',
            label_difficulty: 'Difficulty',
            label_visibility: 'Visibility',
            vis_public: 'Public (listed on Explore)',
            vis_unlisted: 'Unlisted (share link only)',
            vis_private: 'Private (only me)',
            btn_save_share: 'Save & Get Share Link',
            btn_follow_gps: 'Start Live GPS',
            btn_stop_gps: 'Stop Live GPS',
            btn_copy_link: 'Copy Share Link',
            btn_copied: 'Link Copied!',
            btn_download_gpx: 'Download GPX',
            btn_start_group: 'Start Group Live Ride',
            btn_open_app: 'Open in GearDex App',
            btn_share_my_gps: 'Share My Live GPS',
            btn_stop_sharing: 'Stop Sharing GPS',
            btn_view_route: 'View Route',
            label_waypoints: 'Waypoints',
            label_riders: 'Active Riders',
            off_route: 'Off route',
            not_found_msg: 'This route or page could not be found.'
        },
        el: {
            nav_explore: 'Εξερεύνηση',
            nav_plan: '+ Νέα Διαδρομή',
            nav_login: 'Σύνδεση',
            nav_logout: 'Αποσύνδεση',
            auth_login: 'Σύνδεση',
            auth_register: 'Δημιουργία λογαριασμού',
            auth_name: 'Όνομα εμφάνισης',
            auth_email: 'Email',
            auth_password: 'Κωδικός',
            explore_title: 'Ανακάλυψε & Μοιράσου Διαδρομές',
            explore_subtitle: 'Χάραξε διαδρομές για αυτοκίνητο, μοτοσυκλέτα ή ATV, στείλε link και δες live GPS.',
            explore_search: 'Αναζήτηση διαδρομής ή περιοχής...',
            filter_all_vehicles: 'Όλα τα οχήματα',
            filter_all_diff: 'Όλες οι δυσκολίες',
            filter_mine: 'Οι διαδρομές μου',
            explore_empty: 'Δεν βρέθηκαν διαδρομές ακόμα. Χάραξε την πρώτη!',
            vehicle_car: 'Αυτοκίνητο',
            vehicle_motorcycle: 'Μοτοσυκλέτα',
            vehicle_atv: 'ATV / Off-road',
            vehicle_any: 'Οποιοδήποτε',
            diff_easy: 'Εύκολη',
            diff_medium: 'Μέτρια',
            diff_hard: 'Δύσκολη',
            planner_title: 'Χάραξη Διαδρομής',
            planner_hint: 'Κάνε κλικ στον χάρτη για να βάλεις Αφετηρία, Σημεία και Τερματισμό. Σύρε τα pins.',
            stat_distance: 'Απόσταση',
            stat_duration: 'Εκτ. Χρόνος',
            mode_road: 'Πάνω σε δρόμο',
            mode_offroad: 'Off-Road ευθεία',
            btn_undo: 'Αναίρεση',
            btn_clear: 'Καθαρισμός',
            btn_my_loc: 'Το GPS μου',
            label_title: 'Τίτλος',
            label_region: 'Περιοχή (προαιρετικό)',
            label_desc: 'Σημειώσεις',
            label_vehicle: 'Όχημα',
            label_difficulty: 'Δυσκολία',
            label_visibility: 'Ορατότητα',
            vis_public: 'Δημόσια (στην Εξερεύνηση)',
            vis_unlisted: 'Μη καταχωρημένη (μόνο με link)',
            vis_private: 'Ιδιωτική (μόνο εγώ)',
            btn_save_share: 'Αποθήκευση & Link',
            btn_follow_gps: 'Έναρξη Live GPS',
            btn_stop_gps: 'Διακοπή Live GPS',
            btn_copy_link: 'Αντιγραφή Link',
            btn_copied: 'Αντιγράφηκε!',
            btn_download_gpx: 'Λήψη GPX',
            btn_start_group: 'Έναρξη Ομαδικού Live',
            btn_open_app: 'Άνοιγμα στο GearDex',
            btn_share_my_gps: 'Κοινοποίηση Live GPS',
            btn_stop_sharing: 'Διακοπή Κοινοποίησης',
            btn_view_route: 'Προβολή Διαδρομής',
            label_waypoints: 'Σημεία Διαδρομής',
            label_riders: 'Ενεργοί Αναβάτες',
            off_route: 'Εκτός διαδρομής',
            not_found_msg: 'Η διαδρομή ή η σελίδα δεν βρέθηκε.'
        }
    };

    const getLang = () => localStorage.getItem('gd_lang') || 'el';
    const applyLang = (lang) => {
        const d = DICT[lang] || DICT.en;
        document.documentElement.lang = lang;
        document.querySelectorAll('[data-i18n]').forEach((el) => {
            const key = el.getAttribute('data-i18n');
            if (d[key]) el.textContent = d[key];
        });
        document.querySelectorAll('[data-i18n-placeholder]').forEach((el) => {
            const key = el.getAttribute('data-i18n-placeholder');
            if (d[key]) el.setAttribute('placeholder', d[key]);
        });
    };
    window.t = (key) => (DICT[getLang()] || DICT.en)[key] || key;

    document.addEventListener('DOMContentLoaded', () => {
        applyLang(getLang());

        document.getElementById('btn-lang-toggle')?.addEventListener('click', () => {
            const next = getLang() === 'el' ? 'en' : 'el';
            localStorage.setItem('gd_lang', next);
            applyLang(next);
        });

        // Auth modal wiring
        const modal = document.getElementById('auth-modal');
        const form = document.getElementById('auth-form');
        const errBox = document.getElementById('auth-error');
        const fieldName = document.getElementById('field-name');
        const submitBtn = document.getElementById('auth-submit');
        let mode = 'login';

        document.getElementById('btn-open-auth')?.addEventListener('click', () => modal?.classList.remove('hidden'));
        document.getElementById('btn-close-auth')?.addEventListener('click', () => modal?.classList.add('hidden'));
        document.querySelectorAll('.auth-tab').forEach((tab) => {
            tab.addEventListener('click', () => {
                mode = tab.getAttribute('data-tab');
                document.querySelectorAll('.auth-tab').forEach((t) => t.classList.toggle('active', t === tab));
                fieldName?.classList.toggle('hidden', mode !== 'register');
                if (submitBtn) submitBtn.textContent = window.t(mode === 'register' ? 'auth_register' : 'auth_login');
            });
        });

        form?.addEventListener('submit', async (e) => {
            e.preventDefault();
            errBox?.classList.add('hidden');
            const payload = {
                email: document.getElementById('auth-email').value.trim(),
                password: document.getElementById('auth-password').value,
                device_label: 'web'
            };
            if (mode === 'register') {
                payload.display_name = document.getElementById('auth-name').value.trim();
            }
            const res = await fetch('/api/v1/auth/' + mode, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(payload)
            });
            const json = await res.json();
            if (!json.ok) {
                if (errBox) {
                    errBox.textContent = json.error?.message || 'Auth failed.';
                    errBox.classList.remove('hidden');
                }
                return;
            }
            location.reload();
        });

        document.getElementById('btn-logout')?.addEventListener('click', async () => {
            await fetch('/api/v1/auth/logout', { method: 'POST' });
            location.reload();
        });
    });
})();
