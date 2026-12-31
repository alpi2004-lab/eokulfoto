package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.AppRules
import com.example.data.ClassEntity
import com.example.data.EditParams
import com.example.data.OkulFotoRepository
import com.example.data.OrigStorageStats
import com.example.data.PhotoCheckResult
import com.example.data.PhotoHistoryEntity
import com.example.data.PhotoPreset
import com.example.data.PhotoStatus
import com.example.data.PhotoStorage
import com.example.data.PinState
import com.example.data.SettingsStore
import com.example.data.ShootingLogEntity
import com.example.data.StudentEntity
import com.example.domain.CaptureQueueJob
import com.example.domain.CaptureQueueOutcome
import com.example.domain.CaptureQueueState
import com.example.domain.CaptureSaveQueue
import com.example.domain.ExcelEngine
import com.example.domain.ExcelImportPreview
import com.example.domain.ExportEngine
import com.example.domain.ExportPreflightReport
import com.example.domain.ImageEngine
import com.example.domain.PinSecurity
import com.example.domain.QualityReport
import com.example.domain.TurkishLocale
import com.example.domain.cleanStudentNo
import com.example.domain.compareClassesByName
import com.example.domain.compareStudentsByNo
import com.example.domain.computeClassProgress
import com.example.domain.extractStudentNoFromFilename
import com.example.domain.formatMb
import com.example.domain.isClassNameTaken
import com.example.domain.localDateFileStamp
import com.example.domain.parseNumberList
import com.example.domain.photoStatusOf
import com.example.domain.sanitizeFolderName
import com.example.domain.validatePhotoFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class EditorSession(
    val classId: String,
    val studentId: String?,
    val sourceBitmap: Bitmap,
    val params: EditParams,
    val previewBitmap: Bitmap? = null,
    val hintMessage: String = "",
    val flags: List<String> = emptyList(),
    val autoRollDegrees: Float? = null,
    val isRecrop: Boolean = false,
    val isBatchImport: Boolean = false,
    val presetImportNo: String? = null,
    val chainMissing: Boolean = false,
    val returnRoute: String = "class",
    val isSaving: Boolean = false,
    val bgWarningShown: Boolean = false,
    val estimatedKB: Double? = null,
    val keepOriginalOverride: Boolean = true,
    val existingOriginalFile: File? = null,
    val qualityReport: QualityReport? = null
)

data class ImportItem(
    val uri: Uri,
    val displayName: String,
    val detectedNo: String
)

data class ImportSession(
    val classId: String,
    val items: List<ImportItem>,
    val currentIndex: Int = 0,
    val savedCount: Int = 0,
    val failedCount: Int = 0,
    val isLoadingItem: Boolean = false,
    val currentBitmap: Bitmap? = null,
    val currentPreview: Bitmap? = null,
    val currentParams: EditParams? = null,
    val currentFlags: List<String> = emptyList(),
    val currentNo: String = "",
    val currentAutoRoll: Float? = null,
    val currentHint: String = ""
)

sealed interface UiEvent {
    data class Toast(val message: String) : UiEvent
    data class Navigate(val route: String, val popUpToHome: Boolean = false) : UiEvent
    data object PopBack : UiEvent
}

data class MainUiState(
    val isReady: Boolean = false,
    val classes: List<ClassEntity> = emptyList(),
    val students: List<StudentEntity> = emptyList(),
    val checks: Map<String, PhotoCheckResult> = emptyMap(),
    val rules: AppRules = AppRules(),
    val pinState: PinState? = null,
    val isLocked: Boolean = false,
    val seenGuide: Boolean = false,
    val lastBackupMillis: Long? = null,
    val busyMessage: String? = null,
    val storageUsedBytes: Long = 0L,
    val origStats: OrigStorageStats = OrigStorageStats(0, 0L, 0L),
    val pinError: String? = null,
    val lastUsedNoByClass: Map<String, String> = emptyMap(),
    val photoHistory: List<PhotoHistoryEntity> = emptyList(),
    val shootingLogs: List<ShootingLogEntity> = emptyList(),
    val autoBackups: List<File> = emptyList(),
    val excelPreview: ExcelImportPreview? = null,
    val excelTargetClassId: String? = null
) {
    fun studentsFor(classId: String): List<StudentEntity> =
        students.filter { it.classId == classId }.sortedWith(::compareStudentsByNo)

    fun classById(classId: String): ClassEntity? =
        classes.firstOrNull { it.id == classId }

    fun studentById(studentId: String): StudentEntity? =
        students.firstOrNull { it.id == studentId }

    fun statusOf(student: StudentEntity): PhotoStatus =
        photoStatusOf(student, checks[student.id])

    val totalPhotos: Int get() = students.count { it.hasPhoto }
    val totalOk: Int get() = students.count { it.hasPhoto && statusOf(it) == PhotoStatus.OK }
    val totalBad: Int get() = students.count { it.hasPhoto && statusOf(it) == PhotoStatus.BAD }
    val totalMissingKnown: Int get() = students.count { !it.hasPhoto }
    val totalUnknownMissing: Int
        get() = classes.sumOf { cls ->
            val count = students.count { it.classId == cls.id }
            if (cls.targetSize > 0) (cls.targetSize - count).coerceAtLeast(0) else 0
        }
    val totalMissingAll: Int get() = totalMissingKnown + totalUnknownMissing
    val totalIssueCount: Int get() = totalBad + totalMissingKnown + totalUnknownMissing
    val totalExpectedStudents: Int
        get() = classes.sumOf { cls ->
            val count = students.count { it.classId == cls.id }
            maxOf(count, cls.targetSize)
        }
    val completionPercent: Int
        get() {
            val exp = totalExpectedStudents
            return if (exp > 0) ((totalPhotos * 100f) / exp).toInt().coerceIn(0, 100) else 0
        }
    val completedClassCount: Int
        get() = classes.count { cls ->
            val list = students.filter { it.classId == cls.id }
            val prog = computeClassProgress(cls, list, checks)
            prog.effectiveTotal > 0 && prog.okCount >= prog.effectiveTotal && prog.badCount == 0
        }
    val activeClassCount: Int get() = (classes.size - completedClassCount).coerceAtLeast(0)
    val totalShots: Int get() = shootingLogs.size
    val totalRetakes: Int get() = shootingLogs.count { it.isRetake }
}

class OkulFotoViewModel(application: Application) : AndroidViewModel(application) {
    val photoStorage = PhotoStorage(application)
    val repository = OkulFotoRepository(AppDatabase.getInstance(application), photoStorage)
    val settingsStore = SettingsStore(application)

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _editor = MutableStateFlow<EditorSession?>(null)
    val editor: StateFlow<EditorSession?> = _editor.asStateFlow()

    private val _importSession = MutableStateFlow<ImportSession?>(null)
    val importSession: StateFlow<ImportSession?> = _importSession.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    private var previewJob: Job? = null
    private var autoBackupJob: Job? = null
    private var backgroundedAtMillis: Long = 0L
    private var initializedLock = false
    private val checkCache = HashMap<String, Pair<String, PhotoCheckResult>>()

    val captureQueue: CaptureSaveQueue = CaptureSaveQueue(
        scope = viewModelScope,
        processor = ::processCaptureJob,
        onQueueDrained = { triggerAutoBackupIfEnabled(debounceMs = 12_000L) }
    )
    val captureQueueState: StateFlow<CaptureQueueState> = captureQueue.state

    init {
        viewModelScope.launch(Dispatchers.IO) {
            photoStorage.cleanExportCache()
            photoStorage.cleanOrphanedSpoolFiles()
        }

        viewModelScope.launch {
            combine(
                repository.classesFlow,
                repository.studentsFlow,
                settingsStore.rulesFlow,
                settingsStore.pinStateFlow,
                combine(settingsStore.seenGuideFlow, settingsStore.lastBackupFlow) { g, b -> g to b }
            ) { classes, students, rules, pin, (seenGuide, lastBackup) ->
                Triple(
                    classes.sortedWith(::compareClassesByName) to students,
                    rules to pin,
                    seenGuide to lastBackup
                )
            }.collect { (classAndStudents, rulesAndPin, guideAndBackup) ->
                val (classes, students) = classAndStudents
                val (rules, pin) = rulesAndPin
                val (seenGuide, lastBackup) = guideAndBackup

                val lockNow = if (!initializedLock) {
                    initializedLock = true
                    pin != null
                } else {
                    if (pin == null) false else _uiState.value.isLocked
                }

                val checks = withContext(Dispatchers.IO) {
                    computeAllChecks(students, rules)
                }
                val storageBytes = withContext(Dispatchers.IO) { photoStorage.totalUsedBytes() }
                val origStats = withContext(Dispatchers.IO) { computeOrigStats(classes, students) }
                val backups = withContext(Dispatchers.IO) { photoStorage.listAutoBackups() }

                _uiState.update { prev ->
                    prev.copy(
                        isReady = true,
                        classes = classes,
                        students = students,
                        checks = checks,
                        rules = rules,
                        pinState = pin,
                        isLocked = lockNow,
                        seenGuide = seenGuide,
                        lastBackupMillis = lastBackup,
                        storageUsedBytes = storageBytes,
                        origStats = origStats,
                        autoBackups = backups
                    )
                }
            }
        }

        viewModelScope.launch {
            combine(
                repository.historyFlow,
                repository.shootingLogsFlow
            ) { history, logs -> history to logs }.collect { (history, logs) ->
                _uiState.update { it.copy(photoHistory = history, shootingLogs = logs) }
            }
        }
    }

    private fun computeAllChecks(
        students: List<StudentEntity>,
        rules: AppRules
    ): Map<String, PhotoCheckResult> {
        val dupCounts = students.groupBy { "${it.classId}|${it.studentNo.lowercase(TurkishLocale.TR)}" }
        val rulesSig = "${rules.width}x${rules.height}:${rules.minKB}-${rules.maxKB}:${rules.numericNo}"
        val activeIds = HashSet<String>(students.size)
        val result = mutableMapOf<String, PhotoCheckResult>()
        for (s in students) {
            if (!s.hasPhoto) continue
            activeIds.add(s.id)
            val isDup = (dupCounts["${s.classId}|${s.studentNo.lowercase(TurkishLocale.TR)}"]?.size ?: 0) > 1
            val sig = "${s.photoTimestamp}|${s.photoSizeBytes}|${s.photoWidth}x${s.photoHeight}|${s.flagsCsv}|${s.studentNo}|$isDup|$rulesSig"
            val cached = synchronized(checkCache) { checkCache[s.id] }
            val check = if (cached != null && cached.first == sig) {
                cached.second
            } else {
                val file = photoStorage.photoFile(s.id)
                validatePhotoFile(s, file, rules, duplicateNoExists = isDup)?.also { fresh ->
                    synchronized(checkCache) { checkCache[s.id] = sig to fresh }
                }
            }
            if (check != null) result[s.id] = check
        }
        synchronized(checkCache) {
            checkCache.keys.retainAll(activeIds)
        }
        return result
    }

    private fun computeOrigStats(
        classes: List<ClassEntity>,
        students: List<StudentEntity>
    ): OrigStorageStats {
        val classMap = classes.associateBy { it.id }
        var deliverableCount = 0
        var deliverableBytes = 0L
        var totalBytes = 0L
        for (s in students) {
            if (!s.hasOriginal) continue
            val f = photoStorage.originalFile(s.id)
            if (!f.exists()) continue
            val len = f.length()
            totalBytes += len
            val cls = classMap[s.classId]
            val deliveredAt = cls?.deliveredAt
            if (deliveredAt != null && s.photoTimestamp <= deliveredAt) {
                deliverableCount++
                deliverableBytes += len
            }
        }
        return OrigStorageStats(deliverableCount, deliverableBytes, totalBytes)
    }

    fun emitToast(msg: String) {
        _events.tryEmit(UiEvent.Toast(msg))
    }

    fun markGuideSeen() {
        viewModelScope.launch { settingsStore.setSeenGuide() }
    }

    // ---------- Lifecycle / PIN Security ----------

    fun onAppBackgrounded() {
        backgroundedAtMillis = System.currentTimeMillis()
    }

    fun onAppForegrounded() {
        val state = _uiState.value
        if (state.pinState != null && backgroundedAtMillis > 0L) {
            if (System.currentTimeMillis() - backgroundedAtMillis > 60_000L) {
                _uiState.update { it.copy(isLocked = true, pinError = null) }
            }
        }
        backgroundedAtMillis = 0L
    }

    fun lockNow() {
        if (_uiState.value.pinState != null) {
            _uiState.update { it.copy(isLocked = true, pinError = null) }
        }
    }

    fun clearPinError() {
        _uiState.update { it.copy(pinError = null) }
    }

    fun unlockWithPin(pin: String) {
        val currentPin = _uiState.value.pinState ?: run {
            _uiState.update { it.copy(isLocked = false, pinError = null) }
            return
        }
        val now = System.currentTimeMillis()
        if (currentPin.lockedUntilMillis > now) {
            val sec = ((currentPin.lockedUntilMillis - now) / 1000L).coerceAtLeast(1L)
            _uiState.update { it.copy(pinError = "Çok fazla yanlış deneme. $sec sn bekleyin.") }
            return
        }
        viewModelScope.launch {
            val valid = withContext(Dispatchers.Default) { PinSecurity.verifyPin(pin, currentPin) }
            if (valid) {
                settingsStore.updatePinFailure(0, 0L)
                _uiState.update { it.copy(isLocked = false, pinError = null) }
            } else {
                val fails = currentPin.failCount + 1
                val lockedUntil = PinSecurity.nextLockoutMillis(fails, System.currentTimeMillis())
                settingsStore.updatePinFailure(fails, lockedUntil)
                val msg = if (lockedUntil > 0L) {
                    "Çok fazla yanlış deneme. ${(lockedUntil - System.currentTimeMillis()) / 1000L} sn bekleyin."
                } else {
                    "PIN hatalı ($fails/5)"
                }
                _uiState.update { it.copy(pinError = msg) }
            }
        }
    }

    fun setPin(newPin: String) {
        viewModelScope.launch {
            val state = withContext(Dispatchers.Default) { PinSecurity.createPin(newPin) }
            settingsStore.savePin(state)
            emitToast("PIN kaydedildi")
        }
    }

    fun removePin() {
        viewModelScope.launch {
            settingsStore.clearPin()
            _uiState.update { it.copy(isLocked = false, pinError = null) }
            emitToast("PIN kaldırıldı")
        }
    }

    // ---------- Classes & Students ----------

    fun createClass(
        rawName: String,
        targetSize: Int,
        rosterText: String,
        onCreated: (String) -> Unit
    ) {
        val name = rawName.trim()
        if (name.isEmpty()) {
            emitToast("Sınıf adı boş olamaz")
            return
        }
        if (isClassNameTaken(_uiState.value.classes, name)) {
            emitToast("Bu sınıf adı zaten var")
            return
        }
        viewModelScope.launch {
            val parsed = parseNumberList(rosterText, _uiState.value.rules.numericNo)
            val finalSize = if (parsed.numbers.isNotEmpty()) parsed.numbers.size else targetSize
            val cls = ClassEntity(
                id = UUID.randomUUID().toString(),
                name = name,
                targetSize = finalSize
            )
            repository.saveClass(cls)
            if (parsed.numbers.isNotEmpty()) {
                val roster = parsed.numbers.map { no ->
                    StudentEntity(
                        id = UUID.randomUUID().toString(),
                        classId = cls.id,
                        studentNo = no,
                        isRoster = true
                    )
                }
                repository.saveStudents(roster)
            }
            if (parsed.invalidCount > 0) {
                emitToast("${parsed.invalidCount} geçersiz numara yok sayıldı")
            }
            onCreated(cls.id)
        }
    }

    fun renameClass(classId: String, rawName: String) {
        val name = rawName.trim()
        if (name.isEmpty()) return emitToast("Sınıf adı boş olamaz")
        if (isClassNameTaken(_uiState.value.classes, name, exceptId = classId)) {
            return emitToast("Bu sınıf adı zaten var")
        }
        val cls = _uiState.value.classById(classId) ?: return
        viewModelScope.launch {
            repository.saveClass(cls.copy(name = name))
            emitToast("Sınıf adı güncellendi")
        }
    }

    fun updateClassSize(classId: String, newSize: Int) {
        val cls = _uiState.value.classById(classId) ?: return
        viewModelScope.launch {
            repository.saveClass(cls.copy(targetSize = newSize.coerceIn(0, 500)))
            emitToast(if (newSize > 0) "Sınıf mevcudu $newSize olarak güncellendi" else "Mevcut takibi kapatıldı")
        }
    }

    fun updateClassRoster(classId: String, rosterText: String) {
        val cls = _uiState.value.classById(classId) ?: return
        viewModelScope.launch {
            val rules = _uiState.value.rules
            val parsed = parseNumberList(rosterText, rules.numericNo)
            val want = parsed.numbers.toMutableSet()
            val current = repository.getStudentsForClass(classId)

            for (s in current) {
                if (s.studentNo in want) {
                    if (!s.isRoster) repository.saveStudent(s.copy(isRoster = true))
                    want.remove(s.studentNo)
                } else if (s.isRoster) {
                    if (s.hasPhoto) repository.saveStudent(s.copy(isRoster = false))
                    else repository.deleteStudent(s.id)
                }
            }

            if (want.isNotEmpty()) {
                val created = want.map { no ->
                    StudentEntity(
                        id = UUID.randomUUID().toString(),
                        classId = classId,
                        studentNo = no,
                        isRoster = true
                    )
                }
                repository.saveStudents(created)
            }

            val updatedRosterCount = repository.getStudentsForClass(classId).count { it.isRoster }
            if (updatedRosterCount > 0 && (cls.targetSize == 0 || updatedRosterCount > cls.targetSize)) {
                repository.saveClass(cls.copy(targetSize = updatedRosterCount))
            }

            val extra = buildString {
                if (parsed.invalidCount > 0) append(" · ${parsed.invalidCount} geçersiz giriş yok sayıldı")
                if (updatedRosterCount in 1 until cls.targetSize) {
                    append(" · mevcut ${cls.targetSize}, listede $updatedRosterCount numara var")
                }
            }
            emitToast("Numara listesi güncellendi$extra")
        }
    }

    fun deleteClasses(classIds: Set<String>, onDone: (() -> Unit)? = null) {
        if (classIds.isEmpty()) return
        viewModelScope.launch {
            repository.deleteClasses(classIds)
            emitToast(if (classIds.size == 1) "Sınıf silindi" else "${classIds.size} sınıf silindi")
            onDone?.invoke()
        }
    }

    fun updateStudentDetails(studentId: String, rawNo: String, rawName: String) {
        val student = _uiState.value.studentById(studentId) ?: return
        val no = cleanStudentNo(rawNo, _uiState.value.rules.numericNo)
        if (no.isEmpty()) return emitToast("Geçerli bir öğrenci numarası girin")
        val duplicate = _uiState.value.students.any {
            it.classId == student.classId && it.studentNo == no && it.id != studentId
        }
        if (duplicate) return emitToast("Bu numara bu sınıfta zaten var")
        viewModelScope.launch {
            repository.saveStudent(student.copy(studentNo = no, fullName = rawName.trim()))
            emitToast("Öğrenci bilgileri güncellendi")
        }
    }

    fun clearWarningFlags(studentId: String) {
        val student = _uiState.value.studentById(studentId) ?: return
        viewModelScope.launch {
            repository.saveStudent(student.copy(flagsCsv = ""))
            emitToast("Uyarı kaldırıldı")
        }
    }

    fun deleteStudentPhoto(studentId: String) {
        val student = _uiState.value.studentById(studentId) ?: return
        viewModelScope.launch {
            repository.clearPhotoForStudent(student)
            emitToast("Fotoğraf silindi")
        }
    }

    fun deleteMissingRosterEntry(studentId: String) {
        viewModelScope.launch {
            repository.deleteStudent(studentId)
            emitToast("Kayıt silindi")
        }
    }

    fun addSingleStudent(classId: String, rawNo: String, rawName: String, isRoster: Boolean = true) {
        val no = cleanStudentNo(rawNo, _uiState.value.rules.numericNo)
        if (no.isEmpty()) return emitToast("Geçerli bir öğrenci numarası girin")
        val duplicate = _uiState.value.students.any { it.classId == classId && it.studentNo == no }
        if (duplicate) return emitToast("Bu numara bu sınıfta zaten kayıtlı")
        viewModelScope.launch {
            repository.saveStudent(
                StudentEntity(
                    id = UUID.randomUUID().toString(),
                    classId = classId,
                    studentNo = no,
                    fullName = rawName.trim(),
                    isRoster = isRoster
                )
            )
            emitToast("No $no eklendi")
        }
    }

    fun bulkDeleteStudents(studentIds: Set<String>) {
        if (studentIds.isEmpty()) return
        viewModelScope.launch {
            repository.deleteStudents(studentIds)
            emitToast("${studentIds.size} öğrenci kaydı silindi")
        }
    }

    fun bulkSetRoster(studentIds: Set<String>, isRoster: Boolean) {
        if (studentIds.isEmpty()) return
        val targets = _uiState.value.students.filter { it.id in studentIds }.map { it.copy(isRoster = isRoster) }
        viewModelScope.launch {
            repository.saveStudents(targets)
            emitToast(if (isRoster) "${targets.size} öğrenci listeye alındı" else "${targets.size} öğrenci listeden çıkarıldı")
        }
    }

    fun bulkMoveStudents(studentIds: Set<String>, targetClassId: String) {
        if (studentIds.isEmpty()) return
        viewModelScope.launch {
            val targets = _uiState.value.students.filter { it.id in studentIds && it.classId != targetClassId }
            if (targets.isEmpty()) return@launch
            var moved = 0
            var skipped = 0
            val existingNos = repository.getStudentsForClass(targetClassId).map { it.studentNo }.toMutableSet()
            for (s in targets) {
                if (s.studentNo in existingNos) {
                    skipped++
                    continue
                }
                repository.saveStudent(s.copy(classId = targetClassId))
                existingNos.add(s.studentNo)
                moved++
            }
            val msg = if (skipped > 0) "$moved öğrenci taşındı ($skipped numara çakıştığı için atlandı)"
            else "$moved öğrenci taşındı"
            emitToast(msg)
        }
    }

    fun getHistoryForStudent(studentId: String): List<PhotoHistoryEntity> =
        _uiState.value.photoHistory.filter { it.studentId == studentId }.sortedByDescending { it.timestamp }

    fun parseExcelImport(uri: Uri, targetClassId: String?) {
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "Excel/CSV dosyası okunuyor…") }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val name = resolveDisplayName(uri)
                    ExcelEngine.parseStudentFile(
                        context = getApplication(),
                        uri = uri,
                        displayName = name,
                        numericOnly = _uiState.value.rules.numericNo
                    )
                }
            }
            _uiState.update { it.copy(busyMessage = null) }
            result.onSuccess { preview ->
                if (preview.rows.isEmpty()) {
                    emitToast("Dosyada geçerli öğrenci satırı bulunamadı")
                } else {
                    _uiState.update { it.copy(excelPreview = preview, excelTargetClassId = targetClassId) }
                }
            }.onFailure { err ->
                emitToast("Dosya okunamadı: ${err.localizedMessage ?: "biçim hatası"}")
            }
        }
    }

    fun dismissExcelPreview() {
        _uiState.update { it.copy(excelPreview = null, excelTargetClassId = null) }
    }

    fun confirmExcelImport(fallbackClassId: String?) {
        val preview = _uiState.value.excelPreview ?: return
        dismissExcelPreview()
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "Öğrenciler aktarılıyor…") }
            var added = 0
            var updated = 0
            var createdClasses = 0
            withContext(Dispatchers.IO) {
                val classes = repository.getAllClasses().toMutableList()
                val students = repository.getAllStudents().toMutableList()
                for (row in preview.rows) {
                    val cls = if (!row.className.isNullOrBlank()) {
                        val found = classes.firstOrNull {
                            it.name.trim().lowercase(TurkishLocale.TR) == row.className.trim().lowercase(TurkishLocale.TR)
                        }
                        found ?: ClassEntity(
                            id = UUID.randomUUID().toString(),
                            name = row.className.trim(),
                            targetSize = 0
                        ).also {
                            repository.saveClass(it)
                            classes.add(it)
                            createdClasses++
                        }
                    } else if (fallbackClassId != null) {
                        classes.firstOrNull { it.id == fallbackClassId }
                    } else null
                    if (cls == null) continue

                    val existing = students.firstOrNull { it.classId == cls.id && it.studentNo == row.studentNo }
                    if (existing != null) {
                        val merged = existing.copy(
                            isRoster = true,
                            fullName = row.fullName.ifBlank { existing.fullName }
                        )
                        if (merged != existing) {
                            repository.saveStudent(merged)
                            students[students.indexOf(existing)] = merged
                            updated++
                        }
                    } else {
                        val created = StudentEntity(
                            id = UUID.randomUUID().toString(),
                            classId = cls.id,
                            studentNo = row.studentNo,
                            fullName = row.fullName,
                            isRoster = true
                        )
                        repository.saveStudent(created)
                        students.add(created)
                        added++
                    }
                }
                // Update class target sizes where roster exceeds current target
                for (c in classes) {
                    val rosterCount = students.count { it.classId == c.id && it.isRoster }
                    if (rosterCount > c.targetSize) {
                        repository.saveClass(c.copy(targetSize = rosterCount))
                    }
                }
            }
            _uiState.update { it.copy(busyMessage = null) }
            val parts = buildList {
                if (added > 0) add("$added yeni öğrenci")
                if (updated > 0) add("$updated güncellendi")
                if (createdClasses > 0) add("$createdClasses yeni sınıf")
            }
            emitToast(if (parts.isEmpty()) "Değişiklik yapılmadı" else "Excel aktarımı: ${parts.joinToString(", ")}")
            triggerAutoBackupIfEnabled()
        }
    }

    fun suggestNextNumber(classId: String): String {
        val students = _uiState.value.studentsFor(classId)
        val firstMissingRoster = students.firstOrNull { it.isRoster && !it.hasPhoto }
        if (firstMissingRoster != null) return firstMissingRoster.studentNo
        val last = _uiState.value.lastUsedNoByClass[classId]
        val parsed = last?.toLongOrNull()
        return if (parsed != null) (parsed + 1L).toString() else ""
    }

    fun nextMissingStudentAfter(studentId: String): StudentEntity? {
        val cur = _uiState.value.studentById(studentId) ?: return null
        val list = _uiState.value.studentsFor(cur.classId)
        val idx = list.indexOfFirst { it.id == studentId }
        val rotated = if (idx >= 0) list.drop(idx + 1) + list.take(idx) else list
        return rotated.firstOrNull { _uiState.value.statusOf(it) == PhotoStatus.MISSING }
    }

    // ---------- Camera / Photo Picker -> Editor ----------

    fun openEditorFromBitmap(
        bitmap: Bitmap,
        classId: String,
        studentId: String?,
        chainMissing: Boolean,
        returnRoute: String,
        autoSaveIfGood: Boolean = false
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "Yüz algılanıyor ve hazırlanıyor…") }
            val rules = _uiState.value.rules
            val analysis = withContext(Dispatchers.Default) {
                ImageEngine.analyzeAndPrepare(bitmap, rules)
            }
            val preview = withContext(Dispatchers.Default) {
                ImageEngine.renderPreview(bitmap, analysis.initialParams, rules, previewWidth = 420)
            }
            val session = EditorSession(
                classId = classId,
                studentId = studentId,
                sourceBitmap = bitmap,
                params = analysis.initialParams,
                previewBitmap = preview,
                hintMessage = analysis.hintMessage,
                flags = analysis.flags,
                autoRollDegrees = analysis.detected?.eyeRollDegrees,
                isRecrop = false,
                chainMissing = chainMissing,
                returnRoute = returnRoute,
                keepOriginalOverride = rules.keepOriginal,
                qualityReport = analysis.qualityReport
            )
            _editor.value?.let { old -> if (old.sourceBitmap !== bitmap) old.sourceBitmap.recycle() }
            _editor.value = session
            _uiState.update { it.copy(busyMessage = null) }

            if (autoSaveIfGood && studentId != null && analysis.detected != null && !analysis.isBlurry) {
                saveCurrentEdit(targetNoOverride = null, fullNameOverride = null)
            } else {
                _events.tryEmit(UiEvent.Navigate("editor"))
            }
        }
    }

    /**
     * Pre-warms CameraX ProcessCameraProvider asynchronously when camera permission is granted
     * so entering CaptureScreen is near-instant.
     */
    fun warmUpCamera() {
        val ctx = getApplication<Application>()
        if (androidx.core.content.ContextCompat.checkSelfPermission(
                ctx,
                android.Manifest.permission.CAMERA
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return
        runCatching {
            androidx.camera.lifecycle.ProcessCameraProvider.getInstance(ctx)
        }
    }

    /**
     * Enqueues a spooled raw JPEG directly into the sequential FIFO background save queue.
     * Returns false if the same student already has a capture actively queued/processing.
     */
    fun enqueueBurstCapture(
        classId: String,
        student: StudentEntity,
        spoolFile: File,
        rotationDegrees: Int,
        isFront: Boolean,
        allowOverwrite: Boolean
    ): Boolean {
        val job = CaptureQueueJob(
            classId = classId,
            studentId = student.id,
            studentNo = student.studentNo,
            studentName = student.fullName,
            spoolFile = spoolFile,
            rotationDegrees = rotationDegrees,
            isFront = isFront,
            capturedAtMillis = System.currentTimeMillis(),
            rulesSnapshot = _uiState.value.rules,
            allowOverwrite = allowOverwrite
        )
        val ok = captureQueue.enqueue(job)
        if (!ok) {
            emitToast("No ${student.studentNo} için kayıt devam ediyor")
        }
        return ok
    }

    fun retryFailedCapture(jobId: String) {
        if (!captureQueue.retryFailed(jobId)) {
            emitToast("Yeniden denenecek dosya bulunamadı")
        }
    }

    fun retryAllFailedCaptures() {
        val n = captureQueue.retryAllFailed()
        if (n > 0) emitToast("$n fotoğraf tekrar kuyruğa alındı")
    }

    fun dismissFailedCapture(jobId: String) {
        captureQueue.dismissFailed(jobId)
    }

    private suspend fun processCaptureJob(job: CaptureQueueJob): CaptureQueueOutcome {
        val target = repository.getStudentById(job.studentId)
            ?: return CaptureQueueOutcome(
                success = false,
                studentNo = job.studentNo,
                errorMessage = "Öğrenci kaydı bulunamadı"
            )
        if (target.hasPhoto && !job.allowOverwrite) {
            return CaptureQueueOutcome(
                success = false,
                studentNo = target.studentNo,
                skippedDuplicate = true
            )
        }
        val bitmap = ImageEngine.decodeSpoolJpeg(
            file = job.spoolFile,
            rotationDegrees = job.rotationDegrees,
            isFront = job.isFront,
            maxDim = 1600
        ) ?: return CaptureQueueOutcome(
            success = false,
            studentNo = target.studentNo,
            errorMessage = "Çekilen fotoğraf okunamadı"
        )
        return try {
            val saved = persistProcessedCapture(
                bitmap = bitmap,
                target = target,
                classId = job.classId,
                rules = job.rulesSnapshot,
                timestamp = job.capturedAtMillis,
                actionNote = "Seri çekim"
            )
            _uiState.update { prev ->
                prev.copy(lastUsedNoByClass = prev.lastUsedNoByClass + (job.classId to saved.first.studentNo))
            }
            CaptureQueueOutcome(
                success = true,
                studentNo = saved.first.studentNo,
                status = saved.first.lastStatus,
                sizeBytes = saved.second
            )
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    private suspend fun persistProcessedCapture(
        bitmap: Bitmap,
        target: StudentEntity,
        classId: String,
        rules: AppRules,
        timestamp: Long,
        actionNote: String
    ): Pair<StudentEntity, Long> {
        val (analysis, processed) = withContext(Dispatchers.Default) {
            val a = ImageEngine.analyzeAndPrepare(bitmap, rules)
            val p = ImageEngine.renderFinalAndEncode(
                src = bitmap,
                params = a.initialParams,
                rules = rules,
                existingFlags = a.flags
            )
            a to p
        }
        return try {
            val isRetake = target.hasPhoto
            photoStorage.writePhoto(target.id, processed.jpegBytes)
            val hasOrig = if (rules.keepOriginal) {
                photoStorage.writeOriginal(target.id, ImageEngine.saveOriginalBytes(bitmap))
                true
            } else target.hasOriginal
            val statusStr = if (processed.flags.isEmpty()) "OK" else "BAD"
            val updated = target.copy(
                hasPhoto = true,
                hasOriginal = hasOrig,
                photoTimestamp = timestamp,
                photoWidth = processed.bitmap.width,
                photoHeight = processed.bitmap.height,
                photoSizeBytes = processed.jpegBytes.size.toLong(),
                flagsCsv = processed.flags.joinToString("|"),
                editParamsJson = if (hasOrig) analysis.initialParams.toJson() else null,
                retakeCount = target.retakeCount + if (isRetake) 1 else 0,
                lastStatus = statusStr
            )
            repository.saveStudent(updated)
            repository.recordHistory(
                PhotoHistoryEntity(
                    id = UUID.randomUUID().toString(),
                    studentId = updated.id,
                    timestamp = timestamp,
                    action = if (isRetake) "Yeniden çekim" else "İlk çekim",
                    width = processed.bitmap.width,
                    height = processed.bitmap.height,
                    sizeBytes = processed.jpegBytes.size.toLong(),
                    note = if (processed.flags.isNotEmpty()) processed.flags.joinToString(", ") else actionNote
                )
            )
            repository.recordShootingLog(
                ShootingLogEntity(
                    id = UUID.randomUUID().toString(),
                    dateKey = localDateFileStamp(timestamp),
                    timestamp = timestamp,
                    studentId = updated.id,
                    classId = classId,
                    isRetake = isRetake
                )
            )
            updated to processed.jpegBytes.size.toLong()
        } finally {
            if (!processed.bitmap.isRecycled) processed.bitmap.recycle()
        }
    }

    /**
     * Direct save from CaptureScreen instant post-capture preview (skips full editor round-trip).
     */
    fun saveDirectFromCapture(
        bitmap: Bitmap,
        classId: String,
        studentId: String,
        onSaved: (StudentEntity?) -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "Fotoğraf işleniyor ve kaydediliyor…") }
            val rules = _uiState.value.rules
            val now = System.currentTimeMillis()
            val savedPair = withContext(Dispatchers.IO) {
                val target = repository.getStudentById(studentId) ?: return@withContext null
                persistProcessedCapture(
                    bitmap = bitmap,
                    target = target,
                    classId = classId,
                    rules = rules,
                    timestamp = now,
                    actionNote = "Hızlı onay"
                )
            }
            val savedStudent = savedPair?.first
            _uiState.update {
                val updatedMap = if (savedStudent != null) {
                    it.lastUsedNoByClass + (classId to savedStudent.studentNo)
                } else it.lastUsedNoByClass
                it.copy(busyMessage = null, lastUsedNoByClass = updatedMap)
            }
            if (savedStudent != null && savedPair != null) {
                val kbText = String.format(TurkishLocale.TR, "%.1f", savedPair.second / 1024.0)
                emitToast("No ${savedStudent.studentNo} kaydedildi · $kbText KB")
                triggerAutoBackupIfEnabled()
            } else {
                emitToast("Öğrenci kaydı bulunamadı")
            }
            onSaved(savedStudent)
        }
    }

    fun openEditorFromUri(
        uri: Uri,
        classId: String,
        studentId: String?,
        chainMissing: Boolean,
        returnRoute: String
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "Fotoğraf okunuyor…") }
            val bmp = withContext(Dispatchers.IO) {
                ImageEngine.decodeBitmapFromUri(getApplication(), uri)
            }
            if (bmp == null) {
                _uiState.update { it.copy(busyMessage = null) }
                emitToast("Görüntü okunamadı")
                return@launch
            }
            openEditorFromBitmap(bmp, classId, studentId, chainMissing, returnRoute, autoSaveIfGood = false)
        }
    }

    fun openRecrop(studentId: String, returnRoute: String) {
        val student = _uiState.value.studentById(studentId) ?: return
        if (!student.hasPhoto) return
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "Fotoğraf açılıyor…") }
            val rules = _uiState.value.rules
            val origFile = photoStorage.originalFile(studentId)
            val hasOrig = student.hasOriginal && origFile.exists()
            val targetFile = if (hasOrig) origFile else photoStorage.photoFile(studentId)
            val bmp = withContext(Dispatchers.IO) {
                ImageEngine.decodeBitmapFromFile(targetFile)
            }
            if (bmp == null) {
                _uiState.update { it.copy(busyMessage = null) }
                emitToast("Fotoğraf açılamadı")
                return@launch
            }
            val savedParams = if (hasOrig) EditParams.fromJson(student.editParamsJson) else null
            val params = savedParams ?: EditParams(
                cx = 0.5f,
                cy = 0.5f,
                zoom = 1f,
                autoLight = false,
                whiteBalance = false,
                portrait = 0,
                sharpness = 0
            )
            val hint = if (hasOrig) {
                "Kırpmayı sürükleyip yakınlaştırarak ayarlayın."
            } else {
                "Bu fotoğrafın yalnızca küçük hali kayıtlı. En iyi kalite için yeniden çekmeniz önerilir."
            }
            val preview = withContext(Dispatchers.Default) {
                ImageEngine.renderPreview(bmp, params, rules, previewWidth = 420)
            }
            _editor.value = EditorSession(
                classId = student.classId,
                studentId = student.id,
                sourceBitmap = bmp,
                params = params,
                previewBitmap = preview,
                hintMessage = hint,
                flags = student.flags,
                isRecrop = true,
                returnRoute = returnRoute,
                keepOriginalOverride = hasOrig,
                existingOriginalFile = if (hasOrig) origFile else null
            )
            _uiState.update { it.copy(busyMessage = null) }
            _events.tryEmit(UiEvent.Navigate("editor"))
        }
    }

    fun updateEditorParams(transform: (EditParams) -> EditParams) {
        val current = _editor.value ?: return
        val rules = _uiState.value.rules
        val next = transform(current.params)
        val geom = ImageEngine.computeCropRect(
            current.sourceBitmap.width,
            current.sourceBitmap.height,
            rules.aspectRatio,
            next
        )
        val clamped = next.copy(
            cx = geom.clampedCx / current.sourceBitmap.width.toFloat(),
            cy = geom.clampedCy / current.sourceBitmap.height.toFloat(),
            zoom = geom.clampedZoom
        )
        _editor.value = current.copy(params = clamped)
        schedulePreviewRefresh()
    }

    fun rotateEditor90(delta: Int) {
        val current = _editor.value ?: return
        val nextRot = ((current.params.rotation90 + delta) % 4 + 4) % 4
        val box = current.params.faceBox
        updateEditorParams {
            it.copy(
                rotation90 = nextRot,
                zoom = 1f,
                cx = if (box != null) box.left + box.width / 2f else 0.5f,
                cy = if (box != null) box.top + box.height / 2f else 0.5f
            )
        }
    }

    fun autoStraightenEditor() {
        val current = _editor.value ?: return
        val roll = current.autoRollDegrees
        if (roll == null) {
            emitToast("Baş eğikliği ölçülemedi")
            return
        }
        val corr = (-roll).coerceIn(-20f, 20f)
        if (kotlin.math.abs(corr) < 1f) {
            emitToast("Baş zaten düz")
            return
        }
        val rounded = kotlin.math.round(corr * 2f) / 2f
        updateEditorParams { it.copy(fineAngle = rounded) }
        emitToast("Eğiklik düzeltildi (${rounded}°)")
    }

    fun resetEditorRotation() {
        updateEditorParams { it.copy(rotation90 = 0, fineAngle = 0f) }
    }

    private fun schedulePreviewRefresh() {
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            delay(50L)
            val s = _editor.value ?: return@launch
            val rules = _uiState.value.rules
            val paramsSnapshot = s.params
            val preview = withContext(Dispatchers.Default) {
                ImageEngine.renderPreview(s.sourceBitmap, paramsSnapshot, rules, previewWidth = 380)
            }
            val stillSame = _editor.value ?: run {
                preview.recycle()
                return@launch
            }
            if (stillSame.sourceBitmap === s.sourceBitmap) {
                _editor.value = stillSame.copy(previewBitmap = preview)
            } else {
                preview.recycle()
            }
        }
    }

    fun closeEditor() {
        previewJob?.cancel()
        _editor.value?.let {
            if (!it.sourceBitmap.isRecycled) it.sourceBitmap.recycle()
        }
        _editor.value = null
    }

    fun saveCurrentEdit(targetNoOverride: String?, fullNameOverride: String?) {
        val session = _editor.value ?: return
        if (session.isSaving) return

        val rules = _uiState.value.rules
        _editor.value = session.copy(isSaving = true)

        viewModelScope.launch {
            try {
                val targetStudent = withContext(Dispatchers.IO) {
                    if (session.studentId != null) {
                        repository.getStudentById(session.studentId)
                    } else {
                        val no = cleanStudentNo(
                            targetNoOverride ?: session.presetImportNo ?: "",
                            rules.numericNo
                        )
                        if (no.isEmpty()) null
                        else {
                            val existing = repository.findStudent(session.classId, no)
                            existing ?: StudentEntity(
                                id = UUID.randomUUID().toString(),
                                classId = session.classId,
                                studentNo = no,
                                fullName = fullNameOverride?.trim().orEmpty(),
                                isRoster = false
                            )
                        }
                    }
                }

                if (targetStudent == null) {
                    _editor.value = _editor.value?.copy(isSaving = false)
                    emitToast("Geçerli bir öğrenci numarası girin")
                    return@launch
                }

                val processed = withContext(Dispatchers.Default) {
                    ImageEngine.renderFinalAndEncode(
                        src = session.sourceBitmap,
                        params = session.params,
                        rules = rules,
                        existingFlags = session.flags
                    )
                }

                val now = System.currentTimeMillis()
                val shouldKeepOrig = session.keepOriginalOverride && rules.keepOriginal
                withContext(Dispatchers.IO) {
                    photoStorage.writePhoto(targetStudent.id, processed.jpegBytes)
                    val hasOrig = if (session.isRecrop && session.existingOriginalFile != null) {
                        true
                    } else if (shouldKeepOrig) {
                        val origBytes = ImageEngine.saveOriginalBytes(session.sourceBitmap)
                        photoStorage.writeOriginal(targetStudent.id, origBytes)
                        true
                    } else {
                        targetStudent.hasOriginal
                    }

                    val updatedName = if (!fullNameOverride.isNullOrBlank()) {
                        fullNameOverride.trim()
                    } else targetStudent.fullName

                    val isRetake = targetStudent.hasPhoto && !session.isRecrop
                    val actionLabel = when {
                        session.isRecrop -> "Kırpma düzenleme"
                        isRetake -> "Yeniden çekim"
                        session.isBatchImport -> "Galeri aktarımı"
                        else -> "İlk çekim"
                    }
                    val statusStr = if (processed.flags.isEmpty()) "OK" else "BAD"

                    val updated = targetStudent.copy(
                        fullName = updatedName,
                        hasPhoto = true,
                        hasOriginal = hasOrig,
                        photoTimestamp = now,
                        photoWidth = processed.bitmap.width,
                        photoHeight = processed.bitmap.height,
                        photoSizeBytes = processed.jpegBytes.size.toLong(),
                        flagsCsv = processed.flags.joinToString("|"),
                        editParamsJson = if (hasOrig) session.params.toJson() else null,
                        retakeCount = targetStudent.retakeCount + if (isRetake) 1 else 0,
                        lastStatus = statusStr
                    )
                    repository.saveStudent(updated)
                    repository.recordHistory(
                        PhotoHistoryEntity(
                            id = UUID.randomUUID().toString(),
                            studentId = updated.id,
                            timestamp = now,
                            action = actionLabel,
                            width = processed.bitmap.width,
                            height = processed.bitmap.height,
                            sizeBytes = processed.jpegBytes.size.toLong(),
                            note = processed.flags.joinToString(", ")
                        )
                    )
                    if (!session.isRecrop) {
                        repository.recordShootingLog(
                            ShootingLogEntity(
                                id = UUID.randomUUID().toString(),
                                dateKey = localDateFileStamp(now),
                                timestamp = now,
                                studentId = updated.id,
                                classId = session.classId,
                                isRetake = isRetake
                            )
                        )
                    }
                }
                processed.bitmap.recycle()

                val kbText = String.format(TurkishLocale.TR, "%.1f", processed.jpegBytes.size / 1024.0)
                val bgNote = if (session.params.bgMode != com.example.data.BgMode.NONE && !processed.bgApplied) {
                    " · arka plan uygulanamadı"
                } else ""

                _uiState.update {
                    it.copy(lastUsedNoByClass = it.lastUsedNoByClass + (session.classId to targetStudent.studentNo))
                }
                emitToast("No ${targetStudent.studentNo} kaydedildi · $kbText KB$bgNote")
                triggerAutoBackupIfEnabled()

                val wasBatch = session.isBatchImport
                val wasChain = session.chainMissing
                val wasRecrop = session.isRecrop
                val retRoute = session.returnRoute
                val cid = session.classId
                val savedSid = targetStudent.id
                closeEditor()

                when {
                    wasBatch -> advanceBatchImport(saved = true)
                    wasRecrop -> _events.tryEmit(UiEvent.PopBack)
                    wasChain -> {
                        val nextMiss = nextMissingStudentAfter(savedSid)
                        if (nextMiss != null) {
                            _events.tryEmit(UiEvent.Navigate("capture/$cid?studentId=${nextMiss.id}&chain=true&back=$retRoute", popUpToHome = false))
                        } else {
                            emitToast("Eksik fotoğraf kalmadı")
                            _events.tryEmit(UiEvent.Navigate("class/$cid", popUpToHome = true))
                        }
                    }
                    retRoute == "missing" -> _events.tryEmit(UiEvent.PopBack)
                    session.studentId != null -> _events.tryEmit(UiEvent.PopBack)
                    else -> _events.tryEmit(UiEvent.PopBack)
                }
            } catch (e: Exception) {
                _editor.value = _editor.value?.copy(isSaving = false)
                emitToast("Fotoğraf kaydedilemedi: ${e.localizedMessage ?: "hata"}")
            }
        }
    }

    // ---------- Batch Photo Picker Import ----------

    fun startBatchImport(classId: String, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val rules = _uiState.value.rules
            val items = withContext(Dispatchers.IO) {
                uris.map { uri ->
                    val displayName = resolveDisplayName(uri)
                    ImportItem(
                        uri = uri,
                        displayName = displayName,
                        detectedNo = extractStudentNoFromFilename(displayName, rules.numericNo)
                    )
                }.sortedWith { a, b ->
                    a.displayName.compareTo(b.displayName, ignoreCase = true)
                }
            }
            _importSession.value = ImportSession(classId = classId, items = items)
            _events.tryEmit(UiEvent.Navigate("import/$classId"))
            loadCurrentImportItem()
        }
    }

    private fun resolveDisplayName(uri: Uri): String {
        val ctx = getApplication<Application>()
        return runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "foto.jpg"
    }

    private fun loadCurrentImportItem() {
        val imp = _importSession.value ?: return
        if (imp.currentIndex >= imp.items.size) {
            val msg = "${imp.savedCount} fotoğraf aktarıldı" +
                if (imp.failedCount > 0) ", ${imp.failedCount} okunamadı" else ""
            _importSession.value = null
            emitToast(msg)
            _events.tryEmit(UiEvent.PopBack)
            return
        }
        val item = imp.items[imp.currentIndex]
        _importSession.value = imp.copy(isLoadingItem = true, currentBitmap = null, currentPreview = null)
        viewModelScope.launch {
            val rules = _uiState.value.rules
            val bmp = withContext(Dispatchers.IO) {
                ImageEngine.decodeBitmapFromUri(getApplication(), item.uri)
            }
            if (bmp == null) {
                _importSession.value = _importSession.value?.copy(
                    failedCount = imp.failedCount + 1,
                    currentIndex = imp.currentIndex + 1,
                    isLoadingItem = false
                )
                loadCurrentImportItem()
                return@launch
            }
            val analysis = withContext(Dispatchers.Default) {
                ImageEngine.analyzeAndPrepare(bmp, rules)
            }
            val preview = withContext(Dispatchers.Default) {
                ImageEngine.renderPreview(bmp, analysis.initialParams, rules, previewWidth = 420)
            }
            val still = _importSession.value
            if (still == null || still.currentIndex != imp.currentIndex) {
                bmp.recycle()
                preview.recycle()
                return@launch
            }
            val suggested = item.detectedNo.ifBlank { suggestNextNumber(imp.classId) }
            _importSession.value = still.copy(
                isLoadingItem = false,
                currentBitmap = bmp,
                currentPreview = preview,
                currentParams = analysis.initialParams,
                currentFlags = analysis.flags,
                currentAutoRoll = analysis.detected?.eyeRollDegrees,
                currentHint = analysis.hintMessage,
                currentNo = suggested
            )
        }
    }

    fun updateImportNo(value: String) {
        _importSession.value = _importSession.value?.copy(currentNo = value)
    }

    fun saveCurrentImportItem() {
        val imp = _importSession.value ?: return
        val bmp = imp.currentBitmap ?: return
        val params = imp.currentParams ?: return
        val rules = _uiState.value.rules
        val no = cleanStudentNo(imp.currentNo, rules.numericNo)
        if (no.isEmpty()) {
            emitToast("Geçerli bir öğrenci numarası girin")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "Kaydediliyor…") }
            val processed = withContext(Dispatchers.Default) {
                ImageEngine.renderFinalAndEncode(bmp, params, rules, imp.currentFlags)
            }
            withContext(Dispatchers.IO) {
                val existing = repository.findStudent(imp.classId, no)
                val target = existing ?: StudentEntity(
                    id = UUID.randomUUID().toString(),
                    classId = imp.classId,
                    studentNo = no,
                    isRoster = false
                )
                photoStorage.writePhoto(target.id, processed.jpegBytes)
                val hasOrig = if (rules.keepOriginal) {
                    photoStorage.writeOriginal(target.id, ImageEngine.saveOriginalBytes(bmp))
                    true
                } else target.hasOriginal
                val isRetake = target.hasPhoto
                val now = System.currentTimeMillis()
                repository.saveStudent(
                    target.copy(
                        hasPhoto = true,
                        hasOriginal = hasOrig,
                        photoTimestamp = now,
                        photoWidth = processed.bitmap.width,
                        photoHeight = processed.bitmap.height,
                        photoSizeBytes = processed.jpegBytes.size.toLong(),
                        flagsCsv = processed.flags.joinToString("|"),
                        editParamsJson = if (hasOrig) params.toJson() else null,
                        retakeCount = target.retakeCount + if (isRetake) 1 else 0,
                        lastStatus = if (processed.flags.isEmpty()) "OK" else "BAD"
                    )
                )
                repository.recordHistory(
                    PhotoHistoryEntity(
                        id = UUID.randomUUID().toString(),
                        studentId = target.id,
                        timestamp = now,
                        action = if (isRetake) "Galeri yenileme" else "Galeri aktarımı",
                        width = processed.bitmap.width,
                        height = processed.bitmap.height,
                        sizeBytes = processed.jpegBytes.size.toLong(),
                        note = processed.flags.joinToString(", ")
                    )
                )
                repository.recordShootingLog(
                    ShootingLogEntity(
                        id = UUID.randomUUID().toString(),
                        dateKey = localDateFileStamp(now),
                        timestamp = now,
                        studentId = target.id,
                        classId = imp.classId,
                        isRetake = isRetake
                    )
                )
            }
            processed.bitmap.recycle()
            _uiState.update {
                it.copy(
                    busyMessage = null,
                    lastUsedNoByClass = it.lastUsedNoByClass + (imp.classId to no)
                )
            }
            advanceBatchImport(saved = true)
        }
    }

    fun openEditorForCurrentImport() {
        val imp = _importSession.value ?: return
        val bmp = imp.currentBitmap ?: return
        val params = imp.currentParams ?: return
        val no = cleanStudentNo(imp.currentNo, _uiState.value.rules.numericNo)
        if (no.isEmpty()) {
            emitToast("Önce geçerli bir numara girin")
            return
        }
        _editor.value = EditorSession(
            classId = imp.classId,
            studentId = null,
            sourceBitmap = bmp,
            params = params,
            previewBitmap = imp.currentPreview,
            hintMessage = imp.currentHint,
            flags = imp.currentFlags,
            autoRollDegrees = imp.currentAutoRoll,
            isBatchImport = true,
            presetImportNo = no,
            keepOriginalOverride = _uiState.value.rules.keepOriginal
        )
        _events.tryEmit(UiEvent.Navigate("editor"))
    }

    fun skipCurrentImportItem() {
        advanceBatchImport(saved = false)
    }

    fun cancelBatchImport() {
        _importSession.value?.currentBitmap?.recycle()
        _importSession.value = null
        _events.tryEmit(UiEvent.PopBack)
    }

    private fun advanceBatchImport(saved: Boolean) {
        val imp = _importSession.value ?: return
        _importSession.value = imp.copy(
            currentIndex = imp.currentIndex + 1,
            savedCount = imp.savedCount + if (saved) 1 else 0,
            currentBitmap = null,
            currentPreview = null
        )
        loadCurrentImportItem()
    }

    // ---------- Settings & Rules ----------

    fun updateRules(transform: (AppRules) -> AppRules) {
        val current = _uiState.value.rules
        val next = transform(current).let { r ->
            val maxKB = r.maxKB.coerceAtLeast(1)
            r.copy(
                width = r.width.coerceIn(20, 4000),
                height = r.height.coerceIn(20, 4000),
                minKB = r.minKB.coerceIn(0, maxKB),
                maxKB = maxKB
            )
        }
        viewModelScope.launch {
            settingsStore.saveRules(next)
        }
    }

    fun applyPreset(preset: PhotoPreset) {
        updateRules {
            it.copy(
                width = preset.width,
                height = preset.height,
                minKB = preset.minKB,
                maxKB = preset.maxKB
            )
        }
        emitToast("${preset.name}: ${preset.width}×${preset.height} px, ${preset.minKB}–${preset.maxKB} KB")
    }

    fun resetRules() {
        viewModelScope.launch {
            settingsStore.saveRules(AppRules())
            emitToast("e-Okul varsayılanlarına dönüldü")
        }
    }

    fun rebuildAllFromOriginals() {
        val state = _uiState.value
        val rules = state.rules
        val candidates = state.students.filter { it.hasPhoto && it.hasOriginal && photoStorage.hasOriginal(it.id) }
        if (candidates.isEmpty()) {
            emitToast("Orijinali kayıtlı fotoğraf bulunamadı")
            return
        }
        viewModelScope.launch {
            var okCount = 0
            var failCount = 0
            for ((idx, student) in candidates.withIndex()) {
                _uiState.update {
                    it.copy(busyMessage = "Yeniden oluşturuluyor… ${idx + 1}/${candidates.size}")
                }
                val success = withContext(Dispatchers.IO) {
                    runCatching {
                        val origFile = photoStorage.originalFile(student.id)
                        val bmp = ImageEngine.decodeBitmapFromFile(origFile) ?: return@runCatching false
                        val params = EditParams.fromJson(student.editParamsJson) ?: EditParams()
                        val processed = ImageEngine.renderFinalAndEncode(bmp, params, rules, student.flags)
                        photoStorage.writePhoto(student.id, processed.jpegBytes)
                        repository.saveStudent(
                            student.copy(
                                photoTimestamp = System.currentTimeMillis(),
                                photoWidth = processed.bitmap.width,
                                photoHeight = processed.bitmap.height,
                                photoSizeBytes = processed.jpegBytes.size.toLong(),
                                flagsCsv = processed.flags.joinToString("|")
                            )
                        )
                        processed.bitmap.recycle()
                        bmp.recycle()
                        true
                    }.getOrDefault(false)
                }
                if (success) okCount++ else failCount++
            }
            _uiState.update { it.copy(busyMessage = null) }
            emitToast(
                if (failCount > 0) "$okCount fotoğraf yenilendi, $failCount yenilenemedi"
                else "$okCount fotoğraf ${rules.width}×${rules.height} px olarak yenilendi"
            )
        }
    }

    fun cleanDeliveredOriginals() {
        val state = _uiState.value
        val classMap = state.classes.associateBy { it.id }
        viewModelScope.launch {
            var deleted = 0
            var freed = 0L
            withContext(Dispatchers.IO) {
                for (s in state.students) {
                    if (!s.hasOriginal) continue
                    val deliveredAt = classMap[s.classId]?.deliveredAt ?: continue
                    if (s.photoTimestamp > deliveredAt) continue
                    val f = photoStorage.originalFile(s.id)
                    if (f.exists()) {
                        freed += f.length()
                        f.delete()
                        repository.saveStudent(s.copy(hasOriginal = false, editParamsJson = null))
                        deleted++
                    }
                }
            }
            emitToast("$deleted orijinal silindi · ${formatMb(freed)} yer açıldı")
        }
    }

    fun wipeAllData() {
        viewModelScope.launch {
            repository.wipeAllData()
            emitToast("Tüm veriler silindi")
            _events.tryEmit(UiEvent.Navigate("home", popUpToHome = true))
        }
    }

    // ---------- Export / Backup / Restore ----------

    fun getPreflightReport(classIds: List<String>, onlyStudentIds: Set<String>? = null): ExportPreflightReport {
        val state = _uiState.value
        val targets = state.classes.filter { it.id in classIds }
        return ExportEngine.buildPreflightReport(targets, state.students, state.checks, onlyStudentIds)
    }

    fun exportZip(classIds: List<String>, label: String, onlyStudentIds: Set<String>? = null) {
        val state = _uiState.value
        val targets = state.classes.filter { it.id in classIds }
        if (targets.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "ZIP hazırlanıyor ve doğrulanıyor…") }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    ExportEngine.buildEokulZipVerified(
                        repository = repository,
                        classes = targets,
                        allStudents = state.students,
                        checks = state.checks,
                        rules = state.rules,
                        label = label,
                        onlyStudentIds = onlyStudentIds
                    )
                }
            }
            _uiState.update { it.copy(busyMessage = null) }
            result.onSuccess { zipRes ->
                if (onlyStudentIds == null) {
                    val now = System.currentTimeMillis()
                    targets.forEach { repository.saveClass(it.copy(deliveredAt = now)) }
                }
                ExportEngine.shareFile(getApplication(), zipRes.file, "application/zip", "ZIP dosyasını paylaş")
                val verifyText = if (zipRes.verifiedOk) "bütünlük doğrulandı" else "doğrulama uyarısı!"
                emitToast(
                    "${zipRes.entryCount} fotoğraf ZIP hazır · $verifyText"
                )
            }.onFailure { err ->
                emitToast("ZIP oluşturulamadı: ${err.localizedMessage ?: "hata"}")
            }
        }
    }

    fun exportPdf(classIds: List<String>, label: String, onlyStudentIds: Set<String>? = null) {
        val state = _uiState.value
        val targets = state.classes.filter { it.id in classIds }
        if (targets.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "PDF albümü hazırlanıyor…") }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    ExportEngine.buildPdfAlbum(
                        repository = repository,
                        classes = targets,
                        allStudents = state.students,
                        rules = state.rules,
                        label = label,
                        onlyStudentIds = onlyStudentIds
                    )
                }
            }
            _uiState.update { it.copy(busyMessage = null) }
            result.onSuccess { file ->
                ExportEngine.shareFile(getApplication(), file, "application/pdf", "PDF albümünü paylaş")
                emitToast("PDF albümü hazırlandı")
            }.onFailure { err ->
                emitToast("PDF oluşturulamadı: ${err.localizedMessage ?: "hata"}")
            }
        }
    }

    fun exportStatusReportXlsx() {
        val state = _uiState.value
        if (state.classes.isEmpty()) {
            emitToast("Raporlanacak veri yok")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "Excel raporu hazırlanıyor…") }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    ExcelEngine.buildStatusReportXlsx(
                        exportsDir = photoStorage.exportsDir,
                        classes = state.classes,
                        students = state.students,
                        checks = state.checks,
                        logs = state.shootingLogs
                    )
                }
            }
            _uiState.update { it.copy(busyMessage = null) }
            result.onSuccess { file ->
                ExportEngine.shareFile(
                    getApplication(),
                    file,
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "Excel raporunu paylaş"
                )
                emitToast("Excel (.xlsx) durum raporu hazır")
            }.onFailure { err ->
                emitToast("Excel raporu oluşturulamadı: ${err.localizedMessage ?: "hata"}")
            }
        }
    }

    fun exportSummaryReportPdf() {
        val state = _uiState.value
        if (state.classes.isEmpty()) {
            emitToast("Raporlanacak veri yok")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "Özet PDF raporu hazırlanıyor…") }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    ExportEngine.buildSummaryReportPdf(
                        exportsDir = photoStorage.exportsDir,
                        classes = state.classes,
                        students = state.students,
                        checks = state.checks,
                        logs = state.shootingLogs
                    )
                }
            }
            _uiState.update { it.copy(busyMessage = null) }
            result.onSuccess { file ->
                ExportEngine.shareFile(getApplication(), file, "application/pdf", "Özet PDF raporunu paylaş")
                emitToast("PDF özet raporu hazır")
            }.onFailure { err ->
                emitToast("PDF raporu oluşturulamadı: ${err.localizedMessage ?: "hata"}")
            }
        }
    }

    fun triggerAutoBackupIfEnabled(debounceMs: Long = 2500L) {
        if (!_uiState.value.rules.autoBackup || _uiState.value.classes.isEmpty()) return
        autoBackupJob?.cancel()
        autoBackupJob = viewModelScope.launch(Dispatchers.IO) {
            delay(debounceMs)
            if (!captureQueue.state.value.isIdle) return@launch
            runCatching {
                val classes = repository.getAllClasses()
                val students = repository.getAllStudents()
                if (classes.isEmpty()) return@runCatching
                ExportEngine.buildBackupZip(
                    repository = repository,
                    classes = classes,
                    students = students,
                    rules = _uiState.value.rules,
                    includeOriginals = false,
                    targetDir = photoStorage.backupsDir,
                    prefix = "oto-yedek"
                )
                photoStorage.pruneAutoBackups(keepCount = 3)
                settingsStore.setLastBackup(System.currentTimeMillis())
                val updatedList = photoStorage.listAutoBackups()
                _uiState.update { it.copy(autoBackups = updatedList) }
            }
        }
    }

    fun exportBackup(includeOriginals: Boolean) {
        val state = _uiState.value
        if (state.classes.isEmpty()) {
            emitToast("Yedeklenecek veri yok")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "Yedek hazırlanıyor…") }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    ExportEngine.buildBackupZip(
                        repository = repository,
                        classes = state.classes,
                        students = state.students,
                        rules = state.rules,
                        includeOriginals = includeOriginals
                    )
                }
            }
            _uiState.update { it.copy(busyMessage = null) }
            result.onSuccess { file ->
                settingsStore.setLastBackup(System.currentTimeMillis())
                ExportEngine.shareFile(getApplication(), file, "application/zip", "Yedek dosyasını kaydet")
                emitToast("Yedek dosyası hazırlandı")
            }.onFailure { err ->
                emitToast("Yedek alınamadı: ${err.localizedMessage ?: "hata"}")
            }
        }
    }

    fun restoreBackup(uri: Uri, replaceAll: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(busyMessage = "Yedek geri yükleniyor…") }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    ExportEngine.restoreBackupZip(getApplication(), uri, repository, replaceAll)
                }
            }
            result.onSuccess { summary ->
                summary.restoredRules?.let { settingsStore.saveRules(it) }
                _uiState.update { it.copy(busyMessage = null) }
                val skippedText = if (summary.skippedPhotos > 0) " · ${summary.skippedPhotos} atlandı" else ""
                emitToast("${summary.restoredPhotos} fotoğraf, ${summary.createdClasses} yeni sınıf yüklendi$skippedText")
            }.onFailure { err ->
                _uiState.update { it.copy(busyMessage = null) }
                emitToast("Geri yüklenemedi: ${err.localizedMessage ?: "geçersiz dosya"}")
            }
        }
    }

    fun restoreLocalBackup(file: File, replaceAll: Boolean) {
        restoreBackup(Uri.fromFile(file), replaceAll)
    }

    fun exportLabelForClass(cls: ClassEntity): String =
        sanitizeFolderName(cls.name, _uiState.value.rules.asciiFolderNames)

    override fun onCleared() {
        super.onCleared()
        captureQueue.close()
        _editor.value?.sourceBitmap?.recycle()
        _importSession.value?.currentBitmap?.recycle()
    }
}
