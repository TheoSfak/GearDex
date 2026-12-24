package com.geardex.app.ui.routes

import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.geardex.app.R
import com.geardex.app.databinding.FragmentRoutesBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayout
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class RoutesFragment : Fragment() {

    private var _binding: FragmentRoutesBinding? = null
    private val binding get() = _binding!!
    private val viewModel: RoutesViewModel by viewModels()
    private lateinit var adapter: RouteCardAdapter
    private var activeTab = 0 // 0 = Saved Offline (default when server unconfigured), 1 = Explore, 2 = My Routes

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRoutesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = RouteCardAdapter { route ->
            findNavController().navigate(
                R.id.action_routes_to_routeDetail,
                bundleOf("routeCode" to route.code)
            )
        }
        binding.rvRoutes.layoutManager = LinearLayoutManager(requireContext())
        binding.rvRoutes.adapter = adapter

        binding.tabRoutes.addTab(binding.tabRoutes.newTab().setText(R.string.routes_tab_saved))
        binding.tabRoutes.addTab(binding.tabRoutes.newTab().setText(R.string.routes_tab_explore))
        binding.tabRoutes.addTab(binding.tabRoutes.newTab().setText(R.string.routes_tab_mine))

        binding.tabRoutes.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                activeTab = tab.position
                refreshCurrentTab()
            }
            override fun onTabUnselected(tab: TabLayout.Tab?) = Unit
            override fun onTabReselected(tab: TabLayout.Tab?) { refreshCurrentTab() }
        })

        binding.etSearchRoutes.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                refreshCurrentTab()
                true
            } else false
        }

        binding.btnServerSettings.setOnClickListener { showServerUrlDialog() }
        binding.fabPlanRoute.setOnClickListener {
            findNavController().navigate(R.id.action_routes_to_routePlanner)
        }

        updateBanner()
        observeState()
    }

    private fun observeState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.savedRoutes.collect { if (activeTab == 0) renderList(it) }
                }
                launch {
                    viewModel.exploreRoutes.collect { if (activeTab == 1) renderList(it) }
                }
                launch {
                    viewModel.myRoutes.collect { if (activeTab == 2) renderList(it) }
                }
                launch {
                    viewModel.isLoading.collect { loading ->
                        binding.progressRoutes.visibility = if (loading) View.VISIBLE else View.GONE
                    }
                }
            }
        }
    }

    private fun refreshCurrentTab() {
        updateBanner()
        val query = binding.etSearchRoutes.text?.toString()?.trim().orEmpty()
        when (activeTab) {
            0 -> {
                val filtered = if (query.isBlank()) viewModel.savedRoutes.value
                else viewModel.savedRoutes.value.filter {
                    it.title.contains(query, ignoreCase = true) ||
                        it.region.contains(query, ignoreCase = true)
                }
                renderList(filtered)
            }
            1 -> viewModel.loadExplore(query)
            2 -> viewModel.loadMyRoutes()
        }
    }

    private fun renderList(items: List<com.geardex.app.data.model.GearDexRoute>) {
        adapter.submitList(items)
        binding.tvRoutesEmpty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun updateBanner() {
        binding.layoutServerBanner.visibility =
            if (!viewModel.isServerConfigured) View.VISIBLE else View.GONE
    }

    private fun showServerUrlDialog() {
        val input = EditText(requireContext()).apply {
            inputType = InputType.TYPE_TEXT_VARIATION_URI
            hint = "https://routes.yourdomain.com"
            setText(viewModel.serverBaseUrl)
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.routes_server_config)
            .setMessage(R.string.routes_server_dialog_msg)
            .setView(input)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                viewModel.updateCustomServerUrl(input.text?.toString())
                refreshCurrentTab()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
