package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.ClassEntity
import com.example.data.PhotoStatus
import com.example.data.StudentEntity
import com.example.ui.MainUiState
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.EditStudentDialog
import com.example.ui.components.StudentOptionsSheet
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.OkulFotoThemeTokens
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(
    uiState: MainUiState,
    cls: ClassEntity,
    photoFileProvider: (String) -> File,
    onBack: () -> Unit,
    onRecropStudent: (String) -> Unit,
    onShootStudent: (String) -> Unit,
    onEditStudent: (studentId: String, no: String, name: String) -> Unit,
    onClearFlags: (String) -> Unit,
    onDeletePhoto: (String) -> Unit,
    onDeleteRecord: (String) -> Unit
) {
    val sc = OkulFotoThemeTokens.status
    var warnOnly by remember { mutableStateOf(false) }
    var activeStudent by remember { mutableStateOf<StudentEntity?>(null) }
    var editDetailsStudent by remember { mutableStateOf<StudentEntity?>(null) }
    var deletePhotoStudent by remember { mutableStateOf<StudentEntity?>(null) }

    val allWithPhoto = remember(uiState.students, cls.id) {
        uiState.studentsFor(cls.id).filter { it.hasPhoto }
    }
    fun issueOf(s: StudentEntity): String? = when {
        uiState.statusOf(s) == PhotoStatus.BAD -> "Kurala uymuyor"
        s.flags.isNotEmpty() -> s.flags.first()
        else -> null
    }
    val warned = allWithPhoto.filter { issueOf(it) != null }
    val items = if (warnOnly) warned else allWithPhoto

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
                            "Kontrol ekranı · ${warned.size} uyarılı",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !warnOnly,
                    onClick = { warnOnly = false },
                    label = { Text("Tümü ${allWithPhoto.size}") }
                )
                FilterChip(
                    selected = warnOnly,
                    onClick = { warnOnly = true },
                    label = { Text("Uyarılı ${warned.size}") }
                )
            }

            if (items.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "Gösterilecek fotoğraf yok",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(items, key = { it.id }) { student ->
                        val issue = issueOf(student)
                        val isBad = uiState.statusOf(student) == PhotoStatus.BAD
                        val borderColor = when {
                            isBad -> sc.bad
                            issue != null -> sc.warn
                            else -> sc.ok
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(uiState.rules.aspectRatio.coerceIn(0.45f, 1.8f))
                                .clip(RoundedCornerShape(10.dp))
                                .border(3.dp, borderColor, RoundedCornerShape(10.dp))
                                .clickable { onRecropStudent(student.id) }
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(LocalContext.current)
                                    .data(photoFileProvider(student.id))
                                    .memoryCacheKey("${student.id}_${student.photoTimestamp}")
                                    .crossfade(true)
                                    .build(),
                                contentDescription = "No ${student.studentNo}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            IconButton(
                                onClick = { activeStudent = student },
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(2.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.55f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Filled.MoreVert,
                                        contentDescription = stringResource(R.string.cd_options),
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            if (issue != null) {
                                Surface(
                                    color = if (isBad) sc.bad else Color(0xFFF0B35A),
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(5.dp)
                                ) {
                                    Text(
                                        text = issue,
                                        color = if (isBad) Color.White else Color(0xFF2B1A00),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .background(Color.Black.copy(alpha = 0.65f))
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "No ${student.studentNo}",
                                    fontFamily = JetBrainsMono,
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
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
            onCapture = { onShootStudent(st.id) },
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
