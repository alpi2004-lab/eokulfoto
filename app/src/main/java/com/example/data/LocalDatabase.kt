package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface ClassDao {
    @Query("SELECT * FROM classes")
    fun observeAll(): Flow<List<ClassEntity>>

    @Query("SELECT * FROM classes")
    suspend fun getAll(): List<ClassEntity>

    @Query("SELECT * FROM classes WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ClassEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ClassEntity)

    @Update
    suspend fun update(entity: ClassEntity)

    @Query("DELETE FROM classes WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM classes")
    suspend fun deleteAll()
}

@Dao
interface StudentDao {
    @Query("SELECT * FROM students")
    fun observeAll(): Flow<List<StudentEntity>>

    @Query("SELECT * FROM students WHERE classId = :classId")
    fun observeByClass(classId: String): Flow<List<StudentEntity>>

    @Query("SELECT * FROM students")
    suspend fun getAll(): List<StudentEntity>

    @Query("SELECT * FROM students WHERE classId = :classId")
    suspend fun getByClass(classId: String): List<StudentEntity>

    @Query("SELECT * FROM students WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): StudentEntity?

    @Query("SELECT * FROM students WHERE classId = :classId AND studentNo = :studentNo LIMIT 1")
    suspend fun findByClassAndNo(classId: String, studentNo: String): StudentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: StudentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<StudentEntity>)

    @Query("DELETE FROM students WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM students WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM students WHERE classId = :classId")
    suspend fun deleteByClass(classId: String)

    @Query("DELETE FROM students")
    suspend fun deleteAll()
}

@Dao
interface PhotoHistoryDao {
    @Query("SELECT * FROM photo_history WHERE studentId = :studentId ORDER BY timestamp DESC")
    suspend fun getForStudent(studentId: String): List<PhotoHistoryEntity>

    @Query("SELECT * FROM photo_history ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<PhotoHistoryEntity>>

    @Query("SELECT * FROM photo_history ORDER BY timestamp DESC")
    suspend fun getAll(): List<PhotoHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: PhotoHistoryEntity)

    @Query("DELETE FROM photo_history")
    suspend fun deleteAll()
}

@Dao
interface ShootingLogDao {
    @Query("SELECT * FROM shooting_logs ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<ShootingLogEntity>>

    @Query("SELECT * FROM shooting_logs ORDER BY timestamp DESC")
    suspend fun getAll(): List<ShootingLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: ShootingLogEntity)

    @Query("DELETE FROM shooting_logs")
    suspend fun deleteAll()
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE students ADD COLUMN retakeCount INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE students ADD COLUMN lastStatus TEXT NOT NULL DEFAULT 'MISSING'")
        db.execSQL(
            """
            UPDATE students SET lastStatus = CASE
                WHEN hasPhoto = 1 THEN 'OK'
                ELSE 'MISSING'
            END
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS photo_history (
                id TEXT NOT NULL PRIMARY KEY,
                studentId TEXT NOT NULL,
                timestamp INTEGER NOT NULL,
                action TEXT NOT NULL,
                width INTEGER NOT NULL,
                height INTEGER NOT NULL,
                sizeBytes INTEGER NOT NULL,
                note TEXT NOT NULL,
                FOREIGN KEY(studentId) REFERENCES students(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_photo_history_studentId ON photo_history(studentId)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS shooting_logs (
                id TEXT NOT NULL PRIMARY KEY,
                dateKey TEXT NOT NULL,
                timestamp INTEGER NOT NULL,
                studentId TEXT NOT NULL,
                classId TEXT NOT NULL,
                isRetake INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS index_shooting_logs_dateKey ON shooting_logs(dateKey)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_shooting_logs_classId ON shooting_logs(classId)")
    }
}

@Database(
    entities = [
        ClassEntity::class,
        StudentEntity::class,
        PhotoHistoryEntity::class,
        ShootingLogEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun classDao(): ClassDao
    abstract fun studentDao(): StudentDao
    abstract fun photoHistoryDao(): PhotoHistoryDao
    abstract fun shootingLogDao(): ShootingLogDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "okul_foto_db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}

class OkulFotoRepository(
    private val db: AppDatabase,
    val photoStorage: PhotoStorage
) {
    val classesFlow: Flow<List<ClassEntity>> = db.classDao().observeAll()
    val studentsFlow: Flow<List<StudentEntity>> = db.studentDao().observeAll()
    val historyFlow: Flow<List<PhotoHistoryEntity>> = db.photoHistoryDao().observeAll()
    val shootingLogsFlow: Flow<List<ShootingLogEntity>> = db.shootingLogDao().observeAll()

    suspend fun getAllClasses(): List<ClassEntity> = db.classDao().getAll()
    suspend fun getAllStudents(): List<StudentEntity> = db.studentDao().getAll()
    suspend fun getAllHistory(): List<PhotoHistoryEntity> = db.photoHistoryDao().getAll()
    suspend fun getAllShootingLogs(): List<ShootingLogEntity> = db.shootingLogDao().getAll()
    suspend fun getHistoryForStudent(studentId: String): List<PhotoHistoryEntity> =
        db.photoHistoryDao().getForStudent(studentId)

    suspend fun getStudentsForClass(classId: String): List<StudentEntity> =
        db.studentDao().getByClass(classId)

    suspend fun getClassById(id: String): ClassEntity? = db.classDao().getById(id)
    suspend fun getStudentById(id: String): StudentEntity? = db.studentDao().getById(id)
    suspend fun findStudent(classId: String, no: String): StudentEntity? =
        db.studentDao().findByClassAndNo(classId, no)

    suspend fun saveClass(entity: ClassEntity) = db.classDao().upsert(entity)
    suspend fun saveStudent(entity: StudentEntity) = db.studentDao().upsert(entity)
    suspend fun saveStudents(entities: List<StudentEntity>) = db.studentDao().upsertAll(entities)
    suspend fun recordHistory(entry: PhotoHistoryEntity) = db.photoHistoryDao().insert(entry)
    suspend fun recordShootingLog(entry: ShootingLogEntity) = db.shootingLogDao().insert(entry)

    suspend fun deleteClasses(classIds: Set<String>) {
        for (cid in classIds) {
            val students = db.studentDao().getByClass(cid)
            for (s in students) {
                photoStorage.deleteStudentFiles(s.id)
            }
            db.classDao().deleteById(cid)
        }
    }

    suspend fun deleteStudent(studentId: String) {
        photoStorage.deleteStudentFiles(studentId)
        db.studentDao().deleteById(studentId)
    }

    suspend fun deleteStudents(studentIds: Set<String>) {
        if (studentIds.isEmpty()) return
        for (id in studentIds) {
            photoStorage.deleteStudentFiles(id)
        }
        db.studentDao().deleteByIds(studentIds.toList())
    }

    suspend fun clearPhotoForStudent(student: StudentEntity) {
        photoStorage.deleteStudentFiles(student.id)
        if (!student.isRoster) {
            db.studentDao().deleteById(student.id)
        } else {
            db.studentDao().upsert(
                student.copy(
                    hasPhoto = false,
                    hasOriginal = false,
                    photoTimestamp = 0L,
                    photoWidth = 0,
                    photoHeight = 0,
                    photoSizeBytes = 0L,
                    flagsCsv = "",
                    editParamsJson = null,
                    lastStatus = "MISSING"
                )
            )
        }
    }

    suspend fun wipeAllData() {
        db.photoHistoryDao().deleteAll()
        db.shootingLogDao().deleteAll()
        db.studentDao().deleteAll()
        db.classDao().deleteAll()
        photoStorage.wipeAll()
    }
}
