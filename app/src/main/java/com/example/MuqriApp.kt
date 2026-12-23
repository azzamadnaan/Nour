package com.example

import android.app.Application
import com.example.audio.AudioCapturePipeline
import com.example.data.local.MuqriDatabase
import com.example.data.local.QuranRepository
import com.example.reciter.ReciterAudioManager
import com.example.ui.theme.AppearancePreferencesManager

class MuqriApp : Application() {
    val database: MuqriDatabase by lazy { MuqriDatabase.getInstance(this) }
    val repository: QuranRepository by lazy { QuranRepository(this, database.quranDao()) }
    val audioPipeline: AudioCapturePipeline by lazy { AudioCapturePipeline() }
    val reciterAudioManager: ReciterAudioManager by lazy { ReciterAudioManager(this, repository) }
    val appearancePrefs: AppearancePreferencesManager by lazy { AppearancePreferencesManager(this) }
}
