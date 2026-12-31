package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PhotoStatus
import com.example.data.StudentEntity
import com.example.domain.computeClassProgress
import com.example.ui.MainUiState
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.EditStudentDialog
import com.example.ui.components.StudentOptionsSheet
import com.example.ui.components.StudentRow
import com.example.ui.theme.OkulFotoThemeTokens
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MissingScreen(
    uiState: MainUiState,
    photoFileProvider: (String) -> File,
    onBack: () -> Unit,
    onShootStudent: (classId: String, studentId: String) -> Unit,
    onRecropStudent: (String) -> Unit,
    onEditStudent: (studentId: String, no: String, name: String) -> Unit,
    onClearFlags: (String) -> Unit,
    onDeletePhoto: (String) -> Unit,
    onDeleteRecord: (String) -> Unit
) {
    val sc = OkulFotoThemeTokens.status
    var activeStudent by remember { mutableStateOf<StudentEntity?>(null) }
    var editDetailsStudent by remember { mutableStateOf<StudentEntity?>(null) }
    var deletePhotoStudent by remember { mutableStateOf<StudentEntity?>(null) }

    val groups = remember(uiState.classes, uiState.students, uiState.checks) {
        uiState.classes.mapNotNull { cls ->
            val students = uiState.studentsFor(cls.id)
            val issues = students.filter { uiState.statusOf(it) != PhotoStatus.OK }
            val prog = computeClassProgress(cls, students, uiState.checks)
            if (issues.isEmpty() && prog.unknownMissing == 0) null
            else Triple(cls, prog, issues)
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
                title = { Text(stringResource(R.string.title_missing), style = MaterialTheme.typography.titleLarge) }
            )
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.TopCenter) {
            if (groups.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = sc.ok, modifier = Modifier.size(56.dp))
                    Text("Hepsi tamam", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp))
                    Text(
                        "Eksik ya da hatalı fotoğraf bulunmuyor.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    groups.forEach { (cls, prog, issues) ->
                        item(key = "hdr_${cls.id}") {
                            Column(modifier = Modifier.padding(top = 6.dp)) {
                                Text(
                                    text = "${cls.name} · ${
                                        if (prog.targetSize > 0 || prog.hasRoster) "${prog.doneCount}/${prog.effectiveTotal} tamamlandı"
                                        else "${issues.size} kayıt"
                                    }",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (prog.unknownMissing > 0) {
                                    Text(
                                        "Numarası henüz girilmemiş ${prog.unknownMissing} öğrenci daha çekilecek (mevcut ${prog.targetSize}).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = sc.warn
                                    )
                                }
                            }
                        }
                        items(issues, key = { it.id }) { student ->
                            StudentRow(
                                student = student,
                                photoFile = photoFileProvider(student.id),
                                status = uiState.statusOf(student),
                                className = cls.name,
                                onClick = {
                                    if (student.hasPhoto) onRecropStudent(student.id)
                                    else onShootStudent(student.classId, student.id)
                                },
                                onLongClick = { activeStudent = student },
                                onMoreClick = { activeStudent = student }
                            )
                        }
                    }
                }
            }
        }
    }

    activeStudent?.let { st ->
        StudentOptionsSheet(
            student = st,
            photoFile = photoFileProvider(st.id),
            checkResult = uiState.checks[st.id],
            aspectRatio = uiState.rules.aspectRatio,
            onRecrop = { onRecropStudent(st.id) },
            onCapture = { onShootStudent(st.classId, st.id) },
            onEditDetails = { editDetailsStudent = st },
            onClearFlags = { onClearFlags(st.id) },
            onDeletePhoto = { deletePhotoStudent = st },
            onDeleteRecord = { onDeleteRecord(st.id) },
            onDismiss = { activeStudent = null }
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
            confirmLabel = "Sil",
            isDanger = true,
            onConfirm = { onDeletePhoto(st.id) },
            onDismiss = { deletePhotoStudent = null }
        )
    }
}
