// [NO AC] Spec: specs/settings/SCREEN_SPEC.md
package com.example.mpa_android.data.ai

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.mpa_android.model.AIKeyConnection
import com.example.mpa_android.model.AIProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KeystoreAIKeyStoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val preferences = context.getSharedPreferences("ai_key_test", Context.MODE_PRIVATE)
    private val sut = KeystoreAIKeyStore(preferences, keyAlias = "mpa.aiKey.test")

    @Before
    fun setUp() = sut.delete()

    @After
    fun tearDown() = sut.delete()

    private fun sample(provider: AIProvider, key: String) =
        StoredAIKey(key, AIKeyConnection(provider, "masked", 100, 50))

    @Test
    fun loadIsNullWhenEmpty() {
        assertNull(sut.load())
    }

    @Test
    fun saveThenLoadReturnsSameValue() {
        val stored = sample(AIProvider.GEMINI, "AIzaTEST123")
        sut.save(stored)

        assertEquals(stored, sut.load())
    }

    @Test
    fun saveReplacesPreviousKey() {
        sut.save(sample(AIProvider.GEMINI, "AIzaTEST123"))
        val replacement = sample(AIProvider.GEMINI, "AQ.TEST456")
        sut.save(replacement)

        assertEquals(replacement, sut.load())
    }

    @Test
    fun deleteRemovesKey() {
        sut.save(sample(AIProvider.GEMINI, "AIzaTEST123"))
        sut.delete()

        assertNull(sut.load())
    }

    @Test
    fun keyIsNotStoredAsPlainText() {
        sut.save(sample(AIProvider.GEMINI, "AIzaTEST123"))

        val values = preferences.all.values.joinToString()
        assertEquals(false, values.contains("AIzaTEST123"))
    }
}
