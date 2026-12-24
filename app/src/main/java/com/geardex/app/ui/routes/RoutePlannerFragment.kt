package com.geardex.app.ui.routes

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.geardex.app.R
import com.geardex.app.data.model.GearDexRoute
import com.geardex.app.data.model.RoutePoint
import com.geardex.app.data.model.RouteWaypoint
import com.geardex.app.databinding.FragmentRoutePlannerBinding
import com.google.android.gms.location.LocationServices
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.MapEventsOverlay
import kotlin.math.roundToInt

@AndroidEntryPoint
class RoutePlannerFragment : Fragment() {

    private var _binding: FragmentRoutePlannerBinding? = null
    private val binding get() = _binding!!
    private val viewModel: RoutesViewModel by viewModels()

    private val waypoints = mutableListOf<RoutePoint>()
    private var currentPolyline: List<RoutePoint> = emptyList()
    private var distanceMeters = 0
    private var durationSeconds = 0
    private var routingMode = "road"

    private val locationPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) centerOnMyLocation()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRoutePlannerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        OsmMapHelper.init(requireContext(), binding.mapPlanner)

        val tapReceiver = object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                waypoints.add(RoutePoint(p.latitude, p.longitude))
                recomputeAndRedraw()
                return true
            }
            override fun longPressHelper(p: GeoPoint): Boolean = false
        }
        binding.mapPlanner.overlays.add(0, MapEventsOverlay(tapReceiver))

        binding.btnPlannerMode.setOnClickListener {
            routingMode = if (routingMode == "road") "offroad" else "road"
            binding.btnPlannerMode.setText(
                if (routingMode == "road") R.string.routes_mode_road else R.string.routes_mode_offroad
            )
            recomputeAndRedraw()
        }
        binding.btnPlannerUndo.setOnClickListener {
            if (waypoints.isNotEmpty()) {
                waypoints.removeAt(waypoints.lastIndex)
                recomputeAndRedraw()
            }
        }
        binding.btnPlannerClear.setOnClickListener {
            waypoints.clear()
            recomputeAndRedraw()
        }
        binding.fabPlannerMyLoc.setOnClickListener { requestMyLocation() }
        binding.btnSaveRoute.setOnClickListener { saveCurrentRoute() }

        updateStatsText()
    }

    private fun recomputeAndRedraw() {
        if (waypoints.size < 2) {
            currentPolyline = emptyList()
            distanceMeters = 0
            durationSeconds = 0
            OsmMapHelper.drawRouteOverlays(
                binding.mapPlanner,
                emptyList(),
                toDomainWaypoints(),
                fitBounds = false
            )
            updateStatsText()
            return
        }
        viewLifecycleOwner.lifecycleScope.launch {
            val snap = viewModel.snapWaypoints(waypoints.toList(), routingMode)
            if (_binding == null) return@launch
            currentPolyline = snap.polyline
            distanceMeters = snap.distanceMeters
            durationSeconds = snap.durationSeconds
            OsmMapHelper.drawRouteOverlays(
                binding.mapPlanner,
                currentPolyline,
                toDomainWaypoints(),
                fitBounds = false
            )
            updateStatsText()
        }
    }

    private fun toDomainWaypoints(): List<RouteWaypoint> =
        waypoints.mapIndexed { idx, p ->
            val kind = when (idx) {
                0 -> "start"
                waypoints.lastIndex -> "end"
                else -> "via"
            }
            RouteWaypoint(seqOrder = idx, lat = p.lat, lng = p.lng, kind = kind)
        }

    private fun updateStatsText() {
        val km = String.format("%.1f km", distanceMeters / 1000.0)
        val mins = (durationSeconds / 60.0).roundToInt()
        binding.tvPlannerStats.text = "$km · $mins min · ${waypoints.size} pts"
    }

    private fun saveCurrentRoute() {
        if (waypoints.size < 2) {
            Snackbar.make(binding.root, R.string.routes_need_two_points, Snackbar.LENGTH_SHORT).show()
            return
        }
        val title = binding.etRouteTitle.text?.toString()?.trim().orEmpty()
        if (title.isBlank()) {
            binding.etRouteTitle.error = getString(R.string.routes_title_hint)
            return
        }
        val route = GearDexRoute(
            code = "",
            title = title,
            routingMode = routingMode,
            distanceMeters = distanceMeters,
            durationSeconds = durationSeconds,
            waypoints = toDomainWaypoints(),
            polyline = currentPolyline.ifEmpty { waypoints.toList() }
        )
        viewLifecycleOwner.lifecycleScope.launch {
            val res = viewModel.saveRoute(route, publish = true)
            if (_binding == null) return@launch
            res.onSuccess { saved ->
                if (saved.shareUrl.isNotBlank()) {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "${saved.title}\n${saved.shareUrl}")
                    }
                    startActivity(Intent.createChooser(shareIntent, saved.title))
                } else {
                    Snackbar.make(binding.root, R.string.routes_saved_local, Snackbar.LENGTH_SHORT).show()
                }
                findNavController().navigate(
                    R.id.action_routePlanner_to_routeDetail,
                    bundleOf("routeCode" to saved.code)
                )
            }.onFailure { err ->
                Snackbar.make(binding.root, err.message ?: "Error", Snackbar.LENGTH_SHORT).show()
            }
        }
    }

    private fun requestMyLocation() {
        val fine = ContextCompat.checkSelfPermission(
            requireContext(), Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            requireContext(), Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (fine || coarse) {
            centerOnMyLocation()
        } else {
            locationPermLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun centerOnMyLocation() {
        LocationServices.getFusedLocationProviderClient(requireContext())
            .lastLocation
            .addOnSuccessListener { loc ->
                if (loc != null && _binding != null) {
                    binding.mapPlanner.controller.animateTo(GeoPoint(loc.latitude, loc.longitude), 14.0, 400L)
                }
            }
    }

    override fun onResume() {
        super.onResume()
        binding.mapPlanner.onResume()
    }

    override fun onPause() {
        binding.mapPlanner.onPause()
        super.onPause()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
