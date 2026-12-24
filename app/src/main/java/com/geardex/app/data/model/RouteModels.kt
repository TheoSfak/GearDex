package com.geardex.app.data.model

data class RouteWaypoint(
    val seqOrder: Int,
    val lat: Double,
    val lng: Double,
    val label: String = "",
    val kind: String = "via" // start, via, fuel, food, viewpoint, end
)

data class RoutePoint(
    val lat: Double,
    val lng: Double
)

data class GearDexRoute(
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
    val likesCount: Int = 0,
    val isLocalOnly: Boolean = false,
    val isSaved: Boolean = false,
    val waypoints: List<RouteWaypoint> = emptyList(),
    val polyline: List<RoutePoint> = emptyList()
)

data class SnapResult(
    val polyline: List<RoutePoint>,
    val distanceMeters: Int,
    val durationSeconds: Int,
    val provider: String
)

data class LiveRider(
    val userId: Long,
    val displayName: String,
    val lat: Double,
    val lng: Double,
    val heading: Int?,
    val speedKmh: Double?,
    val accuracyM: Double?,
    val updatedAt: String
)

data class LiveSessionInfo(
    val sessionCode: String,
    val routeCode: String,
    val title: String,
    val status: String,
    val riders: List<LiveRider>
)

data class RoutesUser(
    val id: Long,
    val email: String?,
    val displayName: String,
    val authProvider: String
)
