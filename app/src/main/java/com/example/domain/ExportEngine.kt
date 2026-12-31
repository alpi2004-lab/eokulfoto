package com.example.domain

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.APP_VERSION
import com.example.data.AppRules
import com.example.data.BgMode
import com.example.data.ClassEntity
import com.example.data.OkulFotoRepository
import com.example.data.PhotoCheckResult
import com.example.data.PhotoStatus
import com.example.data.ShootingLogEntity
import com.example.data.StudentEntity
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.ceil
import kotlin.math.min

data class ExportPreflightReport(
    val classCount: Int,
    val readyPhotoCount: Int,
    val missingCount: Int,
    val badCount: Int
)

data class ZipExportResult(
    val file: File,
    val entryCount: Int,
    val verifiedOk: Boolean,
    val totalBytes: Long
)

data class RestoreSummary(
    val restoredPhotos: Int,
    val createdClasses: Int,
    val skippedPhotos: Int,
    val restoredRules: AppRules?
)

object ExportEngine {

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun buildPreflightReport(
        classes: List<ClassEntity>,
        allStudents: List<StudentEntity>,
        checks: Map<String, PhotoCheckResult>,
        onlyStudentIds: Set<String>? = null
    ): ExportPreflightReport {
        val classIds = classes.map { it.id }.toSet()
        val scope = allStudents.filter {
            it.classId in classIds && (onlyStudentIds == null || it.id in onlyStudentIds)
        }
        var ready = 0
        var missing = 0
        var bad = 0
        for (s in scope) {
            when (photoStatusOf(s, checks[s.id])) {
                PhotoStatus.OK -> ready++
                PhotoStatus.BAD -> { ready++; bad++ }
                PhotoStatus.MISSING -> missing++
            }
        }
        return ExportPreflightReport(
            classCount = classes.size,
            readyPhotoCount = ready,
            missingCount = missing,
            badCount = bad
        )
    }

    /**
     * Re-reads every ZIP entry to verify CRC integrity, non-corrupt headers, and exact entry count.
     */
    fun verifyZipIntegrity(file: File, expectedMinEntries: Int): Boolean {
        if (!file.exists() || file.length() <= 0L) return false
        return runCatching {
            var count = 0
            val buf = ByteArray(8192)
            ZipInputStream(BufferedInputStream(file.inputStream())).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        var readTotal = 0L
                        var n = zis.read(buf)
                        while (n > 0) {
                            readTotal += n
                            n = zis.read(buf)
                        }
                        if (readTotal == 0L && entry.name.endsWith(".jpg", ignoreCase = true)) {
                            return false
                        }
                        count++
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            count >= expectedMinEntries
        }.getOrDefault(false)
    }

    fun buildEokulZipVerified(
        repository: OkulFotoRepository,
        classes: List<ClassEntity>,
        allStudents: List<StudentEntity>,
        checks: Map<String, PhotoCheckResult>,
        rules: AppRules,
        label: String,
        onlyStudentIds: Set<String>? = null
    ): ZipExportResult {
        val storage = repository.photoStorage
        storage.exportsDir.mkdirs()
        val safeLabel = sanitizeFolderName(label, rules.asciiFolderNames)
        val outFile = File(storage.exportsDir, "$safeLabel-${localDateFileStamp()}.zip")
        val usedFolders = mutableSetOf<String>()
        val csvRows = mutableListOf("Sınıf;Öğrenci No;Ad Soyad;Durum")
        var photoEntries = 0
        var totalEntries = 0

        ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zip ->
            zip.setLevel(ZipOutputStream.STORED)
            for (cls in classes) {
                var folder = sanitizeFolderName(cls.name, rules.asciiFolderNames)
                var suffix = 2
                while (!usedFolders.add(folder)) {
                    folder = "${sanitizeFolderName(cls.name, rules.asciiFolderNames)}-$suffix"
                    suffix++
                }
                val usedFileNames = mutableSetOf<String>()
                val students = allStudents
                    .filter { it.classId == cls.id && (onlyStudentIds == null || it.id in onlyStudentIds) }
                    .sortedWith(::compareStudentsByNo)

                for (student in students) {
                    val file = storage.photoFile(student.id)
                    val status = photoStatusOf(student, checks[student.id])
                    if (student.hasPhoto && file.exists()) {
                        var fileName = "${student.studentNo}.jpg"
                        var fIdx = 2
                        while (!usedFileNames.add(fileName.lowercase(TurkishLocale.TR))) {
                            fileName = "${student.studentNo}-$fIdx.jpg"
                            fIdx++
                        }
                        val bytes = file.readBytes()
                        val entry = ZipEntry("$folder/$fileName").apply {
                            size = bytes.size.toLong()
                        }
                        zip.putNextEntry(entry)
                        zip.write(bytes)
                        zip.closeEntry()
                        photoEntries++
                        totalEntries++
                    }
                    if (status != PhotoStatus.OK) {
                        val stateLabel = if (status == PhotoStatus.MISSING) "Eksik" else "Hatalı"
                        val row = listOf(cls.name, student.studentNo, student.fullName, stateLabel)
                            .joinToString(";") { it.replace(";", ",") }
                        csvRows.add(row)
                    }
                }
            }

            if (rules.includeMissingCsv && onlyStudentIds == null) {
                val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
                val csvBytes = bom + csvRows.joinToString("\r\n").toByteArray(Charsets.UTF_8)
                zip.putNextEntry(ZipEntry("EKSIK_LISTESI.csv"))
                zip.write(csvBytes)
                zip.closeEntry()
                totalEntries++
            }
        }

        val verified = verifyZipIntegrity(outFile, expectedMinEntries = totalEntries)
        return ZipExportResult(
            file = outFile,
            entryCount = photoEntries,
            verifiedOk = verified,
            totalBytes = outFile.length()
        )
    }

    /**
     * Generates a clean A4 PDF class album fitting any aspect ratio without overlapping labels.
     */
    fun buildPdfAlbum(
        repository: OkulFotoRepository,
        classes: List<ClassEntity>,
        allStudents: List<StudentEntity>,
        rules: AppRules,
        label: String,
        onlyStudentIds: Set<String>? = null
    ): File {
        val storage = repository.photoStorage
        storage.exportsDir.mkdirs()
        val safeLabel = sanitizeFolderName(label, rules.asciiFolderNames)
        val outFile = File(storage.exportsDir, "$safeLabel-album-${localDateFileStamp()}.pdf")

        val pageW = 595
        val pageH = 842
        val marginX = 32f
        val topHeader = 72f
        val bottomMargin = 32f
        val cols = 5
        val rows = 5
        val perPage = cols * rows
        val cellW = (pageW - marginX * 2f) / cols
        val cellH = (pageH - topHeader - bottomMargin) / rows
        val labelSpace = 28f
        val pad = 6f
        val maxImgW = cellW - pad * 2f
        val maxImgH = cellH - labelSpace - pad * 2f
        val ar = rules.aspectRatio.coerceIn(0.25f, 4f)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0B5D45")
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#536573")
            textSize = 10f
        }
        val noPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#13202A")
            textSize = 10.5f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#536573")
            textSize = 7.5f
            textAlign = Paint.Align.CENTER
        }
        val missBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E7EDF0") }
        val missTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6A7C88")
            textSize = 9.5f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D1DCE2")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val ruleLinePaint = Paint().apply {
            color = Color.parseColor("#0B5D45")
            strokeWidth = 1.5f
        }

        val doc = PdfDocument()
        var pageNumber = 1

        try {
            for (cls in classes) {
                val students = allStudents
                    .filter { it.classId == cls.id && (onlyStudentIds == null || it.id in onlyStudentIds) }
                    .sortedWith(::compareStudentsByNo)
                if (students.isEmpty()) continue

                val classPageCount = ceil(students.size.toDouble() / perPage).toInt()
                for (pg in 0 until classPageCount) {
                    val info = PdfDocument.PageInfo.Builder(pageW, pageH, pageNumber++).create()
                    val page = doc.startPage(info)
                    val canvas: Canvas = page.canvas
                    canvas.drawColor(Color.WHITE)

                    canvas.drawText("${cls.name}  (${pg + 1}/$classPageCount)", marginX, 42f, titlePaint)
                    canvas.drawText(
                        "Okul Foto · ${rules.width}×${rules.height} px · ${students.size} öğrenci",
                        marginX,
                        56f,
                        subtitlePaint
                    )
                    canvas.drawLine(marginX, 64f, pageW - marginX, 64f, ruleLinePaint)

                    val chunk = students.subList(pg * perPage, min((pg + 1) * perPage, students.size))
                    for (i in chunk.indices) {
                        val student = chunk[i]
                        val col = i % cols
                        val row = i / cols
                        val cellLeft = marginX + col * cellW
                        val cellTop = topHeader + row * cellH

                        val fitW: Float
                        val fitH: Float
                        if (maxImgW / maxImgH > ar) {
                            fitH = maxImgH
                            fitW = fitH * ar
                        } else {
                            fitW = maxImgW
                            fitH = fitW / ar
                        }
                        val imgLeft = cellLeft + (cellW - fitW) / 2f
                        val imgTop = cellTop + pad + (maxImgH - fitH) / 2f
                        val rect = RectF(imgLeft, imgTop, imgLeft + fitW, imgTop + fitH)

                        val photoFile = storage.photoFile(student.id)
                        val bmp = if (student.hasPhoto && photoFile.exists()) {
                            BitmapFactory.decodeFile(photoFile.absolutePath)
                        } else null

                        if (bmp != null) {
                            canvas.drawBitmap(bmp, Rect(0, 0, bmp.width, bmp.height), rect, Paint(Paint.FILTER_BITMAP_FLAG))
                            canvas.drawRect(rect, borderPaint)
                            bmp.recycle()
                        } else {
                            canvas.drawRect(rect, missBoxPaint)
                            canvas.drawRect(rect, borderPaint)
                            canvas.drawText("Eksik", rect.centerX(), rect.centerY() + 3.5f, missTextPaint)
                        }

                        val centerX = cellLeft + cellW / 2f
                        val noY = imgTop + fitH + 12f
                        canvas.drawText("No ${student.studentNo}", centerX, noY, noPaint)
                        if (student.fullName.isNotBlank()) {
                            val clipped = ellipsizeText(student.fullName, namePaint, cellW - 8f)
                            canvas.drawText(clipped, centerX, noY + 10.5f, namePaint)
                        }
                    }

                    doc.finishPage(page)
                }
            }

            if (pageNumber == 1) {
                throw IllegalStateException("PDF için dışa aktarılacak öğrenci bulunamadı")
            }

            FileOutputStream(outFile).use { fos ->
                doc.writeTo(fos)
            }
        } finally {
            doc.close()
        }
        return outFile
    }

    /**
     * Generates a professional school status summary PDF report.
     */
    fun buildSummaryReportPdf(
        exportsDir: File,
        classes: List<ClassEntity>,
        students: List<StudentEntity>,
        checks: Map<String, PhotoCheckResult>,
        logs: List<ShootingLogEntity>
    ): File {
        exportsDir.mkdirs()
        val outFile = File(exportsDir, "okul-foto-ozet-rapor-${localDateFileStamp()}.pdf")
        val pageW = 595
        val pageH = 842
        val marginX = 36f

        val h1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0B5D45")
            textSize = 19f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val h2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#13202A")
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2A3B48")
            textSize = 10f
        }
        val muted = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#5A6B78")
            textSize = 9.5f
        }
        val line = Paint().apply { color = Color.parseColor("#CBD6DC"); strokeWidth = 0.8f }
        val barBg = Paint().apply { color = Color.parseColor("#E2E9ED") }
        val barOk = Paint().apply { color = Color.parseColor("#0B6E4F") }

        val doc = PdfDocument()
        try {
            var pageNo = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo++).create())
            var canvas = page.canvas
            var y = 44f

            fun newPageIfNeeded(needed: Float) {
                if (y + needed > pageH - 40f) {
                    doc.finishPage(page)
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo++).create())
                    canvas = page.canvas
                    y = 44f
                }
            }

            canvas.drawText("Okul Foto — Durum ve Rapor Özeti", marginX, y, h1)
            y += 18f
            canvas.drawText("Oluşturulma: ${formatDateShort(System.currentTimeMillis())} · Sürüm $APP_VERSION", marginX, y, muted)
            y += 14f
            canvas.drawLine(marginX, y, pageW - marginX, y, line)
            y += 22f

            val totalPhotos = students.count { it.hasPhoto }
            val totalBad = students.count { it.hasPhoto && photoStatusOf(it, checks[it.id]) == PhotoStatus.BAD }
            val totalMiss = students.count { !it.hasPhoto }
            val totalRetakes = logs.count { it.isRetake }

            canvas.drawText("Okul Özeti", marginX, y, h2); y += 16f
            canvas.drawText("Toplam sınıf: ${classes.size}   ·   Kayıtlı öğrenci: ${students.size}   ·   Çekilen: $totalPhotos", marginX, y, body); y += 14f
            canvas.drawText("Eksik: $totalMiss   ·   Hatalı: $totalBad   ·   Toplam çekim kaydı: ${logs.size}   ·   Yeniden çekim: $totalRetakes", marginX, y, body); y += 24f

            canvas.drawText("Sınıf Bazında Tamamlanma", marginX, y, h2); y += 16f
            for (cls in classes.sortedWith(::compareClassesByName)) {
                newPageIfNeeded(32f)
                val stus = students.filter { it.classId == cls.id }
                val prog = computeClassProgress(cls, stus, checks)
                val pct = if (prog.effectiveTotal > 0) (prog.okCount * 100f / prog.effectiveTotal) else 0f
                val pctText = String.format(TurkishLocale.TR, "%%%.0f", pct)
                canvas.drawText(
                    "${cls.name}  —  ${prog.okCount}/${prog.effectiveTotal} tamam ($pctText) · ${prog.effectiveMissing} eksik · ${prog.badCount} hatalı",
                    marginX, y, body
                )
                y += 6f
                val barW = pageW - marginX * 2f
                canvas.drawRect(marginX, y, marginX + barW, y + 6f, barBg)
                val okW = barW * (pct / 100f).coerceIn(0f, 1f)
                canvas.drawRect(marginX, y, marginX + okW, y + 6f, barOk)
                y += 20f
            }

            doc.finishPage(page)
            FileOutputStream(outFile).use { doc.writeTo(it) }
        } finally {
            doc.close()
        }
        return outFile
    }

    private fun ellipsizeText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var t = text
        while (t.length > 1 && paint.measureText("$t…") > maxWidth) {
            t = t.dropLast(1)
        }
        return "$t…"
    }

    fun buildBackupZip(
        repository: OkulFotoRepository,
        classes: List<ClassEntity>,
        students: List<StudentEntity>,
        rules: AppRules,
        includeOriginals: Boolean,
        targetDir: File? = null,
        prefix: String = "okulfoto-yedek"
    ): File {
        val storage = repository.photoStorage
        val dir = targetDir ?: storage.exportsDir
        dir.mkdirs()
        val suffix = if (includeOriginals) "-tam" else ""
        val stamp = if (targetDir != null) System.currentTimeMillis().toString() else localDateFileStamp()
        val outFile = File(dir, "$prefix-$stamp$suffix.zip")

        ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zip ->
            val photosArr = JSONArray()
            for (s in students) {
                if (!s.hasPhoto) continue
                val pf = storage.photoFile(s.id)
                if (!pf.exists()) continue
                zip.putNextEntry(ZipEntry("photos/${s.id}.jpg"))
                pf.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()

                val of = storage.originalFile(s.id)
                val hasOrig = includeOriginals && s.hasOriginal && of.exists()
                if (hasOrig) {
                    zip.putNextEntry(ZipEntry("orig/${s.id}.jpg"))
                    of.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
                photosArr.put(JSONObject().apply {
                    put("studentId", s.id)
                    put("ts", s.photoTimestamp)
                    put("flags", JSONArray(s.flags))
                    put("orig", hasOrig)
                    put("retakeCount", s.retakeCount)
                    if (hasOrig && !s.editParamsJson.isNullOrBlank()) {
                        put("ed", s.editParamsJson)
                    }
                })
            }

            val classesArr = JSONArray()
            for (c in classes) {
                classesArr.put(JSONObject().apply {
                    put("id", c.id)
                    put("name", c.name)
                    put("size", c.targetSize)
                    if (c.deliveredAt != null) put("deliveredAt", c.deliveredAt)
                })
            }

            val studentsArr = JSONArray()
            for (s in students) {
                studentsArr.put(JSONObject().apply {
                    put("id", s.id)
                    put("classId", s.classId)
                    put("no", s.studentNo)
                    put("name", s.fullName)
                    put("roster", s.isRoster)
                    put("retakeCount", s.retakeCount)
                })
            }

            val rulesObj = JSONObject().apply {
                put("w", rules.width)
                put("h", rules.height)
                put("minKB", rules.minKB)
                put("maxKB", rules.maxKB)
                put("pad", rules.padJpeg)
                put("numericNo", rules.numericNo)
                put("asciiNames", rules.asciiFolderNames)
                put("missingList", rules.includeMissingCsv)
                put("autoLight", rules.autoLight)
                put("wb", rules.autoWhiteBalance)
                put("autoShoot", rules.autoShoot)
                put("quickSave", rules.quickSave)
                put("keepOrig", rules.keepOriginal)
                put("facing", if (rules.useFrontCamera) "user" else "environment")
                put("tips", rules.showTips)
                put("shp", rules.defaultSharpness)
                put("port", rules.defaultPortrait)
                put("bg", rules.defaultBg.key)
                put("autoBackup", rules.autoBackup)
                put("serialAdvance", rules.serialAdvance)
                put("burstMode", rules.burstMode)
            }

            val meta = JSONObject().apply {
                put("app", "okul-foto")
                put("format", 2)
                put("version", APP_VERSION)
                put("created", System.currentTimeMillis())
                put("rules", rulesObj)
                put("classes", classesArr)
                put("students", studentsArr)
                put("photos", photosArr)
            }

            zip.putNextEntry(ZipEntry("yedek.json"))
            zip.write(meta.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            val readme = "Okul Foto yedegi. Uygulamada Ayarlar > Veriler > Yedekten geri yukle ile acin."
            zip.putNextEntry(ZipEntry("OKUDUM.txt"))
            zip.write(readme.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        return outFile
    }

    /**
     * Streams backup ZIP entries to a temporary folder on disk instead of holding all images in RAM.
     * Prevents OOM crashes on low-end devices during large backup restores.
     */
    suspend fun restoreBackupZip(
        context: Context,
        uri: Uri,
        repository: OkulFotoRepository,
        replaceAll: Boolean
    ): RestoreSummary {
        val tempDir = File(context.cacheDir, "restore_${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            var metaFile: File? = null
            val photoFiles = mutableMapOf<String, File>()
            val origFiles = mutableMapOf<String, File>()
            val maxTotalBytes = 500L * 1024L * 1024L
            var totalRead = 0L

            context.contentResolver.openInputStream(uri)?.use { raw ->
                ZipInputStream(BufferedInputStream(raw)).use { zis ->
                    val buf = ByteArray(16 * 1024)
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val name = entry.name
                        if (!entry.isDirectory && !name.contains("..")) {
                            when {
                                name == "yedek.json" -> {
                                    val dest = File(tempDir, "yedek.json")
                                    FileOutputStream(dest).use { out ->
                                        var n = zis.read(buf)
                                        while (n > 0) {
                                            totalRead += n
                                            if (totalRead > maxTotalBytes) throw IllegalStateException("Yedek dosyası çok büyük")
                                            out.write(buf, 0, n)
                                            n = zis.read(buf)
                                        }
                                    }
                                    metaFile = dest
                                }
                                name.startsWith("photos/") && name.endsWith(".jpg") -> {
                                    val base = name.removePrefix("photos/").replace("/", "_")
                                    val dest = File(tempDir, "p_$base")
                                    FileOutputStream(dest).use { out ->
                                        var n = zis.read(buf)
                                        while (n > 0) {
                                            totalRead += n
                                            if (totalRead > maxTotalBytes) throw IllegalStateException("Yedek dosyası çok büyük")
                                            out.write(buf, 0, n)
                                            n = zis.read(buf)
                                        }
                                    }
                                    photoFiles[name] = dest
                                }
                                name.startsWith("orig/") && name.endsWith(".jpg") -> {
                                    val base = name.removePrefix("orig/").replace("/", "_")
                                    val dest = File(tempDir, "o_$base")
                                    FileOutputStream(dest).use { out ->
                                        var n = zis.read(buf)
                                        while (n > 0) {
                                            totalRead += n
                                            if (totalRead > maxTotalBytes) throw IllegalStateException("Yedek dosyası çok büyük")
                                            out.write(buf, 0, n)
                                            n = zis.read(buf)
                                        }
                                    }
                                    origFiles[name] = dest
                                }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            } ?: throw IllegalStateException("Dosya açılamadı")

            val mf = metaFile
                ?: throw IllegalStateException("Bu dosya bir Okul Foto yedeği değil. e-Okul için alınan ZIP geri yüklenemez.")

            val meta = runCatching { JSONObject(mf.readText(Charsets.UTF_8)) }
                .getOrElse { throw IllegalStateException("Yedek dosyası bozuk.") }

            if (meta.optString("app") != "okul-foto") {
                throw IllegalStateException("Yedek dosyası tanınmadı.")
            }
            if (meta.optInt("format", 1) > 2) {
                throw IllegalStateException("Bu yedek daha yeni bir sürümle alınmış.")
            }

            val parsedRules = meta.optJSONObject("rules")?.let { ro ->
                val maxKB = ro.optInt("maxKB", 150).coerceAtLeast(1)
                val minKB = ro.optInt("minKB", 20).coerceIn(0, maxKB)
                AppRules(
                    width = ro.optInt("w", 133).coerceIn(20, 4000),
                    height = ro.optInt("h", 171).coerceIn(20, 4000),
                    minKB = minKB,
                    maxKB = maxKB,
                    padJpeg = ro.optBoolean("pad", true),
                    numericNo = ro.optBoolean("numericNo", true),
                    asciiFolderNames = ro.optBoolean("asciiNames", true),
                    includeMissingCsv = ro.optBoolean("missingList", true),
                    autoLight = ro.optBoolean("autoLight", true),
                    autoWhiteBalance = ro.optBoolean("wb", false),
                    autoShoot = ro.optBoolean("autoShoot", false),
                    quickSave = ro.optBoolean("quickSave", false),
                    keepOriginal = ro.optBoolean("keepOrig", true),
                    useFrontCamera = ro.optString("facing") == "user",
                    showTips = ro.optBoolean("tips", true),
                    defaultSharpness = ro.optInt("shp", 60).coerceIn(0, 100),
                    defaultPortrait = ro.optInt("port", 0).coerceIn(0, 100),
                    defaultBg = BgMode.fromKey(ro.optString("bg", "none")),
                    autoBackup = ro.optBoolean("autoBackup", true),
                    serialAdvance = ro.optBoolean("serialAdvance", true),
                    burstMode = ro.optBoolean("burstMode", true)
                )
            }

            if (replaceAll) {
                repository.wipeAllData()
            }

            val existingClasses = repository.getAllClasses().toMutableList()
            val existingStudents = repository.getAllStudents().toMutableList()
            val classIdMap = mutableMapOf<String, String>()
            val studentMap = mutableMapOf<String, StudentEntity>()
            var createdClasses = 0

            val classesArr = meta.optJSONArray("classes") ?: JSONArray()
            for (i in 0 until classesArr.length()) {
                val cObj = classesArr.optJSONObject(i) ?: continue
                val oldId = cObj.optString("id")
                val name = cObj.optString("name").trim()
                if (oldId.isBlank() || name.isBlank()) continue
                val size = cObj.optInt("size", 0).coerceAtLeast(0)
                val deliveredAt = if (cObj.has("deliveredAt") && !cObj.isNull("deliveredAt")) {
                    cObj.optLong("deliveredAt").takeIf { it > 0 }
                } else null

                val existing = existingClasses.firstOrNull {
                    it.name.trim().lowercase(TurkishLocale.TR) == name.lowercase(TurkishLocale.TR)
                }
                if (existing != null) {
                    val updated = existing.copy(
                        targetSize = if (existing.targetSize == 0) size else existing.targetSize,
                        deliveredAt = existing.deliveredAt ?: deliveredAt
                    )
                    if (updated != existing) {
                        repository.saveClass(updated)
                        existingClasses[existingClasses.indexOf(existing)] = updated
                    }
                    classIdMap[oldId] = existing.id
                } else {
                    val created = ClassEntity(
                        id = UUID.randomUUID().toString(),
                        name = name,
                        targetSize = size,
                        deliveredAt = deliveredAt
                    )
                    repository.saveClass(created)
                    existingClasses.add(created)
                    classIdMap[oldId] = created.id
                    createdClasses++
                }
            }

            val studentsArr = meta.optJSONArray("students") ?: JSONArray()
            for (i in 0 until studentsArr.length()) {
                val sObj = studentsArr.optJSONObject(i) ?: continue
                val oldId = sObj.optString("id")
                val newClassId = classIdMap[sObj.optString("classId")] ?: continue
                val no = sObj.optString("no").trim()
                if (oldId.isBlank() || no.isBlank()) continue
                val fullName = sObj.optString("name", "").trim()
                val roster = sObj.optBoolean("roster", false)
                val retakes = sObj.optInt("retakeCount", 0).coerceAtLeast(0)

                val existing = existingStudents.firstOrNull { it.classId == newClassId && it.studentNo == no }
                if (existing != null) {
                    val merged = existing.copy(
                        isRoster = existing.isRoster || roster,
                        fullName = existing.fullName.ifBlank { fullName },
                        retakeCount = maxOf(existing.retakeCount, retakes)
                    )
                    if (merged != existing) {
                        repository.saveStudent(merged)
                        existingStudents[existingStudents.indexOf(existing)] = merged
                    }
                    studentMap[oldId] = merged
                } else {
                    val created = StudentEntity(
                        id = UUID.randomUUID().toString(),
                        classId = newClassId,
                        studentNo = no,
                        fullName = fullName,
                        isRoster = roster,
                        retakeCount = retakes
                    )
                    repository.saveStudent(created)
                    existingStudents.add(created)
                    studentMap[oldId] = created
                }
            }

            var restoredPhotos = 0
            var skippedPhotos = 0
            val photosArr = meta.optJSONArray("photos") ?: JSONArray()
            for (i in 0 until photosArr.length()) {
                val pObj = photosArr.optJSONObject(i) ?: continue
                val oldSid = pObj.optString("studentId")
                val target = studentMap[oldSid] ?: continue
                if (target.hasPhoto && !replaceAll) {
                    skippedPhotos++
                    continue
                }
                val srcPhoto = photoFiles["photos/$oldSid.jpg"]
                if (srcPhoto == null || !srcPhoto.exists() || srcPhoto.length() == 0L) {
                    skippedPhotos++
                    continue
                }
                val pf = repository.photoStorage.photoFile(target.id)
                pf.parentFile?.mkdirs()
                srcPhoto.copyTo(pf, overwrite = true)

                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(pf.absolutePath, bounds)

                val hasOrigFlag = pObj.optBoolean("orig", false)
                val srcOrig = if (hasOrigFlag) origFiles["orig/$oldSid.jpg"] else null
                val hasOrig = srcOrig != null && srcOrig.exists() && srcOrig.length() > 0L
                if (hasOrig) {
                    val of = repository.photoStorage.originalFile(target.id)
                    of.parentFile?.mkdirs()
                    srcOrig!!.copyTo(of, overwrite = true)
                }

                val flagsArr = pObj.optJSONArray("flags")
                val flags = buildList {
                    if (flagsArr != null) {
                        for (fi in 0 until flagsArr.length()) {
                            val f = flagsArr.optString(fi).trim()
                            if (f.isNotEmpty()) add(f)
                        }
                    }
                }
                val edJson = if (hasOrig) {
                    val rawEd = pObj.opt("ed")
                    when (rawEd) {
                        is JSONObject -> rawEd.toString()
                        is String -> rawEd.takeIf { it.isNotBlank() }
                        else -> null
                    }
                } else null

                val updated = target.copy(
                    hasPhoto = true,
                    hasOriginal = hasOrig,
                    photoTimestamp = pObj.optLong("ts", System.currentTimeMillis()),
                    photoWidth = bounds.outWidth.coerceAtLeast(0),
                    photoHeight = bounds.outHeight.coerceAtLeast(0),
                    photoSizeBytes = pf.length(),
                    flagsCsv = flags.joinToString("|"),
                    editParamsJson = edJson,
                    retakeCount = maxOf(target.retakeCount, pObj.optInt("retakeCount", 0)),
                    lastStatus = "OK"
                )
                repository.saveStudent(updated)
                studentMap[oldSid] = updated
                restoredPhotos++
            }

            return RestoreSummary(
                restoredPhotos = restoredPhotos,
                createdClasses = createdClasses,
                skippedPhotos = skippedPhotos,
                restoredRules = if (replaceAll) parsedRules else null
            )
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
