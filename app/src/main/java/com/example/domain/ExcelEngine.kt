package com.example.domain

import android.content.Context
import android.net.Uri
import android.util.Xml
import com.example.data.ClassEntity
import com.example.data.PhotoCheckResult
import com.example.data.PhotoStatus
import com.example.data.ShootingLogEntity
import com.example.data.StudentEntity
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ImportedStudentRow(
    val className: String?,
    val studentNo: String,
    val fullName: String
)

data class ExcelImportPreview(
    val rows: List<ImportedStudentRow>,
    val skippedInvalid: Int,
    val detectedFormat: String
)

/**
 * Zero-dependency Excel (.xlsx OOXML) & CSV importer/exporter.
 * Fully offline, tiny footprint, handles Turkish characters cleanly (UTF-8 / Windows-1254).
 */
object ExcelEngine {

    fun parseStudentFile(
        context: Context,
        uri: Uri,
        displayName: String,
        numericOnly: Boolean
    ): ExcelImportPreview {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Dosya okunamadı")
        val isZipXlsx = displayName.endsWith(".xlsx", ignoreCase = true) ||
            (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte())
        return if (isZipXlsx) {
            parseXlsxBytes(bytes, numericOnly)
        } else {
            parseCsvBytes(bytes, numericOnly)
        }
    }

    internal fun parseCsvBytes(bytes: ByteArray, numericOnly: Boolean): ExcelImportPreview {
        val text = decodeTurkishText(bytes)
        val lines = text.lines().map { it.trimEnd('\r') }.filter { it.isNotBlank() }
        if (lines.isEmpty()) return ExcelImportPreview(emptyList(), 0, "CSV")
        val delim = detectDelimiter(lines.first())
        val grid = lines.map { splitCsvLine(it, delim) }
        return extractRowsFromGrid(grid, numericOnly, "CSV")
    }

    internal fun parseXlsxBytes(bytes: ByteArray, numericOnly: Boolean): ExcelImportPreview {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(BufferedInputStream(ByteArrayInputStream(bytes))).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory &&
                    (entry.name == "xl/sharedStrings.xml" || entry.name.startsWith("xl/worksheets/sheet"))
                ) {
                    val bos = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var n = zis.read(buf)
                    while (n > 0) {
                        bos.write(buf, 0, n)
                        n = zis.read(buf)
                    }
                    entries[entry.name] = bos.toByteArray()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        val sharedStrings = entries["xl/sharedStrings.xml"]?.let(::parseSharedStrings) ?: emptyList()
        val sheetEntry = entries.keys.filter { it.startsWith("xl/worksheets/sheet") }.minOrNull()
            ?: throw IllegalStateException("Excel çalışma sayfası bulunamadı (.xlsx)")
        val grid = parseWorksheet(entries.getValue(sheetEntry), sharedStrings)
        return extractRowsFromGrid(grid, numericOnly, "Excel (.xlsx)")
    }

    private fun decodeTurkishText(bytes: ByteArray): String {
        val clean = if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        ) {
            bytes.copyOfRange(3, bytes.size)
        } else bytes
        val utf8 = clean.toString(Charsets.UTF_8)
        return if (utf8.contains('\uFFFD')) {
            runCatching { clean.toString(Charset.forName("windows-1254")) }.getOrDefault(utf8)
        } else utf8
    }

    private fun detectDelimiter(firstLine: String): Char {
        val semi = firstLine.count { it == ';' }
        val comma = firstLine.count { it == ',' }
        val tab = firstLine.count { it == '\t' }
        return when {
            tab >= semi && tab >= comma && tab > 0 -> '\t'
            semi >= comma && semi > 0 -> ';'
            else -> ','
        }
    }

    private fun splitCsvLine(line: String, delim: Char): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuote = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' -> {
                    if (inQuote && i + 1 < line.length && line[i + 1] == '"') {
                        sb.append('"')
                        i++
                    } else {
                        inQuote = !inQuote
                    }
                }
                c == delim && !inQuote -> {
                    out.add(sb.toString().trim())
                    sb.clear()
                }
                else -> sb.append(c)
            }
            i++
        }
        out.add(sb.toString().trim())
        return out
    }

    internal fun extractRowsFromGrid(
        grid: List<List<String>>,
        numericOnly: Boolean,
        formatLabel: String
    ): ExcelImportPreview {
        if (grid.isEmpty()) return ExcelImportPreview(emptyList(), 0, formatLabel)

        val header = grid.first().map { it.lowercase(TurkishLocale.TR).trim() }
        val noIdx = header.indexOfFirst {
            it.contains("no") || it.contains("numara") || it.contains("okul no")
        }
        val classIdx = header.indexOfFirst {
            it.contains("sınıf") || it.contains("sinif") || it.contains("şube") || it.contains("sube") || it.contains("class")
        }
        val fullNameIdx = header.indexOfFirst {
            (it.contains("soyad") && it.replace("soyad", "").contains("ad")) ||
                it == "adsoyad" || it == "name" || it == "ad soyad" || it == "adı soyadı" || it == "adi soyadi"
        }
        val firstNameIdx = if (fullNameIdx < 0) header.indexOfFirst { it == "ad" || it == "adı" || it == "adi" || it == "isim" } else -1
        val lastNameIdx = if (fullNameIdx < 0) header.indexOfFirst { it.contains("soyad") } else -1

        val hasHeader = noIdx >= 0 || classIdx >= 0 || fullNameIdx >= 0 || firstNameIdx >= 0
        val startRow = if (hasHeader) 1 else 0
        val effNoIdx = if (noIdx >= 0) noIdx else 0
        val effNameIdx = when {
            fullNameIdx >= 0 -> fullNameIdx
            firstNameIdx < 0 && lastNameIdx < 0 && grid.first().size >= 2 -> 1
            else -> -1
        }
        val effClassIdx = when {
            classIdx >= 0 -> classIdx
            !hasHeader && grid.first().size >= 3 -> 2
            else -> -1
        }

        val rows = mutableListOf<ImportedStudentRow>()
        var invalid = 0

        for (r in startRow until grid.size) {
            val cols = grid[r]
            if (cols.all { it.isBlank() }) continue
            val rawNo = cols.getOrNull(effNoIdx).orEmpty()
            // Strip Excel float tail like "1234.0"
            val normNo = rawNo.trim().removeSuffix(".0")
            val cleanedNo = cleanStudentNo(normNo, numericOnly)
            if (cleanedNo.isEmpty()) {
                invalid++
                continue
            }
            val fullName = when {
                effNameIdx >= 0 -> cols.getOrNull(effNameIdx).orEmpty().trim()
                firstNameIdx >= 0 || lastNameIdx >= 0 -> listOfNotNull(
                    cols.getOrNull(firstNameIdx)?.trim()?.takeIf { it.isNotEmpty() },
                    cols.getOrNull(lastNameIdx)?.trim()?.takeIf { it.isNotEmpty() }
                ).joinToString(" ")
                else -> ""
            }
            val clsName = if (effClassIdx >= 0) cols.getOrNull(effClassIdx)?.trim()?.takeIf { it.isNotEmpty() } else null
            rows.add(ImportedStudentRow(clsName, cleanedNo, fullName))
        }
        return ExcelImportPreview(rows, invalid, formatLabel)
    }

    private fun parseSharedStrings(xmlBytes: ByteArray): List<String> {
        val list = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        var inSi = false
        var inT = false
        val sb = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "si" -> { inSi = true; sb.clear() }
                        "t" -> if (inSi) inT = true
                    }
                }
                XmlPullParser.TEXT -> if (inT) sb.append(parser.text)
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "t" -> inT = false
                        "si" -> { inSi = false; list.add(sb.toString()) }
                    }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseWorksheet(xmlBytes: ByteArray, shared: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        var currentRow = mutableListOf<Pair<Int, String>>()
        var cellRef = ""
        var cellType = ""
        var inV = false
        var inIsT = false
        val valBuf = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "row" -> currentRow = mutableListOf()
                        "c" -> {
                            cellRef = parser.getAttributeValue(null, "r").orEmpty()
                            cellType = parser.getAttributeValue(null, "t").orEmpty()
                            valBuf.clear()
                        }
                        "v" -> inV = true
                        "t" -> if (cellType == "inlineStr") inIsT = true
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inV || inIsT) valBuf.append(parser.text)
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "v" -> inV = false
                        "t" -> inIsT = false
                        "c" -> {
                            val raw = valBuf.toString()
                            val text = if (cellType == "s") {
                                raw.toIntOrNull()?.let { shared.getOrNull(it) }.orEmpty()
                            } else raw
                            val colIdx = columnRefToIndex(cellRef)
                            currentRow.add(colIdx to text.trim())
                        }
                        "row" -> {
                            if (currentRow.isNotEmpty()) {
                                val maxCol = currentRow.maxOf { it.first }
                                val dense = MutableList(maxCol + 1) { "" }
                                currentRow.forEach { (idx, v) -> if (idx >= 0) dense[idx] = v }
                                rows.add(dense)
                            }
                        }
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun columnRefToIndex(ref: String): Int {
        var col = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') col = col * 26 + (ch - 'A' + 1)
            else if (ch in 'a'..'z') col = col * 26 + (ch - 'a' + 1)
            else break
        }
        return (col - 1).coerceAtLeast(0)
    }

    /**
     * Generates a multi-sheet real Excel (.xlsx) status report:
     * Sheet 1: Özet (class completion rates & school totals)
     * Sheet 2: Öğrenciler (full roster, status, dimensions, KB, retakes)
     * Sheet 3: Eksik ve Hatalı (actionable list)
     */
    fun buildStatusReportXlsx(
        exportsDir: File,
        classes: List<ClassEntity>,
        students: List<StudentEntity>,
        checks: Map<String, PhotoCheckResult>,
        logs: List<ShootingLogEntity>,
        label: String = "okul-foto-rapor"
    ): File {
        exportsDir.mkdirs()
        val outFile = File(exportsDir, "$label-${localDateFileStamp()}.xlsx")
        val classMap = classes.associateBy { it.id }

        val summaryRows = mutableListOf<List<String>>(
            listOf("Sınıf", "Mevcut", "Toplam Kayıt", "Tamam", "Hatalı", "Eksik", "Tamamlanma (%)")
        )
        for (cls in classes.sortedWith(::compareClassesByName)) {
            val stus = students.filter { it.classId == cls.id }
            val prog = computeClassProgress(cls, stus, checks)
            val pct = if (prog.effectiveTotal > 0) (prog.okCount * 100.0 / prog.effectiveTotal) else 0.0
            summaryRows.add(
                listOf(
                    cls.name,
                    prog.targetSize.toString(),
                    prog.effectiveTotal.toString(),
                    prog.okCount.toString(),
                    prog.badCount.toString(),
                    prog.effectiveMissing.toString(),
                    String.format(TurkishLocale.TR, "%.1f", pct)
                )
            )
        }
        summaryRows.add(emptyList())
        summaryRows.add(listOf("Toplam Çekim Kaydı", logs.size.toString()))
        summaryRows.add(listOf("Yeniden Çekim Sayısı", logs.count { it.isRetake }.toString()))

        val allRows = mutableListOf<List<String>>(
            listOf("Sınıf", "Öğrenci No", "Ad Soyad", "Durum", "Genişlik (px)", "Yükseklik (px)", "Boyut (KB)", "Yeniden Çekim", "Uyarılar")
        )
        val issueRows = mutableListOf<List<String>>(
            listOf("Sınıf", "Öğrenci No", "Ad Soyad", "Durum", "Açıklama")
        )

        val sortedStudents = students.sortedWith(
            compareBy<StudentEntity> { classMap[it.classId]?.name.orEmpty() }
                .thenComparator { a, b -> compareStudentsByNo(a, b) }
        )
        for (s in sortedStudents) {
            val clsName = classMap[s.classId]?.name.orEmpty()
            val chk = checks[s.id]
            val st = photoStatusOf(s, chk)
            val stLabel = when (st) {
                PhotoStatus.OK -> "Tamam"
                PhotoStatus.BAD -> "Hatalı"
                PhotoStatus.MISSING -> "Eksik"
            }
            val kb = if (s.hasPhoto) String.format(TurkishLocale.TR, "%.1f", s.photoSizeBytes / 1024.0) else ""
            val warnings = buildList {
                chk?.items?.filter { !it.ok }?.forEach { add(it.message) }
                addAll(s.flags)
            }.joinToString(" | ")
            allRows.add(
                listOf(
                    clsName,
                    s.studentNo,
                    s.fullName,
                    stLabel,
                    if (s.hasPhoto) s.photoWidth.toString() else "",
                    if (s.hasPhoto) s.photoHeight.toString() else "",
                    kb,
                    s.retakeCount.toString(),
                    warnings
                )
            )
            if (st != PhotoStatus.OK || s.flags.isNotEmpty()) {
                issueRows.add(listOf(clsName, s.studentNo, s.fullName, stLabel, warnings.ifBlank { "Fotoğraf eksik" }))
            }
        }

        writeXlsxWorkbook(
            outFile = outFile,
            sheets = listOf(
                "Ozet" to summaryRows,
                "Ogrenciler" to allRows,
                "Eksik ve Hatali" to issueRows
            )
        )
        return outFile
    }

    private fun writeXlsxWorkbook(outFile: File, sheets: List<Pair<String, List<List<String>>>>) {
        ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zip ->
            fun put(path: String, xml: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(xml.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            val sheetOverrides = sheets.indices.joinToString("") { i ->
                """<Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>"""
            }
            put(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                  <Default Extension="xml" ContentType="application/xml"/>
                  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                  $sheetOverrides
                </Types>""".trimIndent()
            )
            put(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
                </Relationships>""".trimIndent()
            )
            val sheetRefs = sheets.mapIndexed { i, (name, _) ->
                """<sheet name="${xmlEsc(name.take(31))}" sheetId="${i + 1}" r:id="rId${i + 1}"/>"""
            }.joinToString("")
            put(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                  <sheets>$sheetRefs</sheets>
                </workbook>""".trimIndent()
            )
            val wbRels = sheets.indices.joinToString("") { i ->
                """<Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>"""
            }
            put(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">$wbRels</Relationships>""".trimIndent()
            )

            sheets.forEachIndexed { idx, (_, rows) ->
                val sb = StringBuilder()
                sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
                rows.forEachIndexed { rIdx, cols ->
                    sb.append("""<row r="${rIdx + 1}">""")
                    cols.forEachIndexed { cIdx, cell ->
                        val ref = "${indexToColRef(cIdx)}${rIdx + 1}"
                        sb.append("""<c r="$ref" t="inlineStr"><is><t>${xmlEsc(cell)}</t></is></c>""")
                    }
                    sb.append("</row>")
                }
                sb.append("</sheetData></worksheet>")
                put("xl/worksheets/sheet${idx + 1}.xml", sb.toString())
            }
        }
    }

    private fun indexToColRef(index: Int): String {
        var n = index + 1
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append(('A' + rem))
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    private fun xmlEsc(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
