package com.example

import com.example.data.AppRules
import com.example.domain.CaptureQueueJob
import com.example.domain.CaptureQueueOutcome
import com.example.domain.CaptureSaveQueue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

class CaptureSaveQueueTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun hundredStudentBurst_preservesOrderAndCleansSpoolFiles() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val processedPairs = Collections.synchronizedList(mutableListOf<Pair<String, String>>())
        val drainedCount = AtomicInteger(0)
        val allDone = CompletableDeferred<Unit>()

        val queue = CaptureSaveQueue(
            scope = scope,
            processor = { job ->
                val payload = job.spoolFile.readText()
                // Simulate quick background encoding/DB write
                delay(1L)
                processedPairs.add(job.studentId to payload)
                CaptureQueueOutcome(
                    success = true,
                    studentNo = job.studentNo,
                    status = "OK",
                    sizeBytes = job.spoolFile.length()
                )
            },
            onQueueDrained = {
                drainedCount.incrementAndGet()
                if (processedPairs.size >= 100) allDone.complete(Unit)
            }
        )

        val spoolFiles = (1..100).map { i ->
            val f = tempFolder.newFile("burst_$i.jpg")
            f.writeText("payload_for_student_$i")
            val ok = queue.enqueue(
                CaptureQueueJob(
                    jobId = "job_$i",
                    classId = "cls_1",
                    studentId = "stu_$i",
                    studentNo = i.toString(),
                    studentName = "Öğrenci $i",
                    spoolFile = f,
                    rotationDegrees = 0,
                    isFront = false,
                    rulesSnapshot = AppRules()
                )
            )
            assertTrue("Expected job $i to enqueue cleanly", ok)
            f
        }

        allDone.await()
        // Allow final StateFlow update to settle
        delay(50L)

        assertEquals(100, processedPairs.size)
        for (i in 1..100) {
            assertEquals("stu_$i", processedPairs[i - 1].first)
            assertEquals("payload_for_student_$i", processedPairs[i - 1].second)
            assertFalse("Spool file $i must be deleted on success", spoolFiles[i - 1].exists())
        }
        assertEquals(100, queue.state.value.savedCount)
        assertTrue(queue.state.value.isIdle)
        assertTrue(queue.state.value.failedJobs.isEmpty())
        assertTrue(queue.state.value.inFlightStudentIds.isEmpty())
        assertTrue(drainedCount.get() >= 1)

        queue.close()
        scope.cancel()
    }

    @Test
    fun duplicateInFlightStudent_isRejectedAndSpoolCleaned() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val releaseFirst = CompletableDeferred<Unit>()
        val firstStarted = CompletableDeferred<Unit>()

        val queue = CaptureSaveQueue(
            scope = scope,
            processor = { job ->
                firstStarted.complete(Unit)
                releaseFirst.await()
                CaptureQueueOutcome(success = true, studentNo = job.studentNo)
            }
        )

        val f1 = tempFolder.newFile("dup_1.jpg").apply { writeText("first") }
        val f2 = tempFolder.newFile("dup_2.jpg").apply { writeText("second") }

        assertTrue(
            queue.enqueue(
                CaptureQueueJob(
                    jobId = "j1",
                    classId = "cls",
                    studentId = "same_student",
                    studentNo = "105",
                    studentName = "",
                    spoolFile = f1,
                    rotationDegrees = 0,
                    isFront = false,
                    rulesSnapshot = AppRules()
                )
            )
        )
        firstStarted.await()

        val dupAccepted = queue.enqueue(
            CaptureQueueJob(
                jobId = "j2",
                classId = "cls",
                studentId = "same_student",
                studentNo = "105",
                studentName = "",
                spoolFile = f2,
                rotationDegrees = 0,
                isFront = false,
                rulesSnapshot = AppRules()
            )
        )
        assertFalse("Duplicate in-flight capture must be rejected", dupAccepted)
        assertFalse("Rejected duplicate spool file must be deleted", f2.exists())
        assertTrue(f1.exists())

        releaseFirst.complete(Unit)
        delay(50L)
        assertFalse(f1.exists())
        assertEquals(1, queue.state.value.savedCount)

        queue.close()
        scope.cancel()
    }

    @Test
    fun failedJob_retainsSpoolFileUntilRetriedOrDismissed() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val attempts = AtomicInteger(0)
        val firstFailed = CompletableDeferred<Unit>()
        val retrySucceeded = CompletableDeferred<Unit>()

        val queue = CaptureSaveQueue(
            scope = scope,
            processor = { job ->
                val attempt = attempts.incrementAndGet()
                if (attempt == 1) {
                    CaptureQueueOutcome(
                        success = false,
                        studentNo = job.studentNo,
                        errorMessage = "Geçici disk hatası"
                    )
                } else {
                    CaptureQueueOutcome(success = true, studentNo = job.studentNo)
                }
            },
            onQueueDrained = {
                if (attempts.get() == 1) firstFailed.complete(Unit)
                if (attempts.get() == 2) retrySucceeded.complete(Unit)
            }
        )

        val f = tempFolder.newFile("retry_1.jpg").apply { writeText("photo_bytes") }
        assertTrue(
            queue.enqueue(
                CaptureQueueJob(
                    jobId = "retry_job",
                    classId = "cls",
                    studentId = "stu_99",
                    studentNo = "99",
                    studentName = "",
                    spoolFile = f,
                    rotationDegrees = 0,
                    isFront = false,
                    rulesSnapshot = AppRules()
                )
            )
        )

        firstFailed.await()
        delay(30L)
        assertEquals(1, queue.state.value.failedJobs.size)
        assertTrue("Spool file must survive failure for retry", f.exists())

        assertTrue(queue.retryFailed("retry_job"))
        retrySucceeded.await()
        delay(30L)

        assertTrue(queue.state.value.failedJobs.isEmpty())
        assertEquals(1, queue.state.value.savedCount)
        assertFalse("Spool file must be deleted after successful retry", f.exists())

        queue.close()
        scope.cancel()
    }
}
