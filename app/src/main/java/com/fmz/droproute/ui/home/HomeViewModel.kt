package com.fmz.droproute.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fmz.droproute.data.local.DeliveryStatus
import com.fmz.droproute.data.local.StopEntity
import com.fmz.droproute.data.local.needsPin
import com.fmz.droproute.data.location.LocationProvider
import com.fmz.droproute.data.preferences.NavigationApp
import com.fmz.droproute.data.preferences.UserPreferences
import com.fmz.droproute.data.preferences.UserPreferencesRepository
import com.fmz.droproute.data.repository.StopRepository
import com.fmz.droproute.domain.optimizer.RouteOptimizer
import com.fmz.droproute.domain.parser.MalaysianLabelParser
import com.fmz.droproute.ui.components.StopFormData
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val stops: List<StopEntity> = emptyList(),
    val deliveredCount: Int = 0,
    val failedCount: Int = 0,
    val pendingCount: Int = 0,
    val totalCount: Int = 0,
    val totalPendingParcels: Int = 0,
    val preferredNavApp: NavigationApp = NavigationApp.WAZE,
    val returnToStart: Boolean = false,
    val isOptimizing: Boolean = false,
    val isSavingStop: Boolean = false,
    val activeSheetData: StopFormData? = null
) {
    val progress: Float
        get() = if (totalCount == 0) 0f else deliveredCount.toFloat() / totalCount.toFloat()
}

sealed interface HomeEvent {
    data object NavigateToActiveDelivery : HomeEvent
    data class ShowMessage(val message: String) : HomeEvent
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val stopRepository: StopRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val locationProvider: LocationProvider
) : ViewModel() {

    private val isOptimizing = MutableStateFlow(false)
    private val isSavingStop = MutableStateFlow(false)
    private val activeSheetData = MutableStateFlow<StopFormData?>(null)

    private val _events = MutableSharedFlow<HomeEvent>()
    val events: SharedFlow<HomeEvent> = _events.asSharedFlow()

    val uiState: StateFlow<HomeUiState> = combine(
        stopRepository.observeAllStops(),
        preferencesRepository.userPreferencesFlow,
        isOptimizing,
        isSavingStop,
        activeSheetData
    ) { stops, prefs, optimizing, saving, sheetData ->
        val delivered = stops.count { it.status == DeliveryStatus.DELIVERED }
        val failed = stops.count { it.status == DeliveryStatus.FAILED }
        val pendingStops = stops.filter { it.status == DeliveryStatus.PENDING }
        HomeUiState(
            stops = stops,
            deliveredCount = delivered,
            failedCount = failed,
            pendingCount = pendingStops.size,
            totalCount = stops.size,
            totalPendingParcels = pendingStops.sumOf { it.parcelCount },
            preferredNavApp = prefs.preferredNavApp,
            returnToStart = prefs.returnToStart,
            isOptimizing = optimizing,
            isSavingStop = saving,
            activeSheetData = sheetData
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    fun openAddStopSheet() {
        activeSheetData.value = StopFormData()
    }

    fun openEditStopSheet(stop: StopEntity) {
        activeSheetData.value = StopFormData(
            stopId = stop.id,
            fullAddress = stop.fullAddress,
            unitOrBuilding = stop.unitOrBuilding.orEmpty(),
            recipientName = stop.recipientName.orEmpty(),
            phoneNumber = stop.phoneNumber.orEmpty(),
            note = stop.note.orEmpty(),
            parcelCount = stop.parcelCount,
            presetLatitude = stop.latitude.takeUnless { stop.needsPin },
            presetLongitude = stop.longitude.takeUnless { stop.needsPin }
        )
    }

    fun handleIncomingSharedText(sharedText: String) {
        if (sharedText.isBlank()) return
        val parsed = MalaysianLabelParser.parse(sharedText)
        activeSheetData.value = StopFormData(
            fullAddress = parsed.fullAddress,
            unitOrBuilding = parsed.unitOrBuilding.orEmpty(),
            recipientName = parsed.recipientName.orEmpty(),
            phoneNumber = parsed.phoneNumber.orEmpty(),
            note = parsed.note.orEmpty(),
            parcelCount = parsed.parcelCount,
            presetLatitude = parsed.extractedLatitude,
            presetLongitude = parsed.extractedLongitude
        )
    }

    fun dismissSheet() {
        activeSheetData.value = null
    }

    fun saveStop(formData: StopFormData) {
        if (formData.fullAddress.isBlank() || isSavingStop.value) return
        viewModelScope.launch {
            isSavingStop.value = true
            try {
                val saved = if (formData.stopId == null) {
                    stopRepository.addStop(
                        fullAddress = formData.fullAddress,
                        recipientName = formData.recipientName,
                        phoneNumber = formData.phoneNumber,
                        unitOrBuilding = formData.unitOrBuilding,
                        note = formData.note,
                        parcelCount = formData.parcelCount,
                        presetLatitude = formData.presetLatitude,
                        presetLongitude = formData.presetLongitude
                    )
                } else {
                    val existing = stopRepository.getStopById(formData.stopId)
                    if (existing != null) {
                        val addressChanged = existing.fullAddress != formData.fullAddress.trim()
                        stopRepository.updateStop(
                            stop = existing.copy(
                                fullAddress = formData.fullAddress.trim(),
                                unitOrBuilding = formData.unitOrBuilding.trim().ifBlank { null },
                                recipientName = formData.recipientName.trim().ifBlank { null },
                                phoneNumber = formData.phoneNumber.trim().ifBlank { null },
                                note = formData.note.trim().ifBlank { null },
                                parcelCount = formData.parcelCount.coerceAtLeast(1),
                                latitude = formData.presetLatitude ?: if (addressChanged) 0.0 else existing.latitude,
                                longitude = formData.presetLongitude ?: if (addressChanged) 0.0 else existing.longitude
                            ),
                            regeocodeIfNeeded = addressChanged && formData.presetLatitude == null
                        )
                    } else {
                        null
                    }
                }
                activeSheetData.value = null
                if (saved != null && saved.needsPin) {
                    _events.emit(
                        HomeEvent.ShowMessage("Saved offline — flagged as 'Pin needed'")
                    )
                }
            } finally {
                isSavingStop.value = false
            }
        }
    }

    fun deleteStop(stopId: Long) {
        viewModelScope.launch {
            stopRepository.deleteStop(stopId)
            activeSheetData.value = null
            _events.emit(HomeEvent.ShowMessage("Stop removed"))
        }
    }

    fun retryGeocode(stopId: Long) {
        viewModelScope.launch {
            val updated = stopRepository.retryGeocode(stopId)
            if (updated != null && !updated.needsPin) {
                _events.emit(HomeEvent.ShowMessage("GPS pin resolved"))
            } else {
                _events.emit(HomeEvent.ShowMessage("Still unable to geocode — check connection or address"))
            }
        }
    }

    fun optimizeAndStart(hasLocationPermission: Boolean) {
        if (isOptimizing.value) return
        viewModelScope.launch {
            val pending = stopRepository.getPendingStopsOnce()
            if (pending.isEmpty()) {
                _events.emit(HomeEvent.ShowMessage("Add at least one pending stop first"))
                return@launch
            }

            isOptimizing.value = true
            try {
                val riderGps = if (hasLocationPermission) {
                    locationProvider.getCurrentLocation()
                } else {
                    null
                }

                val firstPinned = pending.firstOrNull { !it.needsPin }
                val startLat = riderGps?.latitude ?: firstPinned?.latitude ?: KL_FALLBACK_LAT
                val startLng = riderGps?.longitude ?: firstPinned?.longitude ?: KL_FALLBACK_LNG

                val result = RouteOptimizer.optimize(
                    startLat = startLat,
                    startLng = startLng,
                    stops = pending,
                    returnToStart = uiState.value.returnToStart
                )

                stopRepository.saveOptimizedOrder(result.orderedStops)

                val distanceLabel = if (result.totalDistanceKm > 0.0) {
                    String.format("~%.1f km", result.totalDistanceKm)
                } else {
                    ""
                }
                val gpsHint = if (riderGps == null) " (no GPS lock)" else ""
                val msg = buildString {
                    append("Route optimized: ${result.orderedStops.size} stops")
                    if (distanceLabel.isNotEmpty()) append(" • $distanceLabel")
                    if (result.unpinnedCount > 0) append(" • ${result.unpinnedCount} need pin")
                    append(gpsHint)
                }
                _events.emit(HomeEvent.ShowMessage(msg))
                _events.emit(HomeEvent.NavigateToActiveDelivery)
            } finally {
                isOptimizing.value = false
            }
        }
    }

    fun setPreferredNavApp(app: NavigationApp) {
        viewModelScope.launch {
            preferencesRepository.setPreferredNavApp(app)
            _events.emit(HomeEvent.ShowMessage("Navigation set to ${app.displayName}"))
        }
    }

    fun toggleReturnToStart(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setReturnToStart(enabled)
        }
    }

    fun clearCompletedStops() {
        viewModelScope.launch {
            stopRepository.clearCompletedStops()
            _events.emit(HomeEvent.ShowMessage("Delivered stops cleared"))
        }
    }

    fun clearAllStops() {
        viewModelScope.launch {
            stopRepository.clearAllStops()
            _events.emit(HomeEvent.ShowMessage("All stops cleared for a fresh day"))
        }
    }

    companion object {
        private const val KL_FALLBACK_LAT = 3.1390
        private const val KL_FALLBACK_LNG = 101.6869
    }
}
