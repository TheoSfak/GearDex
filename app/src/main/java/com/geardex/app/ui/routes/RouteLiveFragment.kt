package com.geardex.app.ui.routes

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.Location
import android.os.Bundle
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.geardex.app.R
import com.geardex.app.data.model.GearDexRoute
import com.geardex.app.data.remote.routes.RouteMath
import com.geardex.app.databinding.FragmentRouteLiveBinding
import com.geardex.app.service.LiveTrackingService
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import kotlin.math.roundToInt

/**
 * Full-screen map showing the plotted route polyline alongside the rider's
 * live GPS position, speed, remaining distance, off-route alert, and optional
 * group live-sharing session (friends rendered as live markers on the map).
 */
@AndroidEntryPoint
class RouteLiveFragment : Fragment() {

    private var _binding: FragmentRouteLiveBinding? = null
    private val binding get() = _binding!!
    private val viewModel: RoutesViewModel by viewModels()

    private lateinit var fusedClient: FusedLocationProviderClient
    private var currentRoute: GearDexRoute? = null
    private var autoFollow = true
    private var userMarker: Marker? = null
    private var accuracyCircle: Polygon? = null
    private val friendMarkers = mutableMapOf<Long, Marker>()

    private var activeSessionCode: String? = null
    private var pollJob: Job? = null

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val loc = result.lastLocation ?: return
            updateUserLocation(loc)
        }
    }

    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) {
            startLocationUpdates()
        } else {
            Snackbar.make(binding.root, R.string.parking_location_denied, Snackbar.LENGTH_SHORT).show()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRouteLiveBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        fusedClient = LocationServices.getFusedLocationProviderClient(requireContext())
        OsmMapHelper.init(requireContext(), binding.mapLive)

        val code = arguments?.getString("routeCode").orEmpty()
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.getRoute(code).onSuccess { route ->
                if (_binding == null) return@onSuccess
                currentRoute = route
                OsmMapHelper.drawRouteOverlays(binding.mapLive, route.polyline, route.waypoints)
            }
        }

        binding.fabLiveFollow.setOnClickListener {
            autoFollow = true
            userMarker?.position?.let { binding.mapLive.controller.animateTo(it, 16.0, 350L) }
        }
        binding.btnStopLive.setOnClickListener {
            stopGroupSharing()
            findNavController().navigateUp()
        }
        binding.switchShareLive.setOnCheckedChangeListener { _, checked ->
            if (checked) startGroupSharing() else stopGroupSharing()
        }

        ensureLocationPermissionAndStart()
    }

    private fun ensureLocationPermissionAndStart() {
        val fine = ContextCompat.checkSelfPermission(
            requireContext(), Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            requireContext(), Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (fine || coarse) {
            startLocationUpdates()
        } else {
            permLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2500L)
            .setMinUpdateIntervalMillis(1500L)
            .build()
        fusedClient.requestLocationUpdates(req, locationCallback, Looper.getMainLooper())
    }

    private fun updateUserLocation(loc: Location) {
        val b = _binding ?: return
        val point = GeoPoint(loc.latitude, loc.longitude)

        if (accuracyCircle == null) {
            accuracyCircle = Polygon(b.mapLive).apply {
                fillPaint.color = Color.argb(38, 25, 118, 210)
                outlinePaint.color = Color.argb(120, 25, 118, 210)
                outlinePaint.strokeWidth = 2f
            }
            b.mapLive.overlays.add(accuracyCircle)
        }
        accuracyCircle?.points = Polygon.pointsAsCircle(point, loc.accuracy.toDouble().coerceAtLeast(10.0))

        if (userMarker == null) {
            userMarker = Marker(b.mapLive).apply {
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                title = getString(R.string.routes_my_location)
                icon = ContextCompat.getDrawable(requireContext(), R.drawable.ic_my_location)
            }
            b.mapLive.overlays.add(userMarker)
        }
        userMarker?.position = point
        if (loc.hasBearing()) {
            userMarker?.rotation = -loc.bearing
        }

        if (autoFollow) {
            b.mapLive.controller.animateTo(point)
        }

        val speedKmh = if (loc.hasSpeed()) (loc.speed * 3.6f).roundToInt() else 0
        b.tvLiveSpeed.text = "$speedKmh km/h"

        currentRoute?.let { r ->
            val end = r.polyline.lastOrNull()
            if (end != null) {
                val remKm = RouteMath.haversineMeters(loc.latitude, loc.longitude, end.lat, end.lng) / 1000.0
                b.tvLiveRemaining.text = String.format("%.1f km", remKm)
            }
            val offDist = RouteMath.minDistanceToPolylineMeters(loc.latitude, loc.longitude, r.polyline)
            b.tvLiveOffroute.visibility = if (offDist > 80.0) View.VISIBLE else View.GONE
        }

        b.mapLive.invalidate()
    }

    private fun startGroupSharing() {
        val route = currentRoute ?: run {
            binding.switchShareLive.isChecked = false
            return
        }
        if (!viewModel.isServerConfigured || !viewModel.isLoggedIn) {
            binding.switchShareLive.isChecked = false
            Snackbar.make(binding.root, R.string.routes_share_live_requires_login, Snackbar.LENGTH_LONG).show()
            return
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.startLiveSession(route.code, route.title)
                .onSuccess { sessionCode ->
                    activeSessionCode = sessionCode
                    val svcIntent = Intent(requireContext(), LiveTrackingService::class.java).apply {
                        action = LiveTrackingService.ACTION_START
                        putExtra(LiveTrackingService.EXTRA_SESSION_CODE, sessionCode)
                    }
                    ContextCompat.startForegroundService(requireContext(), svcIntent)
                    startPollingFriends(sessionCode)
                    Snackbar.make(
                        binding.root,
                        getString(R.string.routes_live_started, sessionCode),
                        Snackbar.LENGTH_LONG
                    ).show()
                }
                .onFailure { err ->
                    binding.switchShareLive.isChecked = false
                    Snackbar.make(binding.root, err.message ?: "Error", Snackbar.LENGTH_SHORT).show()
                }
        }
    }

    private fun stopGroupSharing() {
        pollJob?.cancel()
        pollJob = null
        activeSessionCode = null
        runCatching {
            requireContext().stopService(Intent(requireContext(), LiveTrackingService::class.java))
        }
        friendMarkers.values.forEach { _binding?.mapLive?.overlays?.remove(it) }
        friendMarkers.clear()
        _binding?.mapLive?.invalidate()
    }

    private fun startPollingFriends(sessionCode: String) {
        pollJob?.cancel()
        pollJob = viewLifecycleOwner.lifecycleScope.launch {
            while (isActive) {
                viewModel.fetchLiveSession(sessionCode).onSuccess { session ->
                    val b = _binding ?: return@onSuccess
                    val activeIds = mutableSetOf<Long>()
                    session.riders.forEach { rider ->
                        activeIds.add(rider.userId)
                        val pos = GeoPoint(rider.lat, rider.lng)
                        val existing = friendMarkers[rider.userId]
                        if (existing == null) {
                            val m = Marker(b.mapLive).apply {
                                position = pos
                                title = rider.displayName
                                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                            }
                            b.mapLive.overlays.add(m)
                            friendMarkers[rider.userId] = m
                        } else {
                            existing.position = pos
                        }
                    }
                    val toRemove = friendMarkers.keys - activeIds
                    toRemove.forEach { uid ->
                        friendMarkers.remove(uid)?.let { b.mapLive.overlays.remove(it) }
                    }
                    b.mapLive.invalidate()
                }
                delay(5000L)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        binding.mapLive.onResume()
    }

    override fun onPause() {
        binding.mapLive.onPause()
        super.onPause()
    }

    override fun onDestroyView() {
        fusedClient.removeLocationUpdates(locationCallback)
        pollJob?.cancel()
        activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        super.onDestroyView()
        _binding = null
    }
}
