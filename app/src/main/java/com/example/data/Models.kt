package com.example.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import org.json.JSONObject

const val APP_VERSION = "4.1.0"

enum class BgMode(val key: String, val label: String) {
    NONE("none", "Orijinal"),
    WHITE("white", "Beyaz"),
    GRAY("gray", "Açık gri");

    companion object {
        fun fromKey(key: String?): BgMode =
            entries.firstOrNull { it.key == key } ?: NONE
    }
}

data class PhotoPreset(
    val multiplier: Int,
    val name: String,
    val minKB: Int,
    val maxKB: Int
) {
    val width: Int get() = 133 * multiplier
    val height: Int get() = 171 * multiplier

    companion object {
        val ALL = listOf(
            PhotoPreset(1, "e-Okul standart", 20, 150),
            PhotoPreset(2, "Yüksek kalite", 40, 300),
            PhotoPreset(3, "Çok yüksek kalite", 60, 450),
            PhotoPreset(4, "Arşiv kalitesi", 80, 600)
        )
    }
}

data class AppRules(
    val width: Int = 133,
    val height: Int = 171,
    val minKB: Int = 20,
    val maxKB: Int = 150,
    val padJpeg: Boolean = true,
    val numericNo: Boolean = true,
    val asciiFolderNames: Boolean = true,
    val includeMissingCsv: Boolean = true,
    val autoLight: Boolean = true,
    val autoWhiteBalance: Boolean = false,
    val autoShoot: Boolean = false,
    val quickSave: Boolean = false,
    val keepOriginal: Boolean = true,
    val useFrontCamera: Boolean = false,
    val showTips: Boolean = true,
    val defaultSharpness: Int = 60,
    val defaultPortrait: Int = 0,
    val defaultBg: BgMode = BgMode.NONE,
    val autoBackup: Boolean = true,
    val serialAdvance: Boolean = true,
    val burstMode: Boolean = true
) {
    val aspectRatio: Float
        get() = if (height > 0) width.toFloat() / height.toFloat() else 133f / 171f
}

@Entity(
    tableName = "classes",
    indices = [Index(value = ["name"], unique = false)]
)
data class ClassEntity(
    @PrimaryKey val id: String,
    val name: String,
    val targetSize: Int = 0,
    val deliveredAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "students",
    foreignKeys = [
        ForeignKey(
            entity = ClassEntity::class,
            parentColumns = ["id"],
            childColumns = ["classId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["classId"]),
        Index(value = ["classId", "studentNo"], unique = true)
    ]
)
data class StudentEntity(
    @PrimaryKey val id: String,
    val classId: String,
    val studentNo: String,
    val fullName: String = "",
    val isRoster: Boolean = false,
    val hasPhoto: Boolean = false,
    val hasOriginal: Boolean = false,
    val photoTimestamp: Long = 0L,
    val photoWidth: Int = 0,
    val photoHeight: Int = 0,
    val photoSizeBytes: Long = 0L,
    val flagsCsv: String = "",
    val editParamsJson: String? = null,
    val retakeCount: Int = 0,
    val lastStatus: String = "MISSING"
) {
    val flags: List<String>
        get() = if (flagsCsv.isBlank()) emptyList()
        else flagsCsv.split("|").map { it.trim() }.filter { it.isNotEmpty() }
}

@Entity(
    tableName = "photo_history",
    foreignKeys = [
        ForeignKey(
            entity = StudentEntity::class,
            parentColumns = ["id"],
            childColumns = ["studentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["studentId"])]
)
data class PhotoHistoryEntity(
    @PrimaryKey val id: String,
    val studentId: String,
    val timestamp: Long,
    val action: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val note: String = ""
)

@Entity(
    tableName = "shooting_logs",
    indices = [Index(value = ["dateKey"]), Index(value = ["classId"])]
)
data class ShootingLogEntity(
    @PrimaryKey val id: String,
    val dateKey: String,
    val timestamp: Long,
    val studentId: String,
    val classId: String,
    val isRetake: Boolean
)

data class FaceBoxNorm(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float
)

data class EditParams(
    val cx: Float = 0.5f,
    val cy: Float = 0.5f,
    val zoom: Float = 1f,
    val rotation90: Int = 0,
    val fineAngle: Float = 0f,
    val brightness: Int = 0,
    val autoLight: Boolean = true,
    val whiteBalance: Boolean = false,
    val portrait: Int = 0,
    val sharpness: Int = 60,
    val bgMode: BgMode = BgMode.NONE,
    val faceBox: FaceBoxNorm? = null
) {
    val totalRotation: Float get() = rotation90 * 90f + fineAngle

    fun toJson(): String = JSONObject().apply {
        put("cx", cx.toDouble())
        put("cy", cy.toDouble())
        put("zoom", zoom.toDouble())
        put("r90", rotation90)
        put("fine", fineAngle.toDouble())
        put("bright", brightness)
        put("auto", autoLight)
        put("wb", whiteBalance)
        put("port", portrait)
        put("shp", sharpness)
        put("bg", bgMode.key)
        if (faceBox != null) {
            put("box", JSONObject().apply {
                put("x", faceBox.left.toDouble())
                put("y", faceBox.top.toDouble())
                put("w", faceBox.width.toDouble())
                put("h", faceBox.height.toDouble())
            })
        }
    }.toString()

    companion object {
        fun fromJson(json: String?): EditParams? {
            if (json.isNullOrBlank()) return null
            return runCatching {
                val o = JSONObject(json)
                val bo = o.optJSONObject("box")
                val box = if (bo != null) {
                    FaceBoxNorm(
                        left = bo.optDouble("x", 0.0).toFloat(),
                        top = bo.optDouble("y", 0.0).toFloat(),
                        width = bo.optDouble("w", 0.0).toFloat(),
                        height = bo.optDouble("h", 0.0).toFloat()
                    )
                } else null
                EditParams(
                    cx = o.optDouble("cx", 0.5).toFloat(),
                    cy = o.optDouble("cy", 0.5).toFloat(),
                    zoom = o.optDouble("zoom", 1.0).toFloat().coerceIn(1f, 4f),
                    rotation90 = ((o.optInt("r90", 0) % 4) + 4) % 4,
                    fineAngle = o.optDouble("fine", 0.0).toFloat().coerceIn(-20f, 20f),
                    brightness = o.optInt("bright", 0).coerceIn(-40, 40),
                    autoLight = o.optBoolean("auto", false),
                    whiteBalance = o.optBoolean("wb", false),
                    portrait = o.optInt("port", 0).coerceIn(0, 100),
                    sharpness = o.optInt("shp", 0).coerceIn(0, 100),
                    bgMode = BgMode.fromKey(o.optString("bg", "none")),
                    faceBox = box
                )
            }.getOrNull()
        }
    }
}

enum class PhotoStatus { OK, BAD, MISSING }

data class ValidationItem(
    val ok: Boolean,
    val message: String
)

data class PhotoCheckResult(
    val ok: Boolean,
    val items: List<ValidationItem>,
    val width: Int,
    val height: Int,
    val sizeKB: Double
)

data class ClassProgress(
    val totalStudents: Int,
    val okCount: Int,
    val badCount: Int,
    val missingCount: Int,
    val hasRoster: Boolean,
    val targetSize: Int,
    val unknownMissing: Int,
    val effectiveTotal: Int,
    val effectiveMissing: Int,
    val overCount: Int
) {
    val doneCount: Int get() = okCount + badCount
}

data class PinState(
    val saltBase64: String,
    val hashBase64: String,
    val iterations: Int,
    val failCount: Int = 0,
    val lockedUntilMillis: Long = 0L
)

data class OrigStorageStats(
    val deliverableCount: Int,
    val deliverableBytes: Long,
    val totalBytes: Long
)

data class StudentDraftUpdate(
    val student: StudentEntity,
    val jpegBytes: ByteArray,
    val originalBytes: ByteArray?
)
