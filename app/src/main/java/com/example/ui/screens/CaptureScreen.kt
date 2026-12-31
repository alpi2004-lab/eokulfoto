package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.RectF
import android.net.Uri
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
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.ClassEntity
import com.example.data.PhotoPreset
import com.example.data.PhotoStatus
import com.example.data.StudentEntity
import com.example.domain.CaptureQueueState
import com.example.domain.ImageEngine
import com.example.domain.TurkishLocale
import com.example.domain.computeClassProgress
import com.example.ui.MainUiState
import com.example.ui.components.ProgressStrip
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.OkulFotoThemeTokens
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

private data class LiveGuideState(
    val message: String = "Yüz aranıyor…",
    val isReady: Boolean = false,
    val normRect: RectF = RectF(0.15f, 0.12f, 0.85f, 0.88f)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaptureScreen(
    uiState: MainUiState,
    queueState: CaptureQueueState,
    cls: ClassEntity,
    targetStudent: StudentEntity?,
    onBack: () -> Unit,
    onCreateSpoolFile: () -> File,
    onBurstCaptureSpool: (StudentEntity, File, Int, Boolean, Boolean) -> Boolean,
    onRetryFailed: (String) -> Unit,
    onRetryAllFailed: () -> Unit,
    onDismissFailed: (String) -> Unit,
    onCapturedBitmap: (Bitmap, Boolean, String?) -> Unit,
    onQuickSaveBitmap: (Bitmap, String, (StudentEntity?) -> Unit) -> Unit,
    onPickedUri: (Uri, String?) -> Unit,
    onFlipCamera: () -> Unit,
    onToggleAutoShoot: () -> Unit,
    onToggleBurstMode: () -> Unit,
    onSelectPreset: (PhotoPreset) -> Unit
) {
    val context = LocalContext.current
    val localView = LocalView.current
    val haptic = LocalHapticFeedback.current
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

    // Default to targetStudent, or first missing student when entering burst capture directly.
    var activeStudentId by remember(cls.id, targetStudent?.id) {
        mutableStateOf(
            targetStudent?.id
                ?: if (rules.burstMode) {
                    classStudents.firstOrNull { uiState.statusOf(it) == PhotoStatus.MISSING }?.id
                } else null
        )
    }
    val activeStudent = remember(classStudents, activeStudentId) {
        classStudents.firstOrNull { it.id == activeStudentId }
    }
    val activeIndex = remember(classStudents, activeStudent?.id) {
        classStudents.indexOfFirst { it.id == activeStudent?.id }
    }

    // Preview next student in line so the photographer can call them up immediately.
    val nextStudent = remember(classStudents, activeStudent?.id, queueState.inFlightStudentIds, uiState.checks) {
        if (classStudents.isEmpty()) null
        else {
            val idx = classStudents.indexOfFirst { it.id == activeStudent?.id }
            val rotated = if (idx >= 0) classStudents.drop(idx + 1) + classStudents.take(idx) else classStudents
            rotated.firstOrNull {
                uiState.statusOf(it) == PhotoStatus.MISSING && it.id !in queueState.inFlightStudentIds
            } ?: rotated.firstOrNull { it.id != activeStudent?.id }
        }
    }

    var pendingCaptureBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showStudentPicker by remember { mutableStateOf(false) }
    var showExposureSlider by remember { mutableStateOf(false) }
    var pendingOverwriteStudentId by remember { mutableStateOf<String?>(null) }
    var confirmBadgeText by remember { mutableStateOf<String?>(null) }
    var captureErrorText by remember { mutableStateOf<String?>(null) }
    var cameraBindError by remember { mutableStateOf<String?>(null) }
    var effectiveFrontCamera by remember { mutableStateOf(rules.useFrontCamera) }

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

    // Auto-clear overwrite confirmation and transient status indicators.
    LaunchedEffect(pendingOverwriteStudentId) {
        if (pendingOverwriteStudentId != null) {
            delay(3200L)
            pendingOverwriteStudentId = null
        }
    }
    LaunchedEffect(confirmBadgeText) {
        if (confirmBadgeText != null) {
            delay(1300L)
            confirmBadgeText = null
        }
    }
    LaunchedEffect(captureErrorText) {
        if (captureErrorText != null) {
            delay(2500L)
            captureErrorText = null
        }
    }

    // Keep screen awake during continuous photo sessions.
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
    var isShutterBusy by remember { mutableStateOf(false) }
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

    fun advanceToNextStudent(afterId: String?, extraExcludeIds: Set<String> = emptySet()) {
        if (classStudents.isEmpty()) return
        val excluded = queueState.inFlightStudentIds + extraExcludeIds
        val idx = classStudents.indexOfFirst { it.id == afterId }
        val rotated = if (idx >= 0) classStudents.drop(idx + 1) + classStudents.take(idx) else classStudents
        val nextMissing = rotated.firstOrNull {
            uiState.statusOf(it) == PhotoStatus.MISSING && it.id !in excluded
        }
        val nextAny = rotated.firstOrNull { it.id != afterId && it.id !in excluded }
        if (nextMissing != null) {
            activeStudentId = nextMissing.id
        } else if (nextAny != null) {
            activeStudentId = nextAny.id
        }
    }

    fun triggerCapture(isAuto: Boolean) {
        val cap = imageCapture ?: return
        if (pendingCaptureBitmap != null) return

        val studentForShot = activeStudent
        val useBurstNow = rules.burstMode && studentForShot != null

        // Duplicate / accidental overwrite guard in rapid burst mode.
        var allowOverwrite = false
        if (useBurstNow && studentForShot != null) {
            if (studentForShot.id in queueState.inFlightStudentIds) {
                captureErrorText = "No ${studentForShot.studentNo} kaydediliyor…"
                return
            }
            if (studentForShot.hasPhoto) {
                if (pendingOverwriteStudentId == studentForShot.id) {
                    allowOverwrite = true
                    pendingOverwriteStudentId = null
                } else {
                    pendingOverwriteStudentId = studentForShot.id
                    captureErrorText = "Mevcut foto var · Üzerine yazmak için tekrar dokunun"
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    return
                }
            }
        }

        if (!isCapturingFlag.compareAndSet(false, true)) return
        isShutterBusy = true
        captureErrorText = null
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)

        // Short 80ms subtle dark shutter pulse — never blocks or blinds the viewfinder.
        coroutineScope.launch {
            showShutterBlink = true
            delay(80L)
            showShutterBlink = false
        }

        val mainExecutor = ContextCompat.getMainExecutor(context)
        val shotIsFront = effectiveFrontCamera
        val shotStudent = studentForShot
        val shotAllowOverwrite = allowOverwrite
        val shotBurst = useBurstNow
        val shotAuto = isAuto

        cap.takePicture(
            captureExecutor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val rotDeg = image.imageInfo.rotationDegrees
                    val spoolFile = runCatching {
                        val file = onCreateSpoolFile()
                        writeImageProxyJpeg(image, file)
                        file
                    }.getOrNull()
                    // Release camera frame buffer IMMEDIATELY so next capture can fire right away.
                    image.close()

                    if (spoolFile == null || !spoolFile.exists() || spoolFile.length() == 0L) {
                        spoolFile?.delete()
                        mainExecutor.execute {
                            isCapturingFlag.set(false)
                            if (!isDisposedFlag.get()) {
                                isShutterBusy = false
                                captureErrorText = "Görüntü alınamadı, tekrar deneyin"
                            }
                        }
                        return
                    }

                    if (shotBurst && shotStudent != null) {
                        mainExecutor.execute {
                            // Unlock camera shutter immediately; disk processing runs strictly off-thread.
                            isCapturingFlag.set(false)
                            if (isDisposedFlag.get()) {
                                spoolFile.delete()
                                return@execute
                            }
                            isShutterBusy = false
                            val queued = onBurstCaptureSpool(
                                shotStudent,
                                spoolFile,
                                rotDeg,
                                shotIsFront,
                                shotAllowOverwrite
                            )
                            if (queued) {
                                confirmBadgeText = "No ${shotStudent.studentNo}"
                                if (rules.serialAdvance) {
                                    advanceToNextStudent(
                                        afterId = shotStudent.id,
                                        extraExcludeIds = setOf(shotStudent.id)
                                    )
                                }
                            }
                        }
                    } else {
                        // Preview / Editor path: decode off-thread using shared ImageEngine helper.
                        val bmp = try {
                            ImageEngine.decodeSpoolJpeg(
                                file = spoolFile,
                                rotationDegrees = rotDeg,
                                isFront = shotIsFront,
                                maxDim = 1600
                            )
                        } finally {
                            spoolFile.delete()
                        }
                        mainExecutor.execute {
                            isCapturingFlag.set(false)
                            if (isDisposedFlag.get()) {
                                bmp?.let { if (!it.isRecycled) it.recycle() }
                                return@execute
                            }
                            isShutterBusy = false
                            if (bmp != null) {
                                if (shotStudent != null) {
                                    pendingCaptureBitmap = bmp
                                } else {
                                    onCapturedBitmap(bmp, shotAuto || rules.quickSave, null)
                                }
                            } else {
                                captureErrorText = "Fotoğraf işlenemedi, tekrar deneyin"
                            }
                        }
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    mainExecutor.execute {
                        isCapturingFlag.set(false)
                        if (!isDisposedFlag.get()) {
                            isShutterBusy = false
                            captureErrorText = "Çekim başarısız, tekrar deneyin"
                        }
                    }
                }
            }
        )
    }

    // Bind CameraX ONCE per permission / camera lens / target aspect ratio.
    // Never unbinds or restarts between consecutive student captures.
    LaunchedEffect(hasCameraPermission, rules.useFrontCamera, rules.aspectRatio) {
        if (!hasCameraPermission) return@LaunchedEffect
        cameraBindError = null
        val targetRotation = localView.display?.rotation ?: Surface.ROTATION_0
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            if (isDisposedFlag.get()) return@addListener
            val provider = runCatching { providerFuture.get() }.getOrElse {
                cameraBindError = "Kamera servisi başlatılamadı"
                return@addListener
            }

            // Pick requested lens with graceful hardware fallback if device lacks one camera.
            val preferred = if (rules.useFrontCamera) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }
            val fallback = if (rules.useFrontCamera) {
                CameraSelector.DEFAULT_BACK_CAMERA
            } else {
                CameraSelector.DEFAULT_FRONT_CAMERA
            }
            val selector = when {
                runCatching { provider.hasCamera(preferred) }.getOrDefault(false) -> {
                    effectiveFrontCamera = rules.useFrontCamera
                    preferred
                }
                runCatching { provider.hasCamera(fallback) }.getOrDefault(false) -> {
                    effectiveFrontCamera = !rules.useFrontCamera
                    fallback
                }
                else -> {
                    cameraBindError = "Bu cihazda kullanılabilir kamera bulunamadı"
                    return@addListener
                }
            }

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
                .also { it.surfaceProvider = previewView.surfaceProvider }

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
                if (now - lastAnalyzeMs < 200L || isCapturingFlag.get() || pendingCaptureBitmap != null) {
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
                            isFront = effectiveFrontCamera,
                            hasTorch = hasFlash
                        )
                        liveGuide = next
                        if (next.isReady && rules.autoShoot && !isCapturingFlag.get() && pendingCaptureBitmap == null) {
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
            }.onFailure {
                cameraBindError = "Kamera açılamadı: ${it.localizedMessage ?: "donanım hatası"}"
            }
        }, ContextCompat.getMainExecutor(context))
    }

    val progress = computeClassProgress(cls, classStudents, uiState.checks)
    // Live counters reflect queued in-flight captures immediately (no double-counting already-saved students).
    val inFlightMissingCount = remember(classStudents, queueState.inFlightStudentIds, uiState.checks) {
        classStudents.count {
            it.id in queueState.inFlightStudentIds && uiState.statusOf(it) == PhotoStatus.MISSING
        }
    }
    val liveTotal = progress.effectiveTotal
    val liveDone = (progress.doneCount + inFlightMissingCount).coerceAtMost(liveTotal.coerceAtLeast(progress.doneCount))
    val liveRemaining = (liveTotal - liveDone).coerceAtLeast(0)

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
                            text = "Toplam $liveTotal · Çekilen $liveDone · Kalan $liveRemaining",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("capture_live_counters")
                        )
                    }
                },
                actions = {
                    if (queueState.activeCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.padding(end = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "${queueState.activeCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = JetBrainsMono
                                )
                            }
                        }
                    }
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
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ProgressStrip(progress = progress)

            // Non-blocking retry bar when any background save failed.
            val failedList = queueState.failedJobs
            if (failedList.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth().testTag("capture_failed_banner")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        val firstFailed = failedList.first()
                        Text(
                            text = if (failedList.size == 1) "No ${firstFailed.job.studentNo} kaydedilemedi"
                            else "${failedList.size} fotoğraf kaydedilemedi",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                if (failedList.size == 1) onRetryFailed(firstFailed.job.jobId)
                                else onRetryAllFailed()
                            },
                            modifier = Modifier.testTag("capture_retry_failed_btn")
                        ) {
                            Text("Tekrar dene")
                        }
                        IconButton(
                            onClick = { onDismissFailed(firstFailed.job.jobId) }
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "Bildirimi kapat",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Current + next student switcher bar
            if (classStudents.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = {
                                pendingOverwriteStudentId = null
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
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = activeStudent?.let {
                                    "No ${it.studentNo}" + if (it.fullName.isNotBlank()) " · ${it.fullName}" else ""
                                } ?: "Öğrenci seç (otomatik numara)",
                                fontFamily = if (activeStudent != null) JetBrainsMono else null,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subText = when {
                                activeStudent != null && activeStudent.id in queueState.inFlightStudentIds ->
                                    "Arka planda kaydediliyor…"
                                pendingOverwriteStudentId == activeStudent?.id && activeStudent != null ->
                                    "Üzerine yazmak için tekrar dokunun"
                                activeStudent?.hasPhoto == true ->
                                    "Mevcut fotoğraf var · yeniden çekilebilir"
                                nextStudent != null ->
                                    "Sıradaki: No ${nextStudent.studentNo}" +
                                        if (nextStudent.fullName.isNotBlank()) " · ${nextStudent.fullName}" else ""
                                else -> "Dokunarak öğrenci seçin"
                            }
                            val subColor = when {
                                pendingOverwriteStudentId == activeStudent?.id -> MaterialTheme.colorScheme.error
                                activeStudent?.hasPhoto == true -> sc.warn
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Text(
                                text = subText,
                                style = MaterialTheme.typography.labelSmall,
                                color = subColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = {
                                pendingOverwriteStudentId = null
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
                            val action = FocusMeteringAction.Builder(
                                point,
                                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                            )
                                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                .build()
                            cam.cameraControl.startFocusAndMetering(action)
                            focusRingNorm = Offset(
                                pos.x / size.width.coerceAtLeast(1),
                                pos.y / size.height.coerceAtLeast(1)
                            )
                        }
                    }
            ) {
                if (hasCameraPermission && cameraBindError == null) {
                    AndroidView(
                        factory = { previewView },
                        modifier = Modifier.fillMaxSize()
                    )

                    // Lightweight framing guide canvas (no per-frame animation churn)
                    val frameColor = if (liveGuide.isReady) sc.ok else Color(0xFFF0B35A)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val fl = (liveGuide.normRect.left * size.width).coerceIn(0f, size.width)
                        val ft = (liveGuide.normRect.top * size.height).coerceIn(0f, size.height)
                        val fr = (liveGuide.normRect.right * size.width).coerceIn(fl + 10f, size.width)
                        val fb = (liveGuide.normRect.bottom * size.height).coerceIn(ft + 10f, size.height)
                        val fw = fr - fl
                        val fh = fb - ft

                        val maskPath = Path().apply {
                            fillType = PathFillType.EvenOdd
                            addRect(Rect(0f, 0f, size.width, size.height))
                            addRoundRect(
                                RoundRect(
                                    left = fl, top = ft, right = fr, bottom = fb,
                                    cornerRadius = CornerRadius(18f, 18f)
                                )
                            )
                        }
                        drawPath(maskPath, color = Color(0x7A060E14))
                        drawRoundRect(
                            color = frameColor,
                            topLeft = Offset(fl, ft),
                            size = Size(fw, fh),
                            cornerRadius = CornerRadius(18f, 18f),
                            style = Stroke(width = 5f)
                        )
                        drawOval(
                            color = Color.White.copy(alpha = 0.78f),
                            topLeft = Offset(fl + fw * 0.25f, ft + fh * 0.16f),
                            size = Size(fw * 0.50f, fh * 0.52f),
                            style = Stroke(
                                width = 3f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))
                            )
                        )
                        focusRingNorm?.let { f ->
                            drawCircle(
                                color = Color.White,
                                radius = 36f,
                                center = Offset(f.x * size.width, f.y * size.height),
                                style = Stroke(width = 3f)
                            )
                        }
                    }

                    // Compact green checkmark pill when a burst capture succeeds
                    androidx.compose.animation.AnimatedVisibility(
                        visible = confirmBadgeText != null,
                        enter = fadeIn(tween(60)),
                        exit = fadeOut(tween(180)),
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp)
                    ) {
                        Surface(
                            color = sc.ok,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = Color(0xFF04251A),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "${confirmBadgeText.orEmpty()} alındı",
                                    color = Color(0xFF04251A),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Live feedback chip
                    val chipText = when {
                        captureErrorText != null -> captureErrorText!!
                        isShutterBusy -> "Çekiliyor…"
                        stableCount > 0 && rules.autoShoot -> "Sabit durun… ($stableCount/4)"
                        else -> liveGuide.message
                    }
                    val chipColor = when {
                        captureErrorText != null -> Color(0xFFF28B82)
                        isShutterBusy -> MaterialTheme.colorScheme.primaryContainer
                        liveGuide.isReady -> sc.ok
                        else -> Color(0xFFF0B35A)
                    }
                    val chipTextColor = when {
                        captureErrorText != null -> Color(0xFF410E0B)
                        isShutterBusy -> MaterialTheme.colorScheme.onPrimaryContainer
                        liveGuide.isReady -> Color(0xFF04251A)
                        else -> Color(0xFF2B1A00)
                    }
                    Surface(
                        color = chipColor,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp, start = 16.dp, end = 16.dp)
                    ) {
                        Text(
                            text = chipText,
                            color = chipTextColor,
                            style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }

                    // Subtle 80ms shutter pulse
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showShutterBlink,
                        enter = fadeIn(tween(20)),
                        exit = fadeOut(tween(80))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.28f))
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
                            text = cameraBindError ?: "Kamera izni verilmedi",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (cameraBindError != null) {
                                "Kameraya erişilemiyor. Galeriden fotoğraf seçebilirsiniz."
                            } else {
                                "Fotoğraf çekmek için kamera izni verin veya galeriden fotoğraf seçin."
                            },
                            color = Color(0xFFD5E1E8),
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(16.dp))
                        if (cameraBindError == null) {
                            Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                                Text("Kamera izni ver")
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                        OutlinedButton(onClick = {
                            photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) {
                            Text("Galeriden seç", color = Color.White)
                        }
                    }
                }
            }

            // Optional collapsible exposure slider (keeps capture screen uncluttered during bursts)
            if (showExposureSlider) {
                exposureRange?.let { range ->
                    val evText = String.format(TurkishLocale.TR, "%.1f", exposureIndex * exposureStep)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "EV $evText",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMono,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(64.dp)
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
            }

            // Large ergonomic shutter bar (never disabled while background queue saves!)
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
                    modifier = Modifier.height(48.dp).testTag("capture_gallery_btn")
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Galeri")
                }

                // Oversized 84.dp shutter button
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .border(4.dp, MaterialTheme.colorScheme.onBackground, CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable(enabled = hasCameraPermission && cameraBindError == null && !isShutterBusy) {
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
                            .background(
                                if (pendingOverwriteStudentId == activeStudent?.id && activeStudent != null) {
                                    sc.warn
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isShutterBusy) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(28.dp)
                            )
                        } else if (rules.burstMode && activeStudent != null) {
                            Icon(
                                imageVector = Icons.Filled.Bolt,
                                contentDescription = "Seri çek",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(30.dp)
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

            // Horizontally scrollable compact utility chips strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = rules.burstMode,
                    onClick = onToggleBurstMode,
                    label = { Text(if (rules.burstMode) "Seri mod" else "Önizlemeli") },
                    leadingIcon = {
                        Icon(
                            Icons.Filled.Bolt,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.testTag("capture_burst_toggle_chip")
                )
                FilterChip(
                    selected = rules.autoShoot,
                    onClick = onToggleAutoShoot,
                    label = { Text(if (rules.autoShoot) "Oto: Açık" else "Oto çekim") },
                    leadingIcon = {
                        Icon(
                            Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
                if (hasFlash && !effectiveFrontCamera) {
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
                if (exposureRange != null) {
                    FilterChip(
                        selected = showExposureSlider,
                        onClick = { showExposureSlider = !showExposureSlider },
                        label = { Text("Pozlama") }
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

    // Instant Post-Capture Preview Overlay (used when user toggles Önizlemeli mode)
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
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Çekilecek öğrenciyi seç", style = MaterialTheme.typography.titleLarge)
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(classStudents, key = { it.id }) { st ->
                        val isSelected = st.id == activeStudent?.id
                        val isQueued = st.id in queueState.inFlightStudentIds
                        Surface(
                            onClick = {
                                pendingOverwriteStudentId = null
                                activeStudentId = st.id
                                showStudentPicker = false
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "No ${st.studentNo}" + if (st.fullName.isNotBlank()) " · ${st.fullName}" else "",
                                    fontFamily = JetBrainsMono,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isQueued) {
                                    Text(
                                        text = "Kuyrukta…",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                } else {
                                    com.example.ui.components.StatusBadge(status = uiState.statusOf(st))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun writeImageProxyJpeg(image: ImageProxy, outFile: File) {
    val buffer = image.planes[0].buffer
    buffer.rewind()
    val bytes = ByteArray(buffer.remaining())
    buffer.get(bytes)
    FileOutputStream(outFile).use { fos ->
        fos.write(bytes)
        fos.flush()
    }
}

private fun evaluateLiveGuide(
    faces: List<Face>,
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
