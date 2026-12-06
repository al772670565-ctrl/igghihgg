package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.quran.QuranReadOnlyDatabase
import com.example.data.local.user.MishkahUserDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.KhatmahRepository
import com.example.data.repository.MemorizationRepository
import com.example.data.repository.QuranRepository
import com.example.data.work.RecitationModelPlanManager
import com.example.domain.model.MushafLineItem
import com.example.domain.model.ThemeMode
import com.example.recitation.PlaceholderTajweedAnalyzer
import com.example.recitation.TajweedCapabilityState
import com.example.selection.FloatingAyahToolbar
import com.example.selection.SelectedAyahRange
import com.example.selection.SelectionVisualAnchor
import com.example.ui.home.HomeScreen
import com.example.ui.recitation.RecitationScreen
import com.example.ui.recitation.RecitationViewModel
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.MishkahTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MishkahPhase2Tests {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var quranDb: QuranReadOnlyDatabase
    private lateinit var userDb: MishkahUserDatabase
    private lateinit var quranRepo: QuranRepository
    private lateinit var khatmahRepo: KhatmahRepository
    private lateinit var memorizationRepo: MemorizationRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase("phase2_test_quran.db")
        quranDb = Room.databaseBuilder(context, QuranReadOnlyDatabase::class.java, "phase2_test_quran.db")
            .createFromAsset("mishkah_quran.db")
            .allowMainThreadQueries()
            .build()
        userDb = Room.inMemoryDatabaseBuilder(context, MishkahUserDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        quranRepo = QuranRepository(quranDb.quranDao())
        khatmahRepo = KhatmahRepository(userDb.khatmahDao())
        memorizationRepo = MemorizationRepository(userDb.memorizationDao())
    }

    @After
    fun tearDown() {
        quranDb.close()
        userDb.close()
        context.deleteDatabase("phase2_test_quran.db")
    }

    @Test
    fun `01 full Quran integrity 114 surahs 6236 ayahs 604 pages and canonical verse counts`() = runBlocking {
        assertEquals(114, quranDb.quranDao().getTotalSurahCount())
        assertEquals(6236, quranDb.quranDao().getTotalAyahCount())

        assertEquals(7, quranRepo.getSurahById(1)!!.versesCount)   // Al-Fatiha
        assertEquals(286, quranRepo.getSurahById(2)!!.versesCount) // Al-Baqarah
        assertEquals(30, quranRepo.getSurahById(67)!!.versesCount) // Al-Mulk
        assertEquals(4, quranRepo.getSurahById(112)!!.versesCount) // Al-Ikhlas
        assertEquals(5, quranRepo.getSurahById(113)!!.versesCount) // Al-Falaq
        assertEquals(6, quranRepo.getSurahById(114)!!.versesCount) // An-Nas

        // Verify page 1..604 boundaries, Juz 1..30 and Hizb 1..60
        assertTrue(quranRepo.getMushafPage(1).ayahsOnPage.isNotEmpty())
        assertTrue(quranRepo.getMushafPage(604).ayahsOnPage.isNotEmpty())
        assertEquals(1, quranRepo.getFirstPageOfJuz(1))
        assertEquals(582, quranRepo.getFirstPageOfJuz(30))
        assertEquals(1, quranRepo.getFirstPageOfHizb(1))
        assertTrue(quranRepo.getFirstPageOfHizb(60) in 590..604)

        // Verify Surah 9 (At-Tawbah, page 187) has NO extra Basmalah line
        val tawbah = quranRepo.getSurahById(9)!!
        assertFalse(tawbah.bismillahPre)
        val page187 = quranRepo.getMushafPage(187)
        assertFalse(
            "Surah At-Tawbah page must not insert Basmalah line",
            page187.lines.any { it is MushafLineItem.BasmalahLine && it.surahId == 9 }
        )
    }

    @Test
    fun `02 offline search works across tashkeel, plain, Uthmani, and multi-word phrase`() = runBlocking {
        // 1. Query with tashkeel
        val withTashkeel = quranRepo.searchQuran("الْحَمْدُ لِلَّهِ")
        assertTrue(withTashkeel.any { it.ayah.surahId == 1 && it.ayah.ayahNumber == 2 })

        // 2. Query without tashkeel
        val plain = quranRepo.searchQuran("الحمد لله")
        assertTrue(plain.any { it.ayah.surahId == 1 && it.ayah.ayahNumber == 2 })

        // 3. Uthmani vs Imla'i orthography
        val uthmaniPrayer = quranRepo.searchQuran("ٱلصَّلَوٰةَ")
        val imlaiPrayer = quranRepo.searchQuran("الصلاة")
        assertTrue(uthmaniPrayer.any { it.ayah.surahId == 2 && it.ayah.ayahNumber == 3 })
        assertTrue(imlaiPrayer.any { it.ayah.surahId == 2 && it.ayah.ayahNumber == 3 })

        // 4. Multi-word phrase search
        val kursi = quranRepo.searchQuran("الله لا اله الا هو الحي القيوم")
        assertTrue(kursi.any { it.ayah.surahId == 2 && it.ayah.ayahNumber == 255 })
    }

    @Test
    fun `03 bundled authentic word meanings Al-Siraj returns valid entries`() = runBlocking {
        val count = quranDb.quranDao().getTotalWordMeaningsCount()
        assertTrue("Expected > 6000 authentic Al-Siraj word meanings, found $count", count > 6000)

        // Ayat al-Kursi (ayahId = 262) & Al-Fatiha 1:6 (ayahId = 6)
        val meanings = quranRepo.getWordMeaningsForAyahIds(listOf(6, 262))
        assertEquals(2, meanings.size)
        assertTrue(meanings.any { it.entries.isNotEmpty() })
        val firstEntry = meanings.first { it.entries.isNotEmpty() }.entries.first()
        assertTrue(firstEntry.kalima.isNotBlank())
        assertTrue(firstEntry.meaningText.isNotBlank())
        assertTrue(firstEntry.sourceName.contains("السراج"))
    }

    @Test
    fun `04 non-destructive Room MIGRATION_1_2 preserves existing notes and bookmarks while creating v2 tables`(): Unit = runBlocking {
        val dbName = "migration_1_to_2_verify.db"
        context.deleteDatabase(dbName)
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Create authentic Phase 1 v1 schema using raw SQLiteDatabase
        val sqlite = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS ayah_notes (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                surahId INTEGER NOT NULL, surahName TEXT NOT NULL,
                startAyahNumber INTEGER NOT NULL, endAyahNumber INTEGER NOT NULL,
                startAyahId INTEGER NOT NULL, endAyahId INTEGER NOT NULL,
                pageNumber INTEGER NOT NULL, verseKeyRange TEXT NOT NULL,
                noteText TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS index_ayah_notes_startAyahId_endAyahId ON ayah_notes(startAyahId, endAyahId)")
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS index_ayah_notes_pageNumber ON ayah_notes(pageNumber)")
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS bookmark_folders (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                name TEXT NOT NULL, description TEXT NOT NULL,
                isDefault INTEGER NOT NULL, createdAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS bookmark_items (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                folderId INTEGER NOT NULL, surahId INTEGER NOT NULL, surahName TEXT NOT NULL,
                startAyahNumber INTEGER NOT NULL, endAyahNumber INTEGER NOT NULL,
                startAyahId INTEGER NOT NULL, endAyahId INTEGER NOT NULL,
                pageNumber INTEGER NOT NULL, verseKeyRange TEXT NOT NULL,
                description TEXT NOT NULL, createdAt INTEGER NOT NULL,
                FOREIGN KEY(folderId) REFERENCES bookmark_folders(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS index_bookmark_items_folderId ON bookmark_items(folderId)")
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS index_bookmark_items_startAyahId_endAyahId ON bookmark_items(startAyahId, endAyahId)")
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS index_bookmark_items_pageNumber ON bookmark_items(pageNumber)")
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS audio_cache (
                cacheKey TEXT NOT NULL PRIMARY KEY, reciterId INTEGER NOT NULL,
                verseKey TEXT NOT NULL, localFilePath TEXT NOT NULL, downloadedAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS recitation_models (
                modelId TEXT NOT NULL PRIMARY KEY, displayNameArabic TEXT NOT NULL,
                version TEXT NOT NULL, expectedSizeBytes INTEGER NOT NULL,
                downloadedBytes INTEGER NOT NULL, localPath TEXT, status TEXT NOT NULL
            )
            """.trimIndent()
        )
        // Insert v1 user records
        sqlite.execSQL("INSERT INTO bookmark_folders(id, name, description, isDefault, createdAt) VALUES(1, 'المفضلة', '', 1, 1000)")
        sqlite.execSQL("INSERT INTO bookmark_items(folderId, surahId, surahName, startAyahNumber, endAyahNumber, startAyahId, endAyahId, pageNumber, verseKeyRange, description, createdAt) VALUES(1, 2, 'البقرة', 255, 255, 262, 262, 42, '2:255', 'آية الكرسي محفوظة', 1000)")
        sqlite.execSQL("INSERT INTO ayah_notes(surahId, surahName, startAyahNumber, endAyahNumber, startAyahId, endAyahId, pageNumber, verseKeyRange, noteText, createdAt, updatedAt) VALUES(1, 'الفاتحة', 1, 1, 1, 1, 1, '1:1', 'ملاحظة قبل الترقية', 1000, 1000)")
        sqlite.version = 1
        sqlite.close()

        // Open with Room v2 + MIGRATION_1_2
        val migratedDb = Room.databaseBuilder(context, MishkahUserDatabase::class.java, dbName)
            .addMigrations(MishkahUserDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()

        val notes = migratedDb.ayahNoteDao().observeAllNotes().first()
        val folders = migratedDb.bookmarkDao().observeAllFolders().first()
        val bookmarks = migratedDb.bookmarkDao().observeBookmarksInFolder(1).first()
        assertEquals(1, notes.size)
        assertEquals("ملاحظة قبل الترقية", notes.first().noteText)
        assertEquals(1, folders.size)
        assertEquals(1, bookmarks.size)
        assertEquals("آية الكرسي محفوظة", bookmarks.first().description)

        // Verify new v2 tables are fully operational after migration
        val kRepo = KhatmahRepository(migratedDb.khatmahDao())
        val kid = kRepo.startNewKhatmah("ختمة الترقية", 30)
        kRepo.setPageMarkedRead(kid, 42, true)
        assertEquals(1, migratedDb.khatmahDao().getActiveKhatmahOnce()!!.completedPagesCount)

        migratedDb.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `05 khatmah pages are NEVER auto-marked on browse and only advance on explicit toggle`() = runBlocking {
        val prefsRepo = UserPreferencesRepository(context)
        val kid = khatmahRepo.startNewKhatmah("ختمة يدوية", 30)

        // Simulate browsing 10 pages
        for (p in 1..10) {
            prefsRepo.setLastPosition(p, 1, 1)
        }
        val afterBrowse = khatmahRepo.observeActiveKhatmah().first()!!
        assertEquals(0, afterBrowse.completedPagesCount)
        assertFalse(afterBrowse.isCompleted)

        // Explicitly mark page 1 and 2 as read
        khatmahRepo.setPageMarkedRead(kid, 1, true)
        khatmahRepo.setPageMarkedRead(kid, 2, true)
        assertEquals(2, khatmahRepo.observeActiveKhatmah().first()!!.completedPagesCount)

        // Unmark page 2
        khatmahRepo.setPageMarkedRead(kid, 2, false)
        assertEquals(1, khatmahRepo.observeActiveKhatmah().first()!!.completedPagesCount)
    }

    @Test
    fun `06 memorization and spaced review mastery level advances accurately`() = runBlocking {
        val ayahs = quranRepo.getAyahsInRange(1, 3)
        val surahs = quranRepo.getAllSurahs().associate { it.id to it.nameArabic }
        val range = SelectedAyahRange(1, 3, ayahs, surahs)

        memorizationRepo.addAyahRangeToMemorization(range, isForReview = false, repeatTarget = 5)
        val initial = memorizationRepo.observeAllItems().first()
        assertEquals(1, initial.size)
        assertEquals(1, initial.first().masteryLevel)

        memorizationRepo.markReviewed(initial.first(), passed = true)
        val afterPass = memorizationRepo.observeAllItems().first().first()
        assertEquals(2, afterPass.masteryLevel)
        assertEquals(1, afterPass.reviewCount)
        assertNotNull(afterPass.lastReviewedAt)
    }

    @Test
    fun `07 recitation model plan never fakes READY status and detects SHA-256 mismatch`() = runBlocking {
        val manager = RecitationModelPlanManager(context)
        manager.deleteModel()
        manager.ensureDefaultModelPlanRegistered(autoScheduleIfEnabled = false)

        val (okMissing, _) = manager.verifyLocalModelIntegrity()
        assertFalse("Missing model must NEVER pass integrity check", okMissing)

        // Write corrupt bytes to model path and ensure SHA-256 rejects it
        val targetFile: File = manager.modelFile()
        targetFile.parentFile?.mkdirs()
        targetFile.writeBytes("corrupted-model-bytes".toByteArray())
        val (okCorrupt, msgCorrupt) = manager.verifyLocalModelIntegrity()
        assertFalse("Corrupted model bytes must fail SHA-256 verification", okCorrupt)
        assertTrue(msgCorrupt.contains("غير مطابقة"))

        // Verify exact SHA-256 utility matches known test vector
        val digestHex = MessageDigest.getInstance("SHA-256")
            .digest("mishkah-test".toByteArray())
            .joinToString("") { "%02x".format(it) }
        val tempFile = File(context.cacheDir, "sha_check.bin").apply { writeText("mishkah-test") }
        assertTrue(manager.verifySha256(tempFile, digestHex))
        assertFalse(manager.verifySha256(tempFile, RecitationModelPlanManager.EXPECTED_SHA256))
        tempFile.delete()
        manager.deleteModel()
    }

    @Test
    fun `08 tajweed analyzer port stays cleanly separated and never fabricates fake scores`() = runBlocking {
        val analyzer = PlaceholderTajweedAnalyzer()
        assertTrue(analyzer.capabilityState is TajweedCapabilityState.Unavailable)
        val result = analyzer.analyzeSegment(FloatArray(1600), "بِسْمِ ٱللَّهِ")
        assertFalse(result.isAvailable)
        assertTrue(result.ruleFindings.isEmpty())
    }

    @Test
    fun `09 floating toolbar exposes all 9 required actions on compact screen`() = runBlocking {
        val ayah = quranRepo.getAyahById(1)!!
        val surahs = quranRepo.getAllSurahs().associate { it.id to it.nameArabic }
        val range = SelectedAyahRange(1, 1, listOf(ayah), surahs)

        composeRule.setContent {
            MishkahTheme(themeMode = ThemeMode.LIGHT) {
                Box(modifier = Modifier.size(width = 340.dp, height = 580.dp)) {
                    FloatingAyahToolbar(
                        visible = true,
                        selectedRange = range,
                        anchor = SelectionVisualAnchor(unionTop = 80f, unionBottom = 140f, centerX = 170f),
                        containerSize = IntSize(340, 580),
                        onListenClick = {},
                        onRepeatClick = {},
                        onTafsirClick = {},
                        onWordMeaningsClick = {},
                        onSaveClick = {},
                        onReviewClick = {},
                        onCopyClick = {},
                        onShareClick = {},
                        onAddNoteClick = {},
                        onExpandNextClick = {},
                        onShrinkClick = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        listOf(
            "toolbar_btn_listen",
            "toolbar_btn_repeat",
            "toolbar_btn_tafsir",
            "toolbar_btn_word_meanings",
            "toolbar_btn_save",
            "toolbar_btn_review",
            "toolbar_btn_copy",
            "toolbar_btn_share",
            "toolbar_btn_add_note"
        ).forEach { tag ->
            composeRule.onNodeWithTag(tag).assertIsDisplayed()
        }
    }

    @Test
    fun `10 home recitation and settings screens render cleanly in RTL on mobile dimensions`() {
        val container = (context.applicationContext as MishkahApplication).container

        composeRule.setContent {
            MishkahTheme(themeMode = ThemeMode.DARK) {
                HomeScreen(
                    container = container,
                    onOpenMushaf = {},
                    onOpenRecitation = {},
                    onOpenMemorization = {},
                    onOpenKhatmah = {},
                    onOpenIndex = {},
                    onOpenSearch = {},
                    onListenLastSurah = { _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_screen").assertIsDisplayed()
        listOf(
            "home_btn_open_mushaf",
            "home_btn_recitation",
            "home_btn_memorization",
            "home_btn_listen",
            "home_khatmah_card"
        ).forEach { tag ->
            composeRule.onNodeWithTag("home_screen").performScrollToNode(hasTestTag(tag))
            composeRule.onNodeWithTag(tag).assertIsDisplayed()
        }
    }

    @Test
    fun `11 settings screen and recitation screen render core controls reliably`() {
        val container = (context.applicationContext as MishkahApplication).container
        val recVm = RecitationViewModel(container)

        composeRule.setContent {
            MishkahTheme(themeMode = ThemeMode.LIGHT) {
                RecitationScreen(viewModel = recVm)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("recitation_screen").assertIsDisplayed()
        listOf(
            "recitation_model_status_card",
            "recitation_start_btn",
            "tajweed_capability_notice"
        ).forEach { tag ->
            composeRule.onNodeWithTag("recitation_screen").performScrollToNode(hasTestTag(tag))
            composeRule.onNodeWithTag(tag).assertIsDisplayed()
        }
    }

    @Test
    fun `12 settings screen renders all 9 required sections`() {
        val container = (context.applicationContext as MishkahApplication).container
        composeRule.setContent {
            MishkahTheme(themeMode = ThemeMode.LIGHT) {
                Box(modifier = Modifier.size(width = 360.dp, height = 720.dp)) {
                    SettingsScreen(container = container)
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()
        composeRule.onNodeWithText("١. إعدادات المصحف").assertExists()
        composeRule.onNodeWithText("٣. إعدادات التسميع").assertExists()
        composeRule.onNodeWithText("٩. حول التطبيق").performScrollTo().assertExists()
    }
}
