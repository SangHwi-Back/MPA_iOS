package com.example.mpa_android.di

import android.content.Context
import com.example.mpa_android.data.ai.AIKeyStore
import com.example.mpa_android.data.ai.GeminiNanoDeviceStateProvider
import com.example.mpa_android.data.ai.HttpAIKeyTester
import com.example.mpa_android.data.ai.KeystoreAIKeyStore
import com.example.mpa_android.data.ai.OnDeviceAIPreferences
import com.example.mpa_android.data.ai.SharedPreferencesOnDeviceAIPreferences
import com.example.mpa_android.model.AIDeviceStateProvider
import com.example.mpa_android.model.AIKeyTester
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import javax.inject.Singleton
import okhttp3.OkHttpClient

// [NO AC] Spec: specs/settings/SCREEN_SPEC.md
@Module
@InstallIn(SingletonComponent::class)
object SettingsModule {

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient()

    @Provides
    fun provideAIKeyTester(tester: HttpAIKeyTester): AIKeyTester = tester

    @Provides
    @Singleton
    fun provideAIKeyStore(@ApplicationContext context: Context): AIKeyStore = KeystoreAIKeyStore(
        context.getSharedPreferences(KeystoreAIKeyStore.PREFERENCES_NAME, Context.MODE_PRIVATE),
    )

    /** The on-device Gemini Nano client, shared by the device state check and the generators. */
    @Provides
    @Singleton
    fun provideGenerativeModel(): GenerativeModel = Generation.getClient()

    @Provides
    @Singleton
    fun provideOnDeviceAIPreferences(@ApplicationContext context: Context): OnDeviceAIPreferences =
        SharedPreferencesOnDeviceAIPreferences(
            context.getSharedPreferences(SharedPreferencesOnDeviceAIPreferences.PREFERENCES_NAME, Context.MODE_PRIVATE),
        )

    @Provides
    fun provideAIDeviceStateProvider(provider: GeminiNanoDeviceStateProvider): AIDeviceStateProvider = provider
}
