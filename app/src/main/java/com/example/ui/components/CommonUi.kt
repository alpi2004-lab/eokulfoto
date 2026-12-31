package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.APP_VERSION
import com.example.data.ClassEntity
import com.example.data.ClassProgress
import com.example.data.PhotoCheckResult
import com.example.data.PhotoStatus
import com.example.data.StudentEntity
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.History
import com.example.data.PhotoHistoryEntity
import com.example.domain.ExcelImportPreview
import com.example.domain.ExportPreflightReport
import com.example.domain.SizeParseResult
import com.example.domain.formatDateShort
import com.example.domain.formatMb
import com.example.domain.formatStatSummary
import com.example.domain.parseClassSize
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.OkulFotoThemeTokens
import java.io.File

@Composable
fun OkulLogo(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Badge,
            contentDescription = stringResource(R.string.cd_app_logo),
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
fun StatusBadge(status: PhotoStatus, modifier: Modifier = Modifier) {
    val sc = OkulFotoThemeTokens.status
    val (bg, fg, label) = when (status) {
        PhotoStatus.OK -> Triple(sc.okBg, sc.ok, "Tamam")
        PhotoStatus.BAD -> Triple(sc.badBg, sc.bad, "Hatalı")
        PhotoStatus.MISSING -> Triple(sc.warnBg, sc.warn, "Eksik")
    }
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(999.dp)
    ) {
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun ProgressStrip(progress: ClassProgress, modifier: Modifier = Modifier) {
    val total = progress.effectiveTotal.coerceAtLeast(1)
    val okFrac = (progress.okCount.toFloat() / total).coerceIn(0f, 1f)
    val badFrac = (progress.badCount.toFloat() / total).coerceIn(0f, 1f - okFrac)
    val sc = OkulFotoThemeTokens.status

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        if (okFrac > 0f) {
            Box(
                modifier = Modifier
                    .weight(okFrac)
                    .height(8.dp)
                    .background(sc.ok)
            )
        }
        if (badFrac > 0f) {
            Box(
                modifier = Modifier
                    .weight(badFrac)
                    .height(8.dp)
                    .background(sc.bad)
            )
        }
        val rem = (1f - okFrac - badFrac).coerceAtLeast(0f)
        if (rem > 0f) {
            Spacer(modifier = Modifier.weight(rem))
        }
    }
}

@Composable
fun SelectionIndicator(selected: Boolean) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
            .border(
                width = 2.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ClassCard(
    cls: ClassEntity,
    progress: ClassProgress,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sc = OkulFotoThemeTokens.status
    val bg = if (selected) sc.okBg else MaterialTheme.colorScheme.surface
    val border = if (selected) {
        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .testTag("class_card_${cls.id}"),
        shape = MaterialTheme.shapes.medium,
        color = bg,
        border = border,
        tonalElevation = if (selected) 2.dp else 0.dp
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (selectionMode) {
                    SelectionIndicator(selected = selected)
                }
                Text(
                    text = cls.name,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = "${progress.doneCount}",
                        fontFamily = JetBrainsMono,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = formatStatSummary(progress),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (cls.deliveredAt != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Verified,
                        contentDescription = null,
                        tint = sc.ok,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "ZIP teslim edildi",
                        style = MaterialTheme.typography.labelSmall,
                        color = sc.ok
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            ProgressStrip(progress = progress)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StudentRow(
    student: StudentEntity,
    photoFile: File,
    status: PhotoStatus,
    className: String? = null,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sc = OkulFotoThemeTokens.status
    val bg = if (selected) sc.okBg else MaterialTheme.colorScheme.surface
    val border = if (selected) {
        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .testTag("student_row_${student.studentNo}"),
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = border
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (selectionMode) {
                SelectionIndicator(selected = selected)
            }
            Box(
                modifier = Modifier
                    .size(width = 44.dp, height = 56.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (student.hasPhoto && photoFile.exists()) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(photoFile)
                            .memoryCacheKey("${student.id}_${student.photoTimestamp}")
                            .diskCacheKey("${student.id}_${student.photoTimestamp}")
                            .crossfade(true)
                            .build(),
                        contentDescription = stringResource(R.string.cd_student_photo),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "No ${student.studentNo}",
                    fontFamily = JetBrainsMono,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                val subtitle = buildString {
                    if (!className.isNullOrBlank()) append("$className · ")
                    if (student.fullName.isNotBlank()) append(student.fullName)
                    else if (student.hasPhoto) append("Fotoğraf çekildi")
                    else append("Fotoğraf bekleniyor")
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (student.flags.isNotEmpty() && status != PhotoStatus.MISSING) {
                    Text(
                        text = student.flags.first(),
                        style = MaterialTheme.typography.labelSmall,
                        color = sc.warn,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            StatusBadge(status = status)
            if (!selectionMode) {
                IconButton(
                    onClick = onMoreClick,
                    modifier = Modifier.testTag("student_more_${student.studentNo}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.cd_options),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun SelectionActionBar(
    count: Int,
    itemLabel: String,
    showDelete: Boolean,
    primaryLabel: String,
    onSelectAll: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onPrimary: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "$count $itemLabel seçili",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            TextButton(onClick = onSelectAll) { Text("Tümü") }
            IconButton(onClick = onCancel) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Seçimi iptal et",
                    modifier = Modifier.size(20.dp)
                )
            }
            if (showDelete) {
                OutlinedButton(
                    onClick = onDelete,
                    enabled = count > 0,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                ) {
                    Text("Sil")
                }
            }
            Button(
                onClick = onPrimary,
                enabled = count > 0,
                modifier = Modifier.testTag("selection_primary_btn")
            ) {
                Text(primaryLabel)
            }
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    isDanger: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
                colors = if (isDanger) {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                } else ButtonDefaults.buttonColors()
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddClassDialog(
    onCreate: (name: String, size: Int, rosterText: String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var sizeText by remember { mutableStateOf("") }
    var roster by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Yeni sınıf", style = MaterialTheme.typography.titleLarge)
            Text(
                "Sınıf adı ZIP içindeki klasör adı olur. Mevcut ve numara listesi isteğe bağlıdır.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; error = null },
                label = { Text("Sınıf adı (ör. 9-A)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_class_name_input")
            )
            OutlinedTextField(
                value = sizeText,
                onValueChange = { if (it.length <= 3) sizeText = it.filter(Char::isDigit); error = null },
                label = { Text("Sınıf mevcudu (isteğe bağlı)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = roster,
                onValueChange = { roster = it },
                label = { Text("Öğrenci numaraları (isteğe bağlı)") },
                placeholder = { Text("1-30, 35, 41") },
                supportingText = { Text("Aralık için 1-30, ayırmak için virgül veya boşluk kullanın.") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth()
            )
            if (error != null) {
                Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = {
                        if (name.trim().isEmpty()) {
                            error = "Sınıf adı girin"
                            return@Button
                        }
                        when (val parsed = parseClassSize(sizeText)) {
                            SizeParseResult.Invalid -> {
                                error = "Mevcut 1 ile 500 arasında olmalı"
                            }
                            is SizeParseResult.Valid -> {
                                onCreate(name.trim(), parsed.value, roster)
                                onDismiss()
                            }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("add_class_submit_btn")
                ) {
                    Text("Ekle")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentOptionsSheet(
    student: StudentEntity,
    photoFile: File,
    checkResult: PhotoCheckResult?,
    aspectRatio: Float,
    onRecrop: () -> Unit,
    onCapture: () -> Unit,
    onEditDetails: () -> Unit,
    onClearFlags: () -> Unit,
    onDeletePhoto: () -> Unit,
    onDeleteRecord: () -> Unit,
    onDismiss: () -> Unit,
    historyEntries: List<PhotoHistoryEntity> = emptyList()
) {
    val sc = OkulFotoThemeTokens.status
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = buildString {
                    append("No ${student.studentNo}")
                    if (student.fullName.isNotBlank()) append(" · ${student.fullName}")
                },
                style = MaterialTheme.typography.titleLarge
            )
            if (student.hasPhoto && photoFile.exists()) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(photoFile)
                            .memoryCacheKey("${student.id}_${student.photoTimestamp}")
                            .build(),
                        contentDescription = stringResource(R.string.cd_student_photo),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .width(130.dp)
                            .aspectRatio(aspectRatio.coerceIn(0.4f, 2f))
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                    )
                }
                if (checkResult != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            checkResult.items.forEach { item ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (item.ok) Icons.Filled.CheckCircle else Icons.Filled.Error,
                                        contentDescription = null,
                                        tint = if (item.ok) sc.ok else sc.bad,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(item.message, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            } else {
                Text(
                    "Bu öğrencinin fotoğrafı henüz çekilmedi.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (student.hasPhoto) {
                Button(
                    onClick = { onDismiss(); onRecrop() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Crop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Kırpmayı düzenle")
                }
            }
            if (student.hasPhoto) {
                OutlinedButton(
                    onClick = { onDismiss(); onCapture() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Yeniden çek")
                }
            } else {
                Button(
                    onClick = { onDismiss(); onCapture() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Fotoğraf çek")
                }
            }
            OutlinedButton(
                onClick = { onDismiss(); onEditDetails() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Numara ve ad düzenle")
            }
            if (student.hasPhoto && student.flags.isNotEmpty()) {
                OutlinedButton(
                    onClick = { onDismiss(); onClearFlags() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Uyarıyı kaldır (fotoğraf uygun)")
                }
            }
            if (student.hasPhoto) {
                OutlinedButton(
                    onClick = { onDismiss(); onDeletePhoto() },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Fotoğrafı sil")
                }
            } else if (!student.isRoster) {
                OutlinedButton(
                    onClick = { onDismiss(); onDeleteRecord() },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Kaydı sil")
                }
            }
            if (historyEntries.isNotEmpty()) {
                HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Filled.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        "Değişiklik geçmişi (${historyEntries.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                historyEntries.take(6).forEach { entry ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(entry.action, style = MaterialTheme.typography.labelLarge)
                                Text(
                                    formatDateShort(entry.timestamp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            val kb = String.format(com.example.domain.TurkishLocale.TR, "%.1f KB", entry.sizeBytes / 1024.0)
                            Text(
                                "${entry.width}×${entry.height} px · $kb" +
                                    if (entry.note.isNotBlank()) " · ${entry.note}" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportSheet(
    title: String = "Dışa aktar",
    hasBadPhotos: Boolean,
    badCount: Int,
    onExportZip: () -> Unit,
    onExportPdf: () -> Unit,
    onDismiss: () -> Unit
) {
    val sc = OkulFotoThemeTokens.status
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(
                "ZIP dosyası e-Okul'a yüklemeye hazırdır (sınıf klasörleri, öğrenciNo.jpg). PDF albümü ise liste ve paylaşım içindir.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (hasBadPhotos) {
                Surface(
                    color = sc.warnBg,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "$badCount fotoğraf e-Okul kurallarına uymuyor. Kontrol ekranından düzeltebilirsiniz.",
                        color = sc.warn,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            Button(
                onClick = { onDismiss(); onExportZip() },
                modifier = Modifier.fillMaxWidth().testTag("export_zip_btn")
            ) {
                Icon(Icons.Filled.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("ZIP (e-Okul için)")
            }
            OutlinedButton(
                onClick = { onDismiss(); onExportPdf() },
                modifier = Modifier.fillMaxWidth().testTag("export_pdf_btn")
            ) {
                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("PDF albümü (A4)")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupSheet(
    originalBytes: Long,
    onExportCompact: () -> Unit,
    onExportFull: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Yedek al", style = MaterialTheme.typography.titleLarge)
            Text(
                "Sınıflar, numaralar, adlar ve fotoğraflar tek ZIP yedeğinde toplanır. Dosyayı güvenli bir yerde saklayın.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = { onDismiss(); onExportCompact() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Hazır fotoğraflar (küçük dosya)")
            }
            if (originalBytes > 0L) {
                OutlinedButton(
                    onClick = { onDismiss(); onExportFull() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Orijinallerle tam yedek (+${formatMb(originalBytes)})")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuideSheet(onDismiss: () -> Unit) {
    val sc = OkulFotoThemeTokens.status
    val steps = listOf(
        "Sınıf oluşturun" to "Ana ekranda \"Sınıf ekle\" ile başlayın. Sınıf adı ZIP içindeki klasör adı olur.",
        "Fotoğrafı çekin" to "Yüzü ovalin içine alın; çerçeve yeşil olunca çekin. Ölçü ve KB sınırı otomatik ayarlanır.",
        "Numarayı girin" to "Dosya öğrenci numarasıyla kaydedilir (1234.jpg). İsterseniz öğrenci adını da ekleyebilirsiniz.",
        "Kontrol edin" to "Eksik / hatalı listesi ve Kontrol ekranı ile sorunlu fotoğrafları hızlıca düzeltin.",
        "ZIP veya PDF alın" to "Sınıf klasörleriyle e-Okul'a yüklemeye hazır ZIP ya da A4 PDF albümü paylaşın."
    )
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Kullanım kılavuzu", style = MaterialTheme.typography.titleLarge)
            steps.forEachIndexed { idx, (title, desc) ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "${idx + 1}",
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleSmall)
                        Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Surface(color = sc.warnBg, shape = RoundedCornerShape(10.dp)) {
                Text(
                    "Fotoğraflar yalnızca bu cihazda saklanır; hiçbir sunucuya gönderilmez. Düzenli yedek almanız önerilir.",
                    color = sc.warn,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp)
                )
            }
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text("Anladım")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutSheet(onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OkulLogo()
                Column {
                    Text("Okul Foto", style = MaterialTheme.typography.titleLarge)
                    Text("Sürüm $APP_VERSION", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            HorizontalDivider()
            Text(
                "Öğrenci fotoğraflarını e-Okul ölçülerine (133×171 px, 20–150 KB JPEG) uygun şekilde hazırlayan çevrimdışı yardımcı uygulama.",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                "© 2026 Alpay ÖZBEK · Tüm hakları saklıdır.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "Teknolojiler: Android CameraX, ML Kit Face Detection (çevrimdışı), Jetpack Compose, Room & DataStore.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Kapat") }
        }
    }
}

@Composable
fun PinSetupDialog(
    isChange: Boolean,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var pinA by remember { mutableStateOf("") }
    var pinB by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isChange) "PIN'i değiştir" else "PIN oluştur") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pinA,
                    onValueChange = { if (it.length <= 8) pinA = it.filter(Char::isDigit); error = null },
                    label = { Text("Yeni PIN (4–8 rakam)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = pinB,
                    onValueChange = { if (it.length <= 8) pinB = it.filter(Char::isDigit); error = null },
                    label = { Text("PIN'i tekrar girin") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                when {
                    pinA.length !in 4..8 -> error = "PIN 4–8 rakam olmalı"
                    pinA != pinB -> error = "PIN kodları eşleşmiyor"
                    else -> {
                        onSave(pinA)
                        onDismiss()
                    }
                }
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
fun EditStudentDialog(
    initialNo: String,
    initialName: String,
    numericOnly: Boolean,
    title: String = "Öğrenci bilgileri",
    confirmLabel: String = "Kaydet",
    helperText: String? = null,
    existingPhotoNumbers: Set<String> = emptySet(),
    onConfirm: (no: String, name: String) -> Unit,
    onDismiss: () -> Unit
) {
    var no by remember { mutableStateOf(initialNo) }
    var name by remember { mutableStateOf(initialName) }
    var error by remember { mutableStateOf<String?>(null) }
    val sc = OkulFotoThemeTokens.status
    val willOverwrite = no.trim().isNotEmpty() && no.trim() in existingPhotoNumbers

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!helperText.isNullOrBlank()) {
                    Text(helperText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedTextField(
                    value = no,
                    onValueChange = {
                        val cleaned = if (numericOnly) it.filter(Char::isDigit) else it
                        if (cleaned.length <= 12) no = cleaned
                        error = null
                    },
                    label = { Text("Öğrenci numarası") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (numericOnly) KeyboardType.Number else KeyboardType.Text
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("student_number_input")
                )
                if (willOverwrite) {
                    Surface(
                        color = sc.warnBg,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Dikkat: No ${no.trim()} için zaten bir fotoğraf kayıtlı. Kaydederseniz mevcut fotoğraf yenilenecek (geçmişe eklenecek).",
                            color = sc.warn,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 60) name = it },
                    label = { Text("Ad Soyad (isteğe bağlı)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (error != null) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (no.trim().isEmpty()) {
                        error = "Geçerli bir numara girin"
                        return@Button
                    }
                    onConfirm(no.trim(), name.trim())
                    onDismiss()
                },
                colors = if (willOverwrite) ButtonDefaults.buttonColors(containerColor = sc.warn)
                else ButtonDefaults.buttonColors(),
                modifier = Modifier.testTag("student_number_confirm_btn")
            ) { Text(if (willOverwrite) "Üzerine yaz" else confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
fun AddStudentDialog(
    numericOnly: Boolean,
    onAdd: (no: String, name: String) -> Unit,
    onDismiss: () -> Unit
) {
    EditStudentDialog(
        initialNo = "",
        initialName = "",
        numericOnly = numericOnly,
        title = "Yeni öğrenci ekle",
        confirmLabel = "Ekle",
        helperText = "Öğrenci sınıf listesine eklenir ve eksik fotoğraf takibinde görünür.",
        onConfirm = onAdd,
        onDismiss = onDismiss
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExcelImportPreviewDialog(
    preview: ExcelImportPreview,
    targetClassName: String?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val sc = OkulFotoThemeTokens.status
    val uniqueClasses = remember(preview) {
        preview.rows.mapNotNull { it.className?.trim()?.takeIf(String::isNotEmpty) }.distinct()
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Excel / CSV İçe Aktarım Önizlemesi", style = MaterialTheme.typography.titleLarge)
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Biçim: ${preview.detectedFormat}", style = MaterialTheme.typography.labelLarge)
                    Text("Bulunan öğrenci satırı: ${preview.rows.size}", style = MaterialTheme.typography.bodyMedium)
                    if (preview.skippedInvalid > 0) {
                        Text(
                            "${preview.skippedInvalid} geçersiz/eksik satır atlandı",
                            style = MaterialTheme.typography.bodySmall,
                            color = sc.warn
                        )
                    }
                    Text(
                        if (uniqueClasses.isNotEmpty()) "Sınıflar: ${uniqueClasses.take(8).joinToString(", ")}"
                        else "Hedef sınıf: ${targetClassName ?: "Belirtilmedi"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text("İlk kayıtlar:", style = MaterialTheme.typography.labelLarge)
            preview.rows.take(6).forEach { row ->
                Text(
                    "• ${row.className ?: targetClassName.orEmpty()}  ·  No ${row.studentNo}" +
                        if (row.fullName.isNotBlank()) " · ${row.fullName}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (preview.rows.size > 6) {
                Text(
                    "… ve ${preview.rows.size - 6} öğrenci daha",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("İptal")
                }
                Button(
                    onClick = onConfirm,
                    modifier = Modifier.weight(1f).testTag("excel_import_confirm_btn")
                ) {
                    Text("İçe aktar")
                }
            }
        }
    }
}

@Composable
fun BulkMoveClassDialog(
    classes: List<ClassEntity>,
    currentClassId: String,
    selectedCount: Int,
    onMoveTo: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val destinations = classes.filter { it.id != currentClassId }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$selectedCount öğrenciyi taşı") },
        text = {
            if (destinations.isEmpty()) {
                Text("Taşınabilecek başka sınıf bulunmuyor. Önce yeni bir sınıf ekleyin.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Hedef sınıfı seçin. Çakışan öğrenci numaraları güvenliğiniz için atlanır.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    destinations.forEach { cls ->
                        OutlinedButton(
                            onClick = {
                                onMoveTo(cls.id)
                                onDismiss()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(cls.name)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("İptal") }
        }
    )
}

@Composable
fun ExportPreflightDialog(
    title: String,
    report: ExportPreflightReport,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val sc = OkulFotoThemeTokens.status
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Dışa aktarma öncesi kontrol özeti:",
                    style = MaterialTheme.typography.bodyMedium
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Kapsanan sınıf: ${report.classCount}", style = MaterialTheme.typography.bodyMedium)
                        Text("ZIP'e eklenecek fotoğraf: ${report.readyPhotoCount}", fontWeight = FontWeight.Bold, color = sc.ok)
                        Text("Eksik öğrenci: ${report.missingCount}", style = MaterialTheme.typography.bodySmall)
                        if (report.badCount > 0) {
                            Text(
                                "Kurallara uymayan / uyarılı: ${report.badCount}",
                                style = MaterialTheme.typography.bodySmall,
                                color = sc.warn
                            )
                        }
                    }
                }
                Text(
                    "ZIP oluşturulduktan sonra tüm dosyaların bütünlüğü (CRC/okunabilirlik) otomatik doğrulanır.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
                enabled = report.readyPhotoCount > 0,
                modifier = Modifier.testTag("preflight_confirm_btn")
            ) {
                Text("ZIP oluştur ve doğrula")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Vazgeç") }
        }
    )
}

@Composable
fun TipText(text: String, show: Boolean, modifier: Modifier = Modifier) {
    if (!show) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.size(14.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
        )
    }
}
