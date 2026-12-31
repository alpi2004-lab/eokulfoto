package com.example.data

import android.content.Context
import java.io.File

class PhotoStorage(context: Context) {
    private val photosDir = File(context.filesDir, "photos").apply { mkdirs() }
    private val originalsDir = File(context.filesDir, "originals").apply { mkdirs() }
    val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
    val backupsDir = File(context.filesDir, "backups").apply { mkdirs() }
    val spoolDir = File(context.cacheDir, "capture_spool").apply { mkdirs() }

    fun createSpoolFile(jobId: String): File {
        spoolDir.mkdirs()
        return File(spoolDir, "$jobId.jpg")
    }

    fun cleanOrphanedSpoolFiles() {
        spoolDir.listFiles()?.forEach { file ->
            if (file.isFile && file.extension.equals("jpg", ignoreCase = true)) {
                file.delete()
            }
        }
    }

    fun photoFile(studentId: String): File = File(photosDir, "$studentId.jpg")
    fun originalFile(studentId: String): File = File(originalsDir, "$studentId.jpg")

    fun writePhoto(studentId: String, bytes: ByteArray): File {
        photosDir.mkdirs()
        val f = photoFile(studentId)
        val tmp = File(photosDir, "$studentId.jpg.tmp")
        tmp.writeBytes(bytes)
        if (f.exists()) f.delete()
        if (!tmp.renameTo(f)) {
            f.writeBytes(bytes)
            tmp.delete()
        }
        return f
    }

    fun writeOriginal(studentId: String, bytes: ByteArray): File {
        originalsDir.mkdirs()
        val f = originalFile(studentId)
        val tmp = File(originalsDir, "$studentId.jpg.tmp")
        tmp.writeBytes(bytes)
        if (f.exists()) f.delete()
        if (!tmp.renameTo(f)) {
            f.writeBytes(bytes)
            tmp.delete()
        }
        return f
    }

    fun deleteOriginal(studentId: String) {
        originalFile(studentId).delete()
    }

    fun deleteStudentFiles(studentId: String) {
        photoFile(studentId).delete()
        originalFile(studentId).delete()
    }

    fun hasPhoto(studentId: String): Boolean = photoFile(studentId).let { it.exists() && it.length() > 0 }
    fun hasOriginal(studentId: String): Boolean = originalFile(studentId).let { it.exists() && it.length() > 0 }

    fun totalUsedBytes(): Long {
        val p = photosDir.listFiles()?.sumOf { it.length() } ?: 0L
        val o = originalsDir.listFiles()?.sumOf { it.length() } ?: 0L
        val b = backupsDir.listFiles()?.sumOf { it.length() } ?: 0L
        return p + o + b
    }

    fun listAutoBackups(): List<File> {
        backupsDir.mkdirs()
        return backupsDir.listFiles()
            ?.filter { it.isFile && it.extension.equals("zip", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    fun pruneAutoBackups(keepCount: Int = 3) {
        val files = listAutoBackups()
        if (files.size > keepCount) {
            files.drop(keepCount).forEach { it.delete() }
        }
    }

    fun cleanExportCache() {
        exportsDir.listFiles()?.forEach { file ->
            if (file.extension.lowercase() in setOf("zip", "pdf", "xlsx", "csv")) {
                file.delete()
            }
        }
    }

    fun wipeAll() {
        photosDir.listFiles()?.forEach { it.delete() }
        originalsDir.listFiles()?.forEach { it.delete() }
        backupsDir.listFiles()?.forEach { it.delete() }
        cleanOrphanedSpoolFiles()
        cleanExportCache()
    }
}
