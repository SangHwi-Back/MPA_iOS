@file:OptIn(ExperimentalCoroutinesApi::class)

package com.example.mpa_android.viewmodel

import com.example.mpa_android.data.ai.AIKeyRejections
import com.example.mpa_android.data.ai.InMemoryAIKeyStore
import com.example.mpa_android.data.ai.StoredAIKey
import com.example.mpa_android.model.AIConsentRecord
import com.example.mpa_android.model.AIKeyConnection
import com.example.mpa_android.model.AIConnectionState
import com.example.mpa_android.model.AIKeyTestFailure
import com.example.mpa_android.model.AIProvider
import com.example.mpa_android.model.AIUnavailableReason
import com.example.mpa_android.model.keyConnection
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

class SettingsViewModelTest {

    private val geminiKey = "AIzaSyABCDEFG3f9"
    private val deviceDefault = AIConnectionState.NotConnected(AIUnavailableReason.UNSUPPORTED)
    private val dispatcher = StandardTestDispatcher()
    private var testResult: AIKeyTestFailure? = null
    private val store = InMemoryAIKeyStore()
    private lateinit var viewModel: SettingsViewModel

    private val state get() = viewModel.uiState.value

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        viewModel = SettingsViewModel({ _, _ -> testResult }, { AIUnavailableReason.UNSUPPORTED }, store)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.connect() {
        viewModel.updateApiKey(geminiKey)
        viewModel.startConnectionTest()
        viewModel.agreeToConsent()
        advanceUntilIdle()
    }

    @Test
    fun maskedKeyKeepsFourPrefixAndThreeSuffix() {
        assertEquals("AIza••••••3f9", SettingsViewModel.maskedKey(geminiKey))
    }

    @Test
    fun keyFormatValidation() {
        viewModel.updateApiKey("sk-abc")
        assertTrue(state.hasKeyFormatError)
        assertFalse(state.canTestConnection)

        viewModel.updateApiKey("  AIza123456  ")
        assertEquals("AIza123456", state.trimmedKey)
        assertTrue(state.canTestConnection)

        viewModel.updateApiKey("")
        assertFalse(state.hasKeyFormatError)
        assertFalse(state.canTestConnection)
    }

    @Test
    fun geminiAcceptsAuthKeyPrefix() {
        viewModel.updateApiKey("AQ.Ab8xyz123")
        assertFalse(state.hasKeyFormatError)
        assertTrue(state.canTestConnection)
    }

    @Test
    fun geminiRejectsAuthPrefixWithoutDot() {
        viewModel.updateApiKey("AQAb8xyz123")
        assertTrue(state.hasKeyFormatError)
    }

    @Test
    fun keyHintListsAcceptedPrefixes() {
        assertEquals("AQ. 또는 AIza로 시작하는 키", AIProvider.GEMINI.keyHint)
        assertEquals("sk-로 시작하는 키", AIProvider.OPENAI.keyHint)
    }

    @Test
    fun firstConnectionAsksForConsent() {
        viewModel.updateApiKey(geminiKey)
        viewModel.startConnectionTest()

        assertTrue(state.isConsentPresented)
        assertEquals(deviceDefault, state.aiConnection)
    }

    @Test
    fun cancelConsentKeepsDiaryMode() {
        viewModel.updateApiKey(geminiKey)
        viewModel.startConnectionTest()
        viewModel.cancelConsent()

        assertFalse(state.isConsentPresented)
        assertNull(state.consent)
        assertEquals(deviceDefault, state.aiConnection)
    }

    @Test
    fun agreeConnectsAndClearsInput() = runTest(dispatcher) {
        connect()

        assertEquals("AIza••••••3f9", state.aiConnection.keyConnection?.maskedKey)
        assertEquals(AIProvider.GEMINI, state.aiConnection.keyConnection?.provider)
        assertEquals("", state.apiKeyInput)
        assertFalse(state.isConsentPresented)
    }

    @Test
    fun failedFirstTestStaysNotConnected() = runTest(dispatcher) {
        testResult = AIKeyTestFailure.INVALID_KEY
        connect()

        assertEquals(AIKeyTestFailure.INVALID_KEY, state.testFailure)
        assertEquals(deviceDefault, state.aiConnection)
    }

    @Test
    fun keyChangeWithSameProviderSkipsConsent() = runTest(dispatcher) {
        connect()
        viewModel.beginKeyChange()
        viewModel.updateApiKey("AIzaNewKey000999")
        viewModel.startConnectionTest()
        advanceUntilIdle()

        assertFalse(state.isConsentPresented)
        assertEquals("AIza••••••999", state.aiConnection.keyConnection?.maskedKey)
        assertFalse(state.isEditingKey)
    }

    @Test
    fun changingProviderClearsKeyAndRequiresConsent() = runTest(dispatcher) {
        connect()
        viewModel.beginKeyChange()
        viewModel.updateApiKey(geminiKey)
        viewModel.selectProvider(AIProvider.OPENAI)
        assertEquals("", state.apiKeyInput)

        viewModel.updateApiKey("sk-abcdefghij")
        viewModel.startConnectionTest()
        assertTrue(state.isConsentPresented)
    }

    @Test
    fun retestQuotaFailureBecomesKeyError() = runTest(dispatcher) {
        connect()
        testResult = AIKeyTestFailure.QUOTA_EXCEEDED
        viewModel.retestConnection()
        advanceUntilIdle()

        assertTrue(state.aiConnection is AIConnectionState.KeyError)
    }

    @Test
    fun retestOfflineKeepsConnection() = runTest(dispatcher) {
        connect()
        testResult = AIKeyTestFailure.OFFLINE
        viewModel.retestConnection()
        advanceUntilIdle()

        assertTrue(state.aiConnection is AIConnectionState.Connected)
        assertEquals(AIKeyTestFailure.OFFLINE, state.testFailure)
    }

    @Test
    fun disconnectClearsConsentAndRestoresDeviceState() = runTest(dispatcher) {
        connect()
        viewModel.disconnect()

        assertNull(state.consent)
        assertEquals(deviceDefault, state.aiConnection)
    }

    // ---- Key storage ----

    @Test
    fun connectSavesKeyToStore() = runTest(dispatcher) {
        connect()

        assertEquals(geminiKey, store.stored?.key)
        assertEquals(state.aiConnection.keyConnection, store.stored?.connection)
    }

    @Test
    fun failedTestDoesNotSaveKey() = runTest(dispatcher) {
        testResult = AIKeyTestFailure.INVALID_KEY
        connect()

        assertNull(store.stored)
    }

    @Test
    fun disconnectDeletesStoredKey() = runTest(dispatcher) {
        connect()
        viewModel.disconnect()

        assertNull(store.stored)
    }

    @Test
    fun initRestoresStoredConnection() {
        val connection = AIKeyConnection(AIProvider.OPENAI, "sk-a••••••xyz", 500, 400)
        val restored = SettingsViewModel(
            { _, _ -> null },
            { AIUnavailableReason.UNSUPPORTED },
            InMemoryAIKeyStore(StoredAIKey("sk-abcdefxyz", connection)),
        )

        assertEquals(AIConnectionState.Connected(connection), restored.uiState.value.aiConnection)
        assertEquals(AIConsentRecord(AIProvider.OPENAI, 400), restored.uiState.value.consent)
    }

    @Test
    fun retestSuccessSavesNewTestedDate() = runTest(dispatcher) {
        connect()
        viewModel.now = { 2_000 }
        viewModel.retestConnection()
        advanceUntilIdle()

        assertEquals(2_000L, store.stored?.connection?.lastTestedAtMillis)
    }

    // ---- Key rejection ----

    @Test
    fun keyRejectedBecomesKeyError() = runTest(dispatcher) {
        connect()
        viewModel.markKeyRejected()

        assertTrue(state.aiConnection is AIConnectionState.KeyError)
    }

    @Test
    fun keyRejectedWithoutConnectionDoesNothing() {
        viewModel.markKeyRejected()

        assertEquals(deviceDefault, state.aiConnection)
    }

    @Test
    fun reportedRejectionReachesSettings() = runTest(dispatcher) {
        val rejections = AIKeyRejections()
        val restored = SettingsViewModel(
            { _, _ -> null },
            { AIUnavailableReason.UNSUPPORTED },
            InMemoryAIKeyStore(StoredAIKey("sk-abcdefxyz", AIKeyConnection(AIProvider.OPENAI, "m", 1, 1))),
            rejections,
        )
        advanceUntilIdle()
        rejections.report()
        advanceUntilIdle()

        assertTrue(restored.uiState.value.aiConnection is AIConnectionState.KeyError)
    }
}
