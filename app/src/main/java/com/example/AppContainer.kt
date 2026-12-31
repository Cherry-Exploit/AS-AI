package com.example

import android.content.Context
import com.example.data.ai.AstraOpusAiEngine
import com.example.data.ai.TtsManager
import com.example.data.local.AppDatabase
import com.example.data.local.ChatRepository
import com.example.data.local.PreferencesRepository

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val database: AppDatabase by lazy { AppDatabase.getInstance(appContext) }

    val chatRepository: ChatRepository by lazy { ChatRepository(database.chatDao()) }
    val preferencesRepository: PreferencesRepository by lazy { PreferencesRepository(appContext) }
    val aiEngine: AstraOpusAiEngine by lazy { AstraOpusAiEngine() }
    val ttsManager: TtsManager by lazy { TtsManager(appContext) }
}
