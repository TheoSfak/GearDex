<?php
declare(strict_types=1);

// Cron script: run every 15 minutes in production to purge expired live rides,
// stale GPS pings, expired tokens, rate limit buckets, and old routing cache.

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

use GearDex\Database;

$pdo = Database::pdo();
$pdo->exec("UPDATE route_live_sessions SET status = 'ended' WHERE status = 'active' AND expires_at <= UTC_TIMESTAMP()");
$pdo->exec("DELETE FROM route_live_positions WHERE updated_at < DATE_SUB(UTC_TIMESTAMP(), INTERVAL 30 MINUTE)");
$pdo->exec("DELETE FROM api_tokens WHERE expires_at <= UTC_TIMESTAMP()");
$pdo->exec("DELETE FROM rate_limits WHERE reset_at <= UTC_TIMESTAMP()");
$pdo->exec("DELETE FROM routing_cache WHERE created_at < DATE_SUB(UTC_TIMESTAMP(), INTERVAL 14 DAY)");

echo "Cleanup completed at " . gmdate('c') . "\n";
