<?php
declare(strict_types=1);

spl_autoload_register(static function (string $class): void {
    $prefix = 'GearDex\\';
    if (!str_starts_with($class, $prefix)) {
        return;
    }
    $path = dirname(__DIR__) . '/src/' . str_replace('\\', '/', substr($class, strlen($prefix))) . '.php';
    if (is_file($path)) {
        require $path;
    }
});

use GearDex\Auth;
use GearDex\Config;
use GearDex\Controllers\AuthController;
use GearDex\Controllers\LiveController;
use GearDex\Controllers\RouteController;
use GearDex\Controllers\RoutingController;
use GearDex\Http;

Config::load();

$method = strtoupper($_SERVER['REQUEST_METHOD'] ?? 'GET');
$uriPath = parse_url($_SERVER['REQUEST_URI'] ?? '/', PHP_URL_PATH) ?: '/';
$path = '/' . trim($uriPath, '/');
if ($path !== '/') {
    $path = rtrim($path, '/');
}

// ── API preflight ───────────────────────────────────────────────
if ($method === 'OPTIONS' && str_starts_with($path, '/api/')) {
    Http::sendCorsHeaders();
    http_response_code(204);
    exit;
}

// ── REST API (/api/v1/...) ──────────────────────────────────────
if (str_starts_with($path, '/api/v1/')) {
    $api = substr($path, strlen('/api/v1'));

    try {
        // Auth
        if ($api === '/auth/register' && $method === 'POST') (new AuthController())->register();
        if ($api === '/auth/login' && $method === 'POST') (new AuthController())->login();
        if ($api === '/auth/firebase' && $method === 'POST') (new AuthController())->firebase();
        if ($api === '/auth/me' && $method === 'GET') (new AuthController())->me();
        if ($api === '/auth/logout' && $method === 'POST') (new AuthController())->logout();

        // Routing proxy
        if ($api === '/routing/snap' && $method === 'POST') (new RoutingController())->snap();

        // Routes
        if ($api === '/routes' && $method === 'GET') (new RouteController())->list();
        if ($api === '/routes' && $method === 'POST') (new RouteController())->create();

        if (preg_match('#^/routes/([a-zA-Z0-9_-]{3,16})/gpx$#', $api, $m) === 1 && $method === 'GET') {
            (new RouteController())->exportGpx($m[1]);
        }
        if (preg_match('#^/routes/([a-zA-Z0-9_-]{3,16})/geojson$#', $api, $m) === 1 && $method === 'GET') {
            (new RouteController())->exportGeoJson($m[1]);
        }
        if (preg_match('#^/routes/([a-zA-Z0-9_-]{3,16})/like$#', $api, $m) === 1 && $method === 'POST') {
            (new RouteController())->toggleLike($m[1]);
        }
        if (preg_match('#^/routes/([a-zA-Z0-9_-]{3,16})$#', $api, $m) === 1) {
            $ctrl = new RouteController();
            if ($method === 'GET') $ctrl->get($m[1]);
            if ($method === 'PUT') $ctrl->update($m[1]);
            if ($method === 'DELETE') $ctrl->delete($m[1]);
        }

        // Live group rides
        if ($api === '/live/sessions' && $method === 'POST') (new LiveController())->createSession();
        if (preg_match('#^/live/sessions/([a-zA-Z0-9_-]{3,16})/ping$#', $api, $m) === 1 && $method === 'POST') {
            (new LiveController())->ping($m[1]);
        }
        if (preg_match('#^/live/sessions/([a-zA-Z0-9_-]{3,16})/end$#', $api, $m) === 1 && $method === 'POST') {
            (new LiveController())->endSession($m[1]);
        }
        if (preg_match('#^/live/sessions/([a-zA-Z0-9_-]{3,16})$#', $api, $m) === 1 && $method === 'GET') {
            (new LiveController())->getSession($m[1]);
        }

        Http::error('NOT_FOUND', 'API endpoint not found.', 404);
    } catch (\Throwable $e) {
        $msg = Config::isProd() ? 'Internal server error.' : $e->getMessage();
        Http::error('SERVER_ERROR', $msg, 500);
    }
}

// ── Web views ───────────────────────────────────────────────────
$currentUser = Auth::currentUser();
$csrfToken = Auth::csrfToken();
$viewsDir = dirname(__DIR__) . '/src/Views';

$render = static function (string $view, array $vars = []) use ($viewsDir, $currentUser, $csrfToken): void {
    extract($vars, EXTR_SKIP);
    $user = $currentUser;
    $csrf = $csrfToken;
    $baseUrl = Config::baseUrl();
    $contentView = $viewsDir . '/' . $view . '.php';
    require $viewsDir . '/layout.php';
    exit;
};

if ($path === '/' || $path === '/explore') {
    $render('explore', ['pageTitle' => 'GearDex Routes — Explore']);
}

if ($path === '/plan') {
    $render('planner', ['pageTitle' => 'Plan a Route — GearDex Routes']);
}

if (preg_match('#^/r/([a-zA-Z0-9_-]{3,16})$#', $path, $m) === 1) {
    $route = RouteController::fetchByCode($m[1], $currentUser);
    if ($route === null) {
        http_response_code(404);
        $render('not_found', ['pageTitle' => 'Route Not Found — GearDex Routes']);
    }
    $detail = RouteController::formatDetail($route);
    $distKm = number_format($detail['distance_m'] / 1000, 1);
    $render('viewer', [
        'pageTitle' => $detail['title'] . ' — GearDex Routes',
        'ogTitle' => $detail['title'],
        'ogDescription' => trim($detail['description'] ?: ($distKm . ' km · ' . strtoupper((string)$detail['vehicle_type']) . ' route on GearDex')),
        'ogUrl' => $detail['share_url'],
        'route' => $detail,
    ]);
}

if (preg_match('#^/live/([a-zA-Z0-9_-]{3,16})$#', $path, $m) === 1) {
    $render('live', [
        'pageTitle' => 'Live Ride — GearDex Routes',
        'sessionCode' => $m[1],
    ]);
}

http_response_code(404);
$render('not_found', ['pageTitle' => 'Page Not Found — GearDex Routes']);
