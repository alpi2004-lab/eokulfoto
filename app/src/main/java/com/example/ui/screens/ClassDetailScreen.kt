package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ClassEntity
import com.example.data.PhotoStatus
import com.example.data.StudentEntity
import com.example.domain.SizeParseResult
import com.example.domain.TurkishLocale
import com.example.domain.compressNumberList
import com.example.domain.computeClassProgress
import com.example.domain.formatStatSummary
import com.example.domain.parseClassSize
import com.example.domain.ExportPreflightReport
import com.example.ui.MainUiState
import com.example.ui.components.AddStudentDialog
import com.example.ui.components.BulkMoveClassDialog
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.EditStudentDialog
import com.example.ui.components.ExportPreflightDialog
import com.example.ui.components.ExportSheet
import com.example.ui.components.ProgressStrip
import com.example.ui.components.SelectionActionBar
import com.example.ui.components.StudentOptionsSheet
import com.example.ui.components.StudentRow
import com.example.ui.components.TipText
import java.io.File

private enum class ClassFilter { ALL, OK, MISSING, BAD }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClassDetailScreen(
    uiState: MainUiState,
    cls: ClassEntity,
    photoFileProvider: (String) -> File,
    onBack: () -> Unit,
    onNewShot: () -> Unit,
    onShootStudent: (studentId: String, chainMissing: Boolean) -> Unit,
    onRecropStudent: (String) -> Unit,
    onBatchImportUris: (List<android.net.Uri>) -> Unit,
    onImportExcelUri: (android.net.Uri) -> Unit,
    onOpenReview: () -> Unit,
    onRenameClass: (String) -> Unit,
    onUpdateSize: (Int) -> Unit,
    onUpdateRoster: (String) -> Unit,
    onDeleteClass: () -> Unit,
    onAddStudent: (no: String, name: String) -> Unit,
    onEditStudent: (studentId: String, no: String, name: String) -> Unit,
    onBulkMoveStudents: (Set<String>, String) -> Unit,
    onBulkSetRoster: (Set<String>, Boolean) -> Unit,
    onBulkDeleteStudents: (Set<String>) -> Unit,
    onClearFlags: (String) -> Unit,
    onDeletePhoto: (String) -> Unit,
    onDeleteRecord: (String) -> Unit,
    onBuildPreflight: (onlyIds: Set<String>?) -> ExportPreflightReport,
    onExportZip: (onlyIds: Set<String>?) -> Unit,
    onExportPdf: () -> Unit
) {
    val allStudents = remember(uiState.students, cls.id) { uiState.studentsFor(cls.id) }
    val progress = computeClassProgress(cls, allStudents, uiState.checks)

    var filter by remember { mutableStateOf(ClassFilter.ALL) }
    var search by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showMenu by remember { mutableStateOf(false) }
    var showAddStudent by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showSize by remember { mutableStateOf(false) }
    var showRoster by remember { mutableStateOf(false) }
    var showDeleteClass by remember { mutableStateOf(false) }
    var showBulkMove by remember { mutableStateOf(false) }
    var showBulkDelete by remember { mutableStateOf(false) }
    var showExport by remember { mutableStateOf(false) }
    var preflightOnlyIds by remember { mutableStateOf<Pair<Boolean, Set<String>?>?>(null) }
    var activeStudent by remember { mutableStateOf<StudentEntity?>(null) }
    var editDetailsStudent by remember { mutableStateOf<StudentEntity?>(null) }
    var deletePhotoStudent by remember { mutableStateOf<StudentEntity?>(null) }
    val selectionMode = selectedIds.isNotEmpty()

    val batchPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris ->
        if (uris.isNotEmpty()) onBatchImportUris(uris)
    }

    val excelPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportExcelUri(uri)
    }

    val filtered = remember(allStudents, filter, search, uiState.checks) {
        val q = search.trim().lowercase(TurkishLocale.TR)
        allStudents.filter { s ->
            val st = uiState.statusOf(s)
            val matchFilter = when (filter) {
                ClassFilter.ALL -> true
                ClassFilter.OK -> st == PhotoStatus.OK
                ClassFilter.MISSING -> st == PhotoStatus.MISSING
                ClassFilter.BAD -> st == PhotoStatus.BAD
            }
            val matchQuery = q.isEmpty() ||
                s.studentNo.lowercase(TurkishLocale.TR).contains(q) ||
                s.fullName.lowercase(TurkishLocale.TR).contains(q)
            matchFilter && matchQuery
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                title = {
                    Column {
                        Text(cls.name, style = MaterialTheme.typography.titleLarge)
                        Text(
                            formatStatSummary(progress),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.testTag("class_menu_btn")
                        ) {
                            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.cd_class_options))
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Öğrenci ekle") },
                                leadingIcon = { Icon(Icons.Filled.PersonAdd, contentDescription = null) },
                                onClick = { showMenu = false; showAddStudent = true }
                            )
                            DropdownMenuItem(
                                text = { Text("Excel / CSV yükle") },
                                leadingIcon = { Icon(Icons.Filled.UploadFile, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    excelPicker.launch(
                                        arrayOf(
                                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                            "text/csv",
                                            "text/comma-separated-values",
                                            "application/octet-stream"
                                        )
                                    )
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Sınıf mevcudu${if (cls.targetSize > 0) " (${cls.targetSize})" else ""}") },
                                leadingIcon = { Icon(Icons.Filled.Group, contentDescription = null) },
                                onClick = { showMenu = false; showSize = true }
                            )
                            DropdownMenuItem(
                                text = { Text("Numara listesi") },
                                leadingIcon = { Icon(Icons.Filled.ListAlt, contentDescription = null) },
                                onClick = { showMenu = false; showRoster = true }
                            )
                            DropdownMenuItem(
                                text = { Text("Sınıf adını değiştir") },
                                leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                                onClick = { showMenu = false; showRename = true }
                            )
                            DropdownMenuItem(
                                text = { Text("Sınıfı sil", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                onClick = { showMenu = false; showDeleteClass = true }
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (selectionMode) {
                androidx.compose.foundation.layout.Column {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showBulkMove = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.DriveFileMove, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Taşı", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                onBulkSetRoster(selectedIds, true)
                                selectedIds = emptySet()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Listeye al", maxLines = 1)
                        }
                    }
                    SelectionActionBar(
                        count = selectedIds.size,
                        itemLabel = "kayıt",
                        showDelete = true,
                        primaryLabel = "ZIP al",
                        onSelectAll = {
                            val allFiltered = filtered.map { it.id }.toSet()
                            selectedIds = if (selectedIds.size == allFiltered.size) emptySet() else allFiltered
                        },
                        onCancel = { selectedIds = emptySet() },
                        onDelete = { showBulkDelete = true },
                        onPrimary = {
                            preflightOnlyIds = true to selectedIds
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item { ProgressStrip(progress = progress) }

                if (progress.unknownMissing > 0 && !progress.hasRoster) {
                    item {
                        Text(
                            "Mevcut ${progress.targetSize} kişi, ${progress.doneCount} fotoğraf çekildi. Eksik numaraları takip etmek için menüden numara listesi ekleyebilirsiniz.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Primary capture actions
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onNewShot,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("class_take_photo_btn")
                        ) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Fotoğraf çek", style = MaterialTheme.typography.titleMedium)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (progress.missingCount > 0) {
                                OutlinedButton(
                                    onClick = {
                                        val firstMissing = allStudents.firstOrNull { uiState.statusOf(it) == PhotoStatus.MISSING }
                                        if (firstMissing != null) onShootStudent(firstMissing.id, true)
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Eksikleri çek", maxLines = 1)
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    batchPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.weight(1f).testTag("class_batch_import_btn")
                            ) {
                                Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Galeriden aktar", maxLines = 1)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showAddStudent = true },
                                modifier = Modifier.weight(1f).testTag("class_add_student_btn")
                            ) {
                                Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Öğrenci ekle", maxLines = 1)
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
                                modifier = Modifier.weight(1f).testTag("class_excel_import_btn")
                            ) {
                                Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Excel yükle", maxLines = 1)
                            }
                        }
                    }
                }

                if (allStudents.isNotEmpty()) {
                    // Filter chips (scrollable on small phones)
                    item {
                        androidx.compose.foundation.lazy.LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item {
                                FilterChip(
                                    selected = filter == ClassFilter.ALL,
                                    onClick = { filter = ClassFilter.ALL },
                                    label = { Text("Tümü ${allStudents.size}") }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = filter == ClassFilter.OK,
                                    onClick = { filter = ClassFilter.OK },
                                    label = { Text("Tamamlanan ${progress.okCount}") }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = filter == ClassFilter.MISSING,
                                    onClick = { filter = ClassFilter.MISSING },
                                    label = { Text("Eksik ${progress.missingCount}") }
                                )
                            }
                            item {
                                FilterChip(
                                    selected = filter == ClassFilter.BAD,
                                    onClick = { filter = ClassFilter.BAD },
                                    label = { Text("Hatalı ${progress.badCount}") }
                                )
                            }
                        }
                    }

                    // Search by number OR student name
                    item {
                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            placeholder = { Text("Numara veya ad ara") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            trailingIcon = {
                                if (search.isNotEmpty()) {
                                    IconButton(onClick = { search = "" }) {
                                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cd_clear_search))
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("class_search_input")
                        )
                    }
                }

                if (allStudents.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("Bu sınıfta henüz fotoğraf yok", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "“Fotoğraf çek” ile başlayın veya galeriden toplu aktarın.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else if (filtered.isEmpty()) {
                    item {
                        Text(
                            "Bu filtre veya aramada sonuç bulunamadı.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp)
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { student ->
                        val selected = student.id in selectedIds
                        StudentRow(
                            student = student,
                            photoFile = photoFileProvider(student.id),
                            status = uiState.statusOf(student),
                            selectionMode = selectionMode,
                            selected = selected,
                            onClick = {
                                if (selectionMode) {
                                    selectedIds = if (selected) selectedIds - student.id else selectedIds + student.id
                                } else {
                                    if (student.hasPhoto) onRecropStudent(student.id)
                                    else onShootStudent(student.id, false)
                                }
                            },
                            onLongClick = {
                                selectedIds = if (selected) selectedIds - student.id else selectedIds + student.id
                            },
                            onMoreClick = { activeStudent = student }
                        )
                    }
                }

                // Bottom review & export actions
                item {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenReview,
                            enabled = progress.doneCount > 0,
                            modifier = Modifier.weight(1f).testTag("class_review_btn")
                        ) {
                            Icon(Icons.Filled.GridView, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Kontrol ekranı", maxLines = 1)
                        }
                        Button(
                            onClick = { showExport = true },
                            enabled = progress.doneCount > 0,
                            modifier = Modifier.weight(1f).testTag("class_export_btn")
                        ) {
                            Icon(Icons.Filled.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Dışa aktar", maxLines = 1)
                        }
                    }
                }

                item {
                    OutlinedButton(
                        onClick = { showDeleteClass = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sınıfı sil")
                    }
                    TipText(
                        text = "Bir fotoğrafa basılı tutarak seçip yalnızca seçilenleri ZIP alabilirsiniz.",
                        show = uiState.rules.showTips && allStudents.isNotEmpty()
                    )
                }
            }
        }
    }

    activeStudent?.let { st ->
        val hist = remember(st.id, uiState.photoHistory) {
            uiState.photoHistory.filter { it.studentId == st.id }.sortedByDescending { it.timestamp }
        }
        StudentOptionsSheet(
            student = st,
            photoFile = photoFileProvider(st.id),
            checkResult = uiState.checks[st.id],
            aspectRatio = uiState.rules.aspectRatio,
            onRecrop = { onRecropStudent(st.id) },
            onCapture = { onShootStudent(st.id, false) },
            onEditDetails = { editDetailsStudent = st },
            onClearFlags = { onClearFlags(st.id) },
            onDeletePhoto = { deletePhotoStudent = st },
            onDeleteRecord = { onDeleteRecord(st.id) },
            onDismiss = { activeStudent = null },
            historyEntries = hist
        )
    }

    if (showAddStudent) {
        AddStudentDialog(
            numericOnly = uiState.rules.numericNo,
            onAdd = { no, name -> onAddStudent(no, name) },
            onDismiss = { showAddStudent = false }
        )
    }

    editDetailsStudent?.let { st ->
        EditStudentDialog(
            initialNo = st.studentNo,
            initialName = st.fullName,
            numericOnly = uiState.rules.numericNo,
            onConfirm = { no, name -> onEditStudent(st.id, no, name) },
            onDismiss = { editDetailsStudent = null }
        )
    }

    deletePhotoStudent?.let { st ->
        ConfirmDialog(
            title = "Fotoğraf silinsin mi?",
            message = "No ${st.studentNo} için çekilen fotoğraf silinecek.",
            confirmLabel = stringResource(R.string.action_delete),
            isDanger = true,
            onConfirm = { onDeletePhoto(st.id) },
            onDismiss = { deletePhotoStudent = null }
        )
    }

    if (showBulkMove) {
        BulkMoveClassDialog(
            classes = uiState.classes,
            currentClassId = cls.id,
            selectedCount = selectedIds.size,
            onMoveTo = { destId ->
                onBulkMoveStudents(selectedIds, destId)
                selectedIds = emptySet()
            },
            onDismiss = { showBulkMove = false }
        )
    }

    if (showBulkDelete) {
        ConfirmDialog(
            title = "${selectedIds.size} kayıt silinsin mi?",
            message = "Seçili öğrencilerin kayıtları ve varsa fotoğrafları kalıcı olarak silinecek.",
            confirmLabel = "Sil",
            isDanger = true,
            onConfirm = {
                onBulkDeleteStudents(selectedIds)
                selectedIds = emptySet()
            },
            onDismiss = { showBulkDelete = false }
        )
    }

    if (showExport) {
        ExportSheet(
            hasBadPhotos = progress.badCount > 0,
            badCount = progress.badCount,
            onExportZip = { preflightOnlyIds = true to null },
            onExportPdf = onExportPdf,
            onDismiss = { showExport = false }
        )
    }

    preflightOnlyIds?.let { (_, onlyIds) ->
        val report = remember(onlyIds, allStudents, uiState.checks) { onBuildPreflight(onlyIds) }
        ExportPreflightDialog(
            title = "${cls.name} · ZIP dışa aktarma kontrolü",
            report = report,
            onConfirm = {
                onExportZip(onlyIds)
                selectedIds = emptySet()
            },
            onDismiss = { preflightOnlyIds = null }
        )
    }

    if (showRename) {
        var name by remember { mutableStateOf(cls.name) }
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text("Sınıf adını değiştir") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 30) name = it },
                    label = { Text("Yeni ad") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = { onRenameClass(name); showRename = false }) { Text("Kaydet") }
            },
            dismissButton = {
                TextButton(onClick = { showRename = false }) { Text("Vazgeç") }
            }
        )
    }

    if (showSize) {
        var sizeText by remember { mutableStateOf(if (cls.targetSize > 0) cls.targetSize.toString() else "") }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showSize = false },
            title = { Text("Sınıf mevcudu") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Şu an ${progress.doneCount} fotoğraf çekildi. Boş bırakırsanız mevcut takibi kapanır.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = sizeText,
                        onValueChange = { if (it.length <= 3) sizeText = it.filter(Char::isDigit); err = null },
                        label = { Text("Öğrenci sayısı") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    when (val p = parseClassSize(sizeText)) {
                        SizeParseResult.Invalid -> err = "Mevcut 1 ile 500 arasında olmalı"
                        is SizeParseResult.Valid -> { onUpdateSize(p.value); showSize = false }
                    }
                }) { Text("Kaydet") }
            },
            dismissButton = { TextButton(onClick = { showSize = false }) { Text("Vazgeç") } }
        )
    }

    if (showRoster) {
        val currentRoster = remember(allStudents) {
            compressNumberList(allStudents.filter { it.isRoster }.map { it.studentNo })
        }
        var rosterText by remember { mutableStateOf(currentRoster) }
        AlertDialog(
            onDismissRequest = { showRoster = false },
            title = { Text("Numara listesi") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Aralık için 1-30, ayırmak için virgül veya boşluk kullanın.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = rosterText,
                        onValueChange = { rosterText = it },
                        placeholder = { Text("1-30, 35, 41") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = { onUpdateRoster(rosterText); showRoster = false }) { Text("Kaydet") }
            },
            dismissButton = { TextButton(onClick = { showRoster = false }) { Text("Vazgeç") } }
        )
    }

    if (showDeleteClass) {
        ConfirmDialog(
            title = "Sınıf silinsin mi?",
            message = "${cls.name} içindeki ${progress.doneCount} fotoğraf kalıcı olarak silinir.",
            confirmLabel = "Sil",
            isDanger = true,
            onConfirm = onDeleteClass,
            onDismiss = { showDeleteClass = false }
        )
    }
}
