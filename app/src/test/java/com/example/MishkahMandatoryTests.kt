package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.quran.QuranReadOnlyDatabase
import com.example.data.local.user.MishkahUserDatabase
import com.example.data.repository.AyahNoteRepository
import com.example.data.repository.BookmarkRepository
import com.example.data.repository.QuranRepository
import com.example.domain.model.MushafLineItem
import com.example.domain.model.MushafWord
import com.example.domain.model.ShareCardTheme
import com.example.domain.model.ThemeMode
import com.example.selection.AyahCopyManager
import com.example.selection.AyahShareCardGenerator
import com.example.selection.CopyFormatMode
import com.example.selection.FloatingAyahToolbar
import com.example.selection.SelectedAyahRange
import com.example.selection.SelectionManager
import com.example.selection.SelectionVisualAnchor
import com.example.selection.WordVisualBounds
import com.example.selection.computeSelectionLineRects
import com.example.selection.hitTestAyahId
import com.example.ui.theme.LocalMishkahColors
import com.example.ui.theme.MishkahTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MishkahMandatoryTests {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var quranDb: QuranReadOnlyDatabase
    private lateinit var userDb: MishkahUserDatabase
    private lateinit var quranRepo: QuranRepository
    private lateinit var noteRepo: AyahNoteRepository
    private lateinit var bookmarkRepo: BookmarkRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        quranDb = Room.databaseBuilder(context, QuranReadOnlyDatabase::class.java, "test_mishkah_quran.db")
            .createFromAsset("mishkah_quran.db")
            .allowMainThreadQueries()
            .build()
        userDb = Room.inMemoryDatabaseBuilder(context, MishkahUserDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        quranRepo = QuranRepository(quranDb.quranDao())
        noteRepo = AyahNoteRepository(userDb.ayahNoteDao())
        bookmarkRepo = BookmarkRepository(userDb.bookmarkDao())
    }

    @After
    fun tearDown() {
        quranDb.close()
        userDb.close()
        context.deleteDatabase("test_mishkah_quran.db")
    }

    private fun CoroutineScope.newSelectionManager(): SelectionManager {
        return SelectionManager(quranRepo, this)
    }

    @Test
    fun `01 long press selects single ayah completely`() = runBlocking {
        val manager = newSelectionManager()
        val fatiha1 = quranRepo.getAyahById(1)!!
        manager.startLongPressSelection(fatiha1)

        val state = withTimeout(3000) { manager.state.first { it.activeRange != null } }
        assertNotNull(state.activeRange)
        assertEquals(1, state.activeRange!!.ayahCount)
        assertEquals(1, state.activeRange!!.startAyahId)
        assertEquals(1, state.activeRange!!.endAyahId)
        assertTrue(state.isToolbarVisible)
    }

    @Test
    fun `02 drag selects two consecutive ayahs`() = runBlocking {
        val manager = newSelectionManager()
        val ayahs = quranRepo.getAyahsInRange(1, 2)
        manager.startLongPressSelection(ayahs[0])
        withTimeout(3000) { manager.state.first { it.activeRange?.endAyahId == 1 } }
        manager.updateDragFocusAyah(ayahs[1].id)
        withTimeout(3000) { manager.state.first { it.activeRange?.endAyahId == 2 } }
        manager.finishDrag()

        val range = manager.state.value.activeRange!!
        assertEquals(2, range.ayahCount)
        assertEquals(listOf(1, 2), range.ayahs.map { it.id })
        assertFalse(manager.state.value.isDraggingSelection)
    }

    @Test
    fun `03 drag selects five consecutive ayahs`() = runBlocking {
        val manager = newSelectionManager()
        val start = quranRepo.getAyahById(1)!!
        manager.startLongPressSelection(start)
        withTimeout(3000) { manager.state.first { it.activeRange?.endAyahId == 1 } }
        manager.updateDragFocusAyah(5)
        withTimeout(3000) { manager.state.first { it.activeRange?.endAyahId == 5 } }
        manager.finishDrag()

        val range = manager.state.value.activeRange!!
        assertEquals(5, range.ayahCount)
        assertEquals(listOf(1, 2, 3, 4, 5), range.ayahs.map { it.id })
    }

    @Test
    fun `04 selection spans across multiple lines with exact line highlight rects`() = runBlocking {
        val page42 = quranRepo.getMushafPage(42)
        // Ayat al-Kursi (2:255, id = 262) spans lines 8..13 on page 42
        val ayatKursi = page42.ayahsOnPage.first { it.ayahNumber == 255 }
        val linesWithKursi = page42.lines
            .filterIsInstance<MushafLineItem.WordsLine>()
            .filter { line -> line.words.any { it.ayahId == ayatKursi.id } }
        assertTrue("Ayat al-Kursi must span multiple Mushaf lines", linesWithKursi.size >= 5)

        val bounds = linesWithKursi.flatMapIndexed { idx, line ->
            line.words.mapIndexed { wIdx, word ->
                WordVisualBounds(
                    word = word,
                    rect = Rect(
                        left = 500f - (wIdx * 45f) - 40f,
                        top = idx * 60f,
                        right = 500f - (wIdx * 45f),
                        bottom = idx * 60f + 48f
                    )
                )
            }
        }

        val manager = newSelectionManager()
        manager.startLongPressSelection(ayatKursi)
        withTimeout(3000) { manager.state.first { it.activeRange?.startAyahId == ayatKursi.id } }
        manager.finishDrag()

        val rects = computeSelectionLineRects(bounds, manager.state.value.activeRange)
        assertEquals(linesWithKursi.size, rects.size)
        // Hit test on a word inside line 2 resolves to ayatKursi
        val sampleRect = bounds.first { it.word.ayahId == ayatKursi.id }.rect
        val hitId = hitTestAyahId(Offset(sampleRect.center.x, sampleRect.center.y), bounds)
        assertEquals(ayatKursi.id, hitId)
    }

    @Test
    fun `05 selection crosses end of page into start of next page preserving order`() = runBlocking {
        val page2Last = quranRepo.getMushafPage(2).ayahsOnPage.last()
        val page3First = quranRepo.getMushafPage(3).ayahsOnPage.first()
        assertEquals(page2Last.id + 1, page3First.id)

        val manager = newSelectionManager()
        manager.startLongPressSelection(page2Last)
        withTimeout(3000) { manager.state.first { it.activeRange?.startAyahId == page2Last.id } }
        manager.updateDragFocusAyah(page3First.id)
        withTimeout(3000) { manager.state.first { it.activeRange?.endAyahId == page3First.id } }
        manager.finishDrag()

        val range = manager.state.value.activeRange!!
        assertEquals(2, range.startPage)
        assertEquals(3, range.endPage)
        assertEquals(listOf(page2Last.id, page3First.id), range.ayahs.map { it.id })
    }

    @Test
    fun `06 clear selection resets active range and hides toolbar`() = runBlocking {
        val manager = newSelectionManager()
        manager.startLongPressSelection(quranRepo.getAyahById(1)!!)
        withTimeout(3000) { manager.state.first { it.hasSelection } }

        manager.clearSelection()
        assertNull(manager.state.value.activeRange)
        assertFalse(manager.state.value.hasSelection)
        assertFalse(manager.state.value.isToolbarVisible)
    }

    @Test
    fun `07 copy single ayah preserves Uthmani diacritics and excludes UI elements`() = runBlocking {
        val kursi = quranRepo.getAyahById(262)!! // 2:255
        val surahs = quranRepo.getAllSurahs().associate { it.id to it.nameArabic }
        val range = SelectedAyahRange(262, 262, listOf(kursi), surahs)
        val copier = AyahCopyManager(context)

        val textOnly = copier.formatForCopy(range, CopyFormatMode.TEXT_ONLY)
        assertEquals(kursi.textUthmani, textOnly)
        assertTrue(textOnly.contains("ٱللَّهُ لَآ إِلَـٰهَ إِلَّا هُوَ"))
        assertFalse(textOnly.contains("صفحة"))

        val withRef = copier.formatForCopy(range, CopyFormatMode.WITH_REFERENCE)
        assertTrue(withRef.contains(kursi.textUthmani))
        assertTrue(withRef.contains("البقرة"))
        assertTrue(withRef.contains("٢٥٥"))
    }

    @Test
    fun `08 copy multiple ayahs preserves exact sequence`() = runBlocking {
        val ayahs = quranRepo.getAyahsInRange(1, 3)
        val surahs = quranRepo.getAllSurahs().associate { it.id to it.nameArabic }
        val range = SelectedAyahRange(1, 3, ayahs, surahs)
        val copier = AyahCopyManager(context)

        val copied = copier.formatForCopy(range, CopyFormatMode.TEXT_ONLY)
        val idx1 = copied.indexOf(ayahs[0].textUthmani)
        val idx2 = copied.indexOf(ayahs[1].textUthmani, startIndex = idx1 + 1)
        val idx3 = copied.indexOf(ayahs[2].textUthmani, startIndex = idx2 + 1)
        assertTrue(idx1 >= 0)
        assertTrue(idx2 > idx1)
        assertTrue(idx3 > idx2)
    }

    @Test
    fun `09 share single ayah generates high-res card bitmap`() = runBlocking {
        val ayah = quranRepo.getAyahById(1)!!
        val surahs = quranRepo.getAllSurahs().associate { it.id to it.nameArabic }
        val range = SelectedAyahRange(1, 1, listOf(ayah), surahs)
        val generator = AyahShareCardGenerator(context)

        val cards = generator.generateCardBitmaps(range, ShareCardTheme.CALM_GREEN)
        assertEquals(1, cards.size)
        assertEquals(1080, cards.first().width)
        assertTrue(cards.first().height >= 720)
    }

    @Test
    fun `10 share long multi-ayah selection splits into multiple cards without truncation`() = runBlocking {
        // Long range including Ayat al-Dayn (2:282, id=289) through end of Al-Baqarah
        val ayahs = quranRepo.getAyahsInRange(287, 293)
        val surahs = quranRepo.getAllSurahs().associate { it.id to it.nameArabic }
        val range = SelectedAyahRange(287, 293, ayahs, surahs)
        val generator = AyahShareCardGenerator(context)

        val cards = generator.generateCardBitmaps(range, ShareCardTheme.PAPER)
        assertTrue("Long multi-ayah selection should create multiple share cards without truncating", cards.size >= 2)
    }

    @Test
    fun `11 save ayah to custom folder and retrieve from bookmarks`() = runBlocking {
        val ayah = quranRepo.getAyahById(262)!!
        val surahs = quranRepo.getAllSurahs().associate { it.id to it.nameArabic }
        val range = SelectedAyahRange(262, 262, listOf(ayah), surahs)

        val folderId = bookmarkRepo.createFolder("آيات الحفظ", "مراجعة أسبوعية")
        val bookmarkId = bookmarkRepo.saveBookmark(range, folderId, "آية الكرسي")

        val saved = bookmarkRepo.observeBookmarksInFolder(folderId).first()
        assertEquals(1, saved.size)
        assertEquals(bookmarkId, saved.first().id)
        assertEquals(42, saved.first().pageNumber)
        assertEquals(262, saved.first().startAyahId)
        assertEquals("آية الكرسي", saved.first().description)
    }

    @Test
    fun `12 write note, close DB (simulate app restart), reopen and verify persistence`(): Unit = runBlocking {
        val dbName = "persistent_notes_test.db"
        context.deleteDatabase(dbName)
        val db1 = Room.databaseBuilder(context, MishkahUserDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val repo1 = AyahNoteRepository(db1.ayahNoteDao())
        val ayah = quranRepo.getAyahById(2)!!
        val surahs = quranRepo.getAllSurahs().associate { it.id to it.nameArabic }
        val range = SelectedAyahRange(2, 2, listOf(ayah), surahs)

        repo1.addNote(range, "الحمد ثناء على الله بصفاته الكاملة")
        db1.close()

        // Reopen DB
        val db2 = Room.databaseBuilder(context, MishkahUserDatabase::class.java, dbName)
            .allowMainThreadQueries()
            .build()
        val repo2 = AyahNoteRepository(db2.ayahNoteDao())
        val notes = repo2.observeAllNotes().first()
        assertEquals(1, notes.size)
        assertEquals("الحمد ثناء على الله بصفاته الكاملة", notes.first().noteText)
        assertEquals(2, notes.first().startAyahId)
        db2.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `13 switching Light and Dark themes updates Mushaf palette consistently`() {
        var lightBg: Long = 0
        var darkBg: Long = 0

        composeRule.setContent {
            MishkahTheme(themeMode = ThemeMode.LIGHT) {
                lightBg = LocalMishkahColors.current.pageBackground.value.toLong()
            }
            MishkahTheme(themeMode = ThemeMode.DARK) {
                darkBg = LocalMishkahColors.current.pageBackground.value.toLong()
            }
        }
        composeRule.waitForIdle()
        assertNotEquals(lightBg, darkBg)
    }

    @Test
    fun `14 floating toolbar renders cleanly on small screen without losing buttons`(): Unit = runBlocking {
        val ayah = quranRepo.getAyahById(1)!!
        val surahs = quranRepo.getAllSurahs().associate { it.id to it.nameArabic }
        val range = SelectedAyahRange(1, 1, listOf(ayah), surahs)

        composeRule.setContent {
            MishkahTheme(themeMode = ThemeMode.LIGHT) {
                Box(modifier = Modifier.size(width = 320.dp, height = 540.dp)) {
                    FloatingAyahToolbar(
                        visible = true,
                        selectedRange = range,
                        anchor = SelectionVisualAnchor(unionTop = 80f, unionBottom = 140f, centerX = 160f),
                        containerSize = IntSize(320, 540),
                        onListenClick = {},
                        onRepeatClick = {},
                        onTafsirClick = {},
                        onSaveClick = {},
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
        composeRule.onNodeWithTag("floating_ayah_toolbar").assertIsDisplayed()
        composeRule.onNodeWithTag("toolbar_btn_listen").assertIsDisplayed()
        composeRule.onNodeWithTag("toolbar_btn_repeat").assertIsDisplayed()
        composeRule.onNodeWithTag("toolbar_btn_tafsir").assertIsDisplayed()
        composeRule.onNodeWithTag("toolbar_btn_save").assertIsDisplayed()
        composeRule.onNodeWithTag("toolbar_btn_copy").assertIsDisplayed()
        composeRule.onNodeWithTag("toolbar_btn_share").assertIsDisplayed()
        composeRule.onNodeWithTag("toolbar_btn_add_note").assertIsDisplayed()
    }

    @Test
    fun `15 selection and notes never mutate Quran text or Madani page layout`() = runBlocking {
        // Verify full integrity of bundled Madani Mushaf data
        assertEquals(114, quranDb.quranDao().getTotalSurahCount())
        assertEquals(6236, quranDb.quranDao().getTotalAyahCount())

        val page1Before = quranRepo.getMushafPage(1)
        val page2Before = quranRepo.getMushafPage(2)

        // Al-Fatiha Page 1: Basmalah is Ayah 1 (bismillahPre == false, no extra BasmalahLine)
        assertTrue(page1Before.lines.first() is MushafLineItem.SurahHeaderLine)
        assertFalse(page1Before.lines.any { it is MushafLineItem.BasmalahLine })
        assertEquals(7, page1Before.ayahsOnPage.size)

        // Al-Baqarah Page 2: SurahHeader + separate BasmalahLine + 5 ayahs
        assertTrue(page2Before.lines[0] is MushafLineItem.SurahHeaderLine)
        assertTrue(page2Before.lines[1] is MushafLineItem.BasmalahLine)
        assertEquals(5, page2Before.ayahsOnPage.size)

        // Perform selection + add note + copy
        val targetAyah = page1Before.ayahsOnPage.first()
        val manager = newSelectionManager()
        manager.startLongPressSelection(targetAyah)
        val range = withTimeout(3000) { manager.state.first { it.activeRange != null } }.activeRange!!
        noteRepo.addNote(range, "ملاحظة اختبارية")
        AyahCopyManager(context).formatForCopy(range, CopyFormatMode.TEXT_ONLY)

        // Verify Quran text & lines remain strictly immutable
        val page1After = quranRepo.getMushafPage(1)
        assertEquals(page1Before.ayahsOnPage, page1After.ayahsOnPage)
        assertEquals(page1Before.lines, page1After.lines)
    }
}
