package com.codenytra.amme.dermaxrai.features.scan

import android.app.Application
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.codenytra.amme.dermaxrai.R
import com.codenytra.amme.dermaxrai.core.data.remote.DermaApi
import com.codenytra.amme.dermaxrai.core.data.remote.ScanException
import com.codenytra.amme.dermaxrai.core.data.remote.ScanResult
import com.codenytra.amme.dermaxrai.core.utils.LastScanStore
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

sealed interface ScanUiState {
    data object Loading : ScanUiState
    data class Success(val result: ScanResult) : ScanUiState
    data class Error(
        @StringRes val message: Int,
        /** Message from the server, shown instead of [message] when present. */
        val detail: String? = null,
        val canRetry: Boolean = true
    ) : ScanUiState
}

/** Lowest probability (0.40 = 40%) the top class needs before the result is shown. */
const val MIN_CONFIDENCE = 0.40

/** Sends the photo to the backend once and keeps the answer across screen rotations. */
class ScanResultViewModel(application: Application) : AndroidViewModel(application) {

    var state by mutableStateOf<ScanUiState>(ScanUiState.Loading)
        private set

    private var imageUri: Uri? = null
    private var started = false
    private var job: Job? = null

    /** Called from onCreate; does nothing if this ViewModel already analysed the photo. */
    fun start(uri: Uri?) {
        if (started) return
        started = true
        imageUri = uri
        analyze()
    }

    fun retry() = analyze()

    private fun analyze() {
        val uri = imageUri
        if (uri == null) {
            state = ScanUiState.Error(R.string.result_error_no_image, canRetry = false)
            return
        }
        job?.cancel()
        state = ScanUiState.Loading
        job = viewModelScope.launch {
            state = try {
                val result = DermaApi.analyze(getApplication<Application>(), uri)
                if (uri.scheme == "file") uri.path?.let { java.io.File(it).delete() }

                // The model is unsure about this photo when even its best class is below
                // MIN_CONFIDENCE: show "not available to scan" instead of the predictions,
                // and do not save it as the last scan.
                val topProbability = result.predictions.maxOfOrNull { it.probability } ?: 0.0
                if (topProbability < MIN_CONFIDENCE) {
                    ScanUiState.Error(R.string.result_error_low_confidence, canRetry = false)
                } else {
                    LastScanStore.save(
                        getApplication<Application>(),
                        result.predictions.map {
                            it.displayName to (it.probability * 100).roundToInt()
                        }
                    )
                    ScanUiState.Success(result)
                }
            } catch (e: ScanException) {
                when (e.reason) {
                    ScanException.Reason.NO_IMAGE ->
                        ScanUiState.Error(R.string.result_error_no_image, canRetry = false)
                    ScanException.Reason.NETWORK ->
                        ScanUiState.Error(R.string.result_error_network)
                    ScanException.Reason.BAD_IMAGE ->
                        ScanUiState.Error(R.string.result_error_bad_image, detail = e.message, canRetry = false)
                    ScanException.Reason.SERVER ->
                        ScanUiState.Error(R.string.result_error_server)
                }
            }
        }
    }
}
