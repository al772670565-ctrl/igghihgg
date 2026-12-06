package com.example.ui.recitation

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.user.RecitationModelEntity
import com.example.domain.model.Surah
import com.example.domain.model.toArabicIndicDigits
import com.example.recitation.RecitationWordStatus
import com.example.recitation.TajweedCapabilityState
import com.example.ui.theme.LocalMishkahColors
import com.example.ui.theme.UthmaniQuranFamily
import java.util.Locale

@Composable
fun RecitationScreen(
    viewModel: RecitationViewModel,
    initialSurahId: Int? = null,
    initialStartAyah: Int = 1,
    onBackToMushafPage: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalMishkahColors.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val surahs by viewModel.allSurahs.collectAsStateWithLifecycle()
    val models by viewModel.modelStates.collectAsStateWithLifecycle()
    val model = models.firstOrNull()

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            viewModel.startRecitation()
        }
    }

    LaunchedEffect(initialSurahId, initialStartAyah) {
        if (initialSurahId != null) {
            viewModel.selectSurahAndRange(initialSurahId, initialStartAyah, null)
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxSize()
            .background(colors.pageBackground)
            .testTag("recitation_screen")
    ) {
        item {
            Text(
                text = "التسميع المحلي دون إنترنت",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.mushafText
            )
        }

        // Model Readiness Banner (Section 9)
        item {
            ModelStatusCard(
                model = model,
                onDownload = viewModel::downloadOrResumeModel,
                onVerify = viewModel::verifyModelIntegrity
            )
        }

        if (state.statusMessage != null) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surahBannerBg)
                        .padding(12.dp)
                ) {
                    Icon(Icons.Outlined.Info, contentDescription = null, tint = colors.accentGreen)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = state.statusMessage ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.mushafText
                    )
                }
            }
        }

        when (state.phase) {
            RecitationPhase.SETUP -> {
                item {
                    RecitationSetupCard(
                        surahs = surahs,
                        selectedSurah = state.selectedSurah,
                        startAyah = state.startAyahNumber,
                        endAyah = state.endAyahNumber,
                        hideTextMode = state.hideTextMode,
                        modelReady = model?.status == "READY",
                        onSelectSurah = { s -> viewModel.selectSurahAndRange(s.id, 1, minOf(s.versesCount, 7)) },
                        onChangeRange = viewModel::updateAyahRange,
                        onToggleHideText = viewModel::toggleHideTextMode,
                        onStartClick = {
                            if (hasMicPermission) {
                                viewModel.startRecitation()
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    )
                }
            }

            RecitationPhase.LISTENING, RecitationPhase.PAUSED -> {
                item {
                    LiveRecitationControlsCard(
                        isListening = state.phase == RecitationPhase.LISTENING,
                        isSpeechNow = state.isSpeechActiveNow,
                        energy = state.currentSpeechEnergy,
                        hideTextMode = state.hideTextMode,
                        silenceWarning = state.silencePauseWarning,
                        onToggleHideText = viewModel::toggleHideTextMode,
                        onPauseOrResume = {
                            if (state.phase == RecitationPhase.LISTENING) viewModel.pauseRecitation()
                            else viewModel.resumeRecitation()
                        },
                        onRetryAyah = viewModel::retryCurrentAyah,
                        onFinish = viewModel::stopAndFinishRecitation
                    )
                }

                // Error Correction Card if an error occurred
                val latestErr = state.latestError
                if (latestErr != null) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0x22C62828))
                                .border(1.dp, Color(0x66C62828), RoundedCornerShape(16.dp))
                                .padding(14.dp)
                                .testTag("recitation_error_card")
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = Color(0xFFC62828))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${latestErr.errorType.labelArabic} — آية ${latestErr.ayahNumber.toArabicIndicDigits()}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.mushafText
                                )
                            }
                            if (latestErr.expectedWord.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "المتوقع: ${latestErr.expectedWord}",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.mushafText
                                )
                            }
                            if (latestErr.recognizedWord.isNotBlank()) {
                                Text(
                                    text = "المسموع: ${latestErr.recognizedWord}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.mutedText
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = viewModel::retryCurrentAyah) {
                                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("إعادة المحاولة")
                                }
                                OutlinedButton(onClick = { viewModel.playCorrectAyahAudio(latestErr.ayahId) }) {
                                    Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("استمع للصحيح")
                                }
                            }
                        }
                    }
                }

                // Word-by-word Colored Flow Grid
                item {
                    RecitationWordFlowPanel(
                        summary = state.alignmentSummary,
                        hideText = state.hideTextMode
                    )
                }
            }

            RecitationPhase.REPORT -> {
                val summary = state.alignmentSummary
                if (summary != null) {
                    item {
                        RecitationReportCard(
                            surahName = state.selectedSurah?.nameArabic ?: "",
                            startAyah = state.startAyahNumber,
                            endAyah = state.endAyahNumber,
                            summary = summary,
                            durationMs = state.sessionDurationMs,
                            onListenAyah = viewModel::playCorrectAyahAudio,
                            onReciteAgain = {
                                if (hasMicPermission) viewModel.startRecitation()
                                else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            onBackToSetup = viewModel::backToSetup
                        )
                    }
                    if (summary.errors.isNotEmpty()) {
                        items(summary.errors) { err ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.secondarySurface)
                                    .padding(12.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${err.errorType.labelArabic} (آية ${err.ayahNumber.toArabicIndicDigits()})",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color(0xFFC62828)
                                    )
                                    if (err.expectedWord.isNotBlank()) {
                                        Text(
                                            text = "الكلمة: ${err.expectedWord}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.mushafText
                                        )
                                    }
                                }
                                OutlinedButton(onClick = { viewModel.playCorrectAyahAudio(err.ayahId) }) {
                                    Text("استمع")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section 8 — Separate Honest Tajweed Architecture Notice
        item {
            val tajweed = state.tajweedCapability
            if (tajweed is TajweedCapabilityState.Unavailable) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.secondarySurface)
                        .padding(14.dp)
                        .testTag("tajweed_capability_notice")
                ) {
                    Text(
                        text = tajweed.titleArabic,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.mushafText
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = tajweed.explanationArabic,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.mutedText
                    )
                }
            }
        }
    }
}

@Composable
private fun ModelStatusCard(
    model: RecitationModelEntity?,
    onDownload: () -> Unit,
    onVerify: () -> Unit
) {
    val colors = LocalMishkahColors.current
    val status = model?.status ?: "NOT_DOWNLOADED"
    val isReady = status == "READY"
    val isDownloading = status == "DOWNLOADING" || status == "VERIFYING" || status == "SCHEDULED"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (isReady) colors.surahBannerBg else colors.secondarySurface)
            .border(1.dp, if (isReady) colors.surahBannerBorder else colors.divider, RoundedCornerShape(16.dp))
            .padding(14.dp)
            .testTag("recitation_model_status_card")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "نموذج التعرف القرآني المحلي",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.mushafText
                )
                val statusText = when (status) {
                    "READY" -> "جاهز للعمل دون إنترنت (٣٤.٤ م.ب)"
                    "DOWNLOADING" -> {
                        val mbDone = (model?.downloadedBytes ?: 0L) / (1024f * 1024f)
                        val mbTotal = (model?.expectedSizeBytes ?: 36_081_762L) / (1024f * 1024f)
                        String.format(Locale("ar"), "جاري التنزيل %.1f / %.1f م.ب", mbDone, mbTotal)
                    }
                    "VERIFYING" -> "جاري التحقق من سلامة الملف (SHA-256)…"
                    "SCHEDULED" -> "مجدول للتنزيل في الخلفية…"
                    "FAILED" -> model?.errorMessage ?: "تعذر التنزيل"
                    else -> "غير منزّل بعد — يتطلب ٣٤.٤ م.ب لمرة واحدة"
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isReady) colors.accentGreen else colors.mutedText
                )
            }
            if (isReady) {
                Icon(Icons.Outlined.CheckCircle, contentDescription = "جاهز", tint = colors.accentGreen)
            } else if (!isDownloading) {
                Button(
                    onClick = onDownload,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentGreen),
                    modifier = Modifier.testTag("recitation_download_model_btn")
                ) {
                    Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("تنزيل")
                }
            }
        }

        if (isDownloading && model != null && model.expectedSizeBytes > 0L) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { (model.downloadedBytes.toFloat() / model.expectedSizeBytes.toFloat()).coerceIn(0f, 1f) },
                color = colors.accentGreen,
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
            )
        }

        if (isReady) {
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onVerify, modifier = Modifier.testTag("recitation_verify_model_btn")) {
                    Text("التحقق من السلامة")
                }
            }
        }
    }
}

@Composable
private fun RecitationSetupCard(
    surahs: List<Surah>,
    selectedSurah: Surah?,
    startAyah: Int,
    endAyah: Int,
    hideTextMode: Boolean,
    modelReady: Boolean,
    onSelectSurah: (Surah) -> Unit,
    onChangeRange: (Int, Int) -> Unit,
    onToggleHideText: (Boolean) -> Unit,
    onStartClick: () -> Unit
) {
    val colors = LocalMishkahColors.current
    var showSurahMenu by remember { mutableStateOf(false) }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.secondarySurface)
            .padding(16.dp)
    ) {
        Text("إعداد جلسة التسميع", style = MaterialTheme.typography.titleMedium, color = colors.mushafText)

        Box {
            OutlinedButton(
                onClick = { showSurahMenu = true },
                modifier = Modifier.fillMaxWidth().testTag("recitation_surah_picker")
            ) {
                Text("السورة: ${selectedSurah?.nameArabic ?: "الفاتحة"}")
            }
            DropdownMenu(
                expanded = showSurahMenu,
                onDismissRequest = { showSurahMenu = false }
            ) {
                surahs.forEach { surah ->
                    DropdownMenuItem(
                        text = { Text("${surah.id.toArabicIndicDigits()} - سورة ${surah.nameArabic}") },
                        onClick = {
                            onSelectSurah(surah)
                            showSurahMenu = false
                        }
                    )
                }
            }
        }

        val maxVerses = selectedSurah?.versesCount ?: 7
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            AyahStepper(
                label = "من آية",
                value = startAyah,
                onMinus = { onChangeRange((startAyah - 1).coerceAtLeast(1), endAyah) },
                onPlus = { onChangeRange((startAyah + 1).coerceAtMost(maxVerses), maxOf(endAyah, startAyah + 1).coerceAtMost(maxVerses)) }
            )
            AyahStepper(
                label = "إلى آية",
                value = endAyah,
                onMinus = { onChangeRange(startAyah, (endAyah - 1).coerceAtLeast(startAyah)) },
                onPlus = { onChangeRange(startAyah, (endAyah + 1).coerceAtMost(maxVerses)) }
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (hideTextMode) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    contentDescription = null,
                    tint = colors.accentGreen
                )
                Spacer(Modifier.width(8.dp))
                Text("إخفاء النص (اختبار غيبي)", style = MaterialTheme.typography.bodyLarge, color = colors.mushafText)
            }
            Switch(checked = hideTextMode, onCheckedChange = onToggleHideText)
        }

        Button(
            onClick = onStartClick,
            enabled = modelReady,
            colors = ButtonDefaults.buttonColors(containerColor = colors.accentGreen),
            modifier = Modifier.fillMaxWidth().testTag("recitation_start_btn")
        ) {
            Icon(Icons.Outlined.Mic, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (modelReady) "بدء التسميع المباشر" else "يلزم تنزيل النموذج المحلي أولًا")
        }
    }
}

@Composable
private fun AyahStepper(
    label: String,
    value: Int,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    val colors = LocalMishkahColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = colors.mutedText)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = false, onClick = onMinus, label = { Text("-") })
            Text(value.toArabicIndicDigits(), style = MaterialTheme.typography.titleMedium, color = colors.mushafText)
            FilterChip(selected = false, onClick = onPlus, label = { Text("+") })
        }
    }
}

@Composable
private fun LiveRecitationControlsCard(
    isListening: Boolean,
    isSpeechNow: Boolean,
    energy: Float,
    hideTextMode: Boolean,
    silenceWarning: String?,
    onToggleHideText: (Boolean) -> Unit,
    onPauseOrResume: () -> Unit,
    onRetryAyah: () -> Unit,
    onFinish: () -> Unit
) {
    val colors = LocalMishkahColors.current
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.secondarySurface)
            .padding(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(if (isSpeechNow) colors.accentGreen else if (isListening) Color(0xFFE68A00) else colors.mutedText)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when {
                        !isListening -> "متوقف مؤقتًا"
                        isSpeechNow -> "جاري التقاط التلاوة…"
                        else -> "بانتظار صوت القارئ…"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.mushafText
                )
            }
            OutlinedButton(onClick = { onToggleHideText(!hideTextMode) }) {
                Text(if (hideTextMode) "إظهار النص" else "إخفاء النص")
            }
        }

        LinearProgressIndicator(
            progress = { (energy * 6f).coerceIn(0f, 1f) },
            color = colors.accentGreen,
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
        )

        if (silenceWarning != null) {
            Text(
                text = silenceWarning,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFD97706)
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedButton(
                onClick = onPauseOrResume,
                modifier = Modifier.weight(1f).testTag("recitation_pause_btn")
            ) {
                Icon(if (isListening) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isListening) "إيقاف مؤقت" else "استئناف")
            }
            OutlinedButton(
                onClick = onRetryAyah,
                modifier = Modifier.weight(1f).testTag("recitation_retry_ayah_btn")
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("إعادة الآية")
            }
            Button(
                onClick = onFinish,
                colors = ButtonDefaults.buttonColors(containerColor = colors.accentGreen),
                modifier = Modifier.weight(1f).testTag("recitation_stop_btn")
            ) {
                Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("إنهاء")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecitationWordFlowPanel(
    summary: com.example.recitation.RecitationAlignmentSummary?,
    hideText: Boolean
) {
    val colors = LocalMishkahColors.current
    if (summary == null) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.secondarySurface)
            .padding(14.dp)
            .testTag("recitation_word_flow")
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
        ) {
            LegendDot(color = Color(0xFF2E7D32), label = "صحيح")
            LegendDot(color = Color(0xFFC62828), label = "خطأ مؤكد")
            LegendDot(color = Color(0xFFD97706), label = "غير واضح")
            LegendDot(color = colors.mutedText, label = "لم يُقرأ")
        }
        HorizontalDivider(color = colors.divider)
        Spacer(Modifier.height(10.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            summary.wordResults.forEach { res ->
                val bg = when (res.status) {
                    RecitationWordStatus.VERIFIED_GREEN -> Color(0x242E7D32)
                    RecitationWordStatus.CONFIRMED_ERROR_RED -> Color(0x28C62828)
                    RecitationWordStatus.UNCERTAIN_ORANGE -> Color(0x28D97706)
                    RecitationWordStatus.PENDING_GRAY -> colors.pageBackground
                }
                val fg = when (res.status) {
                    RecitationWordStatus.VERIFIED_GREEN -> Color(0xFF2E7D32)
                    RecitationWordStatus.CONFIRMED_ERROR_RED -> Color(0xFFC62828)
                    RecitationWordStatus.UNCERTAIN_ORANGE -> Color(0xFFD97706)
                    RecitationWordStatus.PENDING_GRAY -> colors.mutedText
                }
                val displayText = if (hideText && res.status == RecitationWordStatus.PENDING_GRAY) {
                    "•••"
                } else {
                    res.expectedWord.displayTextUthmani
                }
                Text(
                    text = displayText,
                    fontFamily = UthmaniQuranFamily,
                    fontSize = 21.sp,
                    color = fg,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(bg)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(4.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = LocalMishkahColors.current.mutedText)
    }
}

@Composable
private fun RecitationReportCard(
    surahName: String,
    startAyah: Int,
    endAyah: Int,
    summary: com.example.recitation.RecitationAlignmentSummary,
    durationMs: Long,
    onListenAyah: (Int) -> Unit,
    onReciteAgain: () -> Unit,
    onBackToSetup: () -> Unit
) {
    val colors = LocalMishkahColors.current
    val pctText = String.format(Locale("ar"), "%.1f%%", summary.accuracyPercent)
    val sec = (durationMs / 1000L).coerceAtLeast(1L)

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.secondarySurface)
            .padding(16.dp)
            .testTag("recitation_report_card")
    ) {
        Text(
            text = "تقرير التسميع — سورة $surahName (${startAyah.toArabicIndicDigits()} - ${endAyah.toArabicIndicDigits()})",
            style = MaterialTheme.typography.titleLarge,
            color = colors.mushafText
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "التقييم: ${summary.evaluationVerdict}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.accentGreen
            )
            Text(
                text = "الدقة: $pctText • ${sec.toInt().toArabicIndicDigits()} ث",
                style = MaterialTheme.typography.labelLarge,
                color = colors.mushafText
            )
        }
        HorizontalDivider(color = colors.divider)
        Text(
            text = "الكلمات الصحيحة: ${summary.verifiedCount.toArabicIndicDigits()} | الأخطاء: ${summary.errorCount.toArabicIndicDigits()} | غير واضحة: ${summary.uncertainCount.toArabicIndicDigits()}",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.mushafText
        )
        Text(
            text = "حذف: ${summary.omissionCount.toArabicIndicDigits()} • تبديل: ${summary.substitutionCount.toArabicIndicDigits()} • زيادة: ${summary.additionCount.toArabicIndicDigits()} • تكرار: ${summary.repetitionCount.toArabicIndicDigits()} • ترتيب: ${summary.orderErrorCount.toArabicIndicDigits()} • توقفات: ${summary.pauseCount.toArabicIndicDigits()}",
            style = MaterialTheme.typography.bodySmall,
            color = colors.mutedText
        )

        if (summary.recommendations.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text("توصيات المراجعة:", style = MaterialTheme.typography.titleSmall, color = colors.accentGreen)
            summary.recommendations.forEach { rec ->
                Text("• $rec", style = MaterialTheme.typography.bodyMedium, color = colors.mushafText)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = onReciteAgain,
                colors = ButtonDefaults.buttonColors(containerColor = colors.accentGreen),
                modifier = Modifier.weight(1f)
            ) {
                Text("إعادة التسميع")
            }
            OutlinedButton(onClick = onBackToSetup, modifier = Modifier.weight(1f)) {
                Text("تغيير المقطع")
            }
        }
    }
}
