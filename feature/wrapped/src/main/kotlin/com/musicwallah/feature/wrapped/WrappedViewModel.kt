package com.musicwallah.feature.wrapped

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musicwallah.core.analyticslocal.WrappedAnalyticsEngine
import com.musicwallah.core.model.WrappedSummary
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class WrappedUiState(
    val summary: WrappedSummary? = null,
    val selectedDays: Int = 30,
    val statusMessage: String? = null,
)

@HiltViewModel
class WrappedViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val analyticsEngine: WrappedAnalyticsEngine,
) : ViewModel() {

    private val _uiState = MutableStateFlow(WrappedUiState())
    val uiState: StateFlow<WrappedUiState> = _uiState.asStateFlow()

    init {
        load(30, "Monthly Recap")
    }

    fun load(days: Int, label: String) {
        viewModelScope.launch {
            val summary = analyticsEngine.buildSummary(daysBack = days, periodLabel = label)
            _uiState.update { it.copy(summary = summary, selectedDays = days) }
        }
    }

    fun shareReceipt() {
        val summary = _uiState.value.summary ?: return
        viewModelScope.launch {
            analyticsEngine.exportListeningReceiptPng(summary)
                .onSuccess { uri ->
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "image/png"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(Intent.createChooser(share, "Share Listening Receipt").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                .onFailure { err -> _uiState.update { it.copy(statusMessage = err.message) } }
        }
    }
}
