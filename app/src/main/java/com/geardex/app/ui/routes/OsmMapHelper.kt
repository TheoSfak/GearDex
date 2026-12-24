package com.geardex.app.ui.routes

import android.content.Context
import android.graphics.Color
import com.geardex.app.BuildConfig
import com.geardex.app.data.model.RoutePoint
import com.geardex.app.data.model.RouteWaypoint
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

object OsmMapHelper {

    fun init(context: Context, mapView: MapView) {
        Configuration.getInstance().userAgentValue = "GearDex/${BuildConfig.VERSION_NAME} (Android)"
        mapView.setTileSource(TileSourceFactory.MAPNIK)
        mapView.setMultiTouchControls(true)
        mapView.controller.setZoom(11.0)
        mapView.controller.setCenter(GeoPoint(37.9838, 23.7275)) // Default: Athens
    }

    fun drawRouteOverlays(
        mapView: MapView,
        polyline: List<RoutePoint>,
        waypoints: List<RouteWaypoint>,
        fitBounds: Boolean = true
    ) {
        mapView.overlays.removeAll { it is Polyline || (it is Marker && it.relatedObject == "route_wp") }

        val geoPoints = polyline.map { GeoPoint(it.lat, it.lng) }
        if (geoPoints.size >= 2) {
            val casing = Polyline().apply {
                setPoints(geoPoints)
                outlinePaint.color = Color.WHITE
                outlinePaint.strokeWidth = 14f
            }
            val line = Polyline().apply {
                setPoints(geoPoints)
                outlinePaint.color = Color.parseColor("#1976D2")
                outlinePaint.strokeWidth = 9f
            }
            mapView.overlays.add(casing)
            mapView.overlays.add(line)

            if (fitBounds) {
                val box = BoundingBox.fromGeoPoints(geoPoints)
                mapView.post {
                    runCatching { mapView.zoomToBoundingBox(box, true, 96) }
                }
            }
        }

        waypoints.forEachIndexed { idx, wp ->
            val m = Marker(mapView).apply {
                position = GeoPoint(wp.lat, wp.lng)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                title = wp.label.ifBlank { "${wp.kind.uppercase()} #${idx + 1}" }
                relatedObject = "route_wp"
            }
            mapView.overlays.add(m)
        }
        mapView.invalidate()
    }
}
