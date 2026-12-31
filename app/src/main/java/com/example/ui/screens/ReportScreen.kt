package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.PhotoStatus
import com.example.domain.TurkishLocale
import com.example.domain.compareStudentsByNo
import com.example.domain.computeClassProgress
import com.example.domain.localDateFileStamp
import com.example.ui.MainUiState
import com.example.ui.components.ProgressStrip
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.OkulFotoThemeTokens
import java.util.Calendar

private enum class ReportTab(val label: String) {
    CLASSES("Sınıflar"),
    MISSING("Eksik"),
    BAD("Hatalı")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onOpenClass: (String) -> Unit,
    onCaptureStudent: (classId: String, studentId: String) -> Unit,
    onRecropStudent: (studentId: String) -> Unit,
    onExportXlsx: () -> Unit,
    onExportPdf: () -> Unit
) {
    val sc = OkulFotoThemeTokens.status
    var activeTab by remember { mutableStateOf(ReportTab.CLASSES) }

    val classMap = remember(uiState.classes) { uiState.classes.associateBy { it.id } }
    val missingStudents = remember(uiState.students, uiState.checks) {
        uiState.students.filter { uiState.statusOf(it) == PhotoStatus.MISSING }.sortedWith(::compareStudentsByNo)
    }
    val badStudents = remember(uiState.students, uiState.checks) {
        uiState.students.filter { uiState.statusOf(it) == PhotoStatus.BAD }.sortedWith(::compareStudentsByNo)
    }

    // Last 7 days shooting stats
    val dailySeries = remember(uiState.shootingLogs) {
        val countsByDate = uiState.shootingLogs.groupingBy { it.dateKey }.eachCount()
        val cal = Calendar.getInstance()
        val days = mutableListOf<Pair<String, Int>>()
        for (i in 6 downTo 0) {
            val c = cal.clone() as Calendar
            c.add(Calendar.DAY_OF_YEAR, -i)
            val key = localDateFileStamp(c.timeInMillis)
            val label = key.takeLast(5).replace("-", ".")
            days.add(label to (countsByDate[key] ?: 0))
        }
        days
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("reports_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri")
                    }
                },
                title = {
                    Column {
                        Text("Raporlama Merkezi", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Genel durum, günlük çekim ve çıktılar",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Export buttons
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onExportXlsx,
                            modifier = Modifier.weight(1f).testTag("report_export_xlsx_btn")
                        ) {
                            Icon(Icons.Filled.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Excel (.xlsx)", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onExportPdf,
                            modifier = Modifier.weight(1f).testTag("report_export_pdf_btn")
                        ) {
                            Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Özet PDF", maxLines = 1)
                        }
                    }
                }

                // Shooting stats KPI row
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReportMetricCard("Tamamlanma", "%${uiState.completionPercent}", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                        ReportMetricCard("Toplam çekim", "${uiState.totalShots}", MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
                        ReportMetricCard("Yeniden çekim", "${uiState.totalRetakes}", sc.warn, Modifier.weight(1f))
                    }
                }

                // 7-day bar chart
                item {
                    val primary = MaterialTheme.colorScheme.primary
                    val track = MaterialTheme.colorScheme.surfaceVariant
                    val maxVal = (dailySeries.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Günlük Çekim İstatistikleri (Son 7 Gün)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Canvas(modifier = Modifier.fillMaxWidth().height(110.dp)) {
                                val count = dailySeries.size
                                val gap = 12.dp.toPx()
                                val barW = (size.width - gap * (count - 1)) / count
                                dailySeries.forEachIndexed { idx, (_, value) ->
                                    val x = idx * (barW + gap)
                                    drawRoundRect(
                                        color = track,
                                        topLeft = Offset(x, 0f),
                                        size = Size(barW, size.height),
                                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                                    )
                                    if (value > 0) {
                                        val bh = (value.toFloat() / maxVal) * size.height
                                        drawRoundRect(
                                            color = primary,
                                            topLeft = Offset(x, size.height - bh),
                                            size = Size(barW, bh),
                                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                                        )
                                    }
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                dailySeries.forEach { (label, count) ->
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                        Text("$count", fontFamily = JetBrainsMono, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }

                // Filter Tabs
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReportTab.entries.forEach { tab ->
                            val count = when (tab) {
                                ReportTab.CLASSES -> uiState.classes.size
                                ReportTab.MISSING -> missingStudents.size
                                ReportTab.BAD -> badStudents.size
                            }
                            FilterChip(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                label = { Text("${tab.label} ($count)") },
                                modifier = Modifier.testTag("report_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                when (activeTab) {
                    ReportTab.CLASSES -> {
                        items(uiState.classes, key = { it.id }) { cls ->
                            val prog = computeClassProgress(cls, uiState.studentsFor(cls.id), uiState.checks)
                            val pct = if (prog.effectiveTotal > 0) (prog.okCount * 100f / prog.effectiveTotal) else 0f
                            Surface(
                                onClick = { onOpenClass(cls.id) },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(cls.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text(
                                            String.format(TurkishLocale.TR, "%%%.0f", pct),
                                            fontFamily = JetBrainsMono,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (pct >= 100f) sc.ok else MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text(
                                        "${prog.okCount}/${prog.effectiveTotal} tamam · ${prog.effectiveMissing} eksik · ${prog.badCount} hatalı",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    ProgressStrip(progress = prog)
                                }
                            }
                        }
                    }

                    ReportTab.MISSING -> {
                        if (missingStudents.isEmpty()) {
                            item {
                                Surface(
                                    color = sc.okBg,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        "Eksik fotoğraf kaydı bulunmuyor.",
                                        color = sc.ok,
                                        modifier = Modifier.padding(16.dp),
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        } else {
                            items(missingStudents, key = { it.id }) { student ->
                                val clsName = classMap[student.classId]?.name.orEmpty()
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "$clsName · No ${student.studentNo}",
                                                fontFamily = JetBrainsMono,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (student.fullName.isNotBlank()) {
                                                Text(
                                                    student.fullName,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        IconButton(onClick = { onCaptureStudent(student.classId, student.id) }) {
                                            Icon(Icons.Filled.CameraAlt, contentDescription = "Fotoğraf çek", tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    ReportTab.BAD -> {
                        if (badStudents.isEmpty()) {
                            item {
                                Surface(
                                    color = sc.okBg,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        "Hatalı veya kurallara uymayan fotoğraf yok.",
                                        color = sc.ok,
                                        modifier = Modifier.padding(16.dp),
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        } else {
                            items(badStudents, key = { it.id }) { student ->
                                val clsName = classMap[student.classId]?.name.orEmpty()
                                val issues = buildList {
                                    uiState.checks[student.id]?.items?.filter { !it.ok }?.forEach { add(it.message) }
                                    addAll(student.flags)
                                }.joinToString(" · ")
                                Surface(
                                    onClick = { onRecropStudent(student.id) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, sc.bad.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            "$clsName · No ${student.studentNo}" +
                                                if (student.fullName.isNotBlank()) " · ${student.fullName}" else "",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            issues.ifBlank { "Kalite kontrol uyarısı" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = sc.bad
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportMetricCard(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontFamily = JetBrainsMono,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = color
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
