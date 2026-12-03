package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.EkranTahlilApp
import com.example.data.RuleActionMode
import com.example.data.RuleTargetType
import com.example.data.ScreenRuleEntity
import com.example.data.UserPreferencesRepository
import com.example.service.AccessibilityStatusHelper
import com.example.web.DemoMiniAppHtml
import com.example.web.WebInspectorScript
import com.example.web.WebTappedTarget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.URI

enum class SavedFilter(val label: String) {
    ALL("Barchasi"),
    APPS("Ilovalar"),
    WEBS("Saytlar"),
    TEXT("Matn"),
    IMAGE("Rasm")
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as EkranTahlilApp
    val ruleRepository = app.ruleRepository
    private val prefsRepository = app.preferencesRepository

    val allRules: StateFlow<List<ScreenRuleEntity>> = ruleRepository.allRules
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val masterPatchingEnabled: StateFlow<Boolean> = prefsRepository.isMasterPatchingEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val volumeShortcutEnabled: StateFlow<Boolean> = prefsRepository.isVolumeShortcutEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    private val _isWebInspectArmed = MutableStateFlow(true)
    val isWebInspectArmed: StateFlow<Boolean> = _isWebInspectArmed.asStateFlow()

    val autoDoubleClickEnabled: StateFlow<Boolean> = prefsRepository.isAutoDoubleClickEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    private val _accessibilityEnabled = MutableStateFlow(
        AccessibilityStatusHelper.isServiceEnabled(application)
    )
    val isAccessibilityEnabled: StateFlow<Boolean> = combine(
        _accessibilityEnabled,
        UserPreferencesRepository.serviceRunning
    ) { settingEnabled, serviceConnected ->
        settingEnabled || serviceConnected
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _currentBrowserUrl = MutableStateFlow(UserPreferencesRepository.DEMO_MINI_APP_URL)
    val currentBrowserUrl: StateFlow<String> = _currentBrowserUrl.asStateFlow()

    private val _currentHost = MutableStateFlow(DemoMiniAppHtml.DEMO_HOST)
    val currentHost: StateFlow<String> = _currentHost.asStateFlow()

    val currentHostRules: StateFlow<List<ScreenRuleEntity>> = combine(
        ruleRepository.enabledRules,
        _currentHost,
        masterPatchingEnabled
    ) { rules, host, masterEnabled ->
        if (!masterEnabled) emptyList()
        else rules.filter { it.targetType == RuleTargetType.WEB && it.scopeKey == host }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeWebTarget = MutableStateFlow<WebTappedTarget?>(null)
    val activeWebTarget: StateFlow<WebTappedTarget?> = _activeWebTarget.asStateFlow()

    private val _activeWebExistingRule = MutableStateFlow<ScreenRuleEntity?>(null)
    val activeWebExistingRule: StateFlow<ScreenRuleEntity?> = _activeWebExistingRule.asStateFlow()

    private val _savedFilter = MutableStateFlow(SavedFilter.ALL)
    val savedFilter: StateFlow<SavedFilter> = _savedFilter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val filteredRules: StateFlow<List<ScreenRuleEntity>> = combine(
        allRules,
        _savedFilter,
        _searchQuery
    ) { rules, filter, query ->
        val q = query.trim().lowercase()
        rules.filter { rule ->
            val matchesFilter = when (filter) {
                SavedFilter.ALL -> true
                SavedFilter.APPS -> rule.targetType == RuleTargetType.APP
                SavedFilter.WEBS -> rule.targetType == RuleTargetType.WEB
                SavedFilter.TEXT -> rule.actionMode != RuleActionMode.REPLACE_IMAGE &&
                    rule.elementType == "TEXT"
                SavedFilter.IMAGE -> rule.actionMode == RuleActionMode.REPLACE_IMAGE ||
                    rule.elementType == "IMAGE"
            }
            val matchesQuery = q.isEmpty() ||
                rule.scopeDisplayName.lowercase().contains(q) ||
                rule.originalText.lowercase().contains(q) ||
                rule.newText.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            prefsRepository.lastBrowserUrl.collect { saved ->
                if (saved.isNotBlank()) {
                    _currentBrowserUrl.value = saved
                    _currentHost.value = extractHost(saved)
                }
            }
        }
    }

    fun refreshAccessibilityStatus() {
        _accessibilityEnabled.value = AccessibilityStatusHelper.isServiceEnabled(app)
    }

    fun toggleMasterPatching(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setMasterPatchingEnabled(enabled) }
    }

    fun toggleVolumeShortcut(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setVolumeShortcutEnabled(enabled) }
    }

    fun toggleWebInspectArmed(): Boolean {
        val next = !_isWebInspectArmed.value
        _isWebInspectArmed.value = next
        return next
    }

    fun toggleAutoDoubleClick(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setAutoDoubleClickEnabled(enabled) }
    }

    fun setSavedFilter(filter: SavedFilter) {
        _savedFilter.value = filter
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun normalizeAndSetBrowserUrl(rawInput: String): String {
        val trimmed = rawInput.trim()
        val normalized = when {
            trimmed.isEmpty() -> UserPreferencesRepository.DEMO_MINI_APP_URL
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed == DemoMiniAppHtml.DEMO_HOST -> UserPreferencesRepository.DEMO_MINI_APP_URL
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> "https://www.google.com/search?q=${Uri.encode(trimmed)}"
        }
        updateCurrentBrowserLocation(normalized)
        return normalized
    }

    fun updateCurrentBrowserLocation(url: String) {
        _currentBrowserUrl.value = url
        _currentHost.value = extractHost(url)
        viewModelScope.launch {
            prefsRepository.setLastBrowserUrl(url)
        }
    }

    fun buildCurrentHostRulesJson(): String {
        return WebInspectorScript.buildRulesJson(currentHostRules.value, ruleRepository.imageHelper)
    }

    fun onWebElementDoubleTapped(pageUrl: String, jsonPayload: String) {
        runCatching {
            val obj = JSONObject(jsonPayload)
            val host = extractHost(pageUrl.ifBlank { _currentBrowserUrl.value })
            val target = WebTappedTarget(
                host = host,
                elementType = obj.optString("elementType", "TEXT"),
                originalText = obj.optString("originalText", ""),
                selectorOrId = obj.optString("selectorOrId", ""),
                occurrenceIndex = obj.optInt("occurrenceIndex", 0)
            )
            viewModelScope.launch {
                val existing = ruleRepository.findMatchingRule(
                    targetType = RuleTargetType.WEB,
                    scopeKey = host,
                    elementType = target.elementType,
                    selectorOrId = target.selectorOrId,
                    originalText = target.originalText
                )
                _activeWebExistingRule.value = existing
                _activeWebTarget.value = target
            }
        }
    }

    fun dismissWebEditor() {
        _activeWebTarget.value = null
        _activeWebExistingRule.value = null
    }

    fun saveWebTextEdit(newText: String) {
        val target = _activeWebTarget.value ?: return
        val existing = _activeWebExistingRule.value
        viewModelScope.launch {
            ruleRepository.saveRule(
                existingId = existing?.id,
                targetType = RuleTargetType.WEB,
                scopeKey = target.host,
                scopeDisplayName = target.host,
                elementType = target.elementType,
                originalText = target.originalText,
                selectorOrId = target.selectorOrId,
                occurrenceIndex = target.occurrenceIndex,
                actionMode = RuleActionMode.REPLACE_TEXT,
                newText = newText
            )
            dismissWebEditor()
        }
    }

    fun hideWebElement() {
        val target = _activeWebTarget.value ?: return
        val existing = _activeWebExistingRule.value
        viewModelScope.launch {
            ruleRepository.saveRule(
                existingId = existing?.id,
                targetType = RuleTargetType.WEB,
                scopeKey = target.host,
                scopeDisplayName = target.host,
                elementType = target.elementType,
                originalText = target.originalText,
                selectorOrId = target.selectorOrId,
                occurrenceIndex = target.occurrenceIndex,
                actionMode = RuleActionMode.HIDE
            )
            dismissWebEditor()
        }
    }

    fun saveWebImageEdit(pickedUri: Uri?) {
        val target = _activeWebTarget.value ?: return
        val existing = _activeWebExistingRule.value
        viewModelScope.launch {
            ruleRepository.saveRule(
                existingId = existing?.id,
                targetType = RuleTargetType.WEB,
                scopeKey = target.host,
                scopeDisplayName = target.host,
                elementType = target.elementType,
                originalText = target.originalText,
                selectorOrId = target.selectorOrId,
                occurrenceIndex = target.occurrenceIndex,
                actionMode = RuleActionMode.REPLACE_IMAGE,
                pickedImageUri = pickedUri,
                existingImagePath = existing?.customImagePath.orEmpty()
            )
            dismissWebEditor()
        }
    }

    fun restoreActiveWebElement() {
        val existing = _activeWebExistingRule.value ?: return
        viewModelScope.launch {
            ruleRepository.deleteRule(existing)
            dismissWebEditor()
        }
    }

    fun toggleRuleEnabled(rule: ScreenRuleEntity) {
        viewModelScope.launch {
            ruleRepository.toggleRuleEnabled(rule.id, !rule.isEnabled)
        }
    }

    fun deleteRule(rule: ScreenRuleEntity) {
        viewModelScope.launch {
            ruleRepository.deleteRule(rule)
        }
    }

    fun clearAllRules() {
        viewModelScope.launch {
            allRules.value.forEach { ruleRepository.deleteRule(it) }
        }
    }

    private fun extractHost(url: String): String {
        return runCatching {
            val uri = URI(url)
            uri.host?.lowercase()?.removePrefix("www.") ?: DemoMiniAppHtml.DEMO_HOST
        }.getOrElse { DemoMiniAppHtml.DEMO_HOST }
    }
}
