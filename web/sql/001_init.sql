-- GearDex Routes — MariaDB 10.6+ initial schema
-- Charset: utf8mb4 for full Greek + emoji support

SET NAMES utf8mb4;
SET time_zone = '+00:00';

CREATE TABLE IF NOT EXISTS users (
    id              BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    auth_provider   ENUM('local', 'firebase') NOT NULL DEFAULT 'local',
    external_uid    VARCHAR(128) NULL UNIQUE,
    email           VARCHAR(190) NULL UNIQUE,
    password_hash   VARCHAR(255) NULL,
    display_name    VARCHAR(80) NOT NULL,
    created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS api_tokens (
    id              BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    user_id         BIGINT UNSIGNED NOT NULL,
    token_hash      CHAR(64) NOT NULL UNIQUE,
    device_label    VARCHAR(80) NULL,
    expires_at      DATETIME NOT NULL,
    created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX idx_tokens_expires (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS routes (
    id               BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    short_code       VARCHAR(12) NOT NULL UNIQUE,
    owner_id         BIGINT UNSIGNED NOT NULL,
    title            VARCHAR(120) NOT NULL,
    description      TEXT NULL,
    region           VARCHAR(80) NULL,
    vehicle_type     ENUM('car', 'motorcycle', 'atv', 'any') NOT NULL DEFAULT 'any',
    difficulty       ENUM('easy', 'medium', 'hard') NOT NULL DEFAULT 'easy',
    routing_mode     ENUM('road', 'offroad') NOT NULL DEFAULT 'road',
    visibility       ENUM('public', 'unlisted', 'private') NOT NULL DEFAULT 'unlisted',
    distance_m       INT UNSIGNED NOT NULL DEFAULT 0,
    duration_s       INT UNSIGNED NOT NULL DEFAULT 0,
    elevation_gain_m INT UNSIGNED NULL,
    bbox_min_lat     DECIMAL(9,6) NOT NULL,
    bbox_min_lng     DECIMAL(9,6) NOT NULL,
    bbox_max_lat     DECIMAL(9,6) NOT NULL,
    bbox_max_lng     DECIMAL(9,6) NOT NULL,
    polyline_geojson LONGTEXT NOT NULL,
    views_count      INT UNSIGNED NOT NULL DEFAULT 0,
    likes_count      INT UNSIGNED NOT NULL DEFAULT 0,
    created_at       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    FOREIGN KEY (owner_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX idx_routes_list (visibility, vehicle_type, difficulty, created_at),
    INDEX idx_routes_bbox (bbox_min_lat, bbox_max_lat, bbox_min_lng, bbox_max_lng)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS route_waypoints (
    id          BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    route_id    BIGINT UNSIGNED NOT NULL,
    seq_order   SMALLINT UNSIGNED NOT NULL,
    lat         DECIMAL(9,6) NOT NULL,
    lng         DECIMAL(9,6) NOT NULL,
    label       VARCHAR(100) NULL,
    kind        ENUM('start', 'via', 'fuel', 'food', 'viewpoint', 'end') NOT NULL DEFAULT 'via',
    FOREIGN KEY (route_id) REFERENCES routes(id) ON DELETE CASCADE,
    UNIQUE KEY uq_route_seq (route_id, seq_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS route_live_sessions (
    id           BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
    route_id     BIGINT UNSIGNED NOT NULL,
    host_user_id BIGINT UNSIGNED NOT NULL,
    session_code VARCHAR(12) NOT NULL UNIQUE,
    title        VARCHAR(120) NULL,
    status       ENUM('active', 'ended') NOT NULL DEFAULT 'active',
    expires_at   DATETIME NOT NULL,
    created_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (route_id) REFERENCES routes(id) ON DELETE CASCADE,
    FOREIGN KEY (host_user_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX idx_live_expires (status, expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS route_live_positions (
    session_id   BIGINT UNSIGNED NOT NULL,
    user_id      BIGINT UNSIGNED NOT NULL,
    display_name VARCHAR(80) NOT NULL,
    lat          DECIMAL(9,6) NOT NULL,
    lng          DECIMAL(9,6) NOT NULL,
    heading      SMALLINT UNSIGNED NULL,
    speed_kmh    DECIMAL(5,1) NULL,
    accuracy_m   DECIMAL(6,1) NULL,
    updated_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (session_id, user_id),
    FOREIGN KEY (session_id) REFERENCES route_live_sessions(id) ON DELETE CASCADE,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS route_likes (
    route_id    BIGINT UNSIGNED NOT NULL,
    user_id     BIGINT UNSIGNED NOT NULL,
    created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (route_id, user_id),
    FOREIGN KEY (route_id) REFERENCES routes(id) ON DELETE CASCADE,
    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS rate_limits (
    bucket_key  VARCHAR(120) NOT NULL PRIMARY KEY,
    hits        INT UNSIGNED NOT NULL DEFAULT 1,
    reset_at    DATETIME NOT NULL,
    INDEX idx_rate_reset (reset_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS routing_cache (
    cache_key   CHAR(64) NOT NULL PRIMARY KEY,
    response_json LONGTEXT NOT NULL,
    created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_rcache_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
