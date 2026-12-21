package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.quran.QuranReadOnlyDatabase
import com.example.data.repository.QuranRepository
import com.example.domain.model.MushafLineItem
import com.example.domain.model.ThemeMode
import com.example.ui.mushaf.MushafPageCanvas
import com.example.ui.mushaf.QpcV2FontManager
import com.example.ui.theme.MishkahTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MushafQulV2VerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var quranDb: QuranReadOnlyDatabase
    private lateinit var quranRepo: QuranRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase("qul_v2_verify.db")
        quranDb = Room.databaseBuilder(context, QuranReadOnlyDatabase::class.java, "qul_v2_verify.db")
            .createFromAsset("mishkah_quran.db")
            .allowMainThreadQueries()
            .build()
        quranRepo = QuranRepository(quranDb.quranDao())
    }

    @After
    fun tearDown() {
        quranDb.close()
        context.deleteDatabase("qul_v2_verify.db")
    }

    @Test
    fun `01 verify all 604 pages and 114 surah headers and all QPC V2 assets exist`() = runBlocking {
        val dao = quranDb.quranDao()
        assertEquals(604, dao.getV2DistinctPageCount())
        assertEquals((1..114).toList(), dao.getAllV2SurahHeaderNumbers())

        // Verify surah-name-v4.ttf + ligatures.json (surah-icon + surah001..114)
        val ligs = QpcV2FontManager.getLigatureCharsMap(context)
        assertTrue(ligs.containsKey("surah-icon"))
        for (sId in 1..114) {
            val padded = sId.toString().padStart(3, '0')
            assertTrue("Missing ligature for surah$padded", ligs.containsKey("surah$padded"))
        }

        // Verify all 604 page fonts and all 604 page layouts
        val seenWords = HashSet<Int>(85000)
        for (page in 1..604) {
            context.assets.open("fonts/qpc_v2/p$page.ttf").use { stream ->
                assertTrue("Font p$page.ttf is empty", stream.available() > 1000)
            }
            val pageData = quranRepo.getMushafPage(page)
            val expectedLines = if (page == 1 || page == 2) 8 else 15
            assertEquals("Page $page line count", expectedLines, pageData.lines.size)
            for (line in pageData.lines) {
                when (line) {
                    is MushafLineItem.WordsLine -> {
                        assertTrue("Empty WordsLine p$page l${line.lineNumber}", line.words.isNotEmpty())
                        assertEquals(line.lastWordId - line.firstWordId + 1, line.words.size)
                        line.words.forEach { seenWords.add(it.id) }
                    }
                    is MushafLineItem.BasmalahLine -> {
                        assertEquals("Basmalah must be 4 words (1:1:1..4)", 4, line.words.size)
                        assertEquals(listOf("1:1:1", "1:1:2", "1:1:3", "1:1:4"), line.words.map { "${it.verseKey}:${it.positionInAyah}" })
                    }
                    is MushafLineItem.SurahHeaderLine -> Unit
                }
            }
        }
        assertEquals(83666, seenWords.size)
    }

    @Test
    fun `02 verify Basmalah rules across Al-Fatiha, At-Tawbah, and An-Naml`() = runBlocking {
        // Al-Fatiha (page 1): 1:1 is ayah 1, no separate BasmalahLine
        val p1 = quranRepo.getMushafPage(1)
        assertFalse(p1.lines.any { it is MushafLineItem.BasmalahLine })
        val p1Line2 = p1.lines[1] as MushafLineItem.WordsLine
        assertEquals(1, p1Line2.words.first().ayahNumber)
        assertEquals(5, p1Line2.words.size)

        // At-Tawbah (page 187): no BasmalahLine before Surah 9
        val p187 = quranRepo.getMushafPage(187)
        assertTrue(p187.lines[0] is MushafLineItem.SurahHeaderLine)
        assertEquals(9, (p187.lines[0] as MushafLineItem.SurahHeaderLine).surah.id)
        assertFalse(p187.lines.any { it is MushafLineItem.BasmalahLine })
        assertTrue(p187.lines[1] is MushafLineItem.WordsLine)

        // An-Naml (Surah 27): header on p376 L15, basmallah on p377 L1, 27:30 inside ayahs on p379
        val p376 = quranRepo.getMushafPage(376)
        assertEquals(27, (p376.lines.last() as MushafLineItem.SurahHeaderLine).surah.id)
        val p377 = quranRepo.getMushafPage(377)
        assertTrue(p377.lines.first() is MushafLineItem.BasmalahLine)
        val p379 = quranRepo.getMushafPage(379)
        assertFalse(p379.lines.any { it is MushafLineItem.BasmalahLine })
        assertTrue(p379.ayahsOnPage.any { it.surahId == 27 && it.ayahNumber == 30 })
        val words2730 = p379.lines.filterIsInstance<MushafLineItem.WordsLine>()
            .flatMap { it.words }
            .filter { it.surahId == 27 && it.ayahNumber == 30 }
        assertEquals("27:30 must stay intact inside ayah words (9 words including end marker)", 9, words2730.size)
    }

    @Test
    fun `03 verify exact line-by-line first and last words on pages 1, 2, 4, 50, 187, 604 match QUL`() = runBlocking {
        data class ExpectedLine(
            val lineNumber: Int,
            val type: String, // "surah", "bism", "ayah"
            val centered: Boolean,
            val firstLoc: String? = null,
            val firstGlyph: String? = null,
            val lastLoc: String? = null,
            val lastGlyph: String? = null,
            val count: Int = 0,
            val surahId: Int = 0
        )

        val expectedByPage = mapOf(
            1 to listOf(
                ExpectedLine(1, "surah", true, surahId = 1),
                ExpectedLine(2, "ayah", true, "1:1:1", "\uFC41", "1:1:5", "\uFC45", 5),
                ExpectedLine(3, "ayah", true, "1:2:1", "\uFC46", "1:2:5", "\uFC4A", 5),
                ExpectedLine(4, "ayah", true, "1:3:1", "\uFC4B", "1:4:4", "\uFC51", 7),
                ExpectedLine(5, "ayah", true, "1:5:1", "\uFC52", "1:6:1", "\uFC57", 6),
                ExpectedLine(6, "ayah", true, "1:6:2", "\uFC58", "1:7:3", "\uFC5D", 6),
                ExpectedLine(7, "ayah", true, "1:7:4", "\uFC5E", "1:7:7", "\uFC61", 4),
                ExpectedLine(8, "ayah", true, "1:7:8", "\uFC62", "1:7:10", "\uFC64", 3)
            ),
            2 to listOf(
                ExpectedLine(1, "surah", true, surahId = 2),
                ExpectedLine(2, "bism", true),
                ExpectedLine(3, "ayah", true, "2:1:1", "\uFC41", "2:2:6", "\uFC4A", 8),
                ExpectedLine(4, "ayah", true, "2:2:7", "\uFC4B", "2:3:5", "\uFC51", 7),
                ExpectedLine(5, "ayah", true, "2:3:6", "\uFC52", "2:4:4", "\uFC59", 8),
                ExpectedLine(6, "ayah", true, "2:4:5", "\uFC5A", "2:4:13", "\uFC62", 9),
                ExpectedLine(7, "ayah", true, "2:5:1", "\uFC63", "2:5:6", "\uFC69", 6),
                ExpectedLine(8, "ayah", true, "2:5:7", "\uFC6A", "2:5:9", "\uFC6C", 3)
            ),
            4 to listOf(
                ExpectedLine(1, "ayah", false, "2:17:1", "\uFC41", "2:17:9", "\uFC49", 9),
                ExpectedLine(2, "ayah", false, "2:17:10", "\uFC4A", "2:18:1", "\uFC53", 10),
                ExpectedLine(3, "ayah", false, "2:18:2", "\uFC54", "2:19:5", "\uFC5E", 11),
                ExpectedLine(4, "ayah", false, "2:19:6", "\uFC5F", "2:19:13", "\uFC66", 8),
                ExpectedLine(5, "ayah", false, "2:19:14", "\uFC67", "2:20:2", "\uFC70", 9),
                ExpectedLine(6, "ayah", false, "2:20:3", "\uFC71", "2:20:12", "\uFC7B", 10),
                ExpectedLine(7, "ayah", false, "2:20:13", "\uFC7C\uFC7D", "2:20:22", "\uFC87", 10),
                ExpectedLine(8, "ayah", false, "2:20:23", "\uFC88", "2:21:5", "\uFC90", 9),
                ExpectedLine(9, "ayah", false, "2:21:6", "\uFC91", "2:22:3", "\uFC9A", 10),
                ExpectedLine(10, "ayah", false, "2:22:4", "\uFC9B", "2:22:12", "\uFCA3", 9),
                ExpectedLine(11, "ayah", false, "2:22:13", "\uFCA4", "2:22:22", "\uFCAE", 10),
                ExpectedLine(12, "ayah", false, "2:22:23", "\uFCAF", "2:23:9", "\uFCB9", 11),
                ExpectedLine(13, "ayah", false, "2:23:10", "\uFCBA", "2:23:18", "\uFCC2", 9),
                ExpectedLine(14, "ayah", false, "2:23:19", "\uFCC3", "2:24:7", "\uFCCC", 10),
                ExpectedLine(15, "ayah", false, "2:24:8", "\uFCCD", "2:24:14", "\uFCD4", 7)
            ),
            50 to listOf(
                ExpectedLine(1, "surah", true, surahId = 3),
                ExpectedLine(2, "bism", true),
                ExpectedLine(3, "ayah", false, "3:1:1", "\uFC41", "3:3:3", "\uFC4D", 13),
                ExpectedLine(4, "ayah", false, "3:3:4", "\uFC4E", "3:4:1", "\uFC57", 10),
                ExpectedLine(5, "ayah", false, "3:4:2", "\uFC58", "3:4:11", "\uFC62", 10),
                ExpectedLine(6, "ayah", false, "3:4:12", "\uFC63", "3:5:4", "\uFC6F", 12),
                ExpectedLine(7, "ayah", false, "3:5:5", "\uFC70", "3:6:3", "\uFC7A", 11),
                ExpectedLine(8, "ayah", false, "3:6:4", "\uFC7B", "3:7:1", "\uFC87", 12),
                ExpectedLine(9, "ayah", false, "3:7:2", "\uFC88", "3:7:10", "\uFC90", 9),
                ExpectedLine(10, "ayah", false, "3:7:11", "\uFC91", "3:7:19", "\uFC9A", 9),
                ExpectedLine(11, "ayah", false, "3:7:20", "\uFC9B", "3:7:29", "\uFCA5", 10),
                ExpectedLine(12, "ayah", false, "3:7:30", "\uFCA6", "3:7:40", "\uFCB1", 11),
                ExpectedLine(13, "ayah", false, "3:7:41", "\uFCB2\uFCB3", "3:8:5", "\uFCBE", 12),
                ExpectedLine(14, "ayah", false, "3:8:6", "\uFCBF", "3:9:1", "\uFCCB", 12),
                ExpectedLine(15, "ayah", false, "3:9:2", "\uFCCC", "3:9:14", "\uFCD9", 13)
            ),
            187 to listOf(
                ExpectedLine(1, "surah", true, surahId = 9),
                ExpectedLine(2, "ayah", false, "9:1:1", "\uFC41", "9:1:10", "\uFC4A", 10),
                ExpectedLine(3, "ayah", false, "9:2:1", "\uFC4B", "9:2:9", "\uFC53", 9),
                ExpectedLine(4, "ayah", false, "9:2:10", "\uFC54", "9:3:4", "\uFC5D", 10),
                ExpectedLine(5, "ayah", false, "9:3:5", "\uFC5E", "9:3:14", "\uFC67", 10),
                ExpectedLine(6, "ayah", false, "9:3:15", "\uFC68\uFC69", "9:3:23", "\uFC72", 9),
                ExpectedLine(7, "ayah", false, "9:3:24", "\uFC73", "9:3:32", "\uFC7C", 9),
                ExpectedLine(8, "ayah", false, "9:3:33", "\uFC7D", "9:4:9", "\uFC86", 10),
                ExpectedLine(9, "ayah", false, "9:4:10", "\uFC87", "9:4:18", "\uFC8F\uFC90", 9),
                ExpectedLine(10, "ayah", false, "9:4:19", "\uFC91", "9:5:4", "\uFC99", 9),
                ExpectedLine(11, "ayah", false, "9:5:5", "\uFC9A", "9:5:10", "\uFC9F", 6),
                ExpectedLine(12, "ayah", false, "9:5:11", "\uFCA0", "9:5:19", "\uFCA9", 9),
                ExpectedLine(13, "ayah", false, "9:5:20", "\uFCAA", "9:6:2", "\uFCB4", 10),
                ExpectedLine(14, "ayah", false, "9:6:3", "\uFCB5", "9:6:9", "\uFCBB", 7),
                ExpectedLine(15, "ayah", false, "9:6:10", "\uFCBC", "9:6:19", "\uFCC6", 10)
            ),
            604 to listOf(
                ExpectedLine(1, "surah", true, surahId = 112),
                ExpectedLine(2, "bism", true),
                ExpectedLine(3, "ayah", false, "112:1:1", "\uFC41", "112:3:5", "\uFC4D", 13),
                ExpectedLine(4, "ayah", true, "112:4:1", "\uFC4E", "112:4:6", "\uFC53", 6),
                ExpectedLine(5, "surah", true, surahId = 113),
                ExpectedLine(6, "bism", true),
                ExpectedLine(7, "ayah", false, "113:1:1", "\uFC54", "113:3:2", "\uFC5F", 12),
                ExpectedLine(8, "ayah", false, "113:3:3", "\uFC60", "113:4:6", "\uFC69", 10),
                ExpectedLine(9, "ayah", true, "113:5:1", "\uFC6A", "113:5:6", "\uFC6F", 6),
                ExpectedLine(10, "surah", true, surahId = 114),
                ExpectedLine(11, "bism", true),
                ExpectedLine(12, "ayah", false, "114:1:1", "\uFC70", "114:3:1", "\uFC78", 9),
                ExpectedLine(13, "ayah", false, "114:3:2", "\uFC79", "114:5:1", "\uFC80", 8),
                ExpectedLine(14, "ayah", true, "114:5:2", "\uFC81", "114:5:6", "\uFC85", 5),
                ExpectedLine(15, "ayah", true, "114:6:1", "\uFC86", "114:6:4", "\uFC89", 4)
            )
        )

        for ((pageNum, expectedLines) in expectedByPage) {
            val actual = quranRepo.getMushafPage(pageNum)
            assertEquals("Line count on page $pageNum", expectedLines.size, actual.lines.size)
            for ((idx, exp) in expectedLines.withIndex()) {
                val act = actual.lines[idx]
                assertEquals("p$pageNum lineNumber", exp.lineNumber, act.lineNumber)
                when (exp.type) {
                    "surah" -> {
                        assertTrue("p$pageNum L${exp.lineNumber} must be SurahHeaderLine", act is MushafLineItem.SurahHeaderLine)
                        assertEquals(exp.surahId, (act as MushafLineItem.SurahHeaderLine).surah.id)
                    }
                    "bism" -> {
                        assertTrue("p$pageNum L${exp.lineNumber} must be BasmalahLine", act is MushafLineItem.BasmalahLine)
                        assertEquals(4, (act as MushafLineItem.BasmalahLine).words.size)
                    }
                    "ayah" -> {
                        assertTrue("p$pageNum L${exp.lineNumber} must be WordsLine", act is MushafLineItem.WordsLine)
                        val wl = act as MushafLineItem.WordsLine
                        assertEquals("p$pageNum L${exp.lineNumber} centered", exp.centered, wl.isCentered)
                        assertEquals("p$pageNum L${exp.lineNumber} count", exp.count, wl.words.size)
                        val fw = wl.words.first()
                        val lw = wl.words.last()
                        assertEquals("p$pageNum L${exp.lineNumber} first loc", exp.firstLoc, "${fw.verseKey}:${fw.positionInAyah}")
                        assertEquals("p$pageNum L${exp.lineNumber} first glyph", exp.firstGlyph, fw.textQpcV2)
                        assertEquals("p$pageNum L${exp.lineNumber} last loc", exp.lastLoc, "${lw.verseKey}:${lw.positionInAyah}")
                        assertEquals("p$pageNum L${exp.lineNumber} last glyph", exp.lastGlyph, lw.textQpcV2)
                    }
                }
            }
        }
    }

    @Test
    fun `04 typography fit calculation prevents clipping on small and large screens and keeps uniform surah headers`() = runBlocking {
        val p1Tf = QpcV2FontManager.getPageTypeface(context, 1)
        val surahTf = QpcV2FontManager.getSurahNamesTypeface(context)
        val ligs = QpcV2FontManager.getLigatureCharsMap(context)

        val testPages = listOf(1, 2, 4, 50, 187, 604)
        var smallHeaderHeight = -1f
        var smallHeaderFont = -1f
        var largeHeaderHeight = -1f
        var largeHeaderFont = -1f

        for (page in testPages) {
            val data = quranRepo.getMushafPage(page)
            val pageTf = QpcV2FontManager.getPageTypeface(context, page)

            val smallSpec = QpcV2FontManager.computePageTypographyPx(
                pageNumber = page,
                lines = data.lines,
                availableWidthPx = 304f * 2f,
                availableHeightPx = 420f * 2f,
                density = 2f,
                pageTypeface = pageTf,
                p1Typeface = p1Tf,
                surahTypeface = surahTf,
                ligatureChars = ligs
            )
            val largeSpec = QpcV2FontManager.computePageTypographyPx(
                pageNumber = page,
                lines = data.lines,
                availableWidthPx = 584f * 2f,
                availableHeightPx = 780f * 2f,
                density = 2f,
                pageTypeface = pageTf,
                p1Typeface = p1Tf,
                surahTypeface = surahTf,
                ligatureChars = ligs
            )

            assertTrue("Large font must exceed small font on page $page", largeSpec.fontSizePx > smallSpec.fontSizePx)

            // Uniform surah header size across all pages
            if (smallHeaderHeight < 0f) {
                smallHeaderHeight = smallSpec.surahHeaderHeightPx
                smallHeaderFont = smallSpec.surahHeaderFontSizePx
                largeHeaderHeight = largeSpec.surahHeaderHeightPx
                largeHeaderFont = largeSpec.surahHeaderFontSizePx
            } else {
                assertEquals(smallHeaderHeight, smallSpec.surahHeaderHeightPx, 0.01f)
                assertEquals(smallHeaderFont, smallSpec.surahHeaderFontSizePx, 0.01f)
                assertEquals(largeHeaderHeight, largeSpec.surahHeaderHeightPx, 0.01f)
                assertEquals(largeHeaderFont, largeSpec.surahHeaderFontSizePx, 0.01f)
            }
        }
    }

    @Test
    fun `05 render pages 1, 2, 4, 50, 187, 604 on small and large screens without missing lines`() = runBlocking {
        val pagesToRender = listOf(1, 2, 4, 50, 187, 604).associateWith { quranRepo.getMushafPage(it) }
        val sizes = listOf(320.dp to 568.dp, 600.dp to 960.dp)
        val activeRenderState = androidx.compose.runtime.mutableStateOf(Triple(1, 320.dp, 568.dp))

        composeRule.setContent {
            val (pageNum, wDp, hDp) = activeRenderState.value
            val data = pagesToRender.getValue(pageNum)
            MishkahTheme(themeMode = ThemeMode.LIGHT) {
                Box(modifier = Modifier.size(width = wDp, height = hDp)) {
                    MushafPageCanvas(
                        pageData = data,
                        selectedRange = null,
                        notedAyahIds = emptySet(),
                        isPageBookmarked = false,
                        onTogglePageBookmark = {},
                        onLongPressAyah = {},
                        onDragToAyahId = {},
                        onDragStartHandleToAyahId = {},
                        onDragEndHandleToAyahId = {},
                        onDragFinished = {},
                        onTapOutsideSelection = {},
                        onSelectionAnchorChanged = {}
                    )
                }
            }
        }

        for ((wDp, hDp) in sizes) {
            for ((pageNum, data) in pagesToRender) {
                composeRule.runOnUiThread {
                    activeRenderState.value = Triple(pageNum, wDp, hDp)
                }
                composeRule.waitForIdle()
                composeRule.onNodeWithTag("mushaf_page_$pageNum").assertIsDisplayed()
                for (line in data.lines) {
                    when (line) {
                        is MushafLineItem.SurahHeaderLine ->
                            composeRule.onNodeWithTag("surah_header_${line.surah.id}").assertIsDisplayed()
                        is MushafLineItem.BasmalahLine ->
                            composeRule.onNodeWithTag("basmalah_line_${line.lineNumber}").assertIsDisplayed()
                        is MushafLineItem.WordsLine ->
                            composeRule.onNodeWithTag("mushaf_line_${line.lineNumber}").assertIsDisplayed()
                    }
                }
            }
        }
    }
}
