package com.example.domain

import android.graphics.BitmapFactory
import com.example.data.AppRules
import com.example.data.ClassEntity
import com.example.data.ClassProgress
import com.example.data.PhotoCheckResult
import com.example.data.PhotoStatus
import com.example.data.StudentEntity
import com.example.data.ValidationItem
import java.io.File
import java.text.Collator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TurkishLocale {
    val TR: Locale = Locale.Builder().setLanguage("tr").setRegion("TR").build()
    val collator: Collator = Collator.getInstance(TR)
}

private val TURKISH_ASCII = mapOf(
    'ç' to 'c', 'ğ' to 'g', 'ı' to 'i', 'ö' to 'o', 'ş' to 's', 'ü' to 'u',
    'Ç' to 'C', 'Ğ' to 'G', 'İ' to 'I', 'Ö' to 'O', 'Ş' to 'S', 'Ü' to 'U'
)

fun cleanStudentNo(raw: String, numericOnly: Boolean): String {
    val trimmed = raw.trim()
    return if (numericOnly) {
        trimmed.filter { it.isDigit() }
    } else {
        trimmed.replace(Regex("""[\\/:*?"<>|\s]+"""), "")
    }
}

fun sanitizeFolderName(name: String, asciiNames: Boolean): String {
    val mapped = if (asciiNames) {
        buildString(name.length) {
            for (ch in name) {
                append(TURKISH_ASCII[ch] ?: ch)
            }
        }
    } else name
    return mapped
        .replace(Regex("""[\\/:*?"<>|]"""), "-")
        .trim()
        .trimEnd('.')
        .trim()
        .ifEmpty { "sinif" }
}

fun compareStudentsByNo(a: StudentEntity, b: StudentEntity): Int {
    val ai = a.studentNo.toLongOrNull()
    val bi = b.studentNo.toLongOrNull()
    return if (ai != null && bi != null) {
        val cmp = ai.compareTo(bi)
        if (cmp != 0) cmp else a.studentNo.compareTo(b.studentNo)
    } else {
        TurkishLocale.collator.compare(a.studentNo, b.studentNo)
    }
}

fun compareClassesByName(a: ClassEntity, b: ClassEntity): Int {
    val regex = Regex("""^(\d+)(.*)$""")
    val ma = regex.find(a.name.trim())
    val mb = regex.find(b.name.trim())
    if (ma != null && mb != null) {
        val na = ma.groupValues[1].toIntOrNull()
        val nb = mb.groupValues[1].toIntOrNull()
        if (na != null && nb != null && na != nb) {
            return na.compareTo(nb)
        }
        val tail = TurkishLocale.collator.compare(ma.groupValues[2].trim(), mb.groupValues[2].trim())
        if (tail != 0) return tail
    }
    return TurkishLocale.collator.compare(a.name, b.name)
}

data class ParsedRoster(val numbers: LinkedHashSet<String>, val invalidCount: Int)

fun parseNumberList(text: String, numericOnly: Boolean): ParsedRoster {
    val out = LinkedHashSet<String>()
    var bad = 0
    val tokens = text.split(Regex("""[\s,;]+""")).filter { it.isNotBlank() }
    val rangeRegex = Regex("""^(\d+)-(\d+)$""")
    for (tok in tokens) {
        val rm = rangeRegex.matchEntire(tok)
        if (rm != null) {
            val start = rm.groupValues[1].toIntOrNull()
            val end = rm.groupValues[2].toIntOrNull()
            if (start != null && end != null && end >= start && end - start <= 2000) {
                for (n in start..end) out.add(n.toString())
            } else {
                bad++
            }
        } else {
            val cleaned = cleanStudentNo(tok, numericOnly)
            if (cleaned.isNotEmpty()) out.add(cleaned) else bad++
        }
    }
    return ParsedRoster(out, bad)
}

fun compressNumberList(numbers: Collection<String>): String {
    val ints = numbers.mapNotNull { it.toIntOrNull() }.distinct().sorted()
    val nonInts = numbers.filter { it.toIntOrNull() == null }.distinct()
    val parts = mutableListOf<String>()
    var i = 0
    while (i < ints.size) {
        var j = i
        while (j + 1 < ints.size && ints[j + 1] == ints[j] + 1) j++
        parts.add(if (j > i) "${ints[i]}-${ints[j]}" else "${ints[i]}")
        i = j + 1
    }
    parts.addAll(nonInts)
    return parts.joinToString(", ")
}

sealed interface SizeParseResult {
    data class Valid(val value: Int) : SizeParseResult
    data object Invalid : SizeParseResult
}

fun parseClassSize(raw: String): SizeParseResult {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return SizeParseResult.Valid(0)
    if (!trimmed.all { it.isDigit() } || trimmed.length > 3) return SizeParseResult.Invalid
    val v = trimmed.toIntOrNull() ?: return SizeParseResult.Invalid
    return if (v in 1..500) SizeParseResult.Valid(v) else SizeParseResult.Invalid
}

fun isJpegMagic(file: File): Boolean {
    if (!file.exists() || file.length() < 3) return false
    return runCatching {
        file.inputStream().use { input ->
            val h = ByteArray(3)
            input.read(h) == 3 &&
                (h[0].toInt() and 0xFF) == 0xFF &&
                (h[1].toInt() and 0xFF) == 0xD8 &&
                (h[2].toInt() and 0xFF) == 0xFF
        }
    }.getOrDefault(false)
}

fun validatePhotoFile(
    student: StudentEntity,
    photoFile: File?,
    rules: AppRules,
    duplicateNoExists: Boolean = false
): PhotoCheckResult? {
    if (!student.hasPhoto || photoFile == null || !photoFile.exists()) return null

    val isJpeg = isJpegMagic(photoFile)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(photoFile.absolutePath, bounds)
    val w = bounds.outWidth.coerceAtLeast(0)
    val h = bounds.outHeight.coerceAtLeast(0)
    val kb = photoFile.length().toDouble() / 1024.0

    val dimOk = w == rules.width && h == rules.height
    val minOk = kb >= rules.minKB
    val maxOk = kb <= rules.maxKB
    val noValid = student.studentNo.isNotBlank() &&
        (!rules.numericNo || student.studentNo.all { it.isDigit() }) &&
        !duplicateNoExists

    val kbText = String.format(TurkishLocale.TR, "%.1f", kb)
    val items = listOf(
        ValidationItem(
            ok = isJpeg,
            message = if (isJpeg) "Biçim: JPEG" else "Dosya geçerli bir JPEG değil"
        ),
        ValidationItem(
            ok = dimOk,
            message = if (dimOk) "Ölçü: ${w}×${h} px"
            else "Ölçü ${w}×${h} px, beklenen ${rules.width}×${rules.height} px"
        ),
        ValidationItem(
            ok = minOk && maxOk,
            message = when {
                minOk && maxOk -> "Boyut: $kbText KB"
                !minOk -> "Dosya $kbText KB, en az ${rules.minKB} KB olmalı"
                else -> "Dosya $kbText KB, en çok ${rules.maxKB} KB olabilir"
            }
        ),
        ValidationItem(
            ok = noValid,
            message = when {
                duplicateNoExists -> "Aynı numara bu sınıfta birden fazla kez var"
                noValid -> "Dosya adı: ${student.studentNo}.jpg"
                else -> "Öğrenci numarası dosya adı için uygun değil"
            }
        )
    )

    return PhotoCheckResult(
        ok = items.all { it.ok },
        items = items,
        width = w,
        height = h,
        sizeKB = kb
    )
}

fun photoStatusOf(student: StudentEntity, check: PhotoCheckResult?): PhotoStatus {
    if (!student.hasPhoto) return PhotoStatus.MISSING
    if (check == null) return PhotoStatus.OK
    return if (check.ok) PhotoStatus.OK else PhotoStatus.BAD
}

fun computeClassProgress(
    cls: ClassEntity?,
    students: List<StudentEntity>,
    checks: Map<String, PhotoCheckResult>
): ClassProgress {
    var ok = 0
    var bad = 0
    var miss = 0
    var hasRoster = false
    for (s in students) {
        if (s.isRoster) hasRoster = true
        when (photoStatusOf(s, checks[s.id])) {
            PhotoStatus.OK -> ok++
            PhotoStatus.BAD -> bad++
            PhotoStatus.MISSING -> miss++
        }
    }
    val size = cls?.targetSize ?: 0
    val done = ok + bad
    val unknown = if (size > 0) (size - students.size).coerceAtLeast(0) else 0
    val total = maxOf(students.size, size)
    val over = if (size > 0 && done > size) done - size else 0
    return ClassProgress(
        totalStudents = students.size,
        okCount = ok,
        badCount = bad,
        missingCount = miss,
        hasRoster = hasRoster,
        targetSize = size,
        unknownMissing = unknown,
        effectiveTotal = total,
        effectiveMissing = miss + unknown,
        overCount = over
    )
}

fun formatStatSummary(progress: ClassProgress): String {
    if (progress.hasRoster || progress.targetSize > 0) {
        return buildString {
            append("${progress.doneCount}/${progress.effectiveTotal} tamamlandı")
            append(" · ")
            if (progress.effectiveMissing > 0) append("${progress.effectiveMissing} eksik")
            else append("eksik yok")
            if (progress.badCount > 0) append(" · ${progress.badCount} hatalı")
            if (progress.overCount > 0) append(" · mevcut ${progress.overCount} fazla")
        }
    }
    if (progress.totalStudents == 0) return "Henüz fotoğraf yok"
    return buildString {
        append("${progress.doneCount} fotoğraf")
        if (progress.badCount > 0) append(" · ${progress.badCount} hatalı")
    }
}

fun formatMb(bytes: Long): String {
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return String.format(TurkishLocale.TR, "%.1f MB", mb)
}

fun formatDateShort(millis: Long): String {
    val sdf = SimpleDateFormat("d MMM yyyy, HH:mm", TurkishLocale.TR)
    return sdf.format(Date(millis))
}

fun localDateFileStamp(millis: Long = System.currentTimeMillis()): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    return sdf.format(Date(millis))
}

fun isClassNameTaken(classes: List<ClassEntity>, name: String, exceptId: String? = null): Boolean {
    val target = name.trim().lowercase(TurkishLocale.TR)
    return classes.any { it.id != exceptId && it.name.trim().lowercase(TurkishLocale.TR) == target }
}

fun extractStudentNoFromFilename(name: String, numericOnly: Boolean): String {
    val base = name.substringBeforeLast('.')
    val m = Regex("""^(\d{1,8})(?:[\s_\-.(].*)?$""").find(base.trim())
    return if (m != null) cleanStudentNo(m.groupValues[1], numericOnly) else ""
}
