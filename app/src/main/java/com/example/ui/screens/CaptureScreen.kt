package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.RectF
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.AppRules
import com.example.data.ClassEntity
import com.example.data.PhotoPreset
import com.example.data.StudentEntity
import com.example.domain.TurkishLocale
import com.example.domain.computeClassProgress
import com.example.domain.formatStatSummary
import com.example.ui.MainUiState
import com.example.ui.components.ProgressStrip
import com.example.ui.theme.OkulFotoThemeTokens
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

private data class LiveGuideState(
    val message: String = "Yüz aranıyor…",
    val isReady: Boolean = false,
    val normRect: RectF = RectF(0.15f, 0.12f, 0.85f, 0.88f)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaptureScreen(
    uiState: MainUiState,
    cls: ClassEntity,
    targetStudent: StudentEntity?,
    onBack: () -> Unit,
    onCapturedBitmap: (Bitmap, Boolean) -> Unit,
    onPickedUri: (android.net.Uri) -> Unit,
    onFlipCamera: () -> Unit,
    onToggleAutoShoot: () -> Unit,
    onSelectPreset: (PhotoPreset) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val rules = uiState.rules
    val sc = OkulFotoThemeTokens.status

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onPickedUri(uri)
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Keep screen awake during camera capture
    DisposableEffect(context) {
        val window = (context as? android.app.Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    var camera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    var hasFlash by remember { mutableStateOf(false) }
    var exposureIndex by remember { mutableIntStateOf(0) }
    var exposureRange by remember { mutableStateOf<IntRange?>(null) }
    var exposureStep by remember { mutableFloatStateOf(0.5f) }
    var showPresetsSheet by remember { mutableStateOf(false) }
    var showFlashEffect by remember { mutableStateOf(false) }
    var isTakingPhoto by remember { mutableStateOf(false) }
    var focusRingNorm by remember { mutableStateOf<Offset?>(null) }
    var liveGuide by remember { mutableStateOf(LiveGuideState()) }
    var stableCount by remember { mutableIntStateOf(0) }
    var lastCenter by remember { mutableStateOf<Offset?>(null) }

    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    val liveDetector = remember {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setMinFaceSize(0.18f)
                .build()
        )
    }
    DisposableEffect(Unit) {
        onDispose {
            analyzerExecutor.shutdown()
            liveDetector.close()
        }
    }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    fun triggerCapture(isAuto: Boolean) {
        val cap = imageCapture ?: return
        if (isTakingPhoto) return
        isTakingPhoto = true
        showFlashEffect = true
        cap.takePicture(
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val bmp = imageProxyToBitmap(image, isFront = rules.useFrontCamera)
                    image.close()
                    showFlashEffect = false
                    isTakingPhoto = false
                    if (bmp != null) {
                        onCapturedBitmap(bmp, isAuto || rules.quickSave)
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    showFlashEffect = false
                    isTakingPhoto = false
                }
            }
        )
    }

    // Bind CameraX whenever permission or lens facing changes
    LaunchedEffect(hasCameraPermission, rules.useFrontCamera, rules.aspectRatio) {
        if (!hasCameraPermission) return@LaunchedEffect
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            val provider = runCatching { providerFuture.get() }.getOrNull() ?: return@addListener
            val preview = Preview.Builder().build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }
            val capture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .setFlashMode(ImageCapture.FLASH_MODE_OFF)
                .build()
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            var lastAnalyzeMs = 0L
            analysis.setAnalyzer(analyzerExecutor) { proxy ->
                val now = System.currentTimeMillis()
                if (now - lastAnalyzeMs < 180L || isTakingPhoto) {
                    proxy.close()
                    return@setAnalyzer
                }
                lastAnalyzeMs = now
                val mediaImage = proxy.image
                if (mediaImage == null) {
                    proxy.close()
                    return@setAnalyzer
                }
                val rotation = proxy.imageInfo.rotationDegrees
                val input = InputImage.fromMediaImage(mediaImage, rotation)
                val imgW = if (rotation == 90 || rotation == 270) proxy.height else proxy.width
                val imgH = if (rotation == 90 || rotation == 270) proxy.width else proxy.height
                val luma = estimateLuminance(proxy)
                liveDetector.process(input)
                    .addOnSuccessListener { faces ->
                        val next = evaluateLiveGuide(
                            faces = faces,
                            imgW = imgW,
                            imgH = imgH,
                            ar = rules.aspectRatio,
                            avgLuma = luma,
                            isFront = rules.useFrontCamera,
                            hasTorch = hasFlash
                        )
                        liveGuide = next
                        if (next.isReady && rules.autoShoot && !isTakingPhoto) {
                            val c = Offset(next.normRect.centerX(), next.normRect.centerY())
                            val prev = lastCenter
                            lastCenter = c
                            if (prev != null && hypot(c.x - prev.x, c.y - prev.y) < 0.035f) {
                                stableCount++
                                if (stableCount >= 4) {
                                    stableCount = 0
                                    triggerCapture(isAuto = true)
                                }
                            } else {
                                stableCount = 1
                            }
                        } else {
                            stableCount = 0
                            lastCenter = null
                        }
                    }
                    .addOnCompleteListener {
                        proxy.close()
                    }
            }

            val selector = if (rules.useFrontCamera) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }
            runCatching {
                provider.unbindAll()
                val cam = provider.bindToLifecycle(lifecycleOwner, selector, preview, capture, analysis)
                camera = cam
                imageCapture = capture
                hasFlash = cam.cameraInfo.hasFlashUnit()
                torchOn = false
                val exp = cam.cameraInfo.exposureState
                if (exp.isExposureCompensationSupported) {
                    exposureRange = exp.exposureCompensationRange.lower..exp.exposureCompensationRange.upper
                    exposureStep = exp.exposureCompensationStep.toFloat()
                    exposureIndex = exp.exposureCompensationIndex
                } else {
                    exposureRange = null
                }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    val classStudents = uiState.studentsFor(cls.id)
    val progress = computeClassProgress(cls, classStudents, uiState.checks)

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
                            text = if (targetStudent != null) "No ${targetStudent.studentNo} için çekim"
                            else formatStatSummary(progress),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showPresetsSheet = true }) {
                        Icon(Icons.Filled.Tune, contentDescription = "Fotoğraf ayarı")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ProgressStrip(progress = progress)

            // Camera Preview Viewport
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF0A1116))
                    .pointerInput(camera) {
                        detectTapGestures { pos ->
                            val cam = camera ?: return@detectTapGestures
                            val factory = previewView.meteringPointFactory
                            val point = factory.createPoint(pos.x, pos.y)
                            val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
                                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                .build()
                            cam.cameraControl.startFocusAndMetering(action)
                            focusRingNorm = Offset(pos.x / size.width.coerceAtLeast(1), pos.y / size.height.coerceAtLeast(1))
                        }
                    }
            ) {
                if (hasCameraPermission) {
                    AndroidView(
                        factory = { previewView },
                        modifier = Modifier.fillMaxSize()
                    )
                    // Framing overlay with mask & oval
                    val frameColor = if (liveGuide.isReady) sc.ok else Color(0xFFF0B35A)
                    val animLeft by animateFloatAsState(liveGuide.normRect.left, tween(160), label = "l")
                    val animTop by animateFloatAsState(liveGuide.normRect.top, tween(160), label = "t")
                    val animRight by animateFloatAsState(liveGuide.normRect.right, tween(160), label = "r")
                    val animBottom by animateFloatAsState(liveGuide.normRect.bottom, tween(160), label = "b")

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val fl = (animLeft * size.width).coerceIn(0f, size.width)
                        val ft = (animTop * size.height).coerceIn(0f, size.height)
                        val fr = (animRight * size.width).coerceIn(fl + 10f, size.width)
                        val fb = (animBottom * size.height).coerceIn(ft + 10f, size.height)
                        val fw = fr - fl
                        val fh = fb - ft

                        val maskPath = Path().apply {
                            fillType = PathFillType.EvenOdd
                            addRect(Rect(0f, 0f, size.width, size.height))
                            addRoundRect(
                                androidx.compose.ui.geometry.RoundRect(
                                    left = fl, top = ft, right = fr, bottom = fb,
                                    cornerRadius = CornerRadius(18f, 18f)
                                )
                            )
                        }
                        drawPath(maskPath, color = Color(0x88060E14))
                        drawRoundRect(
                            color = frameColor,
                            topLeft = Offset(fl, ft),
                            size = Size(fw, fh),
                            cornerRadius = CornerRadius(18f, 18f),
                            style = Stroke(width = 6f)
                        )
                        // Oval face guide inside crop frame
                        drawOval(
                            color = Color.White.copy(alpha = 0.78f),
                            topLeft = Offset(fl + fw * 0.25f, ft + fh * 0.16f),
                            size = Size(fw * 0.50f, fh * 0.52f),
                            style = Stroke(
                                width = 3.5f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))
                            )
                        )
                        focusRingNorm?.let { f ->
                            drawCircle(
                                color = Color.White,
                                radius = 38f,
                                center = Offset(f.x * size.width, f.y * size.height),
                                style = Stroke(width = 3f)
                            )
                        }
                    }

                    // Live feedback chip
                    Surface(
                        color = if (liveGuide.isReady) sc.ok else Color(0xFFF0B35A),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 14.dp, start = 16.dp, end = 16.dp)
                    ) {
                        Text(
                            text = if (stableCount > 0 && rules.autoShoot) "Sabit durun… ($stableCount/4)" else liveGuide.message,
                            color = if (liveGuide.isReady) Color(0xFF04251A) else Color(0xFF2B1A00),
                            style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = showFlashEffect,
                        enter = fadeIn(tween(40)),
                        exit = fadeOut(tween(180))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.White.copy(alpha = 0.75f))
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            "Kamera izni verilmedi",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Fotoğraf çekmek için kamera izni verin veya galeriden fotoğraf seçin.",
                            color = Color(0xFFD5E1E8),
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                            Text("Kamera izni ver")
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = {
                            photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) {
                            Text("Galeriden seç", color = Color.White)
                        }
                    }
                }
            }

            // Exposure slider when supported
            exposureRange?.let { range ->
                val evText = String.format(TurkishLocale.TR, "%.1f", exposureIndex * exposureStep)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Pozlama $evText",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(86.dp)
                    )
                    Slider(
                        value = exposureIndex.toFloat(),
                        onValueChange = {
                            val idx = it.toInt().coerceIn(range.first, range.last)
                            exposureIndex = idx
                            camera?.cameraControl?.setExposureCompensationIndex(idx)
                        },
                        valueRange = range.first.toFloat()..range.last.toFloat(),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Bottom shutter bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.testTag("capture_gallery_btn")
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Galeri")
                }

                // Tactile shutter button
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .border(4.dp, MaterialTheme.colorScheme.onBackground, CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable(enabled = hasCameraPermission && !isTakingPhoto) {
                            triggerCapture(isAuto = false)
                        }
                        .padding(7.dp)
                        .testTag("capture_shutter_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }

                IconButton(
                    onClick = onFlipCamera,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .testTag("capture_flip_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Cameraswitch,
                        contentDescription = stringResource(R.string.cd_switch_camera),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Quick utility chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = rules.autoShoot,
                    onClick = onToggleAutoShoot,
                    label = { Text(if (rules.autoShoot) "Oto çekim: Açık" else "Oto çekim") },
                    leadingIcon = { Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                if (hasFlash && !rules.useFrontCamera) {
                    FilterChip(
                        selected = torchOn,
                        onClick = {
                            val next = !torchOn
                            torchOn = next
                            camera?.cameraControl?.enableTorch(next)
                        },
                        label = { Text(if (torchOn) "Fener açık" else "Fener") },
                        leadingIcon = {
                            Icon(
                                if (torchOn) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                                contentDescription = stringResource(R.string.cd_toggle_torch),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }
                FilterChip(
                    selected = false,
                    onClick = { showPresetsSheet = true },
                    label = { Text("${rules.width}×${rules.height}") }
                )
            }
        }
    }

    if (showPresetsSheet) {
        ModalBottomSheet(onDismissRequest = { showPresetsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Hazır fotoğraf ayarları", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Şu an: ${rules.width}×${rules.height} px · ${rules.minKB}–${rules.maxKB} KB",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PhotoPreset.ALL.forEach { preset ->
                    val active = rules.width == preset.width && rules.height == preset.height
                    if (active) {
                        Button(
                            onClick = {
                                onSelectPreset(preset)
                                showPresetsSheet = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("${preset.name} · ${preset.width}×${preset.height} px · ${preset.minKB}–${preset.maxKB} KB")
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                onSelectPreset(preset)
                                showPresetsSheet = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("${preset.name} · ${preset.width}×${preset.height} px · ${preset.minKB}–${preset.maxKB} KB")
                        }
                    }
                }
            }
        }
    }
}

private fun evaluateLiveGuide(
    faces: List<com.google.mlkit.vision.face.Face>,
    imgW: Int,
    imgH: Int,
    ar: Float,
    avgLuma: Double,
    isFront: Boolean,
    hasTorch: Boolean
): LiveGuideState {
    if (faces.isEmpty() || imgW <= 0 || imgH <= 0) {
        return LiveGuideState(
            message = "Yüz bulunamadı. Yüzü ovalin içine alın",
            isReady = false
        )
    }
    val best = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }!!
    val b = best.boundingBox
    val vw = imgW.toFloat()
    val vh = imgH.toFloat()

    val ch = (b.height() / 0.42f).coerceAtLeast(10f)
    var cw = ch * ar
    var dh = ch
    if (cw > vw) {
        cw = vw
        dh = cw / ar
    }
    if (dh > vh) {
        dh = vh
        cw = dh * ar
    }
    val cx = b.centerX().toFloat()
    val cy = b.centerY().toFloat() + ch * 0.06f
    val left = (cx - cw / 2f).coerceIn(0f, vw - cw)
    val top = (cy - dh / 2f).coerceIn(0f, vh - dh)
    val offset = abs((cx - cw / 2f) - left) + abs((cy - dh / 2f) - top)

    val normLeft = if (isFront) 1f - (left + cw) / vw else left / vw
    val normTop = top / vh
    val normRight = normLeft + cw / vw
    val normBottom = normTop + dh / vh

    val minCh = vh * 0.30f
    val (msg, ok) = when {
        faces.size > 1 -> "Karede birden fazla yüz var" to false
        avgLuma < 60.0 -> (if (hasTorch && !isFront) "Işık yetersiz. Feneri açın" else "Işık yetersiz. Aydınlık yere geçin") to false
        avgLuma > 215.0 -> "Ortam çok parlak. Işığı azaltın" to false
        b.height() / 0.42f > vh -> "Biraz uzaklaşın" to false
        b.height() / 0.42f < minCh -> "Biraz yaklaşın" to false
        offset > cw * 0.10f -> "Yüzü ortalayın" to false
        else -> "Hazır. Çekebilirsiniz" to true
    }

    return LiveGuideState(
        message = msg,
        isReady = ok,
        normRect = RectF(
            normLeft.coerceIn(0f, 0.9f),
            normTop.coerceIn(0f, 0.9f),
            normRight.coerceIn(0.1f, 1f),
            normBottom.coerceIn(0.1f, 1f)
        )
    )
}

private fun estimateLuminance(image: ImageProxy): Double {
    val plane = image.planes.firstOrNull() ?: return 128.0
    val buf = plane.buffer
    val size = buf.remaining()
    if (size <= 0) return 128.0
    val step = max(1, size / 256)
    var sum = 0.0
    var count = 0
    var i = 0
    while (i < size) {
        sum += (buf.get(i).toInt() and 0xFF)
        count++
        i += step
    }
    return if (count > 0) sum / count else 128.0
}

private fun imageProxyToBitmap(image: ImageProxy, isFront: Boolean): Bitmap? {
    return runCatching {
        val buffer = image.planes[0].buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val rot = image.imageInfo.rotationDegrees.toFloat()
        val matrix = Matrix()
        if (rot != 0f) matrix.postRotate(rot)
        if (isFront) matrix.postScale(-1f, 1f)
        val result = if (!matrix.isIdentity) {
            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also {
                if (it !== raw) raw.recycle()
            }
        } else raw
        val longest = max(result.width, result.height)
        if (longest > 2800) {
            val k = 2800f / longest
            Bitmap.createScaledBitmap(result, (result.width * k).toInt(), (result.height * k).toInt(), true).also {
                if (it !== result) result.recycle()
            }
        } else result
    }.getOrNull()
}
