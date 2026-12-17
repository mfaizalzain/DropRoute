package com.fmz.droproute.ui.scanner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fmz.droproute.data.local.needsPin
import com.fmz.droproute.data.repository.StopRepository
import com.fmz.droproute.domain.parser.MalaysianLabelParser
import com.fmz.droproute.ui.components.StopFormData
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ScannerUiState(
    val isCapturing: Boolean = false,
    val isFlashOn: Boolean = false,
    val isBatchMode: Boolean = true,
    val batchScannedCount: Int = 0,
    val isSaving: Boolean = false,
    val pendingConfirmData: StopFormData? = null
)

sealed interface ScannerEvent {
    data object CloseScanner : ScannerEvent
    data object ScanSuccessHaptic : ScannerEvent
    data class ShowMessage(val message: String) : ScannerEvent
}

@HiltViewModel
class ScannerViewModel @Inject constructor(
    private val stopRepository: StopRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScannerUiState())
    val uiState: StateFlow<ScannerUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<ScannerEvent>()
    val events: SharedFlow<ScannerEvent> = _events.asSharedFlow()

    fun toggleFlash() {
        _uiState.update { it.copy(isFlashOn = !it.isFlashOn) }
    }

    fun toggleBatchMode() {
        _uiState.update { it.copy(isBatchMode = !it.isBatchMode) }
    }

    fun onCaptureStarted() {
        _uiState.update { it.copy(isCapturing = true) }
    }

    fun onOcrResult(recognizedText: String) {
        viewModelScope.launch {
            if (recognizedText.isBlank()) {
                _uiState.update { it.copy(isCapturing = false) }
                _events.emit(ScannerEvent.ShowMessage("No text detected — move closer or turn on flash"))
                return@launch
            }

            val parsed = MalaysianLabelParser.parse(recognizedText)
            _uiState.update {
                it.copy(
                    isCapturing = false,
                    pendingConfirmData = StopFormData(
                        fullAddress = parsed.fullAddress,
                        unitOrBuilding = parsed.unitOrBuilding.orEmpty(),
                        recipientName = parsed.recipientName.orEmpty(),
                        phoneNumber = parsed.phoneNumber.orEmpty(),
                        note = parsed.note.orEmpty(),
                        parcelCount = parsed.parcelCount,
                        presetLatitude = parsed.extractedLatitude,
                        presetLongitude = parsed.extractedLongitude
                    )
                )
            }
            _events.emit(ScannerEvent.ScanSuccessHaptic)
        }
    }

    fun onOcrError(errorMessage: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isCapturing = false) }
            _events.emit(ScannerEvent.ShowMessage(errorMessage))
        }
    }

    fun dismissConfirmSheet() {
        _uiState.update { it.copy(pendingConfirmData = null) }
    }

    fun confirmAndSave(formData: StopFormData) {
        if (formData.fullAddress.isBlank() || _uiState.value.isSaving) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            try {
                val saved = stopRepository.addStop(
                    fullAddress = formData.fullAddress,
                    recipientName = formData.recipientName,
                    phoneNumber = formData.phoneNumber,
                    unitOrBuilding = formData.unitOrBuilding,
                    note = formData.note,
                    parcelCount = formData.parcelCount,
                    presetLatitude = formData.presetLatitude,
                    presetLongitude = formData.presetLongitude
                )
                val newCount = _uiState.value.batchScannedCount + 1
                val stayInBatch = _uiState.value.isBatchMode

                _uiState.update {
                    it.copy(
                        isSaving = false,
                        pendingConfirmData = null,
                        batchScannedCount = newCount
                    )
                }

                val pinSuffix = if (saved.needsPin) " (Pin needed)" else ""
                if (stayInBatch) {
                    _events.emit(
                        ScannerEvent.ShowMessage("Saved #$newCount$pinSuffix — ready for next label")
                    )
                } else {
                    _events.emit(ScannerEvent.CloseScanner)
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false) }
                _events.emit(ScannerEvent.ShowMessage("Failed to save stop: ${e.message ?: "unknown error"}"))
            }
        }
    }
}
