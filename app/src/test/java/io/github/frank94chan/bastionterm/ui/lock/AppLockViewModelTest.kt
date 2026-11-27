package io.github.frank94chan.bastionterm.ui.lock

import app.cash.turbine.test
import io.github.frank94chan.bastionterm.core.common.di.MonotonicClock
import io.github.frank94chan.bastionterm.core.domain.repository.AppLockRepository
import io.github.frank94chan.bastionterm.core.domain.repository.SettingsRepository
import io.github.frank94chan.bastionterm.core.model.AppSettings
import io.github.frank94chan.bastionterm.core.model.HighlightRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppLockViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeSettingsRepository(initial: AppSettings) : SettingsRepository {
        private val _settings = MutableStateFlow(initial)
        override val settingsFlow: StateFlow<AppSettings> = _settings.asStateFlow()
        private val _rules = MutableStateFlow<List<HighlightRule>>(emptyList())
        override val highlightRulesFlow: StateFlow<List<HighlightRule>> = _rules.asStateFlow()
        override fun getSettings() = _settings.value
        override fun saveSettings(settings: AppSettings) { _settings.value = settings }
        override fun resetExtraKeysToDefault() {}
        override fun getHighlightRules() = _rules.value
        override fun saveHighlightRules(rules: List<HighlightRule>) { _rules.value = rules }
    }

    private class FakeAppLockRepository(
        initiallyLocked: Boolean,
        var hardwareAvailable: Boolean
    ) : AppLockRepository {
        private val _locked = MutableStateFlow(initiallyLocked)
        override val isLocked: StateFlow<Boolean> = _locked.asStateFlow()
        var lastUnlockedMs = -1L

        override fun isBiometricOrDeviceCredentialAvailable() = hardwareAvailable
        override fun evaluateAndSyncOnPolicyChange(enabled: Boolean) {
            if (!enabled) _locked.value = false
        }
        override fun onAppBackgrounded(nowElapsedRealtimeMs: Long) {}
        override fun onAppForegrounded(nowElapsedRealtimeMs: Long) {}
        override fun markUnlocked(nowElapsedRealtimeMs: Long) {
            lastUnlockedMs = nowElapsedRealtimeMs
            _locked.value = false
        }
        override fun lockNow() { _locked.value = true }
        override fun setSuppressNextBackgroundLock(suppress: Boolean) {}
    }

    @Test
    fun `unlock and fallback hardware removal transitions work cleanly`() = runTest {
        val lockRepo = FakeAppLockRepository(initiallyLocked = true, hardwareAvailable = true)
        val settingsRepo = FakeSettingsRepository(AppSettings(biometricLockEnabled = true, biometricProtectSecrets = true))
        val vm = AppLockViewModel(lockRepo, settingsRepo, MonotonicClock { 42_000L })

        vm.uiState.test {
            val initial = awaitItem()
            assertTrue(initial.isLocked)
            assertTrue(initial.canAuthenticate)

            vm.onAuthenticationError("指纹验证次数过多")
            assertEquals("指纹验证次数过多", awaitItem().errorMessage)

            vm.onAuthenticationSucceeded()
            val unlocked = awaitItem()
            assertFalse(unlocked.isLocked)
            assertNull(unlocked.errorMessage)
            assertEquals(42_000L, lockRepo.lastUnlockedMs)

            // Simulate lock re-activated after user removes OS lock screen PIN
            lockRepo.lockNow()
            assertTrue(awaitItem().isLocked)
            lockRepo.hardwareAvailable = false
            vm.disableLockWhenHardwareRemoved()
            val unlockedAfterDisable = awaitItem()
            assertFalse(unlockedAfterDisable.isLocked)
            val policySynced = awaitItem()
            assertFalse(policySynced.isLocked)
            assertFalse(policySynced.biometricLockEnabled)
            assertFalse(settingsRepo.getSettings().biometricLockEnabled)
            assertFalse(settingsRepo.getSettings().biometricProtectSecrets)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
