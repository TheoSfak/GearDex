package com.geardex.app.ui.routes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.geardex.app.data.model.GearDexRoute
import com.geardex.app.data.model.LiveSessionInfo
import com.geardex.app.data.model.RoutePoint
import com.geardex.app.data.model.SnapResult
import com.geardex.app.data.remote.routes.RoutesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class RoutesViewModel @Inject constructor(
    private val repository: RoutesRepository
) : ViewModel() {

    val savedRoutes: StateFlow<List<GearDexRoute>> = repository.observeSavedRoutes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _exploreRoutes = MutableStateFlow<List<GearDexRoute>>(emptyList())
    val exploreRoutes: StateFlow<List<GearDexRoute>> = _exploreRoutes.asStateFlow()

    private val _myRoutes = MutableStateFlow<List<GearDexRoute>>(emptyList())
    val myRoutes: StateFlow<List<GearDexRoute>> = _myRoutes.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    val isServerConfigured: Boolean
        get() = repository.api.isConfigured

    val serverBaseUrl: String
        get() = repository.api.baseUrl

    val isLoggedIn: Boolean
        get() = repository.api.authToken != null

    fun updateCustomServerUrl(url: String?) {
        repository.api.setCustomBaseUrl(url)
    }

    fun loadExplore(query: String = "") {
        if (!repository.api.isConfigured) {
            _exploreRoutes.value = emptyList()
            return
        }
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            repository.exploreRoutes(query = query)
                .onSuccess { _exploreRoutes.value = it }
                .onFailure { _errorMessage.value = it.message }
            _isLoading.value = false
        }
    }

    fun loadMyRoutes() {
        if (!repository.api.isConfigured || !isLoggedIn) {
            _myRoutes.value = emptyList()
            return
        }
        viewModelScope.launch {
            _isLoading.value = true
            repository.exploreRoutes(mineOnly = true)
                .onSuccess { _myRoutes.value = it }
                .onFailure { _errorMessage.value = it.message }
            _isLoading.value = false
        }
    }

    suspend fun getRoute(code: String): Result<GearDexRoute> = repository.getRoute(code)

    suspend fun snapWaypoints(waypoints: List<RoutePoint>, mode: String): SnapResult =
        repository.snapWaypoints(waypoints, mode)

    suspend fun saveRoute(route: GearDexRoute, publish: Boolean): Result<GearDexRoute> =
        repository.saveRoute(route, publish)

    fun saveOffline(route: GearDexRoute) {
        viewModelScope.launch { repository.saveOfflineCopy(route) }
    }

    fun removeOffline(code: String) {
        viewModelScope.launch { repository.removeOfflineCopy(code) }
    }

    suspend fun startLiveSession(routeCode: String, title: String): Result<String> =
        repository.createLiveSession(routeCode, title)

    suspend fun fetchLiveSession(sessionCode: String): Result<LiveSessionInfo> =
        repository.fetchLiveSession(sessionCode)

    suspend fun pingLivePosition(
        sessionCode: String,
        lat: Double,
        lng: Double,
        heading: Int?,
        speedKmh: Double?,
        accuracyM: Double?
    ): Result<Unit> = repository.pingLivePosition(sessionCode, lat, lng, heading, speedKmh, accuracyM)
}
