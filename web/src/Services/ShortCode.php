<?php
declare(strict_types=1);

namespace GearDex\Services;

use GearDex\Database;

final class ShortCode
{
    private const ALPHABET = '23456789abcdefghjkmnpqrstuvwxyz';

    public static function generateUnique(string $table, string $column, int $length = 7): string
    {
        // Strict allowlist to prevent SQL injection via identifiers.
        $allowed = [
            'routes.short_code',
            'route_live_sessions.session_code',
        ];
        if (!in_array($table . '.' . $column, $allowed, true)) {
            throw new \InvalidArgumentException('Unsupported target table/column.');
        }

        $pdo = Database::pdo();
        $maxIdx = strlen(self::ALPHABET) - 1;

        for ($attempt = 0; $attempt < 12; $attempt++) {
            $code = '';
            for ($i = 0; $i < $length; $i++) {
                $code .= self::ALPHABET[random_int(0, $maxIdx)];
            }
            $stmt = $pdo->prepare("SELECT 1 FROM {$table} WHERE {$column} = :code LIMIT 1");
            $stmt->execute([':code' => $code]);
            if ($stmt->fetchColumn() === false) {
                return $code;
            }
        }
        return bin2hex(random_bytes(5));
    }
}
