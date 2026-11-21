package com.example.mpa_android.di

import android.content.Context
import com.example.mpa_android.data.ai.AIKeyStore
import com.example.mpa_android.data.ai.HttpAIKeyTester
import com.example.mpa_android.data.ai.KeystoreAIKeyStore
import com.example.mpa_android.model.AIConnectionState
import com.example.mpa_android.model.AIDeviceStateProvider
import com.example.mpa_android.model.AIKeyTester
import com.example.mpa_android.model.AIUnavailableReason
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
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

    /** Gemini Nano is not integrated yet, so the device reports no on-device AI. */
    @Provides
    fun provideAIDeviceStateProvider(): AIDeviceStateProvider =
        AIDeviceStateProvider { AIConnectionState.NotConnected(AIUnavailableReason.UNSUPPORTED) }
}
