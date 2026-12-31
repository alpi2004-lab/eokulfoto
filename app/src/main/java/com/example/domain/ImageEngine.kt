package com.example.domain

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.example.data.AppRules
import com.example.data.BgMode
import com.example.data.EditParams
import com.example.data.FaceBoxNorm
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.ArrayDeque
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class QualityCheckItem(
    val id: String,
    val label: String,
    val passed: Boolean,
    val detail: String
)

data class QualityReport(
    val items: List<QualityCheckItem>
) {
    val passedCount: Int get() = items.count { it.passed }
    val allPassed: Boolean get() = items.all { it.passed }
    val warnings: List<QualityCheckItem> get() = items.filter { !it.passed }
}

data class DetectedFaceInfo(
    val count: Int,
    val box: RectF,
    val eyeRollDegrees: Float?,
    val headYawDegrees: Float?,
    val minEyeOpenProb: Float?
)

data class FaceAnalysisResult(
    val detected: DetectedFaceInfo?,
    val initialParams: EditParams,
    val flags: List<String>,
    val hintMessage: String,
    val isBlurry: Boolean,
    val qualityReport: QualityReport
)

data class ProcessedPhoto(
    val bitmap: Bitmap,
    val jpegBytes: ByteArray,
    val flags: List<String>,
    val bgApplied: Boolean
)

object ImageEngine {
    const val MAX_SRC_PX = 3200
    const val MAX_ORIG_SAVE_PX = 2400
    const val SHARP_MIN = 18.0

    private val stillDetector by lazy {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                .setMinFaceSize(0.12f)
                .build()
        )
    }

    fun decodeBitmapFromUri(context: Context, uri: Uri, maxDim: Int = MAX_SRC_PX): Bitmap? {
        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, decodeOpts)
        } ?: return null

        return applyExifAndCap(raw, orientation, maxDim)
    }

    fun decodeBitmapFromFile(file: File, maxDim: Int = MAX_SRC_PX): Bitmap? {
        if (!file.exists()) return null
        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
        val raw = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
        ) ?: return null

        return applyExifAndCap(raw, orientation, maxDim)
    }

    /**
     * Fast, memory-safe decoder for spooled CameraX JPEG files when rotationDegrees is already known.
     * Avoids redundant EXIF parsing and prevents OOM on high-megapixel camera sensors.
     */
    fun decodeSpoolJpeg(
        file: File,
        rotationDegrees: Int,
        isFront: Boolean,
        maxDim: Int = 1600
    ): Bitmap? {
        if (!file.exists() || file.length() == 0L) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
            val raw = BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
            ) ?: return null

            val matrix = Matrix()
            if (rotationDegrees != 0) matrix.postRotate(rotationDegrees.toFloat())
            if (isFront) matrix.postScale(-1f, 1f)
            val rotated = if (!matrix.isIdentity) {
                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also {
                    if (it !== raw) raw.recycle()
                }
            } else raw

            val longest = max(rotated.width, rotated.height)
            if (longest <= maxDim) return rotated
            val scale = maxDim.toFloat() / longest.toFloat()
            val dw = (rotated.width * scale).roundToInt().coerceAtLeast(1)
            val dh = (rotated.height * scale).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(rotated, dw, dh, true).also {
                if (it !== rotated) rotated.recycle()
            }
        }.getOrNull()
    }

    private fun computeInSampleSize(w: Int, h: Int, maxDim: Int): Int {
        var sample = 1
        val largest = max(w, h)
        while (largest / (sample * 2) >= maxDim) {
            sample *= 2
        }
        return sample
    }

    private fun applyExifAndCap(src: Bitmap, orientation: Int, maxDim: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
        }
        val rotated = if (!matrix.isIdentity) {
            Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true).also {
                if (it !== src) src.recycle()
            }
        } else src

        val longest = max(rotated.width, rotated.height)
        if (longest <= maxDim) return rotated
        val scale = maxDim.toFloat() / longest.toFloat()
        val dw = (rotated.width * scale).roundToInt().coerceAtLeast(1)
        val dh = (rotated.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(rotated, dw, dh, true).also {
            if (it !== rotated) rotated.recycle()
        }
    }

    suspend fun detectFaceStill(bitmap: Bitmap): DetectedFaceInfo? {
        val scale = min(1f, 720f / max(bitmap.width, bitmap.height).toFloat())
        val small = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).roundToInt().coerceAtLeast(1),
                (bitmap.height * scale).roundToInt().coerceAtLeast(1),
                true
            )
        } else bitmap

        return try {
            val image = InputImage.fromBitmap(small, 0)
            suspendCancellableCoroutine { cont ->
                stillDetector.process(image)
                    .addOnSuccessListener { faces ->
                        if (faces.isEmpty()) {
                            cont.resume(null)
                            return@addOnSuccessListener
                        }
                        val best = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
                        if (best == null) {
                            cont.resume(null)
                            return@addOnSuccessListener
                        }
                        val inv = 1f / scale
                        val b = best.boundingBox
                        val rect = RectF(
                            (b.left * inv).coerceIn(0f, bitmap.width.toFloat()),
                            (b.top * inv).coerceIn(0f, bitmap.height.toFloat()),
                            (b.right * inv).coerceIn(0f, bitmap.width.toFloat()),
                            (b.bottom * inv).coerceIn(0f, bitmap.height.toFloat())
                        )
                        val leftEye = best.getLandmark(FaceLandmark.LEFT_EYE)?.position
                        val rightEye = best.getLandmark(FaceLandmark.RIGHT_EYE)?.position
                        val eyeRoll = if (leftEye != null && rightEye != null) {
                            val (p1, p2) = if (leftEye.x <= rightEye.x) leftEye to rightEye else rightEye to leftEye
                            (atan2((p2.y - p1.y).toDouble(), (p2.x - p1.x).toDouble()) * 180.0 / PI).toFloat()
                        } else {
                            best.headEulerAngleZ
                        }
                        val leftProb = best.leftEyeOpenProbability
                        val rightProb = best.rightEyeOpenProbability
                        val minEye = listOfNotNull(leftProb, rightProb).minOrNull()
                        cont.resume(
                            DetectedFaceInfo(
                                count = faces.size,
                                box = rect,
                                eyeRollDegrees = eyeRoll,
                                headYawDegrees = best.headEulerAngleY,
                                minEyeOpenProb = minEye
                            )
                        )
                    }
                    .addOnFailureListener {
                        cont.resume(null)
                    }
            }
        } finally {
            if (small !== bitmap) small.recycle()
        }
    }

    suspend fun analyzeAndPrepare(src: Bitmap, rules: AppRules): FaceAnalysisResult {
        val detected = detectFaceStill(src)
        val ar = rules.aspectRatio
        val sw = src.width.toFloat()
        val sh = src.height.toFloat()
        val baseCw = min(sw, sh * ar)

        var cx = 0.5f
        var cy = 0.5f
        var zoom = 1f
        var fine = 0f
        var boxNorm: FaceBoxNorm? = null
        val flags = mutableListOf<String>()
        val notes = mutableListOf<String>()

        if (detected != null) {
            val box = detected.box
            val ch = (box.height() / 0.42f).coerceAtLeast(10f)
            val cw = ch * ar
            zoom = (baseCw / cw).coerceIn(1f, 4f)
            cx = ((box.centerX()) / sw).coerceIn(0.05f, 0.95f)
            cy = ((box.centerY() + ch * 0.06f) / sh).coerceIn(0.05f, 0.95f)
            boxNorm = FaceBoxNorm(
                left = box.left / sw,
                top = box.top / sh,
                width = box.width() / sw,
                height = box.height() / sh
            )
            notes.add("Yüz otomatik ortalandı.")

            val deg = detected.eyeRollDegrees
            if (deg != null) {
                val correction = -deg
                if (abs(correction) in 2.5f..15f) {
                    fine = (correction * 2f).roundToInt() / 2f
                    notes.add("Baş eğikliği düzeltildi (${formatDeg(fine)}).")
                }
            }

            if (detected.count > 1) {
                flags.add("Birden fazla yüz")
                notes.add("Karede birden fazla yüz tespit edildi.")
            }
            val eyeProb = detected.minEyeOpenProb
            if (eyeProb != null && eyeProb < 0.25f) {
                flags.add("Gözler kapalı")
                notes.add("Gözler kapalı görünüyor.")
            }
            val yaw = detected.headYawDegrees
            if (yaw != null && abs(yaw) > 22f) {
                flags.add("Yana dönük")
                notes.add("Yüz yana dönük görünüyor.")
            }
        } else {
            notes.add("Sürükleyip yakınlaştırarak yüzü oval içine alın.")
        }

        val sharpScore = computeSharpness(src, detected?.box)
        val lightMetrics = measureLightingAndBacklight(src, detected?.box)
        val bgUniformity = measureBackgroundUniformity(src)

        val params = EditParams(
            cx = cx,
            cy = cy,
            zoom = zoom,
            rotation90 = 0,
            fineAngle = fine,
            brightness = 0,
            autoLight = rules.autoLight,
            whiteBalance = rules.autoWhiteBalance,
            portrait = rules.defaultPortrait,
            sharpness = rules.defaultSharpness,
            bgMode = rules.defaultBg,
            faceBox = boxNorm
        )

        val rc = computeCropRect(src.width, src.height, ar, params)
        val report = evaluateQuality(
            srcWidth = src.width,
            srcHeight = src.height,
            cropHeightPx = rc.cropH,
            detected = detected,
            sharpnessScore = sharpScore,
            faceMeanLum = lightMetrics.faceMean,
            borderMeanLum = lightMetrics.borderMean,
            bgUniformityRatio = bgUniformity,
            rules = rules
        )

        val blurry = sharpScore < SHARP_MIN
        if (blurry && !flags.contains("Bulanık")) {
            flags.add("Bulanık")
            notes.add("Görüntü bulanık görünüyor; tekrar çekmeniz önerilir.")
        }
        val lightingIssue = report.items.firstOrNull { it.id == "lighting" && !it.passed }
        if (lightingIssue != null && !flags.contains("Aydınlatma")) {
            flags.add("Aydınlatma")
            notes.add(lightingIssue.detail)
        }
        if (rc.cropH < rules.height * 1.5f) {
            notes.add("Çözünürlük düşük; daha yakından çekin.")
        }
        val orientIssue = report.items.firstOrNull { it.id == "orientation" && !it.passed }
        if (orientIssue != null) {
            notes.add(orientIssue.detail)
        }

        return FaceAnalysisResult(
            detected = detected,
            initialParams = params.copy(
                cx = rc.clampedCx / sw,
                cy = rc.clampedCy / sh,
                zoom = rc.clampedZoom
            ),
            flags = flags,
            hintMessage = notes.joinToString(" "),
            isBlurry = blurry || flags.isNotEmpty(),
            qualityReport = report
        )
    }

    data class LightingMetrics(val faceMean: Float, val borderMean: Float)

    private fun measureLightingAndBacklight(src: Bitmap, faceBox: RectF?): LightingMetrics {
        val sw = src.width
        val sh = src.height
        val target = 64
        val small = Bitmap.createScaledBitmap(src, target, target, true)
        val px = IntArray(target * target)
        small.getPixels(px, 0, target, 0, 0, target, target)
        small.recycle()

        fun lumOf(c: Int): Float = 0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)

        val bx0 = ((faceBox?.left ?: (sw * 0.28f)) / sw * target).toInt().coerceIn(0, target - 1)
        val by0 = ((faceBox?.top ?: (sh * 0.20f)) / sh * target).toInt().coerceIn(0, target - 1)
        val bx1 = ((faceBox?.right ?: (sw * 0.72f)) / sw * target).toInt().coerceIn(bx0 + 1, target)
        val by1 = ((faceBox?.bottom ?: (sh * 0.72f)) / sh * target).toInt().coerceIn(by0 + 1, target)

        var fSum = 0.0; var fN = 0
        var bSum = 0.0; var bN = 0
        for (y in 0 until target) {
            for (x in 0 until target) {
                val l = lumOf(px[y * target + x])
                if (x in bx0 until bx1 && y in by0 until by1) {
                    fSum += l; fN++
                } else if (x < 6 || x >= target - 6 || y < 6) {
                    bSum += l; bN++
                }
            }
        }
        val faceMean = if (fN > 0) (fSum / fN).toFloat() else 128f
        val borderMean = if (bN > 0) (bSum / bN).toFloat() else faceMean
        return LightingMetrics(faceMean, borderMean)
    }

    private fun measureBackgroundUniformity(src: Bitmap): Float {
        val target = 48
        val small = Bitmap.createScaledBitmap(src, target, target, true)
        val px = IntArray(target * target)
        small.getPixels(px, 0, target, 0, 0, target, target)
        small.recycle()

        val lums = ArrayList<Float>()
        for (y in 0 until (target * 0.55f).toInt()) {
            for (x in 0 until target) {
                if (y < 4 || x < 4 || x >= target - 4) {
                    val c = px[y * target + x]
                    lums.add(0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c))
                }
            }
        }
        if (lums.size < 16) return 1f
        val sorted = lums.toFloatArray().also { it.sort() }
        val med = sorted[sorted.size / 2]
        val close = lums.count { abs(it - med) < 28f }
        return close.toFloat() / lums.size.toFloat()
    }

    fun evaluateQuality(
        srcWidth: Int,
        srcHeight: Int,
        cropHeightPx: Float,
        detected: DetectedFaceInfo?,
        sharpnessScore: Double,
        faceMeanLum: Float,
        borderMeanLum: Float,
        bgUniformityRatio: Float,
        rules: AppRules
    ): QualityReport {
        val items = mutableListOf<QualityCheckItem>()

        // 1. Yüz kadrajda
        val facePresent = detected != null && detected.count == 1
        items.add(
            QualityCheckItem(
                id = "face_present",
                label = "Yüz kadrajda",
                passed = facePresent,
                detail = when {
                    detected == null -> "Yüz tespit edilemedi; öğrenciyi doğrudan kameraya çevirin."
                    detected.count > 1 -> "Karede ${detected.count} yüz var; yalnızca 1 öğrenci olmalı."
                    else -> "Tek yüz başarıyla algılandı."
                }
            )
        )

        // 2. Yüz görünürlüğü (göz açıklığı ve açı)
        val eyeOk = detected?.minEyeOpenProb?.let { it >= 0.25f } ?: true
        val yawOk = detected?.headYawDegrees?.let { abs(it) <= 22f } ?: true
        val visibilityOk = detected != null && eyeOk && yawOk
        items.add(
            QualityCheckItem(
                id = "face_visibility",
                label = "Yüz görünürlüğü",
                passed = visibilityOk,
                detail = when {
                    detected == null -> "Yüz görünürlüğü ölçülemedi."
                    !eyeOk -> "Gözler kapalı veya yarı kapalı görünüyor."
                    !yawOk -> "Yüz yana dönük; kameraya düz bakın."
                    else -> "Gözler açık ve baş yönü uygun."
                }
            )
        )

        // 3. Bulanıklık
        val sharpOk = sharpnessScore >= SHARP_MIN
        items.add(
            QualityCheckItem(
                id = "sharpness",
                label = "Netlik",
                passed = sharpOk,
                detail = if (sharpOk) "Netlik yeterli (skor ${sharpnessScore.roundToInt()})."
                else "Görüntü bulanık (skor ${sharpnessScore.roundToInt()}); yeniden çekin."
            )
        )

        // 4. Aydınlatma ve ters ışık
        val tooDark = faceMeanLum < 68f
        val tooBright = faceMeanLum > 225f
        val backlit = (borderMeanLum - faceMeanLum) > 58f
        val lightOk = !tooDark && !tooBright && !backlit
        items.add(
            QualityCheckItem(
                id = "lighting",
                label = "Aydınlatma",
                passed = lightOk,
                detail = when {
                    tooDark -> "Yüz çok karanlık; ışık kaynağına dönün."
                    tooBright -> "Aşırı parlak/patlama var; ışığı yumuşatın."
                    backlit -> "Ters ışık tespit edildi; pencereyi arkadan almayın."
                    else -> "Işık dengesi uygun."
                }
            )
        )

        // 5. Çözünürlük
        val minRequiredH = rules.height * 1.5f
        val resOk = cropHeightPx >= minRequiredH && srcWidth >= rules.width && srcHeight >= rules.height
        items.add(
            QualityCheckItem(
                id = "resolution",
                label = "Çözünürlük",
                passed = resOk,
                detail = if (resOk) "${srcWidth}×${srcHeight} px (hedef ${rules.width}×${rules.height} için yeterli)."
                else "Çözünürlük düşük; öğrenciye biraz daha yaklaşın."
            )
        )

        // 6. Arka plan uygunluğu
        val bgOk = bgUniformityRatio >= 0.55f
        items.add(
            QualityCheckItem(
                id = "background",
                label = "Arka plan",
                passed = bgOk,
                detail = if (bgOk) "Arka plan yeterince sade ve homojen."
                else "Arka plan karışık; düz renkli duvar önünde çekim yapın."
            )
        )

        // 7. Dikey / yatay yön uyumu
        val targetPortrait = rules.height >= rules.width
        val srcPortrait = srcHeight >= srcWidth
        val orientOk = targetPortrait == srcPortrait
        items.add(
            QualityCheckItem(
                id = "orientation",
                label = "Yön uyumu",
                passed = orientOk,
                detail = if (orientOk) {
                    if (targetPortrait) "Dikey çekim hedef oranla uyumlu." else "Yatay çekim hedef oranla uyumlu."
                } else {
                    if (targetPortrait) "Yatay çekilmiş; dikey hedef için kırpma veya döndürme gerekir."
                    else "Dikey çekilmiş; yatay hedef için döndürme gerekir."
                }
            )
        )

        // 8. Yüzün kadrajda konumu
        val posOk = if (detected != null && srcWidth > 0 && srcHeight > 0) {
            val fcx = detected.box.centerX() / srcWidth.toFloat()
            val fcy = detected.box.centerY() / srcHeight.toFloat()
            val fRatio = detected.box.height() / srcHeight.toFloat()
            fcx in 0.22f..0.78f && fcy in 0.16f..0.78f && fRatio >= 0.14f
        } else false
        items.add(
            QualityCheckItem(
                id = "positioning",
                label = "Yüz konumu",
                passed = posOk,
                detail = when {
                    detected == null -> "Yüz kadrajda hizalanamadı."
                    !posOk -> "Yüz kenara yakın veya uzak; otomatik kırpma ile ortalayın."
                    else -> "Yüz kadraj içinde dengeli konumda."
                }
            )
        )

        return QualityReport(items)
    }

    private fun formatDeg(d: Float): String {
        val text = if (d % 1f == 0f) d.toInt().toString() else String.format(TurkishLocale.TR, "%.1f", d)
        return "$text°"
    }

    /**
     * Exact rotation-aware crop rectangle.
     * Fixes the HTML bug where rotating 90 degrees left base crop width unadjusted,
     * causing sudden zoom clamping or out-of-bounds jumps.
     */
    data class CropGeometry(
        val cropW: Float,
        val cropH: Float,
        val baseCropW: Float,
        val clampedCx: Float,
        val clampedCy: Float,
        val clampedZoom: Float,
        val rotationDeg: Float
    )

    fun computeCropRect(srcW: Int, srcH: Int, aspectRatio: Float, params: EditParams): CropGeometry {
        val sw = srcW.toFloat().coerceAtLeast(1f)
        val sh = srcH.toFloat().coerceAtLeast(1f)
        val ar = aspectRatio.coerceAtLeast(0.1f)
        val theta = params.totalRotation * PI / 180.0
        val co = abs(cos(theta)).toFloat()
        val si = abs(sin(theta)).toFloat()

        // Maximum inscribed crop width at zoom = 1 given the current rotation
        val maxFitByW = sw / (co + si / ar).coerceAtLeast(0.001f)
        val maxFitByH = sh / (si + co / ar).coerceAtLeast(0.001f)
        val baseCw = min(maxFitByW, maxFitByH).coerceAtLeast(1f)

        val zoom = params.zoom.coerceIn(1f, 4f)
        val cw = (baseCw / zoom).coerceAtLeast(1f)
        val ch = (cw / ar).coerceAtLeast(1f)

        val hw = (cw * co + ch * si) / 2f
        val hh = (cw * si + ch * co) / 2f

        val rawCx = params.cx * sw
        val rawCy = params.cy * sh
        val cx = if (hw * 2f >= sw) sw / 2f else rawCx.coerceIn(hw, sw - hw)
        val cy = if (hh * 2f >= sh) sh / 2f else rawCy.coerceIn(hh, sh - hh)

        return CropGeometry(
            cropW = cw,
            cropH = ch,
            baseCropW = baseCw,
            clampedCx = cx,
            clampedCy = cy,
            clampedZoom = zoom,
            rotationDeg = params.totalRotation
        )
    }

    fun renderPreview(
        src: Bitmap,
        params: EditParams,
        rules: AppRules,
        previewWidth: Int = 420
    ): Bitmap {
        val ar = rules.aspectRatio
        val pw = previewWidth.coerceIn(180, 640)
        val ph = (pw / ar).roundToInt().coerceAtLeast(1)
        val cropped = drawCroppedBitmap(src, params, ar, pw, ph)
        applyColorPipeline(cropped, params, rules, isFinal = false)
        return cropped
    }

    fun renderFinalAndEncode(
        src: Bitmap,
        params: EditParams,
        rules: AppRules,
        existingFlags: List<String> = emptyList()
    ): ProcessedPhoto {
        val ar = rules.aspectRatio
        val geom = computeCropRect(src.width, src.height, ar, params)
        val stageMaxW = max(rules.width * 2, min(1600, geom.cropW.roundToInt()))
        val stageW = stageMaxW.coerceAtLeast(rules.width)
        val stageH = (stageW / ar).roundToInt().coerceAtLeast(rules.height)

        var work = drawCroppedBitmap(src, params, ar, stageW, stageH)
        // Progressive 2x box downsampling down to <= 4x target before final Lanczos-3 pass
        while (work.width / 2 >= rules.width * 4 && work.height / 2 >= rules.height * 4) {
            val next = Bitmap.createScaledBitmap(work, work.width / 2, work.height / 2, true)
            work.recycle()
            work = next
        }
        val finalBmp = if (work.width != rules.width || work.height != rules.height) {
            lanczos3Scale(work, rules.width, rules.height).also { work.recycle() }
        } else work

        val bgApplied = applyColorPipeline(finalBmp, params, rules, isFinal = true)
        val flags = existingFlags.toMutableList()
        if (params.bgMode != BgMode.NONE && !bgApplied && !flags.contains("Arka plan uygulanamadı")) {
            flags.add("Arka plan uygulanamadı")
        } else if (bgApplied) {
            flags.remove("Arka plan uygulanamadı")
        }

        val jpeg = encodeToSizeBounds(finalBmp, rules)
        return ProcessedPhoto(
            bitmap = finalBmp,
            jpegBytes = jpeg,
            flags = flags,
            bgApplied = bgApplied
        )
    }

    fun saveOriginalBytes(src: Bitmap): ByteArray {
        val longest = max(src.width, src.height)
        val bmp = if (longest > MAX_ORIG_SAVE_PX) {
            val k = MAX_ORIG_SAVE_PX.toFloat() / longest.toFloat()
            Bitmap.createScaledBitmap(
                src,
                (src.width * k).roundToInt().coerceAtLeast(1),
                (src.height * k).roundToInt().coerceAtLeast(1),
                true
            )
        } else src
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
        if (bmp !== src) bmp.recycle()
        return out.toByteArray()
    }

    private fun drawCroppedBitmap(
        src: Bitmap,
        params: EditParams,
        ar: Float,
        outW: Int,
        outH: Int
    ): Bitmap {
        val geom = computeCropRect(src.width, src.height, ar, params)
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)

        val scale = outW.toFloat() / geom.cropW
        val matrix = Matrix().apply {
            postTranslate(-geom.clampedCx, -geom.clampedCy)
            postRotate(geom.rotationDeg)
            postScale(scale, scale)
            postTranslate(outW / 2f, outH / 2f)
        }
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        canvas.drawBitmap(src, matrix, paint)
        return out
    }

    private fun applyColorPipeline(
        bmp: Bitmap,
        params: EditParams,
        rules: AppRules,
        isFinal: Boolean
    ): Boolean {
        if (params.whiteBalance) applyWhiteBalance(bmp)
        if (params.autoLight || params.brightness != 0) {
            applyAutoLevelsAndBrightness(bmp, params.autoLight, params.brightness)
        }
        if (params.portrait > 0) {
            applyPortraitRetouch(bmp, params.portrait / 100f)
        }
        if (params.sharpness > 0) {
            val scaleFactor = max(1f, bmp.width.toFloat() / rules.width.coerceAtLeast(1).toFloat())
            applyUnsharpMask(bmp, sigma = 0.7f * scaleFactor, amount = 0.9f * (params.sharpness / 100f))
        }
        return if (params.bgMode != BgMode.NONE) {
            applyBackgroundReplacement(bmp, params.bgMode, params.faceBox, params, rules)
        } else {
            true
        }
    }

    fun computeSharpness(src: Bitmap, box: RectF?): Double {
        val sw = src.width
        val sh = src.height
        if (sw < 16 || sh < 16) return 100.0
        val left = (box?.left?.toInt() ?: 0).coerceIn(0, sw - 8)
        val top = (box?.top?.toInt() ?: 0).coerceIn(0, sh - 8)
        val w = (box?.width()?.toInt() ?: sw).coerceIn(8, sw - left)
        val h = (box?.height()?.toInt() ?: sh).coerceIn(8, sh - top)

        val targetW = 96
        val targetH = ((targetW.toFloat() * h / w).roundToInt()).coerceAtLeast(8)
        val roi = Bitmap.createBitmap(src, left, top, w, h)
        val scaled = Bitmap.createScaledBitmap(roi, targetW, targetH, true)
        if (roi !== src) roi.recycle()

        val px = IntArray(targetW * targetH)
        scaled.getPixels(px, 0, targetW, 0, 0, targetW, targetH)
        scaled.recycle()

        val lum = FloatArray(px.size) { i ->
            val c = px[i]
            0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)
        }
        var sum = 0.0
        var sumSq = 0.0
        var n = 0
        for (y in 1 until targetH - 1) {
            val row = y * targetW
            for (x in 1 until targetW - 1) {
                val k = row + x
                val v = (4f * lum[k] - lum[k - 1] - lum[k + 1] - lum[k - targetW] - lum[k + targetW]).toDouble()
                sum += v
                sumSq += v * v
                n++
            }
        }
        if (n == 0) return 100.0
        val mean = sum / n
        return (sumSq / n) - (mean * mean)
    }

    private fun lanczos3Scale(src: Bitmap, dw: Int, dh: Int): Bitmap {
        val sw = src.width
        val sh = src.height
        val pixels = IntArray(sw * sh)
        src.getPixels(pixels, 0, sw, 0, 0, sw, sh)
        val a = 3.0

        fun kernel(x: Double): Double {
            if (x == 0.0) return 1.0
            if (x <= -a || x >= a) return 0.0
            val p = PI * x
            return a * sin(p) * sin(p / a) / (p * p)
        }

        class Tap(val start: Int, val weights: DoubleArray)

        fun buildTaps(n: Int, m: Int): Array<Tap> {
            val sc = n.toDouble() / m.toDouble()
            val f = max(1.0, sc)
            val sup = a * f
            return Array(m) { i ->
                val center = (i + 0.5) * sc
                val s = max(0, floor(center - sup).toInt())
                val e = min(n - 1, ceil(center + sup).toInt())
                val ws = DoubleArray(e - s + 1)
                var sum = 0.0
                for (j in s..e) {
                    val v = kernel((j + 0.5 - center) / f)
                    ws[j - s] = v
                    sum += v
                }
                if (sum != 0.0) {
                    for (k in ws.indices) ws[k] /= sum
                }
                Tap(s, ws)
            }
        }

        val wx = buildTaps(sw, dw)
        val wy = buildTaps(sh, dh)
        val tmp = FloatArray(dw * sh * 3)

        for (y in 0 until sh) {
            val row = y * sw
            val outRow = y * dw * 3
            for (x in 0 until dw) {
                val tap = wx[x]
                var r = 0.0
                var g = 0.0
                var b = 0.0
                val ws = tap.weights
                for (k in ws.indices) {
                    val c = pixels[row + tap.start + k]
                    val w = ws[k]
                    r += Color.red(c) * w
                    g += Color.green(c) * w
                    b += Color.blue(c) * w
                }
                val idx = outRow + x * 3
                tmp[idx] = r.toFloat()
                tmp[idx + 1] = g.toFloat()
                tmp[idx + 2] = b.toFloat()
            }
        }

        val outPixels = IntArray(dw * dh)
        for (y in 0 until dh) {
            val tap = wy[y]
            val ws = tap.weights
            val row = y * dw
            for (x in 0 until dw) {
                var r = 0.0
                var g = 0.0
                var b = 0.0
                for (k in ws.indices) {
                    val idx = ((tap.start + k) * dw + x) * 3
                    val w = ws[k]
                    r += tmp[idx] * w
                    g += tmp[idx + 1] * w
                    b += tmp[idx + 2] * w
                }
                outPixels[row + x] = Color.rgb(
                    r.roundToInt().coerceIn(0, 255),
                    g.roundToInt().coerceIn(0, 255),
                    b.roundToInt().coerceIn(0, 255)
                )
            }
        }

        return Bitmap.createBitmap(outPixels, dw, dh, Bitmap.Config.ARGB_8888)
    }

    private fun applyWhiteBalance(bmp: Bitmap) {
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)

        var rSum = 0.0
        var gSum = 0.0
        var bSum = 0.0
        var n = 0
        for (c in px) {
            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)
            val y = 0.299 * r + 0.587 * g + 0.114 * b
            val cb = 128.0 - 0.1687 * r - 0.3313 * g + 0.5 * b
            val cr = 128.0 + 0.5 * r - 0.4187 * g - 0.0813 * b
            if (y < 35 || y > 235 || (cr in 135.0..180.0 && cb in 85.0..135.0)) continue
            rSum += r
            gSum += g
            bSum += b
            n++
        }
        if (n < px.size * 0.12) return
        val rMean = rSum / n
        val gMean = gSum / n
        val bMean = bSum / n
        val avg = (rMean + gMean + bMean) / 3.0
        val kr = (1.0 + (avg / max(1.0, rMean) - 1.0) * 0.7).coerceIn(0.88, 1.15)
        val kg = (1.0 + (avg / max(1.0, gMean) - 1.0) * 0.7).coerceIn(0.88, 1.15)
        val kb = (1.0 + (avg / max(1.0, bMean) - 1.0) * 0.7).coerceIn(0.88, 1.15)

        for (i in px.indices) {
            val c = px[i]
            px[i] = Color.rgb(
                (Color.red(c) * kr).roundToInt().coerceIn(0, 255),
                (Color.green(c) * kg).roundToInt().coerceIn(0, 255),
                (Color.blue(c) * kb).roundToInt().coerceIn(0, 255)
            )
        }
        bmp.setPixels(px, 0, w, 0, 0, w, h)
    }

    private fun applyAutoLevelsAndBrightness(bmp: Bitmap, autoLight: Boolean, brightness: Int) {
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)

        var lo = 0f
        var gain = 1f
        if (autoLight) {
            val hist = IntArray(256)
            var sum = 0.0
            for (c in px) {
                val l = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)).roundToInt().coerceIn(0, 255)
                hist[l]++
                sum += l
            }
            val n = px.size
            var acc = 0
            var p1 = 0
            var p99 = 255
            for (i in 0..255) {
                acc += hist[i]
                if (acc >= n * 0.01) {
                    p1 = i
                    break
                }
            }
            acc = 0
            for (i in 0..255) {
                acc += hist[i]
                if (acc >= n * 0.99) {
                    p99 = i
                    break
                }
            }
            val rawMean = sum / n
            val lowVal = min(p1, 60).toFloat()
            val alreadyBright = rawMean >= 125.0
            val highVal = max(p99, if (alreadyBright) 228 else 205).toFloat()
            val maxGain = if (alreadyBright) 1.12f else 1.35f
            gain = min(255f / max(1f, highVal - lowVal), maxGain)
            val mean = (rawMean - lowVal) * gain
            val extra = if (alreadyBright) 0f else (110.0 - mean).coerceIn(0.0, 22.0).toFloat()
            lo = lowVal - extra / gain
        }

        val lut = IntArray(256) { i ->
            ((i - lo) * gain + brightness).roundToInt().coerceIn(0, 255)
        }
        for (i in px.indices) {
            val c = px[i]
            px[i] = Color.rgb(lut[Color.red(c)], lut[Color.green(c)], lut[Color.blue(c)])
        }
        bmp.setPixels(px, 0, w, 0, 0, w, h)
    }

    /**
     * Gentle bilateral smoothing + face lift with clamped border sampling
     * (fixes the 2px border artifact present in the original HTML version).
     */
    private fun applyPortraitRetouch(bmp: Bitmap, strength: Float) {
        val k = strength.coerceIn(0f, 1f)
        if (k <= 0f) return
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)

        val lum = FloatArray(px.size) { i ->
            val c = px[i]
            0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)
        }

        // Compute face luminance mean in central ellipse
        val fx = w * 0.5f
        val fy = h * 0.42f
        val rx = w * 0.30f
        val ry = h * 0.28f
        var sum = 0.0
        var n = 0
        for (y in 0 until h) {
            for (x in 0 until w) {
                val ex = (x - fx) / rx
                val ey = (y - fy) / ry
                if (ex * ex + ey * ey < 0.5f) {
                    sum += lum[y * w + x]
                    n++
                }
            }
        }
        val gamma = if (n > 20) {
            val rawG = (ln(0.54) / ln((sum / n / 255.0).coerceAtLeast(0.05))).coerceIn(0.85, 1.08)
            1.0 + (rawG - 1.0) * k
        } else 1.0
        val gammaLut = IntArray(256) { i -> (255.0 * (i / 255.0).pow(gamma)).roundToInt().coerceIn(0, 255) }

        val sigmaRangeSq = 2f * 18f * 18f
        val spatialWeights = Array(5) { dy ->
            FloatArray(5) { dx ->
                exp(-((dx - 2) * (dx - 2) + (dy - 2) * (dy - 2)) / 3.92f)
            }
        }

        val out = IntArray(px.size)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val idx = y * w + x
                val c = px[idx]
                val r0 = Color.red(c)
                val g0 = Color.green(c)
                val b0 = Color.blue(c)
                val ex = (x - fx) / rx
                val ey = (y - fy) / ry
                val d = sqrt(ex * ex + ey * ey)
                val rawMask = when {
                    d < 1f -> 1f
                    d > 1.5f -> 0f
                    else -> (1.5f - d) / 0.5f
                }
                val mask = rawMask * rawMask * (3f - 2f * rawMask)
                if (mask <= 0f) {
                    out[idx] = c
                    continue
                }
                val l0 = lum[idx]
                var rs = 0f
                var gs = 0f
                var bs = 0f
                var ws = 0f
                for (dy in -2..2) {
                    val yy = (y + dy).coerceIn(0, h - 1)
                    val row = yy * w
                    for (dx in -2..2) {
                        val xx = (x + dx).coerceIn(0, w - 1)
                        val q = row + xx
                        val diff = lum[q] - l0
                        val wt = spatialWeights[dy + 2][dx + 2] * exp(-(diff * diff) / sigmaRangeSq)
                        val qc = px[q]
                        rs += Color.red(qc) * wt
                        gs += Color.green(qc) * wt
                        bs += Color.blue(qc) * wt
                        ws += wt
                    }
                }
                val cb = 128.0 - 0.1687 * r0 - 0.3313 * g0 + 0.5 * b0
                val cr = 128.0 + 0.5 * r0 - 0.4187 * g0 - 0.0813 * b0
                val skin = if (cr in 133.0..180.0 && cb in 77.0..135.0) 1f else 0.3f
                val smoothW = (k * mask * skin * 0.72f).coerceIn(0f, 1f)
                val liftW = (k * mask).coerceIn(0f, 1f)

                val sr = r0 * (1f - smoothW) + (rs / ws) * smoothW
                val sg = g0 * (1f - smoothW) + (gs / ws) * smoothW
                val sb = b0 * (1f - smoothW) + (bs / ws) * smoothW

                val fr = sr * (1f - liftW) + gammaLut[sr.roundToInt().coerceIn(0, 255)] * liftW
                val fg = sg * (1f - liftW) + gammaLut[sg.roundToInt().coerceIn(0, 255)] * liftW
                val fb = sb * (1f - liftW) + gammaLut[sb.roundToInt().coerceIn(0, 255)] * liftW

                out[idx] = Color.rgb(
                    fr.roundToInt().coerceIn(0, 255),
                    fg.roundToInt().coerceIn(0, 255),
                    fb.roundToInt().coerceIn(0, 255)
                )
            }
        }
        bmp.setPixels(out, 0, w, 0, 0, w, h)
    }

    private fun gaussianBlur1D(src: FloatArray, w: Int, h: Int, sigma: Float): FloatArray {
        val radius = max(1, ceil(sigma * 3f).toInt())
        val kernel = FloatArray(2 * radius + 1)
        var sum = 0f
        for (i in -radius..radius) {
            val v = exp(-(i * i) / (2f * sigma * sigma))
            kernel[i + radius] = v
            sum += v
        }
        for (i in kernel.indices) kernel[i] /= sum

        val tmp = FloatArray(w * h)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var acc = 0f
                for (k in -radius..radius) {
                    val xx = (x + k).coerceIn(0, w - 1)
                    acc += src[row + xx] * kernel[k + radius]
                }
                tmp[row + x] = acc
            }
        }
        val out = FloatArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var acc = 0f
                for (k in -radius..radius) {
                    val yy = (y + k).coerceIn(0, h - 1)
                    acc += tmp[yy * w + x] * kernel[k + radius]
                }
                out[y * w + x] = acc
            }
        }
        return out
    }

    private fun applyUnsharpMask(bmp: Bitmap, sigma: Float, amount: Float, threshold: Float = 5f, clip: Float = 14f) {
        if (amount <= 0f) return
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        val lum = FloatArray(px.size) { i ->
            val c = px[i]
            0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)
        }
        val blurred = gaussianBlur1D(lum, w, h, sigma)
        for (i in px.indices) {
            val diff = lum[i] - blurred[i]
            val ad = abs(diff)
            if (ad <= threshold * 0.5f) continue
            val ramp = ((ad - threshold * 0.5f) / threshold).coerceIn(0f, 1f)
            val delta = (diff * amount * ramp).coerceIn(-clip, clip)
            val c = px[i]
            px[i] = Color.rgb(
                (Color.red(c) + delta).roundToInt().coerceIn(0, 255),
                (Color.green(c) + delta).roundToInt().coerceIn(0, 255),
                (Color.blue(c) + delta).roundToInt().coerceIn(0, 255)
            )
        }
        bmp.setPixels(px, 0, w, 0, 0, w, h)
    }

    private fun applyBackgroundReplacement(
        bmp: Bitmap,
        mode: BgMode,
        faceBoxNorm: FaceBoxNorm?,
        params: EditParams,
        rules: AppRules
    ): Boolean {
        val w = bmp.width
        val h = bmp.height
        val n = w * h
        val px = IntArray(n)
        bmp.getPixels(px, 0, w, 0, 0, w, h)

        val lum = FloatArray(n)
        val cb = FloatArray(n)
        val cr = FloatArray(n)
        for (i in 0 until n) {
            val c = px[i]
            val r = Color.red(c).toFloat()
            val g = Color.green(c).toFloat()
            val b = Color.blue(c).toFloat()
            lum[i] = 0.299f * r + 0.587f * g + 0.114f * b
            cb[i] = -0.1687f * r - 0.3313f * g + 0.5f * b
            cr[i] = 0.5f * r - 0.4187f * g - 0.0813f * b
        }

        // Protected head/shoulder zone
        val fx = w * 0.5f
        val fy = h * 0.42f
        val fw = w * 0.40f
        val fh = h * 0.42f
        val prot = BooleanArray(n)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val ex = (x - fx) / (fw * 0.80f)
                val ey = (y - fy) / (fh * 1.02f)
                if (ex * ex + ey * ey < 1f || (y > fy + fh * 0.32f && abs(x - fx) < fw * 1.08f)) {
                    prot[y * w + x] = true
                }
            }
        }

        val borderIndices = ArrayList<Int>()
        for (y in 0 until (h * 0.6f).toInt()) {
            for (x in 0 until w) {
                if (y < h * 0.06f || x < w * 0.06f || x > w * 0.94f) {
                    val idx = y * w + x
                    if (!prot[idx]) borderIndices.add(idx)
                }
            }
        }
        if (borderIndices.size < 30) return false

        fun median(list: List<Float>): Float {
            val arr = list.toFloatArray().also { it.sort() }
            return arr[arr.size / 2]
        }
        val refY = median(borderIndices.map { lum[it] })
        val refB = median(borderIndices.map { cb[it] })
        val refR = median(borderIndices.map { cr[it] })

        fun distRef(i: Int): Float = sqrt(
            ((lum[i] - refY) * 0.5f).let { it * it } +
                (cb[i] - refB).let { it * it } +
                (cr[i] - refR).let { it * it }
        )

        var uniformCount = 0
        for (i in borderIndices) {
            if (distRef(i) < 20f) uniformCount++
        }
        if (uniformCount < borderIndices.size * 0.60f) return false

        val threshold = 24f
        val stepThreshold = 7.5f
        val mask = BooleanArray(n)
        val queue = ArrayDeque<Int>()
        for (i in borderIndices) {
            if (!mask[i] && distRef(i) < threshold) {
                mask[i] = true
                queue.add(i)
            }
        }
        var filled = queue.size
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            val x = cur % w
            val y = cur / w
            if (x > 0) {
                val j = cur - 1
                if (!mask[j] && !prot[j] && distRef(j) < threshold &&
                    hypot((lum[j] - lum[cur]) * 0.5f, hypot(cb[j] - cb[cur], cr[j] - cr[cur])) < stepThreshold
                ) {
                    mask[j] = true; queue.add(j); filled++
                }
            }
            if (x < w - 1) {
                val j = cur + 1
                if (!mask[j] && !prot[j] && distRef(j) < threshold &&
                    hypot((lum[j] - lum[cur]) * 0.5f, hypot(cb[j] - cb[cur], cr[j] - cr[cur])) < stepThreshold
                ) {
                    mask[j] = true; queue.add(j); filled++
                }
            }
            if (y > 0) {
                val j = cur - w
                if (!mask[j] && !prot[j] && distRef(j) < threshold &&
                    hypot((lum[j] - lum[cur]) * 0.5f, hypot(cb[j] - cb[cur], cr[j] - cr[cur])) < stepThreshold
                ) {
                    mask[j] = true; queue.add(j); filled++
                }
            }
            if (y < h - 1) {
                val j = cur + w
                if (!mask[j] && !prot[j] && distRef(j) < threshold &&
                    hypot((lum[j] - lum[cur]) * 0.5f, hypot(cb[j] - cb[cur], cr[j] - cr[cur])) < stepThreshold
                ) {
                    mask[j] = true; queue.add(j); filled++
                }
            }
        }

        val coverage = filled.toFloat() / n.toFloat()
        if (coverage < 0.04f || coverage > 0.85f) return false

        val softMask = FloatArray(n) { i -> if (mask[i]) 255f else 0f }
        val feathered = gaussianBlur1D(softMask, w, h, max(1f, w / 110f))
        val bgR = if (mode == BgMode.GRAY) 236 else 255
        val bgG = if (mode == BgMode.GRAY) 238 else 255
        val bgB = if (mode == BgMode.GRAY) 240 else 255

        for (i in 0 until n) {
            var a = ((feathered[i] / 255f) - 0.2f) / 0.4f
            a = a.coerceIn(0f, 1f)
            a = a * a * (3f - 2f * a)
            val c = px[i]
            val r = Color.red(c) * (1f - a) + bgR * a
            val g = Color.green(c) * (1f - a) + bgG * a
            val b = Color.blue(c) * (1f - a) + bgB * a
            px[i] = Color.rgb(
                r.roundToInt().coerceIn(0, 255),
                g.roundToInt().coerceIn(0, 255),
                b.roundToInt().coerceIn(0, 255)
            )
        }
        bmp.setPixels(px, 0, w, 0, 0, w, h)
        return true
    }

    /**
     * Binary-searches JPEG quality to fit <= maxKB and safely inserts JPEG COM (0xFFFE)
     * comment markers if < minKB and padJpeg is enabled.
     * Fixes HTML bug where APP1/EXIF headers could break insertion offset.
     */
    fun encodeToSizeBounds(bitmap: Bitmap, rules: AppRules): ByteArray {
        val minBytes = rules.minKB * 1024
        val maxBytes = (rules.maxKB * 1024).coerceAtLeast(1024)

        fun compress(quality: Int): ByteArray {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(5, 100), out)
            return out.toByteArray()
        }

        var bytes = compress(100)
        if (bytes.size > maxBytes) {
            var lo = 5
            var hi = 98
            var best: ByteArray? = null
            repeat(8) {
                val mid = (lo + hi) / 2
                val candidate = compress(mid)
                if (candidate.size <= maxBytes) {
                    best = candidate
                    lo = mid + 1
                } else {
                    hi = mid - 1
                }
            }
            bytes = best ?: compress(5)
        }

        if (rules.padJpeg && bytes.size < minBytes) {
            bytes = padJpegWithComments(bytes, minBytes, maxBytes)
        }
        return bytes
    }

    internal fun padJpegWithComments(jpeg: ByteArray, minBytes: Int, maxBytes: Int): ByteArray {
        if (jpeg.size < 4 || (jpeg[0].toInt() and 0xFF) != 0xFF || (jpeg[1].toInt() and 0xFF) != 0xD8) {
            return jpeg
        }
        val target = min(minBytes + 1024, maxBytes)
        var need = target - jpeg.size
        if (need < 4) return jpeg

        // Advance past SOI and any leading APP0..APP15 markers safely
        var insertOffset = 2
        while (insertOffset + 4 < jpeg.size) {
            val ff = jpeg[insertOffset].toInt() and 0xFF
            val marker = jpeg[insertOffset + 1].toInt() and 0xFF
            if (ff == 0xFF && marker in 0xE0..0xEF) {
                val len = ((jpeg[insertOffset + 2].toInt() and 0xFF) shl 8) or
                    (jpeg[insertOffset + 3].toInt() and 0xFF)
                if (len < 2 || insertOffset + 2 + len >= jpeg.size) break
                insertOffset += 2 + len
            } else {
                break
            }
        }

        val out = ByteArrayOutputStream(jpeg.size + need)
        out.write(jpeg, 0, insertOffset)
        while (need >= 4) {
            // Each COM segment overhead = 4 bytes (FF FE LL LL), max payload = 65533 bytes
            val payloadLen = min(need - 4, 65533)
            val segLen = payloadLen + 2
            out.write(0xFF)
            out.write(0xFE)
            out.write((segLen shr 8) and 0xFF)
            out.write(segLen and 0xFF)
            val pad = ByteArray(payloadLen) { 0x20 }
            out.write(pad)
            need -= (payloadLen + 4)
        }
        out.write(jpeg, insertOffset, jpeg.size - insertOffset)
        return out.toByteArray()
    }
}
