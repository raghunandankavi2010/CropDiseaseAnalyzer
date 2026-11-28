package com.raghu.croptriage.feature.scan

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.raghu.croptriage.core.data.scan.ScanRepository
import com.raghu.croptriage.core.ml.NoVisionModelException
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ScanUiState(
    val modelInstalled: Boolean = true,
    /** Laplacian variance of the latest preview frame; null before the first frame. */
    val sharpness: Double? = null,
    val busy: Boolean = false,
    val error: String? = null,
) {
    val isSharp get() = (sharpness ?: 0.0) >= SHARP_THRESHOLD

    companion object {
        /**
         * Laplacian variance on the 640x480 luma preview (every 2nd pixel). Picked on test shots: a sharp
         * leaf at 20-30 cm scores well above 120, a shaken or out-of-focus shot under 40.
         */
        const val SHARP_THRESHOLD = 60.0
    }
}

@HiltViewModel
class ScanViewModel @Inject constructor(private val scans: ScanRepository) : ViewModel() {
    private val _state = MutableStateFlow(ScanUiState(modelInstalled = scans.modelInstalled()))
    val state: StateFlow<ScanUiState> = _state.asStateFlow()

    private val _results = Channel<String>(Channel.BUFFERED)
    /** Emits the id of each finished scan, for navigation to its result. */
    val results = _results.receiveAsFlow()

    fun onSharpness(value: Double) = _state.update { it.copy(sharpness = value) }

    fun analyze(photo: Bitmap) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                val d = scans.diagnose(photo)
                _results.send(d.scan.id)
            } catch (e: NoVisionModelException) {
                _state.update { it.copy(modelInstalled = false) }
            } catch (e: Exception) {
                _state.update { it.copy(error = "Couldn't check this photo: ${e.message ?: e.javaClass.simpleName}") }
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    fun clearError() = _state.update { it.copy(error = null) }
}
