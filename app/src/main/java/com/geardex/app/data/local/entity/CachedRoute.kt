package com.geardex.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Offline cache of routes created locally, saved from the community API,
 * or opened via a share link. Allows full route viewing and live GPS tracking
 * without mobile connectivity.
 */
@Entity(tableName = "cached_routes")
data class CachedRoute(
    @PrimaryKey
    val code: String,
    val title: String,
    val description: String = "",
    val region: String = "",
    val vehicleType: String = "motorcycle",
    val difficulty: String = "easy",
    val routingMode: String = "road",
    val visibility: String = "unlisted",
    val distanceMeters: Int = 0,
    val durationSeconds: Int = 0,
    val ownerName: String = "",
    val shareUrl: String = "",
    /** JSON array of waypoints: [{lat, lng, label, kind, seq_order}] */
    val waypointsJson: String = "[]",
    /** GeoJSON LineString coordinates: [[lng, lat], ...] */
    val polylineJson: String = "[]",
    val isLocalOnly: Boolean = false,
    val isSaved: Boolean = true,
    val likesCount: Int = 0,
    val updatedAtMs: Long = System.currentTimeMillis()
)
