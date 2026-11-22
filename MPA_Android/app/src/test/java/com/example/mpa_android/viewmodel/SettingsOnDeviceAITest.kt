// [NO AC] Spec: specs/settings/SCREEN_SPEC.md
@file:OptIn(ExperimentalCoroutinesApi::class)

package com.example.mpa_android.viewmodel

import com.example.mpa_android.data.ai.AIKeyRejections
import com.example.mpa_android.data.ai.InMemoryAIKeyStore
import com.example.mpa_android.data.ai.InMemoryOnDeviceAIPreferences
import com.example.mpa_android.model.AIChoice
import com.example.mpa_android.model.AIConnectionState
import com.example.mpa_android.model.AIDeviceStateProvider
import com.example.mpa_android.model.AIProvider
import com.example.mpa_android.model.AIUnavailableReason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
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

class SettingsOnDeviceAITest {

    private val dispatcher = StandardTestDispatcher()
    private val store = InMemoryAIKeyStore()
    private var deviceReason: AIUnavailableReason? = null
    private lateinit var viewModel: SettingsViewModel

    private val state get() = viewModel.uiState.value

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun makeViewModel() = SettingsViewModel(
        { _, _ -> null },
        AIDeviceStateProvider { deviceReason },
        store,
        AIKeyRejections(),
        InMemoryOnDeviceAIPreferences(),
    )

    private fun TestScope.connect() {
        viewModel.updateApiKey("AIzaSyABCDEFG3f9")
        viewModel.startConnectionTest()
        viewModel.agreeToConsent()
        advanceUntilIdle()
    }

    @Test
    fun firstLaunchWithDeviceAITurnsSwitchOn() = runTest(dispatcher) {
        deviceReason = null
        viewModel = makeViewModel()
        advanceUntilIdle()

        assertTrue(state.isOnDeviceEnabled)
        assertEquals(AIConnectionState.DeviceAI(false), state.aiConnection)
    }

    @Test
    fun downloadingTurnsOnWhenReady() = runTest(dispatcher) {
        deviceReason = AIUnavailableReason.DOWNLOADING
        viewModel = makeViewModel()
        advanceUntilIdle()

        assertFalse(state.isOnDeviceEnabled)

        deviceReason = null
        viewModel.refreshDeviceState()
        advanceUntilIdle()

        assertTrue(state.isOnDeviceEnabled)
    }

    @Test
    fun turningOnWithSavedKeyAsksFirst() = runTest(dispatcher) {
        deviceReason = AIUnavailableReason.UNSUPPORTED
        viewModel = makeViewModel()
        advanceUntilIdle()
        connect()

        deviceReason = null
        viewModel.refreshDeviceState()
        advanceUntilIdle()

        assertFalse(state.isOnDeviceEnabled)

        viewModel.requestOnDeviceEnabled(true)
        assertEquals(AIChoice.Device, state.pendingAIChange?.to)
        assertFalse(state.isOnDeviceEnabled)

        viewModel.cancelAIChange()
        assertNull(state.pendingAIChange)

        viewModel.requestOnDeviceEnabled(true)
        viewModel.confirmAIChange()

        assertEquals(AIConnectionState.DeviceAI(true), state.aiConnection)
        assertTrue(state.isKeyOnStandby)
    }

    @Test
    fun turningOffWithoutKeyAsksAndEntersDiaryMode() = runTest(dispatcher) {
        deviceReason = null
        viewModel = makeViewModel()
        advanceUntilIdle()

        viewModel.requestOnDeviceEnabled(false)

        assertTrue(state.isTurnOffDeviceConfirmPresented)
        assertTrue(state.isOnDeviceEnabled)

        viewModel.confirmTurnOffDevice()

        assertEquals(AIConnectionState.NotConnected(AIUnavailableReason.SWITCHED_OFF), state.aiConnection)
    }

    @Test
    fun otherProviderKeyWaitsForConfirmation() = runTest(dispatcher) {
        deviceReason = AIUnavailableReason.UNSUPPORTED
        viewModel = makeViewModel()
        advanceUntilIdle()
        connect()

        viewModel.beginKeyChange()
        viewModel.selectProvider(AIProvider.OPENAI)
        viewModel.updateApiKey("sk-abcdefghij")
        viewModel.startConnectionTest()
        viewModel.agreeToConsent()
        advanceUntilIdle()

        assertEquals(AIChoice.Key(AIProvider.OPENAI), state.pendingAIChange?.to)
        assertEquals(AIProvider.GEMINI, store.stored?.connection?.provider)

        viewModel.confirmAIChange()

        assertEquals(AIProvider.OPENAI, store.stored?.connection?.provider)
        assertEquals(AIProvider.OPENAI, state.keyConnection?.provider)
    }
}
