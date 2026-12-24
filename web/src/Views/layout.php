<?php
/** @var string $pageTitle */
/** @var string $contentView */
/** @var array<string, mixed>|null $user */
/** @var string $csrf */
/** @var string $baseUrl */
use GearDex\Http;
?>
<!DOCTYPE html>
<html lang="el">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <meta name="csrf-token" content="<?= Http::e($csrf) ?>">
    <title><?= Http::e($pageTitle ?? 'GearDex Routes') ?></title>
    <?php if (!empty($ogTitle)): ?>
    <meta property="og:title" content="<?= Http::e($ogTitle) ?>">
    <meta property="og:description" content="<?= Http::e($ogDescription ?? '') ?>">
    <meta property="og:url" content="<?= Http::e($ogUrl ?? '') ?>">
    <meta property="og:type" content="website">
    <?php endif; ?>
    <link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css" crossorigin="">
    <link rel="stylesheet" href="/assets/css/app.css">
</head>
<body>
<header class="topbar">
    <div class="topbar-inner">
        <a class="brand" href="/">
            <span class="brand-dot"></span>
            <span>GearDex <strong>Routes</strong></span>
        </a>
        <nav class="nav-links">
            <a href="/" data-i18n="nav_explore">Explore</a>
            <a href="/plan" class="btn-primary-sm" data-i18n="nav_plan">+ Plan Route</a>
            <button type="button" id="btn-lang-toggle" class="btn-ghost-sm">EL / EN</button>
            <?php if ($user): ?>
                <span class="user-pill"><?= Http::e((string)$user['display_name']) ?></span>
                <button type="button" id="btn-logout" class="btn-ghost-sm" data-i18n="nav_logout">Logout</button>
            <?php else: ?>
                <button type="button" id="btn-open-auth" class="btn-ghost-sm" data-i18n="nav_login">Sign in</button>
            <?php endif; ?>
        </nav>
    </div>
</header>

<main class="main-content">
    <?php require $contentView; ?>
</main>

<!-- Auth Modal -->
<div id="auth-modal" class="modal hidden" role="dialog" aria-modal="true">
    <div class="modal-card">
        <button type="button" class="modal-close" id="btn-close-auth" aria-label="Close">&times;</button>
        <div class="auth-tabs">
            <button type="button" class="auth-tab active" data-tab="login" data-i18n="auth_login">Sign in</button>
            <button type="button" class="auth-tab" data-tab="register" data-i18n="auth_register">Create account</button>
        </div>
        <form id="auth-form">
            <div id="field-name" class="field hidden">
                <label for="auth-name" data-i18n="auth_name">Display name</label>
                <input id="auth-name" type="text" maxlength="80" placeholder="Rider">
            </div>
            <div class="field">
                <label for="auth-email" data-i18n="auth_email">Email</label>
                <input id="auth-email" type="email" required placeholder="you@example.com">
            </div>
            <div class="field">
                <label for="auth-password" data-i18n="auth_password">Password</label>
                <input id="auth-password" type="password" required minlength="8" placeholder="••••••••">
            </div>
            <div id="auth-error" class="form-error hidden"></div>
            <button type="submit" class="btn-primary w-full" id="auth-submit" data-i18n="auth_login">Sign in</button>
        </form>
    </div>
</div>

<script>
    window.GEARDEX_CONFIG = {
        baseUrl: <?= json_encode($baseUrl, JSON_HEX_TAG | JSON_HEX_APOS | JSON_HEX_QUOT | JSON_HEX_AMP) ?>,
        csrfToken: <?= json_encode($csrf, JSON_HEX_TAG | JSON_HEX_APOS | JSON_HEX_QUOT | JSON_HEX_AMP) ?>,
        user: <?= json_encode($user ? ['id' => (int)$user['id'], 'display_name' => $user['display_name']] : null, JSON_HEX_TAG | JSON_HEX_APOS | JSON_HEX_QUOT | JSON_HEX_AMP) ?>
    };
</script>
<script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js" crossorigin=""></script>
<script src="/assets/js/i18n.js"></script>
</body>
</html>
