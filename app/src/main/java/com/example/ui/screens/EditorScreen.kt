package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BgMode
import com.example.data.EditParams
import com.example.domain.ImageEngine
import com.example.domain.TurkishLocale
import com.example.ui.EditorSession
import com.example.ui.MainUiState
import com.example.ui.components.EditStudentDialog
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.OkulFotoThemeTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    uiState: MainUiState,
    session: EditorSession,
    suggestedNo: String,
    onCancel: () -> Unit,
    onUpdateParams: ((EditParams) -> EditParams) -> Unit,
    onRotate90: (Int) -> Unit,
    onAutoStraighten: () -> Unit,
    onResetRotation: () -> Unit,
    onSave: (targetNo: String?, fullName: String?) -> Unit
) {
    val rules = uiState.rules
    val sc = OkulFotoThemeTokens.status
    val targetStudent = session.studentId?.let { uiState.studentById(it) }
    var showAdjustments by remember { mutableStateOf(false) }
    var showAskNumber by remember { mutableStateOf(false) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val missingRosterNos = uiState.studentsFor(session.classId)
        .filter { it.isRoster && !it.hasPhoto }
        .map { it.studentNo }
    val existingPhotoNos = remember(uiState.students, session.classId) {
        uiState.studentsFor(session.classId).filter { it.hasPhoto }.map { it.studentNo }.toSet()
    }
    var showQualityDetails by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                title = {
                    Column {
                        Text(
                            text = if (targetStudent != null) "No ${targetStudent.studentNo}"
                            else if (session.isBatchImport && !session.presetImportNo.isNullOrBlank()) "No ${session.presetImportNo}"
                            else "Yeni fotoğraf",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            "Kırpmayı ayarlayın · ${rules.width}×${rules.height} px",
                            fontFamily = JetBrainsMono,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onCancel,
                        enabled = !session.isSaving,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (session.isRecrop || session.isBatchImport) "İptal" else "Tekrar çek")
                    }
                    Button(
                        onClick = {
                            if (targetStudent != null || (session.isBatchImport && !session.presetImportNo.isNullOrBlank())) {
                                onSave(null, null)
                            } else {
                                showAskNumber = true
                            }
                        },
                        enabled = !session.isSaving,
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("editor_save_btn")
                    ) {
                        Text(
                            when {
                                session.isSaving -> "Kaydediliyor…"
                                targetStudent != null || session.isBatchImport -> "Kaydet"
                                else -> "Devam: numara gir"
                            }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Interactive Crop Canvas
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .aspectRatio(rules.aspectRatio.coerceIn(0.4f, 2f))
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0E161D))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                        .onSizeChanged { canvasSize = it }
                        .pointerInput(session.sourceBitmap, rules.aspectRatio) {
                            detectTransformGestures { _, pan, zoomChange, _ ->
                                val widthPx = canvasSize.width.coerceAtLeast(1).toFloat()
                                onUpdateParams { p ->
                                    val newZoom = (p.zoom * zoomChange).coerceIn(1f, 4f)
                                    val geom = ImageEngine.computeCropRect(
                                        session.sourceBitmap.width,
                                        session.sourceBitmap.height,
                                        rules.aspectRatio,
                                        p.copy(zoom = newZoom)
                                    )
                                    val scale = geom.cropW / widthPx
                                    val rad = (p.totalRotation * PI / 180.0)
                                    val co = cos(rad).toFloat()
                                    val si = sin(rad).toFloat()
                                    val dSrcX = (pan.x * co + pan.y * si) * scale
                                    val dSrcY = (-pan.x * si + pan.y * co) * scale
                                    p.copy(
                                        zoom = newZoom,
                                        cx = p.cx - dSrcX / session.sourceBitmap.width.toFloat(),
                                        cy = p.cy - dSrcY / session.sourceBitmap.height.toFloat()
                                    )
                                }
                            }
                        }
                ) {
                    val bmp = session.previewBitmap
                    if (bmp != null && !bmp.isRecycled) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Kırpma önizlemesi",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    // Biometric oval guide
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawOval(
                            color = Color.White.copy(alpha = 0.8f),
                            topLeft = Offset(size.width * 0.25f, size.height * 0.16f),
                            size = Size(size.width * 0.50f, size.height * 0.52f),
                            style = Stroke(
                                width = 3f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 9f))
                            )
                        )
                    }
                }
            }

            if (session.flags.isNotEmpty()) {
                Surface(
                    color = sc.warnBg,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = sc.warn, modifier = Modifier.size(18.dp))
                        Text(
                            session.flags.joinToString(" · "),
                            color = sc.warn,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            session.qualityReport?.let { qr ->
                Surface(
                    color = if (qr.allPassed) sc.okBg else sc.warnBg,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showQualityDetails = !showQualityDetails }
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (qr.allPassed) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                                    contentDescription = null,
                                    tint = if (qr.allPassed) sc.ok else sc.warn,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    "Kalite kontrolü: ${qr.passedCount}/${qr.items.size} uygun",
                                    color = if (qr.allPassed) sc.ok else sc.warn,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Icon(
                                if (showQualityDetails) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = null,
                                tint = if (qr.allPassed) sc.ok else sc.warn
                            )
                        }
                        AnimatedVisibility(visible = showQualityDetails) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                qr.items.forEach { item ->
                                    Row(
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (item.passed) Icons.Filled.CheckCircle else Icons.Filled.Error,
                                            contentDescription = null,
                                            tint = if (item.passed) sc.ok else sc.bad,
                                            modifier = Modifier.size(15.dp).padding(top = 2.dp)
                                        )
                                        Text(
                                            "${item.label}: ${item.detail}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Text(
                text = "${session.hintMessage} Kaydedilecek ölçü ${rules.width}×${rules.height} px (${rules.minKB}–${rules.maxKB} KB).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            // Zoom & Rotation Card
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Yakınlaştırma", style = MaterialTheme.typography.titleSmall)
                        Text(
                            String.format(TurkishLocale.TR, "%.2fx", session.params.zoom),
                            fontFamily = JetBrainsMono,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    Slider(
                        value = session.params.zoom,
                        onValueChange = { z -> onUpdateParams { it.copy(zoom = z) } },
                        valueRange = 1f..4f
                    )

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Döndür", style = MaterialTheme.typography.titleSmall)
                        Text(
                            String.format(TurkishLocale.TR, "%.1f°", session.params.fineAngle),
                            fontFamily = JetBrainsMono,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    Slider(
                        value = session.params.fineAngle,
                        onValueChange = { deg -> onUpdateParams { it.copy(fineAngle = deg) } },
                        valueRange = -20f..20f
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(onClick = { onRotate90(-1) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.AutoMirrored.Filled.RotateLeft, contentDescription = "90° sola döndür", modifier = Modifier.size(18.dp))
                        }
                        OutlinedButton(onClick = { onRotate90(1) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "90° sağa döndür", modifier = Modifier.size(18.dp))
                        }
                        OutlinedButton(onClick = onAutoStraighten, modifier = Modifier.weight(1.3f)) {
                            Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Düzelt", maxLines = 1)
                        }
                        OutlinedButton(onClick = onResetRotation, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Döndürmeyi sıfırla", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Expandable optional image adjustments
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAdjustments = !showAdjustments }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Fotoğraf ayarları (isteğe bağlı)", style = MaterialTheme.typography.titleSmall)
                        Icon(
                            if (showAdjustments) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null
                        )
                    }
                    AnimatedVisibility(visible = showAdjustments) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp)
                                .padding(bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Parlaklık", style = MaterialTheme.typography.bodyMedium)
                                Text("${session.params.brightness}", fontFamily = JetBrainsMono, style = MaterialTheme.typography.labelMedium)
                            }
                            Slider(
                                value = session.params.brightness.toFloat(),
                                onValueChange = { b -> onUpdateParams { it.copy(brightness = b.toInt()) } },
                                valueRange = -40f..40f
                            )

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Yüz görünümü (aydınlatma / cilt)", style = MaterialTheme.typography.bodyMedium)
                                Text("%${session.params.portrait}", fontFamily = JetBrainsMono, style = MaterialTheme.typography.labelMedium)
                            }
                            Slider(
                                value = session.params.portrait.toFloat(),
                                onValueChange = { p -> onUpdateParams { it.copy(portrait = (p.toInt() / 5) * 5) } },
                                valueRange = 0f..100f
                            )

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Netlik", style = MaterialTheme.typography.bodyMedium)
                                Text("%${session.params.sharpness}", fontFamily = JetBrainsMono, style = MaterialTheme.typography.labelMedium)
                            }
                            Slider(
                                value = session.params.sharpness.toFloat(),
                                onValueChange = { s -> onUpdateParams { it.copy(sharpness = (s.toInt() / 5) * 5) } },
                                valueRange = 0f..100f
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Otomatik ışık ve kontrast", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = session.params.autoLight,
                                    onCheckedChange = { on -> onUpdateParams { it.copy(autoLight = on) } }
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Renk dengesi (ten korumalı)", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = session.params.whiteBalance,
                                    onCheckedChange = { on -> onUpdateParams { it.copy(whiteBalance = on) } }
                                )
                            }

                            Text("Arka plan", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                BgMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = session.params.bgMode == mode,
                                        onClick = { onUpdateParams { it.copy(bgMode = mode) } },
                                        label = { Text(mode.label) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }

    if (showAskNumber) {
        val helper = if (missingRosterNos.isNotEmpty()) {
            "Eksik numaralar: ${missingRosterNos.take(12).joinToString(", ")}" +
                if (missingRosterNos.size > 12) "…" else ""
        } else {
            "Dosya adı öğrenci numarası olur (örn. 1234.jpg)."
        }
        EditStudentDialog(
            initialNo = suggestedNo,
            initialName = "",
            numericOnly = rules.numericNo,
            title = "Öğrenci numarası",
            confirmLabel = "Kaydet",
            helperText = helper,
            existingPhotoNumbers = existingPhotoNos,
            onConfirm = { no, name ->
                onSave(no, name)
            },
            onDismiss = { showAskNumber = false }
        )
    }
}
