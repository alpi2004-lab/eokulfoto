package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.RectF
import androidx.room.Room
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.AppRules
import com.example.data.ClassEntity
import com.example.data.MIGRATION_1_2
import com.example.data.PhotoHistoryEntity
import com.example.data.ShootingLogEntity
import com.example.data.StudentEntity
import com.example.domain.DetectedFaceInfo
import com.example.domain.ExcelEngine
import com.example.domain.ExportEngine
import com.example.domain.ImageEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OkulFotoV41RobolectricTest {

    @Test
    fun excelCsvParser_handlesTurkishAndSemicolon() {
        val csv = "\uFEFFSınıf;Öğrenci No;Ad;Soyad\r\n9-A;101;Şeyma;Gürbüz\r\n9-A;102;İbrahim;Öztürk\r\n"
        val preview = ExcelEngine.parseCsvBytes(csv.toByteArray(Charsets.UTF_8), numericOnly = true)
        assertEquals(2, preview.rows.size)
        assertEquals("9-A", preview.rows[0].className)
        assertEquals("101", preview.rows[0].studentNo)
        assertEquals("Şeyma Gürbüz", preview.rows[0].fullName)
        assertEquals("İbrahim Öztürk", preview.rows[1].fullName)
    }

    @Test
    fun excelXlsx_exportAndReimportRoundTrip() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val dir = File(ctx.cacheDir, "xlsx_test_${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            val cls = ClassEntity(id = "c1", name = "10-B", targetSize = 2)
            val students = listOf(
                StudentEntity(id = "s1", classId = "c1", studentNo = "201", fullName = "Ayşe Yılmaz", hasPhoto = true, photoWidth = 133, photoHeight = 171, photoSizeBytes = 40960),
                StudentEntity(id = "s2", classId = "c1", studentNo = "202", fullName = "Mehmet Kaya", hasPhoto = false)
            )
            val logs = listOf(
                ShootingLogEntity(id = "l1", dateKey = "2026-12-31", timestamp = 1000L, studentId = "s1", classId = "c1", isRetake = false)
            )
            val out = ExcelEngine.buildStatusReportXlsx(dir, listOf(cls), students, emptyMap(), logs, label = "test-rapor")
            assertTrue(out.exists() && out.length() > 500L)

            val parsed = ExcelEngine.parseXlsxBytes(out.readBytes(), numericOnly = true)
            // First sheet is Ozet (class summary); verify workbook is valid readable OOXML without crashing
            assertTrue(parsed.detectedFormat.contains("xlsx"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun zipIntegrity_validPassesAndCorruptFails() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val validZip = File(ctx.cacheDir, "valid_${System.currentTimeMillis()}.zip")
        val corruptZip = File(ctx.cacheDir, "corrupt_${System.currentTimeMillis()}.zip")
        try {
            ZipOutputStream(FileOutputStream(validZip)).use { zos ->
                zos.putNextEntry(ZipEntry("9-A/101.jpg"))
                zos.write(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()))
                zos.closeEntry()
            }
            assertTrue(ExportEngine.verifyZipIntegrity(validZip, expectedMinEntries = 1))
            assertFalse(ExportEngine.verifyZipIntegrity(validZip, expectedMinEntries = 2))

            corruptZip.writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x00, 0x01, 0x02))
            assertFalse(ExportEngine.verifyZipIntegrity(corruptZip, expectedMinEntries = 1))
        } finally {
            validZip.delete()
            corruptZip.delete()
        }
    }

    @Test
    fun preflightReport_countsReadyMissingAndBad() {
        val cls = ClassEntity(id = "c1", name = "9-A", targetSize = 3)
        val students = listOf(
            StudentEntity(id = "s1", classId = "c1", studentNo = "1", hasPhoto = true),
            StudentEntity(id = "s2", classId = "c1", studentNo = "2", hasPhoto = true),
            StudentEntity(id = "s3", classId = "c1", studentNo = "3", hasPhoto = false)
        )
        val report = ExportEngine.buildPreflightReport(listOf(cls), students, emptyMap())
        assertEquals(1, report.classCount)
        assertEquals(2, report.readyPhotoCount)
        assertEquals(1, report.missingCount)
        assertEquals(0, report.badCount)
    }

    @Test
    fun qualityEvaluation_checksAllEightCriteria() {
        val rules = AppRules(width = 133, height = 171)
        val goodFace = DetectedFaceInfo(
            count = 1,
            box = RectF(300f, 350f, 700f, 950f),
            eyeRollDegrees = 1f,
            headYawDegrees = 3f,
            minEyeOpenProb = 0.9f
        )
        val goodReport = ImageEngine.evaluateQuality(
            srcWidth = 1000,
            srcHeight = 1400,
            cropHeightPx = 1200f,
            detected = goodFace,
            sharpnessScore = 45.0,
            faceMeanLum = 135f,
            borderMeanLum = 145f,
            bgUniformityRatio = 0.85f,
            rules = rules
        )
        assertEquals(8, goodReport.items.size)
        assertTrue("Expected all 8 checks to pass, warnings: ${goodReport.warnings}", goodReport.allPassed)

        val badReport = ImageEngine.evaluateQuality(
            srcWidth = 1200,
            srcHeight = 800,
            cropHeightPx = 200f,
            detected = null,
            sharpnessScore = 5.0,
            faceMeanLum = 40f,
            borderMeanLum = 180f,
            bgUniformityRatio = 0.25f,
            rules = rules
        )
        assertEquals(8, badReport.items.size)
        assertFalse(badReport.allPassed)
        assertTrue(badReport.warnings.size >= 6)
    }

    @Test
    fun roomMigration1To2_preservesExistingDataAndAddsTables() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_${System.currentTimeMillis()}.db"
        val dbFile = ctx.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Create legacy v1 schema manually & insert existing data
        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { raw ->
            raw.version = 1
            raw.execSQL("CREATE TABLE IF NOT EXISTS classes (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, targetSize INTEGER NOT NULL, deliveredAt INTEGER, createdAt INTEGER NOT NULL)")
            raw.execSQL(
                "CREATE TABLE IF NOT EXISTS students (" +
                    "id TEXT NOT NULL PRIMARY KEY, classId TEXT NOT NULL, studentNo TEXT NOT NULL, fullName TEXT NOT NULL, " +
                    "isRoster INTEGER NOT NULL, hasPhoto INTEGER NOT NULL, hasOriginal INTEGER NOT NULL, " +
                    "photoTimestamp INTEGER NOT NULL, photoWidth INTEGER NOT NULL, photoHeight INTEGER NOT NULL, " +
                    "photoSizeBytes INTEGER NOT NULL, flagsCsv TEXT NOT NULL, editParamsJson TEXT, " +
                    "FOREIGN KEY(classId) REFERENCES classes(id) ON DELETE CASCADE)"
            )
            raw.execSQL("CREATE INDEX IF NOT EXISTS index_classes_name ON classes(name)")
            raw.execSQL("CREATE INDEX IF NOT EXISTS index_students_classId ON students(classId)")
            raw.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_students_classId_studentNo ON students(classId, studentNo)")
            raw.execSQL("INSERT INTO classes VALUES ('c1', '9-A', 2, NULL, 1000)")
            raw.execSQL("INSERT INTO students VALUES ('s1', 'c1', '101', 'Ali Veli', 1, 1, 0, 2000, 133, 171, 30000, '', NULL)")
            raw.execSQL("INSERT INTO students VALUES ('s2', 'c1', '102', 'Ece Demir', 1, 0, 0, 0, 0, 0, 0, '', NULL)")
        }

        val migrated = Room.databaseBuilder(ctx, AppDatabase::class.java, dbName)
            .openHelperFactory(FrameworkSQLiteOpenHelperFactory())
            .addMigrations(MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()

        try {
            val classes = migrated.classDao().getAll()
            val students = migrated.studentDao().getAll()
            assertEquals(1, classes.size)
            assertEquals("9-A", classes[0].name)
            assertEquals(2, students.size)
            val s1 = students.first { it.id == "s1" }
            val s2 = students.first { it.id == "s2" }
            assertEquals(0, s1.retakeCount)
            assertEquals("OK", s1.lastStatus)
            assertEquals("MISSING", s2.lastStatus)

            // Verify new tables accept inserts
            migrated.photoHistoryDao().insert(
                PhotoHistoryEntity("h1", "s1", 3000L, "İlk çekim", 133, 171, 30000L, "")
            )
            migrated.shootingLogDao().insert(
                ShootingLogEntity("l1", "2026-12-31", 3000L, "s1", "c1", false)
            )
            assertEquals(1, migrated.photoHistoryDao().getForStudent("s1").size)
            assertEquals(1, migrated.shootingLogDao().getAll().size)
        } finally {
            migrated.close()
            dbFile.delete()
        }
    }
}
