package com.fmz.droproute.ui.active

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fmz.droproute.data.local.DeliveryStatus
import com.fmz.droproute.data.local.StopEntity
import com.fmz.droproute.data.preferences.NavigationApp
import com.fmz.droproute.data.preferences.UserPreferencesRepository
import com.fmz.droproute.data.repository.StopRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class UndoSnapshot(
    val stopId: Long,
    val previousStatus: DeliveryStatus,
    val previousNote: String?,
    val label: String
)

data class ActiveDeliveryUiState(
    val currentStop: StopEntity? = null,
    val remainingCount: Int = 0,
    val deliveredCount: Int = 0,
    val failedCount: Int = 0,
    val totalCount: Int = 0,
    val preferredNavApp: NavigationApp = NavigationApp.WAZE,
    val showFailureReasonSheet: Boolean = false
)

sealed interface ActiveDeliveryEvent {
    data class ShowUndoSnackbar(val snapshot: UndoSnapshot) : ActiveDeliveryEvent
    data class ShowMessage(val message: String) : ActiveDeliveryEvent
}

@HiltViewModel
class ActiveDeliveryViewModel @Inject constructor(
    private val stopRepository: StopRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val showFailureReasonSheet = MutableStateFlow(false)

    private val _events = MutableSharedFlow<ActiveDeliveryEvent>()
    val events: SharedFlow<ActiveDeliveryEvent> = _events.asSharedFlow()

    val uiState: StateFlow<ActiveDeliveryUiState> = combine(
        stopRepository.observeAllStops(),
        preferencesRepository.userPreferencesFlow,
        showFailureReasonSheet
    ) { allStops, prefs, showFailSheet ->
        val pending = allStops.filter { it.status == DeliveryStatus.PENDING }
        val delivered = allStops.count { it.status == DeliveryStatus.DELIVERED }
        val failed = allStops.count { it.status == DeliveryStatus.FAILED }
        ActiveDeliveryUiState(
            currentStop = pending.firstOrNull(),
            remainingCount = pending.size,
            deliveredCount = delivered,
            failedCount = failed,
            totalCount = allStops.size,
            preferredNavApp = prefs.preferredNavApp,
            showFailureReasonSheet = showFailSheet
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ActiveDeliveryUiState()
    )

    fun markCurrentDelivered() {
        val stop = uiState.value.currentStop ?: return
        viewModelScope.launch {
            val snapshot = UndoSnapshot(
                stopId = stop.id,
                previousStatus = stop.status,
                previousNote = stop.note,
                label = "Marked Delivered"
            )
            stopRepository.updateStopStatus(
                id = stop.id,
                status = DeliveryStatus.DELIVERED,
                note = stop.note
            )
            _events.emit(ActiveDeliveryEvent.ShowUndoSnackbar(snapshot))
        }
    }

    fun openFailureReasonSheet() {
        if (uiState.value.currentStop != null) {
            showFailureReasonSheet.value = true
        }
    }

    fun dismissFailureReasonSheet() {
        showFailureReasonSheet.value = false
    }

    fun markCurrentFailed(reason: String) {
        val stop = uiState.value.currentStop ?: return
        showFailureReasonSheet.value = false
        viewModelScope.launch {
            val snapshot = UndoSnapshot(
                stopId = stop.id,
                previousStatus = stop.status,
                previousNote = stop.note,
                label = "Marked Failed ($reason)"
            )
            val combinedNote = listOfNotNull(
                reason.trim().takeIf { it.isNotBlank() },
                stop.note?.takeIf { it.isNotBlank() && !it.contains(reason, ignoreCase = true) }
            ).joinToString(" • ")

            stopRepository.updateStopStatus(
                id = stop.id,
                status = DeliveryStatus.FAILED,
                note = combinedNote.ifBlank { reason }
            )
            _events.emit(ActiveDeliveryEvent.ShowUndoSnackbar(snapshot))
        }
    }

    fun undoStatusChange(snapshot: UndoSnapshot) {
        viewModelScope.launch {
            stopRepository.updateStopStatus(
                id = snapshot.stopId,
                status = snapshot.previousStatus,
                note = snapshot.previousNote
            )
        }
    }

    fun togglePreferredNavApp() {
        viewModelScope.launch {
            val next = if (uiState.value.preferredNavApp == NavigationApp.WAZE) {
                NavigationApp.GOOGLE_MAPS
            } else {
                NavigationApp.WAZE
            }
            preferencesRepository.setPreferredNavApp(next)
            _events.emit(ActiveDeliveryEvent.ShowMessage("Switched navigation to ${next.displayName}"))
        }
    }

    fun retryFailedStops() {
        viewModelScope.launch {
            val stops = stopRepository.observeAllStops().first()
            stops.filter { it.status == DeliveryStatus.FAILED }.forEach { failedStop ->
                stopRepository.updateStopStatus(
                    id = failedStop.id,
                    status = DeliveryStatus.PENDING,
                    note = failedStop.note
                )
            }
        }
    }
}
