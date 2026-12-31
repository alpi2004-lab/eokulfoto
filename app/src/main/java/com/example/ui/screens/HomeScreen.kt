package com.example.ui.screens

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
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.filled.ReportProblem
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.APP_VERSION
import com.example.data.ClassEntity
import com.example.domain.computeClassProgress
import com.example.ui.MainUiState
import com.example.ui.components.AddClassDialog
import com.example.ui.components.ClassCard
import com.example.ui.components.ConfirmDialog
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
    onOpenSettings: () -> Unit,
    onExportZip: (List<String>, String) -> Unit,
    onExportPdf: (List<String>, String) -> Unit
) {
    val sc = OkulFotoThemeTokens.status
    var showAddClass by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var exportTarget by remember { mutableStateOf<Pair<List<String>, String>?>(null) }
    var confirmDeleteIds by remember { mutableStateOf<Set<String>?>(null) }
    val selectionMode = selectedIds.isNotEmpty()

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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = if (selectionMode) 24.dp else 96.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (uiState.classes.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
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
                                        .padding(20.dp)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            "Hoş geldiniz",
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Text(
                                            "e-Okul için öğrenci fotoğraflarını birkaç adımda çevrimdışı hazırlayın.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                                        )
                                    }
                                }
                            }

                            val steps = listOf(
                                "Sınıf oluşturun" to "Her sınıf ZIP içinde ayrı bir klasör olur.",
                                "Fotoğrafı çekin" to "Yüzü oval içine alın, uygulama e-Okul ölçüsüne getirsin.",
                                "Numarayı girin" to "Dosya öğrenci numarasıyla kaydedilir (1234.jpg).",
                                "ZIP veya PDF aktarın" to "Sınıf klasörleriyle e-Okul'a yüklemeye hazır."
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
                    // Summary hero metrics bar
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SummaryStatTile(
                                label = "Fotoğraf",
                                value = "${uiState.totalPhotos}",
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            SummaryStatTile(
                                label = "Sınıf",
                                value = "${uiState.classes.size}",
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.weight(1f)
                            )
                            SummaryStatTile(
                                label = "Eksik/Hata",
                                value = "${uiState.totalIssueCount}",
                                color = if (uiState.totalIssueCount > 0) sc.warn else sc.ok,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Quick action buttons when data exists
                    item {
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
                                    Text("Eksik / hatalı (${uiState.totalIssueCount})", maxLines = 1)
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
                                    Text("Tümünü aktar", maxLines = 1)
                                }
                            }
                        }
                    }

                    items(uiState.classes, key = { it.id }) { cls ->
                        val progress = computeClassProgress(
                            cls = cls,
                            students = uiState.studentsFor(cls.id),
                            checks = uiState.checks
                        )
                        val selected = cls.id in selectedIds
                        ClassCard(
                            cls = cls,
                            progress = progress,
                            selectionMode = selectionMode,
                            selected = selected,
                            onClick = {
                                if (selectionMode) {
                                    selectedIds = if (selected) selectedIds - cls.id else selectedIds + cls.id
                                } else {
                                    onOpenClass(cls.id)
                                }
                            },
                            onLongClick = {
                                selectedIds = if (selected) selectedIds - cls.id else selectedIds + cls.id
                            }
                        )
                    }

                    item {
                        TipText(
                            text = "Birden fazla sınıf seçmek için bir sınıfa basılı tutun.",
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
            it.classId in ids && it.hasPhoto && uiState.statusOf(it) == com.example.data.PhotoStatus.BAD
        }
        ExportSheet(
            hasBadPhotos = badCount > 0,
            badCount = badCount,
            onExportZip = {
                onExportZip(ids, label)
                selectedIds = emptySet()
            },
            onExportPdf = {
                onExportPdf(ids, label)
                selectedIds = emptySet()
            },
            onDismiss = { exportTarget = null }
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
private fun SummaryStatTile(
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
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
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
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
