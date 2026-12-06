package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.AppContainer
import com.example.R
import com.example.data.preferences.UserPreferences
import com.example.domain.model.ReciterCatalog
import com.example.domain.model.ThemeMode
import com.example.domain.model.toArabicIndicDigits
import com.example.ui.theme.LocalMishkahColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@Composable
fun SettingsScreen(
    container: AppContainer,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalMishkahColors.current
    val prefs by container.userPreferencesRepository.preferencesFlow
        .collectAsStateWithLifecycle(initialValue = UserPreferences())
    val models by container.userDatabase.downloadMetadataDao().observeRecitationModels()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val surahDownloads by container.userDatabase.downloadMetadataDao().observeSurahDownloads()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()

    var statusBanner by remember { mutableStateOf<String?>(null) }
    var storageTrigger by remember { mutableLongStateOf(0L) }

    val storageStats by produceState(initialValue = 0L to 0L, key1 = storageTrigger, key2 = models) {
        value = withContext(Dispatchers.IO) {
            val audioDir = File(context.filesDir, "audio_cache")
            val audioBytes = audioDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            val modelBytes = container.recitationModelPlanManager.modelDirectory()
                .walkTopDown().filter { it.isFile }.sumOf { it.length() }
            audioBytes to modelBytes
        }
    }

    val tafsirSources by produceState(initialValue = emptyList<com.example.domain.model.TafsirSource>()) {
        value = container.quranRepository.getTafsirSources()
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxSize()
            .background(colors.pageBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("settings_screen")
    ) {
        Text(
            text = stringResource(R.string.nav_settings),
            style = MaterialTheme.typography.headlineMedium,
            color = colors.mushafText
        )

        if (statusBanner != null) {
            Text(
                text = statusBanner ?: "",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.accentGreen,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surahBannerBg)
                    .padding(12.dp)
            )
        }

        // 1. إعدادات المصحف
        SettingsSectionCard(title = "١. إعدادات المصحف") {
            SettingsSwitchRow(
                label = "إبقاء الشاشة مضاءة أثناء القراءة",
                checked = prefs.keepScreenOn,
                onCheckedChange = { v -> scope.launch { container.userPreferencesRepository.setKeepScreenOn(v) } }
            )
            SettingsSwitchRow(
                label = "إظهار مؤشر الملاحظات على السطور",
                checked = prefs.showReadingIndicators,
                onCheckedChange = { v -> scope.launch { container.userPreferencesRepository.setShowReadingIndicators(v) } }
            )
            Text(
                text = "آخر موضع محفوظ: صفحة ${prefs.lastPage.toArabicIndicDigits()} • آية ${prefs.lastAyahNumber.toArabicIndicDigits()}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.mutedText
            )
        }

        // 2. إعدادات القراءة والتفسير
        SettingsSectionCard(title = "٢. إعدادات القراءة") {
            SettingsSwitchRow(
                label = "الانتقال التلقائي للآية التالية عند الاستماع",
                checked = prefs.continuousAutoAdvanceAudio,
                onCheckedChange = { v -> scope.launch { container.userPreferencesRepository.setContinuousAutoAdvanceAudio(v) } }
            )
            if (tafsirSources.isNotEmpty()) {
                Text("كتاب التفسير الافتراضي:", style = MaterialTheme.typography.labelLarge, color = colors.mushafText)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    tafsirSources.forEach { src ->
                        FilterChip(
                            selected = prefs.selectedTafsirId == src.id,
                            onClick = { scope.launch { container.userPreferencesRepository.setSelectedTafsirId(src.id) } },
                            label = { Text(src.nameArabic) }
                        )
                    }
                }
            }
        }

        // 3. إعدادات التسميع ونموذج التعرف المحلي
        SettingsSectionCard(title = "٣. إعدادات التسميع") {
            val secVal = prefs.silenceTimeoutMs / 1000f
            Text(
                text = "مهلة الصمت قبل التنبيه للتوقف: ${String.format(Locale("ar"), "%.1f", secVal)} ث",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mushafText
            )
            Slider(
                value = prefs.silenceTimeoutMs.toFloat(),
                onValueChange = { v -> scope.launch { container.userPreferencesRepository.setSilenceTimeoutMs(v.toInt()) } },
                valueRange = 1500f..6500f
            )
            Text(
                text = "حساسية التقاط الصوت (VAD): ${(prefs.vadSensitivity * 100).toInt().toArabicIndicDigits()}%",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mushafText
            )
            Slider(
                value = prefs.vadSensitivity,
                onValueChange = { v -> scope.launch { container.userPreferencesRepository.setVadSensitivity(v) } },
                valueRange = 0.2f..0.9f
            )
            SettingsSwitchRow(
                label = "إخفاء النص افتراضيًا عند بدء التسميع",
                checked = prefs.recitationHideTextByDefault,
                onCheckedChange = { v -> scope.launch { container.userPreferencesRepository.setRecitationHideText(v) } }
            )
            SettingsSwitchRow(
                label = "تنزيل النموذج عبر Wi-Fi فقط",
                checked = prefs.modelDownloadWifiOnly,
                onCheckedChange = { v -> scope.launch { container.userPreferencesRepository.setModelDownloadWifiOnly(v) } }
            )
            SettingsSwitchRow(
                label = "التنزيل التلقائي للنموذج عند التثبيت",
                checked = prefs.autoDownloadModelOnInstall,
                onCheckedChange = { v -> scope.launch { container.userPreferencesRepository.setAutoDownloadModelOnInstall(v) } }
            )
            HorizontalDivider(color = colors.divider)
            val model = models.firstOrNull()
            val statusLabel = when (model?.status) {
                "READY" -> "جاهز محليًا (${if (model.selfTestPassed) "اجتاز الاختبار الذاتي" else "SHA-256 موثّق"})"
                "DOWNLOADING" -> "جاري التنزيل…"
                "SCHEDULED" -> "مجدول في الخلفية"
                "FAILED" -> model?.errorMessage ?: "تعذر التنزيل"
                else -> "غير منزّل بعد"
            }
            Text("حالة النموذج المحلي: $statusLabel", style = MaterialTheme.typography.labelLarge, color = colors.accentGreen)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        container.recitationModelPlanManager.scheduleDownload(prefs.modelDownloadWifiOnly, replaceExisting = true)
                        statusBanner = "تم جدولة تنزيل النموذج المحلي في الخلفية"
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentGreen),
                    modifier = Modifier.weight(1f).testTag("settings_download_model_btn")
                ) {
                    Text(if (model?.status == "READY") "إعادة التنزيل" else "تنزيل النموذج")
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val (_, msg) = container.recitationModelPlanManager.verifyLocalModelIntegrity()
                            statusBanner = msg
                        }
                    },
                    modifier = Modifier.weight(1f).testTag("settings_verify_model_btn")
                ) {
                    Text("التحقق من السلامة")
                }
            }
        }

        // 4. إعدادات الصوتيات
        SettingsSectionCard(title = "٤. إعدادات الصوتيات") {
            Text("القارئ المعتمد:", style = MaterialTheme.typography.labelLarge, color = colors.mushafText)
            ReciterCatalog.reciters.forEach { reciter ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            scope.launch { container.userPreferencesRepository.setSelectedReciterId(reciter.id) }
                        }
                        .padding(vertical = 4.dp)
                ) {
                    RadioButton(
                        selected = prefs.selectedReciterId == reciter.id,
                        onClick = { scope.launch { container.userPreferencesRepository.setSelectedReciterId(reciter.id) } }
                    )
                    Column {
                        Text(reciter.nameArabic, style = MaterialTheme.typography.bodyLarge, color = colors.mushafText)
                        Text(reciter.styleArabic, style = MaterialTheme.typography.labelMedium, color = colors.mutedText)
                    }
                }
            }
            Text(
                text = "سرعة التلاوة: ${prefs.playbackSpeed}x",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mushafText
            )
            Slider(
                value = prefs.playbackSpeed,
                onValueChange = { container.audioManager.setPlaybackSpeed(it) },
                valueRange = 0.5f..2.0f
            )
            Text(
                text = "مستوى الصوت: ${(prefs.audioVolume * 100).toInt().toArabicIndicDigits()}%",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mushafText
            )
            Slider(
                value = prefs.audioVolume,
                onValueChange = { container.audioManager.setVolume(it) },
                valueRange = 0.1f..1.0f
            )
            Text(
                text = "السور المحملة محليًا: ${surahDownloads.count { it.status == "READY" }.toArabicIndicDigits()} سورة",
                style = MaterialTheme.typography.bodySmall,
                color = colors.mutedText
            )
        }

        // 5. إعدادات الحفظ
        SettingsSectionCard(title = "٥. إعدادات الحفظ") {
            Text(
                text = "الهدف اليومي للحفظ: ${prefs.dailyMemorizationTarget.toArabicIndicDigits()} آيات",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mushafText
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(3, 5, 10, 15).forEach { target ->
                    FilterChip(
                        selected = prefs.dailyMemorizationTarget == target,
                        onClick = { scope.launch { container.userPreferencesRepository.setDailyMemorizationTarget(target) } },
                        label = { Text("${target.toArabicIndicDigits()} آيات") }
                    )
                }
            }
        }

        // 6. إعدادات المظهر
        SettingsSectionCard(title = "٦. ${stringResource(R.string.theme_section_title)}") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilterChip(
                    selected = prefs.themeMode == ThemeMode.LIGHT,
                    onClick = { scope.launch { container.userPreferencesRepository.setThemeMode(ThemeMode.LIGHT) } },
                    label = { Text(stringResource(R.string.theme_light)) },
                    modifier = Modifier.weight(1f).testTag("theme_btn_light")
                )
                FilterChip(
                    selected = prefs.themeMode == ThemeMode.DARK,
                    onClick = { scope.launch { container.userPreferencesRepository.setThemeMode(ThemeMode.DARK) } },
                    label = { Text(stringResource(R.string.theme_dark)) },
                    modifier = Modifier.weight(1f).testTag("theme_btn_dark")
                )
                FilterChip(
                    selected = prefs.themeMode == ThemeMode.SYSTEM,
                    onClick = { scope.launch { container.userPreferencesRepository.setThemeMode(ThemeMode.SYSTEM) } },
                    label = { Text(stringResource(R.string.theme_system)) },
                    modifier = Modifier.weight(1f).testTag("theme_btn_system")
                )
            }
        }

        // 7. إدارة البيانات
        SettingsSectionCard(title = "٧. إدارة البيانات") {
            Text(
                text = "يمكنك مسح بيانات المستخدم فقط مع بقاء المصحف والتفسير سليمين بالكامل.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.mutedText
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            container.recitationRepository.clearHistory()
                            statusBanner = "تم مسح سجل جلسات التسميع"
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("مسح سجل التسميع") }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            container.userPreferencesRepository.resetAllPreferences()
                            statusBanner = "تمت إعادة تعيين الإعدادات"
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("إعادة التفضيلات") }
            }
        }

        // 8. إدارة التخزين
        SettingsSectionCard(title = "٨. إدارة التخزين") {
            val audioMb = storageStats.first / (1024f * 1024f)
            val modelMb = storageStats.second / (1024f * 1024f)
            Text(
                text = String.format(Locale("ar"), "ذاكرة الصوتيات: %.1f م.ب • نموذج التسميع: %.1f م.ب", audioMb, modelMb),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mushafText
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        scope.launch(Dispatchers.IO) {
                            File(context.filesDir, "audio_cache").deleteRecursively()
                            container.userDatabase.downloadMetadataDao().clearAllAudioCache()
                            container.userDatabase.downloadMetadataDao().clearAllSurahDownloads()
                            storageTrigger++
                            statusBanner = "تم تنظيف ذاكرة الصوتيات المحلية"
                        }
                    },
                    modifier = Modifier.weight(1f).testTag("clear_audio_cache_btn")
                ) { Text("حذف الصوتيات") }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            container.recitationModelPlanManager.deleteModel()
                            storageTrigger++
                            statusBanner = "تم حذف ملف النموذج الصوتي"
                        }
                    },
                    modifier = Modifier.weight(1f).testTag("delete_asr_model_btn")
                ) { Text("حذف النموذج", color = Color(0xFFC62828)) }
            }
        }

        // 9. حول التطبيق
        SettingsSectionCard(title = "٩. حول التطبيق") {
            Text(
                text = "تطبيق مشكاة للقرآن الكريم — الإصدار 1.0 (Offline-First)",
                style = MaterialTheme.typography.titleSmall,
                color = colors.mushafText
            )
            Text(
                text = "المصادر المعتمدة:\n" +
                    "• تخطيط المصحف الشريف والخط العثماني: مجمع الملك فهد لطباعة المصحف الشريف / KFGQPC (٦٠٤ صفحات، ١٥ سطرًا).\n" +
                    "• التفسير الميسر وتفسير السعدي (quran.com / tafsir.net).\n" +
                    "• معاني الكلمات: كتاب السراج في بيان غريب القرآن للدكتور محمد الخضيري.\n" +
                    "• التسميع المحلي دون إنترنت: Abdou/quran-asr-small (MIT) عبر Sherpa-ONNX (Apache-2.0).",
                style = MaterialTheme.typography.bodySmall,
                color = colors.mutedText
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalMishkahColors.current
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.secondarySurface)
            .padding(16.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.accentGreen
        )
        content()
    }
}

@Composable
private fun SettingsSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalMishkahColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.mushafText,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
