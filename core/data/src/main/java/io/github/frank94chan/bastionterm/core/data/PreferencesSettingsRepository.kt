package io.github.frank94chan.bastionterm.core.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.frank94chan.bastionterm.core.common.di.IoDispatcher
import io.github.frank94chan.bastionterm.core.domain.repository.SettingsRepository
import io.github.frank94chan.bastionterm.core.model.AntiIdleMode
import io.github.frank94chan.bastionterm.core.model.AppSettings
import io.github.frank94chan.bastionterm.core.model.BackspaceMode
import io.github.frank94chan.bastionterm.core.model.ExtraKeyDefaults
import io.github.frank94chan.bastionterm.core.model.HighlightRule
import io.github.frank94chan.bastionterm.core.model.RefreshRatePolicy
import io.github.frank94chan.bastionterm.core.model.SelectionHighlightStyle
import io.github.frank94chan.bastionterm.core.model.TerminalFontDefaults
import io.github.frank94chan.bastionterm.core.model.TerminalScrollbackDefaults
import io.github.frank94chan.bastionterm.core.model.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PreferencesSettingsRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val json: Json,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : SettingsRepository {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("app_settings_prefs", Context.MODE_PRIVATE)
    private val repoScope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val highlightRulesLock = Any()
    @Volatile
    private var highlightRulesInitialized = false

    private val _highlightRulesFlow = MutableStateFlow<List<HighlightRule>>(emptyList())
    override val highlightRulesFlow: StateFlow<List<HighlightRule>> = _highlightRulesFlow.asStateFlow()

    private val _settingsFlow = MutableStateFlow(getSettingsInternal())
    override val settingsFlow: StateFlow<AppSettings> = _settingsFlow.asStateFlow()

    init {
        repoScope.launch {
            ensureHighlightRulesLoaded()
        }
    }

    private fun ensureHighlightRulesLoaded(): List<HighlightRule> {
        synchronized(highlightRulesLock) {
            if (highlightRulesInitialized) {
                return _highlightRulesFlow.value
            }
            val loaded = getHighlightRulesInternal()
            highlightRulesInitialized = true
            _highlightRulesFlow.value = loaded
            return loaded
        }
    }

    private fun getSettingsInternal(): AppSettings {
        val backspaceModeStr = prefs.getString(KEY_DEFAULT_BACKSPACE_MODE, BackspaceMode.DEL_ASCII_127.name)
        val mode = try {
            BackspaceMode.valueOf(backspaceModeStr ?: BackspaceMode.DEL_ASCII_127.name)
        } catch (_: Exception) {
            BackspaceMode.DEL_ASCII_127
        }

        val extraKeysRow1 = prefs.getString(KEY_EXTRA_KEYS_ROW1, null)?.let { raw ->
            try { json.decodeFromString<List<String>>(raw) } catch (_: Exception) { null }
        } ?: ExtraKeyDefaults.defaultRow1

        val extraKeysRow2 = prefs.getString(KEY_EXTRA_KEYS_ROW2, null)?.let { raw ->
            try { json.decodeFromString<List<String>>(raw) } catch (_: Exception) { null }
        } ?: ExtraKeyDefaults.defaultRow2

        val themeModeStr = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
        val themeMode = try {
            ThemeMode.valueOf(themeModeStr ?: ThemeMode.SYSTEM.name)
        } catch (_: Exception) {
            ThemeMode.SYSTEM
        }

        val selectionStyleStr = prefs.getString(
            KEY_SELECTION_HIGHLIGHT_STYLE,
            SelectionHighlightStyle.THEME_ACCENT.name
        )
        val selectionStyle = try {
            SelectionHighlightStyle.valueOf(selectionStyleStr ?: SelectionHighlightStyle.THEME_ACCENT.name)
        } catch (_: Exception) {
            SelectionHighlightStyle.THEME_ACCENT
        }
        val selectionAlpha = prefs.getInt(KEY_SELECTION_HIGHLIGHT_ALPHA, 65).coerceIn(35, 95)

        val antiIdleModeStr = prefs.getString(KEY_ANTI_IDLE_MODE, AntiIdleMode.PROTOCOL_ONLY.name)
        val antiIdleMode = try {
            AntiIdleMode.valueOf(antiIdleModeStr ?: AntiIdleMode.PROTOCOL_ONLY.name)
        } catch (_: Exception) {
            AntiIdleMode.PROTOCOL_ONLY
        }
        val antiIdleIntervalSeconds = prefs.getInt(KEY_ANTI_IDLE_INTERVAL_SECONDS, 180).coerceIn(15, 1800)
        val antiIdleCustomString = prefs.getString(KEY_ANTI_IDLE_CUSTOM_STRING, "\\n") ?: "\\n"
        val autoReconnectOnNetworkDrop = prefs.getBoolean(KEY_AUTO_RECONNECT_ON_NETWORK_DROP, true)
        val autoReconnectMaxAttempts = prefs.getInt(KEY_AUTO_RECONNECT_MAX_ATTEMPTS, 5).coerceIn(1, 10)
        val refreshRatePolicyStr = prefs.getString(KEY_REFRESH_RATE_POLICY, RefreshRatePolicy.ADAPTIVE_VRR.name)
        val refreshRatePolicy = try {
            RefreshRatePolicy.valueOf(refreshRatePolicyStr ?: RefreshRatePolicy.ADAPTIVE_VRR.name)
        } catch (_: Exception) {
            RefreshRatePolicy.ADAPTIVE_VRR
        }

        return AppSettings(
            defaultFont = prefs.getString(KEY_DEFAULT_FONT, TerminalFontDefaults.SYSTEM_MONOSPACE) ?: TerminalFontDefaults.SYSTEM_MONOSPACE,
            defaultFontSizeSp = prefs.getInt(KEY_DEFAULT_FONT_SIZE, 14),
            defaultColorScheme = prefs.getString(KEY_DEFAULT_COLOR_SCHEME, TerminalFontDefaults.DEFAULT_COLOR_SCHEME) ?: TerminalFontDefaults.DEFAULT_COLOR_SCHEME,
            defaultColumns = prefs.getInt(KEY_DEFAULT_COLUMNS, 80),
            defaultRows = prefs.getInt(KEY_DEFAULT_ROWS, 24),
            terminalMaxScrollbackLines = TerminalScrollbackDefaults.sanitize(
                prefs.getInt(KEY_TERMINAL_MAX_SCROLLBACK_LINES, TerminalScrollbackDefaults.DEFAULT_LINES)
            ),
            defaultKeepAliveSeconds = prefs.getInt(KEY_DEFAULT_KEEPALIVE, 10),
            defaultBackspaceMode = mode,
            hapticFeedbackEnabled = prefs.getBoolean(KEY_HAPTIC_FEEDBACK, true),
            audibleBellEnabled = prefs.getBoolean(KEY_AUDIBLE_BELL, false),
            cursorBlinkingEnabled = prefs.getBoolean(KEY_CURSOR_BLINKING, true),
            secureScreenProtectionEnabled = prefs.getBoolean(KEY_SECURE_SCREEN_PROTECTION, false),
            extraKeysRow1 = extraKeysRow1,
            extraKeysRow2 = extraKeysRow2,
            themeMode = themeMode,
            dynamicColorEnabled = prefs.getBoolean(KEY_DYNAMIC_COLOR, true),
            amoledDarkEnabled = prefs.getBoolean(KEY_AMOLED_DARK, false),
            biometricLockEnabled = prefs.getBoolean(KEY_BIOMETRIC_LOCK_ENABLED, false),
            biometricTimeoutSeconds = prefs.getInt(KEY_BIOMETRIC_TIMEOUT_SECONDS, 30),
            biometricProtectSecrets = prefs.getBoolean(KEY_BIOMETRIC_PROTECT_SECRETS, false),
            showRttHudEnabled = prefs.getBoolean(KEY_SHOW_RTT_HUD, true),
            tabletDualPaneEnabled = prefs.getBoolean(KEY_TABLET_DUAL_PANE, true),
            lockPhonePortraitEnabled = prefs.getBoolean(KEY_LOCK_PHONE_PORTRAIT, true),
            selectionHighlightStyle = selectionStyle,
            selectionHighlightAlphaPercent = selectionAlpha,
            antiIdleMode = antiIdleMode,
            antiIdleIntervalSeconds = antiIdleIntervalSeconds,
            antiIdleCustomString = antiIdleCustomString,
            autoReconnectOnNetworkDrop = autoReconnectOnNetworkDrop,
            autoReconnectMaxAttempts = autoReconnectMaxAttempts,
            refreshRatePolicy = refreshRatePolicy
        )
    }

    private fun getHighlightRulesInternal(): List<HighlightRule> {
        val rawJson = prefs.getString(KEY_HIGHLIGHT_RULES, null)
        if (rawJson.isNullOrBlank()) {
            return HighlightRule.getDefaultRules()
        }
        return try {
            json.decodeFromString<List<HighlightRule>>(rawJson)
        } catch (_: Exception) {
            HighlightRule.getDefaultRules()
        }
    }

    override fun getSettings(): AppSettings = getSettingsInternal()

    override fun saveSettings(settings: AppSettings) {
        prefs.edit {
            putString(KEY_DEFAULT_FONT, settings.defaultFont)
            putInt(KEY_DEFAULT_FONT_SIZE, settings.defaultFontSizeSp)
            putString(KEY_DEFAULT_COLOR_SCHEME, settings.defaultColorScheme)
            putInt(KEY_DEFAULT_COLUMNS, settings.defaultColumns)
            putInt(KEY_DEFAULT_ROWS, settings.defaultRows)
            putInt(
                KEY_TERMINAL_MAX_SCROLLBACK_LINES,
                TerminalScrollbackDefaults.sanitize(settings.terminalMaxScrollbackLines)
            )
            putInt(KEY_DEFAULT_KEEPALIVE, settings.defaultKeepAliveSeconds)
            putString(KEY_DEFAULT_BACKSPACE_MODE, settings.defaultBackspaceMode.name)
            putBoolean(KEY_HAPTIC_FEEDBACK, settings.hapticFeedbackEnabled)
            putBoolean(KEY_AUDIBLE_BELL, settings.audibleBellEnabled)
            putBoolean(KEY_CURSOR_BLINKING, settings.cursorBlinkingEnabled)
            putBoolean(KEY_SECURE_SCREEN_PROTECTION, settings.secureScreenProtectionEnabled)
            putString(KEY_EXTRA_KEYS_ROW1, json.encodeToString(settings.extraKeysRow1))
            putString(KEY_EXTRA_KEYS_ROW2, json.encodeToString(settings.extraKeysRow2))
            putString(KEY_THEME_MODE, settings.themeMode.name)
            putBoolean(KEY_DYNAMIC_COLOR, settings.dynamicColorEnabled)
            putBoolean(KEY_AMOLED_DARK, settings.amoledDarkEnabled)
            putBoolean(KEY_BIOMETRIC_LOCK_ENABLED, settings.biometricLockEnabled)
            putInt(KEY_BIOMETRIC_TIMEOUT_SECONDS, settings.biometricTimeoutSeconds)
            putBoolean(KEY_BIOMETRIC_PROTECT_SECRETS, settings.biometricProtectSecrets)
            putBoolean(KEY_SHOW_RTT_HUD, settings.showRttHudEnabled)
            putBoolean(KEY_TABLET_DUAL_PANE, settings.tabletDualPaneEnabled)
            putBoolean(KEY_LOCK_PHONE_PORTRAIT, settings.lockPhonePortraitEnabled)
            putString(KEY_SELECTION_HIGHLIGHT_STYLE, settings.selectionHighlightStyle.name)
            putInt(KEY_SELECTION_HIGHLIGHT_ALPHA, settings.selectionHighlightAlphaPercent.coerceIn(35, 95))
            putString(KEY_ANTI_IDLE_MODE, settings.antiIdleMode.name)
            putInt(KEY_ANTI_IDLE_INTERVAL_SECONDS, settings.antiIdleIntervalSeconds.coerceIn(15, 1800))
            putString(KEY_ANTI_IDLE_CUSTOM_STRING, settings.antiIdleCustomString)
            putBoolean(KEY_AUTO_RECONNECT_ON_NETWORK_DROP, settings.autoReconnectOnNetworkDrop)
            putInt(KEY_AUTO_RECONNECT_MAX_ATTEMPTS, settings.autoReconnectMaxAttempts.coerceIn(1, 10))
            putString(KEY_REFRESH_RATE_POLICY, settings.refreshRatePolicy.name)
        }
        _settingsFlow.value = settings
    }

    override fun resetExtraKeysToDefault() {
        val current = getSettings()
        saveSettings(
            current.copy(
                extraKeysRow1 = ExtraKeyDefaults.defaultRow1,
                extraKeysRow2 = ExtraKeyDefaults.defaultRow2
            )
        )
    }

    override fun getHighlightRules(): List<HighlightRule> = ensureHighlightRulesLoaded()

    override fun saveHighlightRules(rules: List<HighlightRule>) {
        try {
            val rawJson = json.encodeToString(rules)
            prefs.edit { putString(KEY_HIGHLIGHT_RULES, rawJson) }
            synchronized(highlightRulesLock) {
                highlightRulesInitialized = true
                _highlightRulesFlow.value = rules
            }
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val KEY_DEFAULT_FONT = "default_font"
        private const val KEY_DEFAULT_FONT_SIZE = "default_font_size"
        private const val KEY_DEFAULT_COLOR_SCHEME = "default_color_scheme"
        private const val KEY_DEFAULT_COLUMNS = "default_columns"
        private const val KEY_DEFAULT_ROWS = "default_rows"
        private const val KEY_DEFAULT_KEEPALIVE = "default_keepalive"
        private const val KEY_DEFAULT_BACKSPACE_MODE = "default_backspace_mode"
        private const val KEY_HAPTIC_FEEDBACK = "haptic_feedback"
        private const val KEY_AUDIBLE_BELL = "audible_bell"
        private const val KEY_CURSOR_BLINKING = "cursor_blinking"
        private const val KEY_SECURE_SCREEN_PROTECTION = "secure_screen_protection"
        private const val KEY_EXTRA_KEYS_ROW1 = "extra_keys_row1"
        private const val KEY_EXTRA_KEYS_ROW2 = "extra_keys_row2"
        private const val KEY_HIGHLIGHT_RULES = "highlight_rules_json"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color"
        private const val KEY_AMOLED_DARK = "amoled_dark"
        private const val KEY_BIOMETRIC_LOCK_ENABLED = "biometric_lock_enabled"
        private const val KEY_BIOMETRIC_TIMEOUT_SECONDS = "biometric_timeout_seconds"
        private const val KEY_BIOMETRIC_PROTECT_SECRETS = "biometric_protect_secrets"
        private const val KEY_SELECTION_HIGHLIGHT_STYLE = "selection_highlight_style"
        private const val KEY_SELECTION_HIGHLIGHT_ALPHA = "selection_highlight_alpha"
        private const val KEY_ANTI_IDLE_MODE = "anti_idle_mode"
        private const val KEY_ANTI_IDLE_INTERVAL_SECONDS = "anti_idle_interval_seconds"
        private const val KEY_ANTI_IDLE_CUSTOM_STRING = "anti_idle_custom_string"
        private const val KEY_AUTO_RECONNECT_ON_NETWORK_DROP = "auto_reconnect_on_network_drop"
        private const val KEY_AUTO_RECONNECT_MAX_ATTEMPTS = "auto_reconnect_max_attempts"
        private const val KEY_SHOW_RTT_HUD = "show_rtt_hud"
        private const val KEY_TABLET_DUAL_PANE = "tablet_dual_pane"
        private const val KEY_LOCK_PHONE_PORTRAIT = "lock_phone_portrait"
        private const val KEY_REFRESH_RATE_POLICY = "refresh_rate_policy"
        private const val KEY_TERMINAL_MAX_SCROLLBACK_LINES = "terminal_max_scrollback_lines"
    }
}
