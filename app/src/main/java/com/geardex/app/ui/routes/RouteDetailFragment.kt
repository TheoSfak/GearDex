package com.geardex.app.ui.routes

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.FileProvider
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.geardex.app.R
import com.geardex.app.data.model.GearDexRoute
import com.geardex.app.data.remote.routes.RouteMath
import com.geardex.app.databinding.FragmentRouteDetailBinding
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

@AndroidEntryPoint
class RouteDetailFragment : Fragment() {

    private var _binding: FragmentRouteDetailBinding? = null
    private val binding get() = _binding!!
    private val viewModel: RoutesViewModel by viewModels()
    private var currentRoute: GearDexRoute? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRouteDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        OsmMapHelper.init(requireContext(), binding.mapRouteDetail)

        val code = arguments?.getString("routeCode").orEmpty()
        if (code.isBlank()) {
            findNavController().navigateUp()
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.getRoute(code)
                .onSuccess { route ->
                    if (_binding == null) return@onSuccess
                    currentRoute = route
                    bindRoute(route)
                }
                .onFailure { err ->
                    if (_binding == null) return@onFailure
                    Snackbar.make(binding.root, err.message ?: "Error", Snackbar.LENGTH_SHORT).show()
                }
        }

        binding.btnStartLive.setOnClickListener {
            val r = currentRoute ?: return@setOnClickListener
            findNavController().navigate(
                R.id.action_routeDetail_to_routeLive,
                bundleOf("routeCode" to r.code)
            )
        }
        binding.btnShareRoute.setOnClickListener { shareRoute() }
        binding.btnExportGpx.setOnClickListener { exportGpx() }
        binding.btnOpenExternalMaps.setOnClickListener { openExternalMaps() }
        binding.btnToggleSaveOffline.setOnClickListener { toggleSaveOffline() }
    }

    private fun bindRoute(route: GearDexRoute) {
        binding.tvDetailTitle.text = route.title
        val km = String.format("%.1f km", route.distanceMeters / 1000.0)
        val mins = "${(route.durationSeconds / 60.0).roundToInt()} min"
        binding.tvDetailMeta.text = listOfNotNull(
            route.vehicleType.uppercase(),
            route.difficulty.uppercase(),
            km,
            mins,
            route.region.takeIf { it.isNotBlank() }
        ).joinToString(" · ")

        if (route.description.isNotBlank()) {
            binding.tvDetailDesc.text = route.description
            binding.tvDetailDesc.visibility = View.VISIBLE
        }
        binding.btnToggleSaveOffline.setText(
            if (route.isSaved) R.string.routes_remove_offline else R.string.routes_save_offline
        )
        OsmMapHelper.drawRouteOverlays(binding.mapRouteDetail, route.polyline, route.waypoints)
    }

    private fun shareRoute() {
        val r = currentRoute ?: return
        val text = if (r.shareUrl.isNotBlank()) "${r.title}\n${r.shareUrl}" else r.title
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(intent, r.title))
    }

    private fun exportGpx() {
        val r = currentRoute ?: return
        val gpx = RouteMath.buildGpx(r)
        val file = File(requireContext().cacheDir, "geardex-${r.code}.gpx")
        file.writeText(gpx, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(
            requireContext(),
            "${requireContext().packageName}.provider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/gpx+xml"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, r.title))
    }

    private fun openExternalMaps() {
        val r = currentRoute ?: return
        val dest = r.waypoints.lastOrNull() ?: r.polyline.lastOrNull()?.let {
            return@let com.geardex.app.data.model.RouteWaypoint(0, it.lat, it.lng)
        } ?: return
        val uri = Uri.parse("google.navigation:q=${dest.lat},${dest.lng}")
        val intent = Intent(Intent.ACTION_VIEW, uri).setPackage("com.google.android.apps.maps")
        if (intent.resolveActivity(requireContext().packageManager) != null) {
            startActivity(intent)
        } else {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${dest.lat},${dest.lng}?q=${dest.lat},${dest.lng}")))
        }
    }

    private fun toggleSaveOffline() {
        val r = currentRoute ?: return
        if (r.isSaved) {
            viewModel.removeOffline(r.code)
            currentRoute = r.copy(isSaved = false)
            binding.btnToggleSaveOffline.setText(R.string.routes_save_offline)
        } else {
            viewModel.saveOffline(r)
            currentRoute = r.copy(isSaved = true)
            binding.btnToggleSaveOffline.setText(R.string.routes_remove_offline)
            Snackbar.make(binding.root, R.string.routes_saved_local, Snackbar.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        binding.mapRouteDetail.onResume()
    }

    override fun onPause() {
        binding.mapRouteDetail.onPause()
        super.onPause()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
