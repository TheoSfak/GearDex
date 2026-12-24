package com.geardex.app.data.remote.routes

import android.content.SharedPreferences
import androidx.core.content.edit
import com.geardex.app.BuildConfig
import com.geardex.app.data.model.GearDexRoute
import com.geardex.app.data.model.LiveRider
import com.geardex.app.data.model.LiveSessionInfo
import com.geardex.app.data.model.RoutePoint
import com.geardex.app.data.model.RouteWaypoint
import com.geardex.app.data.model.RoutesUser
import com.geardex.app.data.model.SnapResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lightweight OkHttp client for the GearDex Routes PHP + MariaDB REST API.
 * Gracefully reports [isConfigured] == false when no base URL is configured yet
 * (e.g. release builds before the live domain is set in routes.properties).
 */
@Singleton
class RoutesApiClient @Inject constructor(
    private val prefs: SharedPreferences
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()

    val baseUrl: String
        get() = prefs.getString(PREF_CUSTOM_BASE_URL, null)
            ?.takeIf { it.isNotBlank() }
            ?.trimEnd('/')
            ?: BuildConfig.ROUTES_API_BASE_URL.trimEnd('/')

    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() && baseUrl.toHttpUrlOrNull() != null

    val authToken: String?
        get() = prefs.getString(PREF_AUTH_TOKEN, null)?.takeIf { it.isNotBlank() }

    val currentUserDisplayName: String?
        get() = prefs.getString(PREF_USER_NAME, null)?.takeIf { it.isNotBlank() }

    fun setCustomBaseUrl(url: String?) {
        prefs.edit {
            if (url.isNullOrBlank()) remove(PREF_CUSTOM_BASE_URL)
            else putString(PREF_CUSTOM_BASE_URL, url.trim().trimEnd('/'))
        }
    }

    fun saveSession(token: String, user: RoutesUser) {
        prefs.edit {
            putString(PREF_AUTH_TOKEN, token)
            putString(PREF_USER_NAME, user.displayName)
        }
    }

    fun clearSession() {
        prefs.edit {
            remove(PREF_AUTH_TOKEN)
            remove(PREF_USER_NAME)
        }
    }

    suspend fun login(email: String, password: String): Result<RoutesUser> = execute {
        val body = JSONObject().apply {
            put("email", email)
            put("password", password)
            put("device_label", "android")
        }
        val data = postJson("/api/v1/auth/login", body)
        val user = parseUser(data.getJSONObject("user"))
        saveSession(data.getString("token"), user)
        user
    }

    suspend fun register(email: String, password: String, displayName: String): Result<RoutesUser> = execute {
        val body = JSONObject().apply {
            put("email", email)
            put("password", password)
            put("display_name", displayName)
            put("device_label", "android")
        }
        val data = postJson("/api/v1/auth/register", body)
        val user = parseUser(data.getJSONObject("user"))
        saveSession(data.getString("token"), user)
        user
    }

    suspend fun exchangeFirebaseToken(idToken: String, displayName: String?): Result<RoutesUser> = execute {
        val body = JSONObject().apply {
            put("id_token", idToken)
            if (!displayName.isNullOrBlank()) put("display_name", displayName)
            put("device_label", "android")
        }
        val data = postJson("/api/v1/auth/firebase", body)
        val user = parseUser(data.getJSONObject("user"))
        saveSession(data.getString("token"), user)
        user
    }

    suspend fun fetchRoutes(
        query: String = "",
        vehicleType: String = "",
        difficulty: String = "",
        mineOnly: Boolean = false
    ): Result<List<GearDexRoute>> = execute {
        val urlBuilder = requireBaseUrl("/api/v1/routes").newBuilder()
        if (query.isNotBlank()) urlBuilder.addQueryParameter("q", query)
        if (vehicleType.isNotBlank()) urlBuilder.addQueryParameter("vehicle_type", vehicleType)
        if (difficulty.isNotBlank()) urlBuilder.addQueryParameter("difficulty", difficulty)
        if (mineOnly) urlBuilder.addQueryParameter("mine", "1")
        val data = getJson(urlBuilder.build().toString())
        val items = data.optJSONArray("items") ?: JSONArray()
        (0 until items.length()).map { parseRouteSummary(items.getJSONObject(it)) }
    }

    suspend fun fetchRouteDetail(code: String): Result<GearDexRoute> = execute {
        val url = requireBaseUrl("/api/v1/routes/$code").toString()
        parseRouteDetail(getJson(url))
    }

    suspend fun createRoute(route: GearDexRoute): Result<GearDexRoute> = execute {
        val body = JSONObject().apply {
            put("title", route.title)
            put("description", route.description)
            put("region", route.region)
            put("vehicle_type", route.vehicleType)
            put("difficulty", route.difficulty)
            put("routing_mode", route.routingMode)
            put("visibility", route.visibility)
            put("distance_m", route.distanceMeters)
            put("duration_s", route.durationSeconds)
            put("waypoints", JSONArray(RouteMath.serializeWaypoints(route.waypoints)))
            put("polyline", JSONArray(RouteMath.serializePolyline(route.polyline)))
        }
        parseRouteDetail(postJson("/api/v1/routes", body))
    }

    suspend fun deleteRoute(code: String): Result<Unit> = execute {
        val req = requestBuilder(requireBaseUrl("/api/v1/routes/$code").toString())
            .delete()
            .build()
        parseEnvelope(req)
        Unit
    }

    suspend fun snapRoute(
        waypoints: List<RoutePoint>,
        mode: String
    ): Result<SnapResult> = execute {
        val body = JSONObject().apply {
            put("mode", mode)
            put("waypoints", JSONArray().apply {
                waypoints.forEach { p ->
                    put(JSONObject().apply {
                        put("lat", p.lat)
                        put("lng", p.lng)
                    })
                }
            })
        }
        val data = postJson("/api/v1/routing/snap", body)
        SnapResult(
            polyline = RouteMath.parsePolyline(data.getJSONArray("polyline").toString()),
            distanceMeters = data.optInt("distance_m", 0),
            durationSeconds = data.optInt("duration_s", 0),
            provider = data.optString("provider", "osrm")
        )
    }

    suspend fun createLiveSession(routeCode: String, title: String): Result<String> = execute {
        val body = JSONObject().apply {
            put("route_code", routeCode)
            put("title", title)
        }
        val data = postJson("/api/v1/live/sessions", body)
        data.getString("session_code")
    }

    suspend fun fetchLiveSession(sessionCode: String): Result<LiveSessionInfo> = execute {
        val url = requireBaseUrl("/api/v1/live/sessions/$sessionCode").toString()
        val data = getJson(url)
        val ridersArr = data.optJSONArray("riders") ?: JSONArray()
        val riders = (0 until ridersArr.length()).map { i ->
            val r = ridersArr.getJSONObject(i)
            LiveRider(
                userId = r.getLong("user_id"),
                displayName = r.optString("display_name", "Rider"),
                lat = r.getDouble("lat"),
                lng = r.getDouble("lng"),
                heading = if (r.isNull("heading")) null else r.optInt("heading"),
                speedKmh = if (r.isNull("speed_kmh")) null else r.optDouble("speed_kmh"),
                accuracyM = if (r.isNull("accuracy_m")) null else r.optDouble("accuracy_m"),
                updatedAt = r.optString("updated_at", "")
            )
        }
        LiveSessionInfo(
            sessionCode = data.getString("session_code"),
            routeCode = data.getString("route_code"),
            title = data.optString("title", data.optString("route_title", "")),
            status = data.optString("status", "active"),
            riders = riders
        )
    }

    suspend fun pingLivePosition(
        sessionCode: String,
        lat: Double,
        lng: Double,
        heading: Int?,
        speedKmh: Double?,
        accuracyM: Double?
    ): Result<Unit> = execute {
        val body = JSONObject().apply {
            put("lat", lat)
            put("lng", lng)
            if (heading != null) put("heading", heading)
            if (speedKmh != null) put("speed_kmh", speedKmh)
            if (accuracyM != null) put("accuracy_m", accuracyM)
        }
        postJson("/api/v1/live/sessions/$sessionCode/ping", body)
        Unit
    }

    private suspend fun <T> execute(block: () -> T): Result<T> = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext Result.failure(IllegalStateException("Routes server URL is not configured."))
        }
        runCatching(block)
    }

    private fun requireBaseUrl(path: String): okhttp3.HttpUrl {
        val full = baseUrl + path
        return full.toHttpUrlOrNull() ?: throw IllegalStateException("Invalid routes server URL: $baseUrl")
    }

    private fun requestBuilder(url: String): Request.Builder {
        val b = Request.Builder().url(url).header("Accept", "application/json")
        authToken?.let { b.header("Authorization", "Bearer $it") }
        return b
    }

    private fun getJson(url: String): JSONObject {
        val req = requestBuilder(url).get().build()
        return parseEnvelope(req)
    }

    private fun postJson(path: String, body: JSONObject): JSONObject {
        val req = requestBuilder(requireBaseUrl(path).toString())
            .post(body.toString().toRequestBody(jsonMediaType))
            .build()
        return parseEnvelope(req)
    }

    private fun parseEnvelope(request: Request): JSONObject {
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (raw.isBlank()) {
                throw IOException("Empty response (HTTP ${response.code})")
            }
            val root = JSONObject(raw)
            if (!response.isSuccessful || !root.optBoolean("ok", false)) {
                val errMsg = root.optJSONObject("error")?.optString("message")
                    ?.takeIf { it.isNotBlank() }
                    ?: "Server error (HTTP ${response.code})"
                throw IOException(errMsg)
            }
            return root.optJSONObject("data") ?: JSONObject()
        }
    }

    private fun parseUser(obj: JSONObject): RoutesUser = RoutesUser(
        id = obj.getLong("id"),
        email = if (obj.isNull("email")) null else obj.optString("email"),
        displayName = obj.optString("display_name", "Rider"),
        authProvider = obj.optString("auth_provider", "local")
    )

    private fun parseRouteSummary(obj: JSONObject): GearDexRoute = GearDexRoute(
        code = obj.getString("code"),
        title = obj.optString("title", ""),
        description = obj.optString("description", ""),
        region = obj.optString("region", ""),
        vehicleType = obj.optString("vehicle_type", "any"),
        difficulty = obj.optString("difficulty", "easy"),
        routingMode = obj.optString("routing_mode", "road"),
        visibility = obj.optString("visibility", "public"),
        distanceMeters = obj.optInt("distance_m", 0),
        durationSeconds = obj.optInt("duration_s", 0),
        ownerName = obj.optString("owner_name", ""),
        shareUrl = obj.optString("share_url", ""),
        likesCount = obj.optInt("likes_count", 0)
    )

    private fun parseRouteDetail(obj: JSONObject): GearDexRoute {
        val wpArr = obj.optJSONArray("waypoints") ?: JSONArray()
        val waypoints = (0 until wpArr.length()).map { i ->
            val w = wpArr.getJSONObject(i)
            RouteWaypoint(
                seqOrder = w.optInt("seq_order", i),
                lat = w.getDouble("lat"),
                lng = w.getDouble("lng"),
                label = w.optString("label", ""),
                kind = w.optString("kind", "via")
            )
        }
        val polyArr = obj.optJSONArray("polyline") ?: JSONArray()
        val polyline = RouteMath.parsePolyline(polyArr.toString())
        return parseRouteSummary(obj).copy(waypoints = waypoints, polyline = polyline)
    }

    companion object {
        private const val PREF_AUTH_TOKEN = "routes_api_token"
        private const val PREF_USER_NAME = "routes_user_name"
        private const val PREF_CUSTOM_BASE_URL = "routes_custom_base_url"
    }
}
