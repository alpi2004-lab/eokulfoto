package com.example.domain

import com.example.data.AppRules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

/**
 * Immutable capture job backed by a raw JPEG spool file on disk.
 * Keeping raw compressed JPEGs on disk instead of decoded Bitmaps in RAM prevents OOM
 * even across 100+ rapid consecutive student captures.
 */
data class CaptureQueueJob(
    val jobId: String = UUID.randomUUID().toString(),
    val classId: String,
    val studentId: String,
    val studentNo: String,
    val studentName: String,
    val spoolFile: File,
    val rotationDegrees: Int,
    val isFront: Boolean,
    val capturedAtMillis: Long = System.currentTimeMillis(),
    val rulesSnapshot: AppRules,
    val allowOverwrite: Boolean = false
)

data class FailedCaptureJob(
    val job: CaptureQueueJob,
    val errorMessage: String
)

data class CaptureQueueOutcome(
    val success: Boolean,
    val studentNo: String,
    val status: String = "OK",
    val sizeBytes: Long = 0L,
    val skippedDuplicate: Boolean = false,
    val errorMessage: String? = null
)

data class CaptureQueueState(
    val pendingCount: Int = 0,
    val isProcessing: Boolean = false,
    val savedCount: Int = 0,
    val failedJobs: List<FailedCaptureJob> = emptyList(),
    val inFlightStudentIds: Set<String> = emptySet(),
    val lastSavedStudentId: String? = null,
    val lastSavedNo: String? = null,
    val lastSavedStatus: String? = null,
    val lastSavedSizeBytes: Long = 0L,
    val lastSavedAtMillis: Long = 0L,
    val lastSavedEventSeq: Long = 0L,
    val lastMessage: String? = null
) {
    val activeCount: Int get() = pendingCount + if (isProcessing) 1 else 0
    val isIdle: Boolean get() = pendingCount == 0 && !isProcessing
}

/**
 * Strictly sequential FIFO background capture processor.
 * Guarantees:
 * - Zero photo cross-contamination between students (each job carries its exact studentId + spoolFile).
 * - Duplicate/in-flight protection per studentId.
 * - Safe failure retention with one-tap retry (spoolFile kept on failure, deleted immediately on success).
 * - Never blocks the UI or camera shutter.
 */
class CaptureSaveQueue(
    private val scope: CoroutineScope,
    private val processor: suspend (CaptureQueueJob) -> CaptureQueueOutcome,
    private val onQueueDrained: () -> Unit = {}
) {
    private val channel = Channel<CaptureQueueJob>(capacity = Channel.UNLIMITED)
    private val lock = Any()
    private val queuedOrActiveStudents = mutableSetOf<String>()
    private var workerJob: Job? = null

    private val _state = MutableStateFlow(CaptureQueueState())
    val state: StateFlow<CaptureQueueState> = _state.asStateFlow()

    init {
        startWorker()
    }

    private fun startWorker() {
        workerJob = scope.launch(Dispatchers.IO) {
            for (job in channel) {
                _state.update { prev ->
                    prev.copy(
                        pendingCount = (prev.pendingCount - 1).coerceAtLeast(0),
                        isProcessing = true
                    )
                }
                val outcome = runCatching { processor(job) }.getOrElse { err ->
                    CaptureQueueOutcome(
                        success = false,
                        studentNo = job.studentNo,
                        errorMessage = err.localizedMessage?.takeIf { it.isNotBlank() } ?: "Kayıt hatası"
                    )
                }

                val remainingInFlight: Set<String>
                val shouldNotifyDrained: Boolean
                synchronized(lock) {
                    queuedOrActiveStudents.remove(job.studentId)
                    remainingInFlight = queuedOrActiveStudents.toSet()
                    shouldNotifyDrained = queuedOrActiveStudents.isEmpty()
                }

                if (outcome.success) {
                    runCatching { if (job.spoolFile.exists()) job.spoolFile.delete() }
                    _state.update { prev ->
                        prev.copy(
                            isProcessing = false,
                            savedCount = prev.savedCount + 1,
                            inFlightStudentIds = remainingInFlight,
                            lastSavedStudentId = job.studentId,
                            lastSavedNo = outcome.studentNo,
                            lastSavedStatus = outcome.status,
                            lastSavedSizeBytes = outcome.sizeBytes,
                            lastSavedAtMillis = System.currentTimeMillis(),
                            lastSavedEventSeq = prev.lastSavedEventSeq + 1,
                            lastMessage = "No ${outcome.studentNo} kaydedildi"
                        )
                    }
                } else if (outcome.skippedDuplicate) {
                    runCatching { if (job.spoolFile.exists()) job.spoolFile.delete() }
                    _state.update { prev ->
                        prev.copy(
                            isProcessing = false,
                            inFlightStudentIds = remainingInFlight,
                            lastMessage = "No ${outcome.studentNo} zaten kayıtlı (atlandı)"
                        )
                    }
                } else {
                    // Keep spool file on failure so user can retry without losing the photo!
                    val errText = outcome.errorMessage ?: "Kaydedilemedi"
                    _state.update { prev ->
                        val nextFailed = prev.failedJobs.filterNot { it.job.jobId == job.jobId } +
                            FailedCaptureJob(job = job, errorMessage = errText)
                        prev.copy(
                            isProcessing = false,
                            inFlightStudentIds = remainingInFlight,
                            failedJobs = nextFailed,
                            lastMessage = "No ${job.studentNo} kaydedilemedi"
                        )
                    }
                }

                if (shouldNotifyDrained) {
                    runCatching { onQueueDrained() }
                }
            }
        }
    }

    /**
     * Attempts to enqueue a job. Returns false (and cleans up spoolFile) if the same student
     * already has a photo actively queued or processing.
     */
    fun enqueue(job: CaptureQueueJob): Boolean {
        val snapshotInFlight: Set<String>
        synchronized(lock) {
            if (!queuedOrActiveStudents.add(job.studentId)) {
                runCatching { if (job.spoolFile.exists()) job.spoolFile.delete() }
                return false
            }
            snapshotInFlight = queuedOrActiveStudents.toSet()
        }
        val sent = channel.trySend(job)
        if (!sent.isSuccess) {
            synchronized(lock) {
                queuedOrActiveStudents.remove(job.studentId)
            }
            runCatching { if (job.spoolFile.exists()) job.spoolFile.delete() }
            return false
        }
        _state.update { prev ->
            prev.copy(
                pendingCount = prev.pendingCount + 1,
                inFlightStudentIds = snapshotInFlight
            )
        }
        return true
    }

    fun retryFailed(jobId: String): Boolean {
        val failed = _state.value.failedJobs.firstOrNull { it.job.jobId == jobId } ?: return false
        if (!failed.job.spoolFile.exists()) {
            dismissFailed(jobId)
            return false
        }
        _state.update { prev ->
            prev.copy(failedJobs = prev.failedJobs.filterNot { it.job.jobId == jobId })
        }
        val enqueued = enqueue(failed.job.copy(allowOverwrite = true))
        if (!enqueued) {
            _state.update { prev ->
                prev.copy(failedJobs = prev.failedJobs + failed)
            }
        }
        return enqueued
    }

    fun retryAllFailed(): Int {
        val list = _state.value.failedJobs.toList()
        var retried = 0
        for (item in list) {
            if (retryFailed(item.job.jobId)) retried++
        }
        return retried
    }

    fun dismissFailed(jobId: String) {
        val failed = _state.value.failedJobs.firstOrNull { it.job.jobId == jobId } ?: return
        runCatching { if (failed.job.spoolFile.exists()) failed.job.spoolFile.delete() }
        _state.update { prev ->
            prev.copy(failedJobs = prev.failedJobs.filterNot { it.job.jobId == jobId })
        }
    }

    fun resetSessionCounters() {
        _state.update { prev ->
            prev.copy(
                savedCount = 0,
                lastSavedNo = null,
                lastSavedStudentId = null,
                lastMessage = null
            )
        }
    }

    fun close() {
        channel.close()
        workerJob?.cancel()
    }
}
