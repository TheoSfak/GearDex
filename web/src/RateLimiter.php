<?php
declare(strict_types=1);

namespace GearDex;

use PDO;

final class RateLimiter
{
    public static function enforce(string $bucket, int $maxHits, int $windowSeconds): void
    {
        $key = mb_substr($bucket, 0, 120);
        $pdo = Database::pdo();

        $stmt = $pdo->prepare('SELECT hits, reset_at FROM rate_limits WHERE bucket_key = :key LIMIT 1');
        $stmt->execute([':key' => $key]);
        $row = $stmt->fetch(PDO::FETCH_ASSOC);

        $now = time();
        if ($row === false || strtotime((string)$row['reset_at'] . ' UTC') <= $now) {
            $resetAt = gmdate('Y-m-d H:i:s', $now + $windowSeconds);
            $upsert = $pdo->prepare(
                'INSERT INTO rate_limits (bucket_key, hits, reset_at)
                 VALUES (:key, 1, :reset_at)
                 ON DUPLICATE KEY UPDATE hits = 1, reset_at = :reset_at2'
            );
            $upsert->execute([
                ':key' => $key,
                ':reset_at' => $resetAt,
                ':reset_at2' => $resetAt,
            ]);
            return;
        }

        if ((int)$row['hits'] >= $maxHits) {
            Http::error('RATE_LIMITED', 'Too many requests. Please slow down.', 429);
        }

        $upd = $pdo->prepare('UPDATE rate_limits SET hits = hits + 1 WHERE bucket_key = :key');
        $upd->execute([':key' => $key]);
    }
}
