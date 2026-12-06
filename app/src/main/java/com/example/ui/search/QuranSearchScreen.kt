package com.example.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.QuranRepository
import com.example.domain.model.AyahSearchResult
import com.example.domain.model.toArabicIndicDigits
import com.example.ui.theme.LocalMishkahColors
import com.example.ui.theme.UthmaniQuranFamily
import kotlinx.coroutines.delay

@Composable
fun QuranSearchScreen(
    quranRepository: QuranRepository,
    onResultClick: (pageNumber: Int, ayahId: Int) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val colors = LocalMishkahColors.current
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<AyahSearchResult>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) {
            results = emptyList()
            isSearching = false
            return@LaunchedEffect
        }
        isSearching = true
        delay(180)
        results = quranRepository.searchQuran(q)
        isSearching = false
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.pageBackground)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("quran_search_screen")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("search_back_btn")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "رجوع", tint = colors.mushafText)
            }
            Text(
                text = "البحث المحلي في القرآن الكريم",
                style = MaterialTheme.typography.titleLarge,
                color = colors.mushafText
            )
        }

        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = "بحث") },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Outlined.Clear, contentDescription = "مسح")
                    }
                }
            },
            placeholder = { Text("ابحث بكلمة أو عبارة (بالتشكيل أو بدونه أو بالرسم العثماني)…") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("quran_search_input")
        )

        Spacer(Modifier.height(10.dp))

        when {
            isSearching -> {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    CircularProgressIndicator(color = colors.accentGreen)
                }
            }
            query.trim().length < 2 -> {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.mutedText, modifier = Modifier.size(44.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "اكتب كلمتين أو حرفين على الأقل للبحث الفوري دون إنترنت",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.mutedText
                        )
                    }
                }
            }
            results.isEmpty() -> {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Text(
                        text = "لم يُعثر على نتائج مطابقة لـ «$query»",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.mutedText
                    )
                }
            }
            else -> {
                Text(
                    text = "النتائج (${results.size.toArabicIndicDigits()})",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.accentGreen
                )
                Spacer(Modifier.height(6.dp))
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(results, key = { it.ayah.id }) { res ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.secondarySurface)
                                .clickable { onResultClick(res.ayah.pageNumber, res.ayah.id) }
                                .padding(14.dp)
                                .testTag("search_result_${res.ayah.id}")
                        ) {
                            Text(
                                text = "سورة ${res.surahName} • الآية ${res.ayah.ayahNumber.toArabicIndicDigits()} • ص ${res.ayah.pageNumber.toArabicIndicDigits()}",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.accentGreen
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "${res.ayah.textUthmani} ﴿${res.ayah.ayahNumber.toArabicIndicDigits()}﴾",
                                style = TextStyle(
                                    fontFamily = UthmaniQuranFamily,
                                    fontSize = 19.sp,
                                    lineHeight = 32.sp,
                                    color = colors.mushafText
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}
