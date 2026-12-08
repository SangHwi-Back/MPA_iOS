// [NO AC] Spec: specs/home/SCREEN_SPEC.md

package com.example.mpa_android.di

import com.example.mpa_android.data.ai.AIJournalLookup
import com.example.mpa_android.data.ai.AIKeyRejections
import com.example.mpa_android.data.ai.AIJournalSource
import com.example.mpa_android.data.ai.AIConnectionRepository
import com.example.mpa_android.data.ai.GeminiNanoHomeAIGenerator
import com.example.mpa_android.data.ai.RoutedHomeAIGenerator
import com.example.mpa_android.data.ai.AIRouteProvider
import com.example.mpa_android.data.JournalRepository
import com.example.mpa_android.model.HomeAIGenerator
import com.google.mlkit.genai.prompt.GenerativeModel
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first

@Module
@InstallIn(SingletonComponent::class)
object HomeModule {

    /** API key mode goes to the provider; the device side is Gemini Nano. */
    @Provides
    fun provideAIRouteProvider(repository: AIConnectionRepository): AIRouteProvider = repository

    @Provides
    fun provideAIJournalLookup(repository: JournalRepository): AIJournalLookup = AIJournalLookup { ids ->
        val journals = repository.journals.first()
        ids.mapNotNull { id ->
            journals.firstOrNull { it.id == id }?.let(::AIJournalSource)
        }
    }

    @Provides
    fun provideHomeAIGenerator(
        route: AIRouteProvider,
        rejections: AIKeyRejections,
        lookup: AIJournalLookup,
        model: GenerativeModel,
    ): HomeAIGenerator =
        RoutedHomeAIGenerator(route, rejections, lookup, GeminiNanoHomeAIGenerator(lookup, model))
}
