package com.geardex.app.data.remote.routes

import com.geardex.app.data.local.dao.CachedRouteDao
import com.geardex.app.data.local.entity.CachedRoute
import com.geardex.app.data.model.GearDexRoute
import com.geardex.app.data.model.LiveSessionInfo
import com.geardex.app.data.model.RoutePoint
import com.geardex.app.data.model.SnapResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

@Singleton
class RoutesRepository @Inject constructor(
    private val cachedRouteDao: CachedRouteDao,
    val api: RoutesApiClient
) {
    fun observeSavedRoutes(): Flow<List<GearDexRoute>> =
        cachedRouteDao.observeSaved().map { list -> list.map { it.toDomain() } }

    suspend fun getRoute(code: String): Result<GearDexRoute> {
        val local = cachedRouteDao.getByCode(code)
        if (local != null && local.isLocalOnly) {
            return Result.success(local.toDomain())
        }
        if (api.isConfigured) {
            val remote = api.fetchRouteDetail(code)
            if (remote.isSuccess) {
                val r = remote.getOrThrow().copy(isSaved = local?.isSaved ?: false)
                cachedRouteDao.upsert(r.toEntity())
                return Result.success(r)
            }
        }
        return if (local != null) {
            Result.success(local.toDomain())
        } else {
            Result.failure(IllegalStateException("Route not available offline."))
        }
    }

    suspend fun exploreRoutes(
        query: String = "",
        vehicleType: String = "",
        difficulty: String = "",
        mineOnly: Boolean = false
    ): Result<List<GearDexRoute>> {
        if (!api.isConfigured) {
            return Result.failure(IllegalStateException("Server not configured yet."))
        }
        return api.fetchRoutes(query, vehicleType, difficulty, mineOnly)
    }

    /**
     * Saves a newly plotted route. Always caches locally in Room so it works
     * offline immediately; if the user is signed in to the PHP server, also
     * publishes it and returns the real shareable code & URL.
     */
    suspend fun saveRoute(route: GearDexRoute, publish: Boolean): Result<GearDexRoute> {
        if (publish && api.isConfigured && api.authToken != null) {
            val remote = api.createRoute(route)
            if (remote.isSuccess) {
                val saved = remote.getOrThrow().copy(isSaved = true, isLocalOnly = false)
                cachedRouteDao.upsert(saved.toEntity())
                return Result.success(saved)
            }
        }
        val localCode = route.code.ifBlank {
            "loc_" + UUID.randomUUID().toString().replace("-", "").take(8)
        }
        val localRoute = route.copy(
            code = localCode,
            isLocalOnly = true,
            isSaved = true
        )
        cachedRouteDao.upsert(localRoute.toEntity())
        return Result.success(localRoute)
    }

    suspend fun saveOfflineCopy(route: GearDexRoute) {
        cachedRouteDao.upsert(route.copy(isSaved = true).toEntity())
    }

    suspend fun removeOfflineCopy(code: String) {
        cachedRouteDao.deleteByCode(code)
    }

    suspend fun snapWaypoints(waypoints: List<RoutePoint>, mode: String): SnapResult {
        if (mode == "road" && api.isConfigured) {
            val remote = api.snapRoute(waypoints, mode)
            if (remote.isSuccess) return remote.getOrThrow()
        }
        val dist = RouteMath.totalDistanceMeters(waypoints)
        val speedMs = if (mode == "offroad") 8.33 else 13.89
        return SnapResult(
            polyline = waypoints,
            distanceMeters = dist,
            durationSeconds = (dist / speedMs).roundToInt(),
            provider = "direct"
        )
    }

    suspend fun createLiveSession(routeCode: String, title: String): Result<String> =
        api.createLiveSession(routeCode, title)

    suspend fun fetchLiveSession(sessionCode: String): Result<LiveSessionInfo> =
        api.fetchLiveSession(sessionCode)

    suspend fun pingLivePosition(
        sessionCode: String,
        lat: Double,
        lng: Double,
        heading: Int?,
        speedKmh: Double?,
        accuracyM: Double?
    ): Result<Unit> = api.pingLivePosition(sessionCode, lat, lng, heading, speedKmh, accuracyM)

    private fun CachedRoute.toDomain(): GearDexRoute = GearDexRoute(
        code = code,
        title = title,
        description = description,
        region = region,
        vehicleType = vehicleType,
        difficulty = difficulty,
        routingMode = routingMode,
        visibility = visibility,
        distanceMeters = distanceMeters,
        durationSeconds = durationSeconds,
        ownerName = ownerName,
        shareUrl = shareUrl,
        likesCount = likesCount,
        isLocalOnly = isLocalOnly,
        isSaved = isSaved,
        waypoints = RouteMath.parseWaypoints(waypointsJson),
        polyline = RouteMath.parsePolyline(polylineJson)
    )

    private fun GearDexRoute.toEntity(): CachedRoute = CachedRoute(
        code = code,
        title = title,
        description = description,
        region = region,
        vehicleType = vehicleType,
        difficulty = difficulty,
        routingMode = routingMode,
        visibility = visibility,
        distanceMeters = distanceMeters,
        durationSeconds = durationSeconds,
        ownerName = ownerName,
        shareUrl = shareUrl,
        waypointsJson = RouteMath.serializeWaypoints(waypoints),
        polylineJson = RouteMath.serializePolyline(polyline),
        isLocalOnly = isLocalOnly,
        isSaved = isSaved,
        likesCount = likesCount,
        updatedAtMs = System.currentTimeMillis()
    )
}
