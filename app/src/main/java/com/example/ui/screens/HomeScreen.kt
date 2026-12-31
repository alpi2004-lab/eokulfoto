package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.APP_VERSION
import com.example.data.PhotoStatus
import com.example.domain.ExportPreflightReport
import com.example.domain.computeClassProgress
import com.example.ui.MainUiState
import com.example.ui.components.AddClassDialog
import com.example.ui.components.ClassCard
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.ExportPreflightDialog
import com.example.ui.components.ExportSheet
import com.example.ui.components.OkulLogo
import com.example.ui.components.SelectionActionBar
import com.example.ui.components.TipText
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.OkulFotoThemeTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: MainUiState,
    onOpenClass: (String) -> Unit,
    onCreateClass: (name: String, size: Int, roster: String) -> Unit,
    onDeleteClasses: (Set<String>) -> Unit,
    onOpenMissing: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenSettings: () -> Unit,
    onImportExcelUri: (Uri) -> Unit,
    onBuildPreflight: (List<String>) -> ExportPreflightReport,
    onExportZip: (List<String>, String) -> Unit,
    onExportPdf: (List<String>, String) -> Unit
) {
    val sc = OkulFotoThemeTokens.status
    var showAddClass by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var exportTarget by remember { mutableStateOf<Pair<List<String>, String>?>(null) }
    var preflightTarget by remember { mutableStateOf<Pair<List<String>, String>?>(null) }
    var confirmDeleteIds by remember { mutableStateOf<Set<String>?>(null) }
    val selectionMode = selectedIds.isNotEmpty()

    val excelPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportExcelUri(uri)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OkulLogo()
                        Column {
                            Text(
                                text = stringResource(R.string.title_home),
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "${uiState.totalPhotos} fotoğraf · ${uiState.classes.size} sınıf · v$APP_VERSION",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenReports,
                        modifier = Modifier.testTag("home_reports_icon_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.BarChart,
                            contentDescription = "Raporlama Merkezi"
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("home_settings_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.cd_settings)
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            if (!selectionMode) {
                ExtendedFloatingActionButton(
                    onClick = { showAddClass = true },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.action_add_class)) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("home_add_class_fab")
                )
            }
        },
        bottomBar = {
            if (selectionMode) {
                SelectionActionBar(
                    count = selectedIds.size,
                    itemLabel = "sınıf",
                    showDelete = true,
                    primaryLabel = "Dışa aktar",
                    onSelectAll = {
                        selectedIds = if (selectedIds.size == uiState.classes.size) emptySet()
                        else uiState.classes.map { it.id }.toSet()
                    },
                    onCancel = { selectedIds = emptySet() },
                    onDelete = { confirmDeleteIds = selectedIds },
                    onPrimary = {
                        val chosen = uiState.classes.filter { it.id in selectedIds }
                        val label = if (chosen.size == 1) chosen.first().name else "secili-siniflar"
                        exportTarget = chosen.map { it.id } to label
                    }
                )
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            val isWide = maxWidth >= 600.dp
            val maxContentWidth = if (isWide) 960.dp else 640.dp

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = maxContentWidth),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = if (selectionMode) 24.dp else 96.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (uiState.classes.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.fillMaxWidth(),
                                tonalElevation = 2.dp
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            Brush.linearGradient(
                                                listOf(
                                                    MaterialTheme.colorScheme.primary,
                                                    MaterialTheme.colorScheme.secondary
                                                )
                                            )
                                        )
                                        .padding(22.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            "Profesyonel E-Okul Fotoğraf Yönetimi",
                                            style = MaterialTheme.typography.headlineSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Text(
                                            "Çevrimdışı, hızlı seri çekim, 8 noktalı kalite kontrolü, Excel aktarımı ve doğrulanmış ZIP çıktısı.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.92f)
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        OutlinedButton(
                                            onClick = {
                                                excelPicker.launch(
                                                    arrayOf(
                                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                                        "text/csv",
                                                        "text/comma-separated-values",
                                                        "application/octet-stream"
                                                    )
                                                )
                                            },
                                            colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                                                contentColor = MaterialTheme.colorScheme.onPrimary
                                            ),
                                            border = androidx.compose.foundation.BorderStroke(
                                                1.dp,
                                                MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.65f)
                                            ),
                                            modifier = Modifier.testTag("home_empty_excel_btn")
                                        ) {
                                            Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text("Excel / CSV ile sınıf yükle")
                                        }
                                    }
                                }
                            }

                            val steps = listOf(
                                "Sınıf oluşturun veya Excel yükleyin" to "Her sınıf ZIP içinde ayrı bir klasör olur.",
                                "Seri fotoğraf çekin" to "Yüzü oval içine alın, otomatik öğrenci değiştirme ile hızla ilerleyin.",
                                "8 noktalı kalite kontrolü" to "Yüz, göz, netlik, ışık, çözünürlük, arka plan ve yön otomatik incelenir.",
                                "Doğrulanmış ZIP / Excel / PDF alın" to "Tüm dosyalar CRC bütünlük kontrolüyle hazırlanır."
                            )
                            steps.forEachIndexed { idx, (title, desc) ->
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                "${idx + 1}",
                                                fontFamily = JetBrainsMono,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                        Column {
                                            Text(title, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                desc,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Hero Dashboard Progress Card
                    item {
                        DashboardHeroCard(
                            uiState = uiState,
                            isWide = isWide,
                            okColor = sc.ok,
                            warnColor = sc.warn,
                            badColor = sc.bad
                        )
                    }

                    // Action Buttons Row
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onOpenReports,
                                    modifier = Modifier.weight(1f).testTag("home_reports_btn")
                                ) {
                                    Icon(Icons.Filled.BarChart, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Raporlar", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = {
                                        excelPicker.launch(
                                            arrayOf(
                                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                                "text/csv",
                                                "text/comma-separated-values",
                                                "application/octet-stream"
                                            )
                                        )
                                    },
                                    modifier = Modifier.weight(1f).testTag("home_excel_import_btn")
                                ) {
                                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Excel yükle", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (uiState.totalIssueCount > 0) {
                                    OutlinedButton(
                                        onClick = onOpenMissing,
                                        modifier = Modifier.weight(1f).testTag("home_missing_btn")
                                    ) {
                                        Icon(Icons.Filled.ReportProblem, contentDescription = null, modifier = Modifier.size(16.dp), tint = sc.warn)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Eksik/Hatalı (${uiState.totalIssueCount})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                if (uiState.totalPhotos > 0) {
                                    Button(
                                        onClick = {
                                            exportTarget = uiState.classes.map { it.id } to "ogrenci-fotograflari"
                                        },
                                        modifier = Modifier.weight(1f).testTag("home_export_all_btn")
                                    ) {
                                        Icon(Icons.Filled.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Tümünü aktar", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Sınıflar (${uiState.classes.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "${uiState.completedClassCount} tamamlandı · ${uiState.activeClassCount} devam ediyor",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (isWide) {
                        val rows = uiState.classes.chunked(2)
                        items(rows, key = { pair -> pair.joinToString("-") { it.id } }) { rowPair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                for (cls in rowPair) {
                                    val progress = computeClassProgress(cls, uiState.studentsFor(cls.id), uiState.checks)
                                    val selected = cls.id in selectedIds
                                    ClassCard(
                                        cls = cls,
                                        progress = progress,
                                        selectionMode = selectionMode,
                                        selected = selected,
                                        onClick = {
                                            if (selectionMode) selectedIds = if (selected) selectedIds - cls.id else selectedIds + cls.id
                                            else onOpenClass(cls.id)
                                        },
                                        onLongClick = {
                                            selectedIds = if (selected) selectedIds - cls.id else selectedIds + cls.id
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (rowPair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    } else {
                        items(uiState.classes, key = { it.id }) { cls ->
                            val progress = computeClassProgress(cls, uiState.studentsFor(cls.id), uiState.checks)
                            val selected = cls.id in selectedIds
                            ClassCard(
                                cls = cls,
                                progress = progress,
                                selectionMode = selectionMode,
                                selected = selected,
                                onClick = {
                                    if (selectionMode) selectedIds = if (selected) selectedIds - cls.id else selectedIds + cls.id
                                    else onOpenClass(cls.id)
                                },
                                onLongClick = {
                                    selectedIds = if (selected) selectedIds - cls.id else selectedIds + cls.id
                                }
                            )
                        }
                    }

                    item {
                        TipText(
                            text = "Birden fazla sınıf seçip toplu dışa aktarmak veya silmek için bir sınıfa basılı tutun.",
                            show = uiState.rules.showTips
                        )
                    }
                }
            }
        }
    }

    if (showAddClass) {
        AddClassDialog(
            onCreate = { name, size, roster -> onCreateClass(name, size, roster) },
            onDismiss = { showAddClass = false }
        )
    }

    exportTarget?.let { (ids, label) ->
        val badCount = uiState.students.count {
            it.classId in ids && it.hasPhoto && uiState.statusOf(it) == PhotoStatus.BAD
        }
        ExportSheet(
            hasBadPhotos = badCount > 0,
            badCount = badCount,
            onExportZip = {
                preflightTarget = ids to label
            },
            onExportPdf = {
                onExportPdf(ids, label)
                selectedIds = emptySet()
            },
            onDismiss = { exportTarget = null }
        )
    }

    preflightTarget?.let { (ids, label) ->
        val report = remember(ids, uiState.students, uiState.checks) { onBuildPreflight(ids) }
        ExportPreflightDialog(
            title = "ZIP dışa aktarma kontrolü",
            report = report,
            onConfirm = {
                onExportZip(ids, label)
                selectedIds = emptySet()
            },
            onDismiss = { preflightTarget = null }
        )
    }

    confirmDeleteIds?.let { ids ->
        val count = ids.size
        val photoCount = uiState.students.count { it.classId in ids && it.hasPhoto }
        ConfirmDialog(
            title = if (count == 1) "Sınıf silinsin mi?" else "$count sınıf silinsin mi?",
            message = "Seçili sınıflardaki $photoCount fotoğraf kalıcı olarak silinecek.",
            confirmLabel = stringResource(R.string.action_delete),
            isDanger = true,
            onConfirm = {
                onDeleteClasses(ids)
                selectedIds = emptySet()
            },
            onDismiss = { confirmDeleteIds = null }
        )
    }
}

@Composable
private fun DashboardHeroCard(
    uiState: MainUiState,
    isWide: Boolean,
    okColor: Color,
    warnColor: Color,
    badColor: Color
) {
    val pct = uiState.completionPercent
    val sweepTarget = (pct / 100f).coerceIn(0f, 1f) * 360f
    val animatedSweep by animateFloatAsState(
        targetValue = sweepTarget,
        animationSpec = tween(durationMillis = 600),
        label = "progress_ring"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val primaryColor = MaterialTheme.colorScheme.primary

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier.size(84.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round)
                        drawArc(
                            color = trackColor,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = stroke
                        )
                        drawArc(
                            color = primaryColor,
                            startAngle = -90f,
                            sweepAngle = animatedSweep,
                            useCenter = false,
                            style = stroke
                        )
                    }
                    Text(
                        text = "%$pct",
                        fontFamily = JetBrainsMono,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = primaryColor
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Çekim İlerlemesi",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${uiState.totalPhotos} / ${uiState.totalExpectedStudents} öğrenci fotoğrafı hazır",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatusDotText(color = okColor, label = "${uiState.completedClassCount} sınıf tamam")
                        StatusDotText(color = warnColor, label = "${uiState.activeClassCount} devam")
                    }
                }
            }

            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DashboardKpiTile("Toplam öğrenci", "${uiState.totalExpectedStudents}", Icons.Filled.Groups, MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
                    DashboardKpiTile("Çekilen", "${uiState.totalPhotos}", Icons.Filled.PhotoCamera, okColor, Modifier.weight(1f))
                    DashboardKpiTile("Eksik", "${uiState.totalMissingAll}", Icons.Filled.HourglassEmpty, warnColor, Modifier.weight(1f))
                    DashboardKpiTile("Hatalı", "${uiState.totalBad}", Icons.Filled.ErrorOutline, if (uiState.totalBad > 0) badColor else okColor, Modifier.weight(1f))
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DashboardKpiTile("Toplam öğrenci", "${uiState.totalExpectedStudents}", Icons.Filled.Groups, MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
                    DashboardKpiTile("Çekilen", "${uiState.totalPhotos}", Icons.Filled.PhotoCamera, okColor, Modifier.weight(1f))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DashboardKpiTile("Eksik", "${uiState.totalMissingAll}", Icons.Filled.HourglassEmpty, warnColor, Modifier.weight(1f))
                    DashboardKpiTile("Hatalı", "${uiState.totalBad}", Icons.Filled.ErrorOutline, if (uiState.totalBad > 0) badColor else okColor, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun StatusDotText(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DashboardKpiTile(
    label: String,
    value: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            }
            Column {
                Text(
                    text = value,
                    fontFamily = JetBrainsMono,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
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
}
