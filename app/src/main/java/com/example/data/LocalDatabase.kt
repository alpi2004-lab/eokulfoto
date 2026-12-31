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

    @Query("DELETE FROM students WHERE classId = :classId")
    suspend fun deleteByClass(classId: String)

    @Query("DELETE FROM students")
    suspend fun deleteAll()
}

@Database(
    entities = [ClassEntity::class, StudentEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun classDao(): ClassDao
    abstract fun studentDao(): StudentDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "okul_foto_db"
                ).build().also { INSTANCE = it }
            }
    }
}

class OkulFotoRepository(
    private val db: AppDatabase,
    val photoStorage: PhotoStorage
) {
    val classesFlow: Flow<List<ClassEntity>> = db.classDao().observeAll()
    val studentsFlow: Flow<List<StudentEntity>> = db.studentDao().observeAll()

    suspend fun getAllClasses(): List<ClassEntity> = db.classDao().getAll()
    suspend fun getAllStudents(): List<StudentEntity> = db.studentDao().getAll()
    suspend fun getStudentsForClass(classId: String): List<StudentEntity> =
        db.studentDao().getByClass(classId)

    suspend fun getClassById(id: String): ClassEntity? = db.classDao().getById(id)
    suspend fun getStudentById(id: String): StudentEntity? = db.studentDao().getById(id)
    suspend fun findStudent(classId: String, no: String): StudentEntity? =
        db.studentDao().findByClassAndNo(classId, no)

    suspend fun saveClass(entity: ClassEntity) = db.classDao().upsert(entity)
    suspend fun saveStudent(entity: StudentEntity) = db.studentDao().upsert(entity)
    suspend fun saveStudents(entities: List<StudentEntity>) = db.studentDao().upsertAll(entities)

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
                    editParamsJson = null
                )
            )
        }
    }

    suspend fun wipeAllData() {
        db.studentDao().deleteAll()
        db.classDao().deleteAll()
        photoStorage.wipeAll()
    }
}
