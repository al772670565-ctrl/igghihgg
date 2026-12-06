package com.example

import android.app.Application
import androidx.work.Configuration
import com.example.audio.QuranAudioManager
import com.example.data.local.quran.QuranReadOnlyDatabase
import com.example.data.local.user.MishkahUserDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AyahNoteRepository
import com.example.data.repository.BookmarkRepository
import com.example.data.repository.KhatmahRepository
import com.example.data.repository.MemorizationRepository
import com.example.data.repository.QuranRepository
import com.example.data.repository.RecitationRepository
import com.example.data.work.RecitationModelPlanManager
import com.example.recitation.AudioCaptureManager
import com.example.recitation.PlaceholderTajweedAnalyzer
import com.example.recitation.SherpaQuranAsrEngine
import com.example.recitation.TajweedAnalyzerPort
import com.example.selection.AyahCopyManager
import com.example.selection.AyahShareCardGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AppContainer(application: Application) {
    val appContext: Application = application
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val quranDatabase: QuranReadOnlyDatabase by lazy {
        QuranReadOnlyDatabase.getInstance(application)
    }
    val userDatabase: MishkahUserDatabase by lazy {
        MishkahUserDatabase.getInstance(application)
    }

    val quranRepository: QuranRepository by lazy {
        QuranRepository(quranDatabase.quranDao())
    }
    val ayahNoteRepository: AyahNoteRepository by lazy {
        AyahNoteRepository(userDatabase.ayahNoteDao())
    }
    val bookmarkRepository: BookmarkRepository by lazy {
        BookmarkRepository(userDatabase.bookmarkDao())
    }
    val khatmahRepository: KhatmahRepository by lazy {
        KhatmahRepository(userDatabase.khatmahDao())
    }
    val memorizationRepository: MemorizationRepository by lazy {
        MemorizationRepository(userDatabase.memorizationDao())
    }
    val recitationRepository: RecitationRepository by lazy {
        RecitationRepository(userDatabase.recitationDao())
    }
    val userPreferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(application)
    }

    val audioManager: QuranAudioManager by lazy {
        QuranAudioManager(application, quranRepository, userPreferencesRepository, applicationScope)
    }
    val copyManager: AyahCopyManager by lazy {
        AyahCopyManager(application)
    }
    val shareCardGenerator: AyahShareCardGenerator by lazy {
        AyahShareCardGenerator(application)
    }
    val recitationModelPlanManager: RecitationModelPlanManager by lazy {
        RecitationModelPlanManager(application)
    }
    val sherpaAsrEngine: SherpaQuranAsrEngine by lazy {
        SherpaQuranAsrEngine(application)
    }
    val audioCaptureManager: AudioCaptureManager by lazy {
        AudioCaptureManager()
    }
    val tajweedAnalyzer: TajweedAnalyzerPort by lazy {
        PlaceholderTajweedAnalyzer()
    }
}

class MishkahApplication : Application(), Configuration.Provider {
    lateinit var container: AppContainer
        private set

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.applicationScope.launch(Dispatchers.IO) {
            container.bookmarkRepository.ensureDefaultFolder()
            val prefs = container.userPreferencesRepository.preferencesFlow.first()
            container.recitationModelPlanManager.ensureDefaultModelPlanRegistered(
                autoScheduleIfEnabled = prefs.autoDownloadModelOnInstall,
                wifiOnly = prefs.modelDownloadWifiOnly
            )
        }
    }
}
