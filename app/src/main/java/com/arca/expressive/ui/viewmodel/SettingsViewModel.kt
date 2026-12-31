package com.arca.expressive.ui.viewmodel

import android.os.Environment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arca.expressive.data.AppSettings
import com.arca.expressive.data.SettingsRepository
import com.arca.expressive.search.SearchIndexStats
import com.arca.expressive.search.SearchIndexStore
import com.arca.expressive.storage.ShizukuBackend
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val shizukuBackend: ShizukuBackend,
    private val searchIndexStore: SearchIndexStore
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val shizukuStatus = shizukuBackend.status
    val searchIndexStats: StateFlow<SearchIndexStats> = searchIndexStore.stats

    init {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { searchIndexStore.loadStats() }
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            settingsRepository.update(transform)
        }
    }

    fun rebuildSearchIndex() {
        viewModelScope.launch(Dispatchers.IO) {
            val root = Environment.getExternalStorageDirectory().absolutePath
            runCatching { searchIndexStore.refreshIndex(root, forceFull = true) }
        }
    }

    fun clearSearchIndex() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { searchIndexStore.clear() }
        }
    }

    fun requestShizukuPermission() = shizukuBackend.requestPermission()
    fun refreshShizuku() = shizukuBackend.refreshStatus()
}
