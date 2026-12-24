package com.geardex.app.data.remote.routes

import com.geardex.app.data.model.GearDexRoute
import com.geardex.app.data.model.RoutePoint
import com.geardex.app.data.model.RouteWaypoint
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

object RouteMath {

    private const val EARTH_RADIUS_M = 6_371_000.0

    fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2) * sin(dLng / 2)
        return EARTH_RADIUS_M * 2.0 * atan2(sqrt(a), sqrt(max(0.0, 1.0 - a)))
    }

    fun totalDistanceMeters(points: List<RoutePoint>): Int {
        var sum = 0.0
        for (i in 1 until points.size) {
            sum += haversineMeters(
                points[i - 1].lat, points[i - 1].lng,
                points[i].lat, points[i].lng
            )
        }
        return sum.roundToInt()
    }

    /**
     * Approximate minimum distance from (lat, lng) to any vertex of the polyline.
     * Fast and plenty accurate for snapped road polylines with dense vertices.
     */
    fun minDistanceToPolylineMeters(lat: Double, lng: Double, polyline: List<RoutePoint>): Double {
        if (polyline.isEmpty()) return Double.MAX_VALUE
        var best = Double.MAX_VALUE
        for (p in polyline) {
            val d = haversineMeters(lat, lng, p.lat, p.lng)
            if (d < best) best = d
        }
        return best
    }

    fun serializeWaypoints(waypoints: List<RouteWaypoint>): String {
        val arr = JSONArray()
        waypoints.forEachIndexed { idx, wp ->
            arr.put(JSONObject().apply {
                put("seq_order", idx)
                put("lat", wp.lat)
                put("lng", wp.lng)
                put("label", wp.label)
                put("kind", wp.kind)
            })
        }
        return arr.toString()
    }

    fun parseWaypoints(json: String): List<RouteWaypoint> {
        return runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                RouteWaypoint(
                    seqOrder = obj.optInt("seq_order", i),
                    lat = obj.getDouble("lat"),
                    lng = obj.getDouble("lng"),
                    label = obj.optString("label", ""),
                    kind = obj.optString("kind", "via")
                )
            }
        }.getOrDefault(emptyList())
    }

    /** Serializes as GeoJSON [[lng, lat], ...] to match PHP/MariaDB storage. */
    fun serializePolyline(points: List<RoutePoint>): String {
        val arr = JSONArray()
        points.forEach { p ->
            arr.put(JSONArray().apply {
                put(p.lng)
                put(p.lat)
            })
        }
        return arr.toString()
    }

    fun parsePolyline(json: String): List<RoutePoint> {
        return runCatching {
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { i ->
                val pair = arr.optJSONArray(i) ?: return@mapNotNull null
                if (pair.length() < 2) return@mapNotNull null
                RoutePoint(lat = pair.getDouble(1), lng = pair.getDouble(0))
            }
        }.getOrDefault(emptyList())
    }

    fun buildGpx(route: GearDexRoute): String {
        fun esc(s: String): String = s
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")

        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<gpx version="1.1" creator="GearDex Android" xmlns="http://www.topografix.com/GPX/1/1">""")
        sb.appendLine("  <metadata><name>${esc(route.title)}</name></metadata>")
        route.waypoints.forEach { wp ->
            val label = esc(wp.label.ifBlank { wp.kind })
            sb.appendLine("""  <wpt lat="${wp.lat}" lon="${wp.lng}"><name>$label</name></wpt>""")
        }
        sb.appendLine("  <trk><name>${esc(route.title)}</name><trkseg>")
        route.polyline.forEach { p ->
            sb.appendLine("""    <trkpt lat="${p.lat}" lon="${p.lng}" />""")
        }
        sb.appendLine("  </trkseg></trk>")
        sb.appendLine("</gpx>")
        return sb.toString()
    }
}
