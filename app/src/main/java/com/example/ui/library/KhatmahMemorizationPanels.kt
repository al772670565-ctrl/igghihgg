package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.AppContainer
import com.example.domain.model.toArabicIndicDigits
import com.example.ui.theme.LocalMishkahColors
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun MemorizationPanel(
    container: AppContainer,
    onOpenMushaf: (page: Int, startAyahId: Int, endAyahId: Int) -> Unit,
    onStartRecitation: (surahId: Int, startAyah: Int, endAyah: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMishkahColors.current
    val items by container.memorizationRepository.observeAllItems().collectAsStateWithLifecycle(initialValue = emptyList())
    val plans by container.memorizationRepository.observeAllPlans().collectAsStateWithLifecycle(initialValue = emptyList())
    val surahs by container.quranRepository.observeAllSurahs().collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()

    var showAddPlanDialog by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxSize().testTag("memorization_panel")
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("خطط الحفظ والمراجعة", style = MaterialTheme.typography.titleMedium, color = colors.mushafText)
                OutlinedButton(
                    onClick = { showAddPlanDialog = true },
                    modifier = Modifier.testTag("add_memorization_plan_btn")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("خطة جديدة")
                }
            }
        }

        if (plans.isNotEmpty()) {
            items(plans, key = { "plan_${it.id}" }) { plan ->
                val surahName = surahs.firstOrNull { it.id == plan.currentSurahId }?.nameArabic ?: ""
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surahBannerBg)
                        .padding(14.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(plan.title, style = MaterialTheme.typography.titleMedium, color = colors.mushafText)
                        Text(
                            text = "${if (plan.planType == "REVIEW") "مراجعة" else "حفظ جديد"} • ورد يومي: ${plan.dailyPagesOrAyahs.toArabicIndicDigits()} آية • الموضع: سورة $surahName",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.mutedText
                        )
                    }
                    IconButton(onClick = { scope.launch { container.memorizationRepository.deletePlan(plan.id) } }) {
                        Icon(Icons.Outlined.Delete, contentDescription = "حذف الخطة", tint = colors.mutedText)
                    }
                }
            }
        }

        item {
            HorizontalDivider(color = colors.divider)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "المحفوظات وقائمة المراجعة (${items.size.toArabicIndicDigits()})",
                style = MaterialTheme.typography.titleMedium,
                color = colors.mushafText
            )
        }

        if (items.isEmpty()) {
            item {
                Text(
                    text = "لا توجد مقاطع في قائمة الحفظ والمراجعة بعد.\nحدد أي آيات في المصحف واضغط «مراجعة» لإضافتها هنا.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.mutedText,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }
        } else {
            items(items, key = { "mem_${it.id}" }) { item ->
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.secondarySurface)
                        .clickable { onOpenMushaf(item.pageNumber, item.startAyahId, item.endAyahId) }
                        .padding(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "سورة ${item.surahName} • (${item.startAyahNumber.toArabicIndicDigits()} - ${item.endAyahNumber.toArabicIndicDigits()})",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.mushafText
                            )
                            Text(
                                text = "الإتقان: ${item.masteryLevel.toArabicIndicDigits()}/٥ • مراجعات: ${item.reviewCount.toArabicIndicDigits()}",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.accentGreen
                            )
                        }
                        IconButton(onClick = { scope.launch { container.memorizationRepository.deleteItem(item.id) } }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "حذف", tint = colors.mutedText)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onStartRecitation(item.surahId, item.startAyahNumber, item.endAyahNumber) }
                        ) {
                            Icon(Icons.Outlined.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("تسميع")
                        }
                        Button(
                            onClick = { scope.launch { container.memorizationRepository.markReviewed(item, passed = true) } },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accentGreen)
                        ) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("تمت المراجعة")
                        }
                    }
                }
            }
        }
    }

    if (showAddPlanDialog) {
        var title by remember { mutableStateOf("") }
        var planType by remember { mutableStateOf("MEMORIZATION") }
        var dailyAmount by remember { mutableIntStateOf(5) }
        AlertDialog(
            onDismissRequest = { showAddPlanDialog = false },
            title = { Text("إنشاء خطة حفظ أو مراجعة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("اسم الخطة (مثل: حفظ جزء عم)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = planType == "MEMORIZATION",
                            onClick = { planType = "MEMORIZATION" },
                            label = { Text("حفظ جديد") }
                        )
                        FilterChip(
                            selected = planType == "REVIEW",
                            onClick = { planType = "REVIEW" },
                            label = { Text("مراجعة") }
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("الورد اليومي:", style = MaterialTheme.typography.bodyMedium)
                        FilterChip(selected = false, onClick = { dailyAmount = (dailyAmount - 1).coerceAtLeast(1) }, label = { Text("-") })
                        Text("${dailyAmount.toArabicIndicDigits()} آية")
                        FilterChip(selected = false, onClick = { dailyAmount = (dailyAmount + 1).coerceAtMost(30) }, label = { Text("+") })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch { container.memorizationRepository.createPlan(title, planType, dailyAmount, 1) }
                    showAddPlanDialog = false
                }) { Text("إنشاء") }
            },
            dismissButton = {
                TextButton(onClick = { showAddPlanDialog = false }) { Text("إلغاء") }
            }
        )
    }
}

@Composable
fun KhatmahPanel(
    container: AppContainer,
    onOpenPage: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalMishkahColors.current
    val allKhatmahs by container.khatmahRepository.observeAllKhatmahs().collectAsStateWithLifecycle(initialValue = emptyList())
    val activeKhatmah = allKhatmahs.firstOrNull { it.isActive && !it.isCompleted }
    val markedPages by container.khatmahRepository.observeActiveKhatmahMarkedPages().collectAsStateWithLifecycle(initialValue = emptySet())
    val scope = rememberCoroutineScope()

    var showStartDialog by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize().testTag("khatmah_panel")
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("متابعة الختمة اليدوية", style = MaterialTheme.typography.titleMedium, color = colors.mushafText)
                Button(
                    onClick = { showStartDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accentGreen),
                    modifier = Modifier.testTag("start_new_khatmah_btn")
                ) {
                    Text(if (activeKhatmah == null) "بدء ختمة" else "ختمة جديدة")
                }
            }
        }

        if (activeKhatmah != null) {
            item {
                val pct = (activeKhatmah.completedPagesCount / 604f).coerceIn(0f, 1f)
                val pctText = String.format(Locale("ar"), "%.1f%%", pct * 100f)
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surahBannerBg)
                        .padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(activeKhatmah.title, style = MaterialTheme.typography.titleLarge, color = colors.mushafText)
                        Text(pctText, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = colors.accentGreen)
                    }
                    LinearProgressIndicator(
                        progress = { pct },
                        color = colors.accentGreen,
                        trackColor = colors.divider,
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                    )
                    Text(
                        text = "أُنجز ${activeKhatmah.completedPagesCount.toArabicIndicDigits()} من ٦٠٤ صفحة (التسجيل يدوي فقط عند تأكيدك قراءة الصفحة).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.mutedText
                    )
                    val targetPage = activeKhatmah.currentPage
                    val isRead = targetPage in markedPages
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { onOpenPage(targetPage) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("قراءة ص ${targetPage.toArabicIndicDigits()}")
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    container.khatmahRepository.setPageMarkedRead(activeKhatmah.id, targetPage, !isRead)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accentGreen),
                            modifier = Modifier.weight(1f).testTag("khatmah_mark_current_page_btn")
                        ) {
                            Text(if (isRead) "إلغاء ص ${targetPage.toArabicIndicDigits()}" else "تحديد ص ${targetPage.toArabicIndicDigits()} مقروءة")
                        }
                    }
                }
            }
        } else {
            item {
                Text(
                    text = "لا توجد ختمة نشطة حاليًا. اضغط «بدء ختمة» للانطلاق.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.mutedText
                )
            }
        }

        val completed = allKhatmahs.filter { it.isCompleted }
        if (completed.isNotEmpty()) {
            item {
                HorizontalDivider(color = colors.divider)
                Spacer(Modifier.height(6.dp))
                Text("الختمات المكتملة (${completed.size.toArabicIndicDigits()})", style = MaterialTheme.typography.titleMedium, color = colors.mushafText)
            }
            items(completed, key = { "done_${it.id}" }) { k ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.secondarySurface)
                        .padding(14.dp)
                ) {
                    Column {
                        Text(k.title, style = MaterialTheme.typography.titleSmall, color = colors.mushafText)
                        Text("٦٠٤/٦٠٤ صفحة مكتملة", style = MaterialTheme.typography.labelMedium, color = colors.accentGreen)
                    }
                    Icon(Icons.Outlined.CheckCircle, contentDescription = "مكتملة", tint = colors.accentGreen)
                }
            }
        }
    }

    if (showStartDialog) {
        var title by remember { mutableStateOf("ختمة التلاوة") }
        var days by remember { mutableIntStateOf(30) }
        AlertDialog(
            onDismissRequest = { showStartDialog = false },
            title = { Text("بدء ختمة جديدة") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("عنوان الختمة") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15, 30, 60).forEach { d ->
                            FilterChip(selected = days == d, onClick = { days = d }, label = { Text("${d.toArabicIndicDigits()} يومًا") })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch { container.khatmahRepository.startNewKhatmah(title, days) }
                    showStartDialog = false
                }) { Text("بدء") }
            },
            dismissButton = {
                TextButton(onClick = { showStartDialog = false }) { Text("إلغاء") }
            }
        )
    }
}
