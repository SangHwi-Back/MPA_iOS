// [NO AC] Spec: specs/journal/SCREEN_SPEC.md
@file:OptIn(ExperimentalTime::class)

package com.example.mpa_android.di

import com.example.mpa_android.data.ai.AIKeyRejections
import com.example.mpa_android.data.ai.GeminiNanoJournalKeywordGenerator
import com.example.mpa_android.data.ai.RoutedJournalCommentGenerator
import com.example.mpa_android.data.ai.RoutedJournalKeywordGenerator
import com.example.mpa_android.model.JournalKeywordGenerator
import com.example.mpa_android.data.ai.AIRouteProvider
import com.example.mpa_android.model.JournalCommentGenerator
import com.example.mpa_android.model.StubJournalCommentGenerator
import com.google.mlkit.genai.prompt.GenerativeModel
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlin.time.ExperimentalTime

@Module
@InstallIn(SingletonComponent::class)
object JournalDetailModule {

    /** API key mode goes to the provider; Gemini Nano is not integrated yet, so the device side is the stub. */
    @Provides
    fun provideJournalCommentGenerator(route: AIRouteProvider, rejections: AIKeyRejections): JournalCommentGenerator =
        RoutedJournalCommentGenerator(route, rejections, StubJournalCommentGenerator())

    @Provides
    fun provideJournalKeywordGenerator(
        route: AIRouteProvider,
        rejections: AIKeyRejections,
        model: GenerativeModel,
    ): JournalKeywordGenerator =
        RoutedJournalKeywordGenerator(route, rejections, GeminiNanoJournalKeywordGenerator(model))
}
