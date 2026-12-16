package com.local.cnapt9.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.local.cnapt9.AppContainer
import com.local.cnapt9.data.CallLogRepository
import com.local.cnapt9.data.SchemaInspectorData
import com.local.cnapt9.data.db.CallerSource
import com.local.cnapt9.data.db.CapturedCallerEntity
import com.local.cnapt9.data.db.DisplayBadge
import com.local.cnapt9.data.prefs.PreferencesManager
import com.local.cnapt9.search.T9Matcher
import com.local.cnapt9.util.DiagnosticsFormatter
import com.local.cnapt9.util.PermissionAndServiceStatus
import com.local.cnapt9.util.SystemStatusHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class CallerFilter(val label: String) {
    ALL("All"),
    UNSAVED_ONLY("Unsaved Only"),
    SAVED("Saved")
}

data class CallerSearchResult(
    val caller: CapturedCallerEntity,
    val match: T9Matcher.MatchResult?
)

data class HomeUiState(
    val query: String = "",
    val isQwertyMode: Boolean = false,
    val isDialpadExpanded: Boolean = true,
    val filter: CallerFilter = CallerFilter.ALL,
    val results: List<CallerSearchResult> = emptyList(),
    val allCount: Int = 0,
    val unsavedCount: Int = 0,
    val savedCount: Int = 0,
    val unsavedCnapCount: Int = 0,
    val liveCapturedCount: Int = 0,
    val isSyncing: Boolean = false,
    val status: PermissionAndServiceStatus = PermissionAndServiceStatus(
        hasReadCallLog = false,
        hasReadContacts = false,
        hasCallPhone = false,
        isCallScreeningRoleHeld = false,
        isCallScreeningRoleAvailable = false,
        isNotificationListenerEnabled = false
    )
)

class MainViewModel(
    private val appContext: Context,
    private val repository: CallLogRepository,
    private val prefs: PreferencesManager
) : ViewModel() {

    private val _query = MutableStateFlow("")
    private val _isQwertyMode = MutableStateFlow(false)
    private val _isDialpadExpanded = MutableStateFlow(true)
    private val _filter = MutableStateFlow(CallerFilter.ALL)
    private val _status = MutableStateFlow(SystemStatusHelper.checkStatus(appContext))

    private data class SearchInput(
        val callers: List<CapturedCallerEntity>,
        val query: String,
        val isQwerty: Boolean,
        val isDialpadExpanded: Boolean,
        val filter: CallerFilter
    )

    private val searchInputFlow = combine(
        repository.callers,
        _query,
        _isQwertyMode,
        _isDialpadExpanded,
        _filter
    ) { callers, query, isQwerty, dialpadExpanded, filter ->
        SearchInput(callers, query, isQwerty, dialpadExpanded, filter)
    }

    val homeState: StateFlow<HomeUiState> = combine(
        searchInputFlow,
        repository.isSyncing,
        _status
    ) { input, syncing, status ->
        val all = input.callers
        val unsavedCount = all.count { !it.isSavedContact }
        val savedCount = all.count { it.isSavedContact }
        val unsavedCnapCount = all.count { !it.isSavedContact && !it.effectiveName.isNullOrBlank() }
        val liveCapturedCount = all.count {
            it.displayBadge == DisplayBadge.CAPTURED &&
                (it.source == CallerSource.TELECOM_CNAP || it.source == CallerSource.NOTIF_CAPTURE)
        }

        val filteredByTab = when (input.filter) {
            CallerFilter.ALL -> all
            CallerFilter.UNSAVED_ONLY -> all.filter { !it.isSavedContact }
            CallerFilter.SAVED -> all.filter { it.isSavedContact }
        }

        val q = input.query
        val results = if (q.isBlank()) {
            filteredByTab.map { CallerSearchResult(it, null) }
        } else {
            filteredByTab.mapNotNull { caller ->
                val match = if (input.isQwerty) {
                    T9Matcher.matchQwerty(
                        name = caller.effectiveName,
                        displayNumber = caller.displayNumber,
                        normalizedNumber = caller.normalizedNumber,
                        rawQuery = q
                    )
                } else {
                    T9Matcher.matchT9(
                        name = caller.effectiveName,
                        displayNumber = caller.displayNumber,
                        normalizedNumber = caller.normalizedNumber,
                        rawQuery = q
                    )
                }
                if (match != null) CallerSearchResult(caller, match) else null
            }.sortedWith { a, b ->
                val matchCmp = b.match!!.compareTo(a.match!!)
                if (matchCmp != 0) matchCmp
                else b.caller.lastCallTimestamp.compareTo(a.caller.lastCallTimestamp)
            }
        }

        HomeUiState(
            query = q,
            isQwertyMode = input.isQwerty,
            isDialpadExpanded = input.isDialpadExpanded,
            filter = input.filter,
            results = results,
            allCount = all.size,
            unsavedCount = unsavedCount,
            savedCount = savedCount,
            unsavedCnapCount = unsavedCnapCount,
            liveCapturedCount = liveCapturedCount,
            isSyncing = syncing,
            status = status
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = HomeUiState(status = _status.value)
        )

    val inspectorData: StateFlow<SchemaInspectorData> = repository.inspectorData
    val customCnapColumn: StateFlow<String?> = prefs.customCnapColumn
    val unmaskDiagnostics: StateFlow<Boolean> = prefs.unmaskDiagnostics
    val status: StateFlow<PermissionAndServiceStatus> = _status

    init {
        refreshStatusAndSync()
    }

    fun refreshStatusAndSync() {
        val currentStatus = SystemStatusHelper.checkStatus(appContext)
        _status.value = currentStatus
        if (currentStatus.hasReadCallLog) {
            viewModelScope.launch {
                repository.syncFromCallLog()
            }
        }
    }

    fun rescanCallLog() {
        _status.value = SystemStatusHelper.checkStatus(appContext)
        viewModelScope.launch {
            repository.syncFromCallLog()
        }
    }

    fun onQueryChange(newQuery: String) {
        _query.value = newQuery
    }

    fun onAppendDialKey(key: String) {
        _query.value = _query.value + key
    }

    fun onBackspace() {
        val current = _query.value
        if (current.isNotEmpty()) {
            _query.value = current.dropLast(1)
        }
    }

    fun onClearQuery() {
        _query.value = ""
    }

    fun onToggleKeyboardMode(qwerty: Boolean) {
        _isQwertyMode.value = qwerty
        if (!qwerty) {
            _isDialpadExpanded.value = true
        }
    }

    fun onToggleDialpad(expanded: Boolean) {
        _isDialpadExpanded.value = expanded
    }

    fun onSelectFilter(filter: CallerFilter) {
        _filter.value = filter
    }

    fun onEditLocalName(normalizedNumber: String, newName: String?) {
        viewModelScope.launch {
            repository.setLocalOverrideName(normalizedNumber, newName)
        }
    }

    fun onSelectCustomColumn(columnName: String?) {
        prefs.setCustomCnapColumn(columnName)
        rescanCallLog()
    }

    fun onToggleUnmaskDiagnostics(unmask: Boolean) {
        prefs.setUnmaskDiagnostics(unmask)
    }

    fun buildDiagnosticsReport(): String {
        val home = homeState.value
        return DiagnosticsFormatter.buildDiagnosticsReport(
            status = _status.value,
            inspector = inspectorData.value,
            customColumn = customCnapColumn.value,
            unmask = unmaskDiagnostics.value,
            indexedCount = home.allCount,
            unsavedCnapCount = home.unsavedCnapCount,
            capturedCount = home.liveCapturedCount
        )
    }

    class Factory(
        private val appContext: Context,
        private val container: AppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(
                appContext = appContext,
                repository = container.repository,
                prefs = container.preferences
            ) as T
        }
    }
}
