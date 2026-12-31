package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.RectF
import android.view.Surface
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
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import com.example.data.PhotoStatus
import com.example.ui.components.StatusBadge
import com.example.ui.theme.JetBrainsMono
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
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.platform.LocalView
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
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
    onCapturedBitmap: (Bitmap, Boolean, String?) -> Unit,
    onQuickSaveBitmap: (Bitmap, String, (StudentEntity?) -> Unit) -> Unit,
    onPickedUri: (android.net.Uri, String?) -> Unit,
    onFlipCamera: () -> Unit,
    onToggleAutoShoot: () -> Unit,
    onSelectPreset: (PhotoPreset) -> Unit
) {
    val context = LocalContext.current
    val localView = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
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

    val classStudents = remember(uiState.students, cls.id) { uiState.studentsFor(cls.id) }
    var activeStudentId by remember(targetStudent?.id) { mutableStateOf(targetStudent?.id) }
    val activeStudent = remember(classStudents, activeStudentId) {
        classStudents.firstOrNull { it.id == activeStudentId }
    }
    val activeIndex = remember(classStudents, activeStudent?.id) {
        classStudents.indexOfFirst { it.id == activeStudent?.id }
    }
    var pendingCaptureBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showStudentPicker by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onPickedUri(uri, activeStudent?.id)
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
    var showShutterBlink by remember { mutableStateOf(false) }
    var isTakingPhoto by remember { mutableStateOf(false) }
    var captureErrorText by remember { mutableStateOf<String?>(null) }
    var focusRingNorm by remember { mutableStateOf<Offset?>(null) }
    var liveGuide by remember { mutableStateOf(LiveGuideState()) }
    var stableCount by remember { mutableIntStateOf(0) }
    var lastCenter by remember { mutableStateOf<Offset?>(null) }

    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    val captureExecutor = remember { Executors.newSingleThreadExecutor() }
    val isCapturingFlag = remember { AtomicBoolean(false) }
    val isDisposedFlag = remember { AtomicBoolean(false) }
    val liveDetector = remember {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setMinFaceSize(0.18f)
                .build()
        )
    }
    LaunchedEffect(captureErrorText) {
        if (captureErrorText != null) {
            delay(2500L)
            captureErrorText = null
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            isDisposedFlag.set(true)
            analyzerExecutor.shutdown()
            captureExecutor.shutdown()
            liveDetector.close()
            pendingCaptureBitmap?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    fun advanceToNextStudent(afterId: String?) {
        if (classStudents.isEmpty()) return
        val idx = classStudents.indexOfFirst { it.id == afterId }
        val rotated = if (idx >= 0) classStudents.drop(idx + 1) + classStudents.take(idx) else classStudents
        val nextMissing = rotated.firstOrNull { uiState.statusOf(it) == PhotoStatus.MISSING }
        val nextFallback = if (idx >= 0 && idx + 1 < classStudents.size) classStudents[idx + 1] else classStudents.firstOrNull()
        activeStudentId = (nextMissing ?: nextFallback)?.id
    }

    fun triggerCapture(isAuto: Boolean) {
        val cap = imageCapture ?: return
        if (pendingCaptureBitmap != null) return
        if (!isCapturingFlag.compareAndSet(false, true)) return
        isTakingPhoto = true
        captureErrorText = null
        // Brief dark shutter pulse (90ms) — never blocks the viewfinder with a stuck white screen
        coroutineScope.launch {
            showShutterBlink = true
            delay(90L)
            showShutterBlink = false
        }
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val targetIsFront = rules.useFrontCamera
        val targetStudentId = activeStudent?.id
        cap.takePicture(
            captureExecutor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val bmp = try {
                        imageProxyToBitmap(image, isFront = targetIsFront, maxDim = 1600)
                    } finally {
                        image.close()
                    }
                    mainExecutor.execute {
                        if (isDisposedFlag.get()) {
                            bmp?.let { if (!it.isRecycled) it.recycle() }
                            isCapturingFlag.set(false)
                            return@execute
                        }
                        isCapturingFlag.set(false)
                        isTakingPhoto = false
                        if (bmp != null) {
                            if (targetStudentId != null) {
                                pendingCaptureBitmap = bmp
                            } else {
                                onCapturedBitmap(bmp, isAuto || rules.quickSave, null)
                            }
                        } else {
                            captureErrorText = "Fotoğraf işlenemedi, tekrar deneyin"
                        }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    mainExecutor.execute {
                        isCapturingFlag.set(false)
                        if (!isDisposedFlag.get()) {
                            isTakingPhoto = false
                            captureErrorText = "Çekim başarısız, tekrar deneyin"
                        }
                    }
                }
            }
        )
    }

    // Bind CameraX whenever permission or lens facing changes
    LaunchedEffect(hasCameraPermission, rules.useFrontCamera, rules.aspectRatio) {
        if (!hasCameraPermission) return@LaunchedEffect
        val targetRotation = localView.display?.rotation ?: Surface.ROTATION_0
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            val provider = runCatching { providerFuture.get() }.getOrNull() ?: return@addListener
            val previewResSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .build()
            val captureResSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(
                    ResolutionStrategy(
                        android.util.Size(1600, 1200),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                    )
                )
                .build()
            val analysisResSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(
                    ResolutionStrategy(
                        android.util.Size(640, 480),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                    )
                )
                .build()
            val preview = Preview.Builder()
                .setResolutionSelector(previewResSelector)
                .setTargetRotation(targetRotation)
                .build()
                .also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
            val capture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .setFlashMode(ImageCapture.FLASH_MODE_OFF)
                .setJpegQuality(90)
                .setResolutionSelector(captureResSelector)
                .setTargetRotation(targetRotation)
                .build()
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(analysisResSelector)
                .setTargetRotation(targetRotation)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            var lastAnalyzeMs = 0L
            analysis.setAnalyzer(analyzerExecutor) { proxy ->
                val now = System.currentTimeMillis()
                if (now - lastAnalyzeMs < 200L || isCapturingFlag.get()) {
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
                        if (next.isReady && rules.autoShoot && !isCapturingFlag.get()) {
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
                    val range = exp.exposureCompensationRange.lower..exp.exposureCompensationRange.upper
                    exposureRange = range
                    exposureStep = exp.exposureCompensationStep.toFloat()
                    val initialEv = if (0 in range) 0 else exp.exposureCompensationIndex
                    exposureIndex = initialEv
                    cam.cameraControl.setExposureCompensationIndex(initialEv)
                } else {
                    exposureRange = null
                }
            }
        }, ContextCompat.getMainExecutor(context))
    }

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
                            text = if (activeStudent != null) "Seri çekim · No ${activeStudent.studentNo}"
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

            // Serial student switcher bar
            if (classStudents.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = {
                                val prev = if (activeIndex > 0) classStudents[activeIndex - 1] else classStudents.last()
                                activeStudentId = prev.id
                            },
                            modifier = Modifier.testTag("capture_prev_student_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Önceki öğrenci")
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showStudentPicker = true }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = activeStudent?.let { "No ${it.studentNo}" + if (it.fullName.isNotBlank()) " · ${it.fullName}" else "" }
                                    ?: "Öğrenci seç (otomatik numara)",
                                fontFamily = if (activeStudent != null) JetBrainsMono else null,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val sub = activeStudent?.let {
                                if (it.hasPhoto) "Mevcut fotoğraf var · onay = üzerine yaz" else "Eksik fotoğraf · seri çekime hazır"
                            } ?: "Dokunarak öğrenci seçin"
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (activeStudent?.hasPhoto == true) sc.warn else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = {
                                val next = if (activeIndex in 0 until classStudents.lastIndex) classStudents[activeIndex + 1] else classStudents.first()
                                activeStudentId = next.id
                            },
                            modifier = Modifier.testTag("capture_next_student_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Sonraki öğrenci")
                        }
                    }
                }
            }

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
                    val chipText = when {
                        captureErrorText != null -> captureErrorText!!
                        isTakingPhoto -> "Çekiliyor…"
                        stableCount > 0 && rules.autoShoot -> "Sabit durun… ($stableCount/4)"
                        else -> liveGuide.message
                    }
                    val chipColor = when {
                        captureErrorText != null -> Color(0xFFF28B82)
                        isTakingPhoto -> MaterialTheme.colorScheme.primaryContainer
                        liveGuide.isReady -> sc.ok
                        else -> Color(0xFFF0B35A)
                    }
                    val chipTextColor = when {
                        captureErrorText != null -> Color(0xFF410E0B)
                        isTakingPhoto -> MaterialTheme.colorScheme.onPrimaryContainer
                        liveGuide.isReady -> Color(0xFF04251A)
                        else -> Color(0xFF2B1A00)
                    }
                    Surface(
                        color = chipColor,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 14.dp, start = 16.dp, end = 16.dp)
                    ) {
                        Text(
                            text = chipText,
                            color = chipTextColor,
                            style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = showShutterBlink,
                        enter = fadeIn(tween(30)),
                        exit = fadeOut(tween(110))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.35f))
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
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isTakingPhoto) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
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

    // Instant Post-Capture Preview Overlay for Rapid Serial Mode
    pendingCaptureBitmap?.let { captured ->
        val st = activeStudent
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF0A1116)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().navigationBarsPadding().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF17242E),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = st?.let { "No ${it.studentNo}" + if (it.fullName.isNotBlank()) " · ${it.fullName}" else "" } ?: "Önizleme",
                            color = Color.White,
                            fontFamily = JetBrainsMono,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (st?.hasPhoto == true) {
                            Text(
                                "Bu öğrencinin mevcut fotoğrafı var; onaylarsanız yenilenir ve geçmişe eklenir.",
                                color = Color(0xFFF0B35A),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(16.dp)).background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = captured.asImageBitmap(),
                        contentDescription = "Çekilen fotoğraf önizlemesi",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (st != null) {
                    Button(
                        onClick = {
                            val bmp = captured
                            pendingCaptureBitmap = null
                            onQuickSaveBitmap(bmp, st.id) {
                                if (rules.serialAdvance) advanceToNextStudent(st.id)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("capture_approve_next_btn")
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (rules.serialAdvance) "Onayla ve Sonraki" else "Onayla ve Kaydet")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val bmp = captured
                            pendingCaptureBitmap = null
                            onCapturedBitmap(bmp, false, st?.id)
                        },
                        modifier = Modifier.weight(1f).testTag("capture_edit_btn")
                    ) {
                        Icon(Icons.Filled.Crop, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                        Spacer(Modifier.width(4.dp))
                        Text("Düzenle", color = Color.White, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            if (!captured.isRecycled) captured.recycle()
                            pendingCaptureBitmap = null
                        },
                        modifier = Modifier.weight(1f).testTag("capture_retake_btn")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                        Spacer(Modifier.width(4.dp))
                        Text("Yeniden çek", color = Color.White, maxLines = 1)
                    }
                    IconButton(
                        onClick = {
                            if (!captured.isRecycled) captured.recycle()
                            pendingCaptureBitmap = null
                        },
                        modifier = Modifier.testTag("capture_discard_btn")
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = "Sil", tint = Color(0xFFF28B82))
                    }
                }
            }
        }
    }

    if (showStudentPicker) {
        ModalBottomSheet(onDismissRequest = { showStudentPicker = false }) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Çekilecek öğrenciyi seç", style = MaterialTheme.typography.titleLarge)
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(classStudents, key = { it.id }) { st ->
                        val isSelected = st.id == activeStudent?.id
                        Surface(
                            onClick = {
                                activeStudentId = st.id
                                showStudentPicker = false
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "No ${st.studentNo}" + if (st.fullName.isNotBlank()) " · ${st.fullName}" else "",
                                    fontFamily = JetBrainsMono,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.weight(1f)
                                )
                                StatusBadge(status = uiState.statusOf(st))
                            }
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

private fun imageProxyToBitmap(image: ImageProxy, isFront: Boolean, maxDim: Int = 1600): Bitmap? {
    return runCatching {
        val buffer = image.planes[0].buffer
        buffer.rewind()
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        val largestBounds = max(bounds.outWidth, bounds.outHeight)
        while (largestBounds / (sample * 2) >= maxDim) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null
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
        if (longest > maxDim) {
            val k = maxDim.toFloat() / longest.toFloat()
            Bitmap.createScaledBitmap(
                result,
                (result.width * k).toInt().coerceAtLeast(1),
                (result.height * k).toInt().coerceAtLeast(1),
                true
            ).also {
                if (it !== result) result.recycle()
            }
        } else result
    }.getOrNull()
}
