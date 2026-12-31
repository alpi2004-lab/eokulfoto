package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.components.ExcelImportPreviewDialog
import com.example.ui.components.GuideSheet
import com.example.ui.screens.CaptureScreen
import com.example.ui.screens.ClassDetailScreen
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImportScreen
import com.example.ui.screens.LockScreen
import com.example.ui.screens.MissingScreen
import com.example.ui.screens.ReportScreen
import com.example.ui.screens.ReviewScreen
import com.example.ui.screens.SettingsScreen

@Composable
fun OkulFotoApp(viewModel: OkulFotoViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val editorSession by viewModel.editor.collectAsStateWithLifecycle()
    val importSession by viewModel.importSession.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    var showFirstRunGuide by remember { mutableStateOf(false) }

    // Background / foreground auto-lock observer
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> viewModel.onAppBackgrounded()
                Lifecycle.Event.ON_START -> viewModel.onAppForegrounded()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // One-time guide for brand new empty installs
    LaunchedEffect(uiState.isReady, uiState.isLocked, uiState.seenGuide, uiState.classes.size) {
        if (uiState.isReady && !uiState.isLocked && !uiState.seenGuide && uiState.classes.isEmpty()) {
            showFirstRunGuide = true
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.Toast -> snackbarHostState.showSnackbar(event.message)
                is UiEvent.Navigate -> {
                    if (event.popUpToHome) {
                        navController.navigate(event.route) {
                            popUpTo("home") { inclusive = false }
                            launchSingleTop = true
                        }
                    } else {
                        navController.navigate(event.route) {
                            launchSingleTop = true
                        }
                    }
                }
                UiEvent.PopBack -> navController.popBackStack()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (!uiState.isReady) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else if (uiState.isLocked) {
            LockScreen(
                errorText = uiState.pinError,
                onClearError = { viewModel.clearPinError() },
                onUnlock = { viewModel.unlockWithPin(it) }
            )
        } else {
            NavHost(
                navController = navController,
                startDestination = "home"
            ) {
                composable("home") {
                    HomeScreen(
                        uiState = uiState,
                        onOpenClass = { cid -> navController.navigate("class/$cid") },
                        onCreateClass = { name, size, roster ->
                            viewModel.createClass(name, size, roster) { cid ->
                                navController.navigate("class/$cid")
                            }
                        },
                        onDeleteClasses = { ids -> viewModel.deleteClasses(ids) },
                        onOpenMissing = { navController.navigate("missing") },
                        onOpenReports = { navController.navigate("reports") },
                        onOpenSettings = { navController.navigate("settings") },
                        onImportExcelUri = { uri -> viewModel.parseExcelImport(uri, targetClassId = null) },
                        onBuildPreflight = { ids -> viewModel.getPreflightReport(ids) },
                        onExportZip = { ids, label -> viewModel.exportZip(ids, label) },
                        onExportPdf = { ids, label -> viewModel.exportPdf(ids, label) }
                    )
                }

                composable("reports") {
                    ReportScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onOpenClass = { cid -> navController.navigate("class/$cid") },
                        onCaptureStudent = { cid, sid ->
                            navController.navigate("capture/$cid?studentId=$sid&chain=false&back=reports")
                        },
                        onRecropStudent = { sid -> viewModel.openRecrop(sid, returnRoute = "reports") },
                        onExportXlsx = { viewModel.exportStatusReportXlsx() },
                        onExportPdf = { viewModel.exportSummaryReportPdf() }
                    )
                }

                composable(
                    route = "class/{classId}",
                    arguments = listOf(navArgument("classId") { type = NavType.StringType })
                ) { entry ->
                    val cid = entry.arguments?.getString("classId").orEmpty()
                    val cls = uiState.classById(cid)
                    if (cls == null) {
                        LaunchedEffect(Unit) { navController.popBackStack("home", inclusive = false) }
                    } else {
                        ClassDetailScreen(
                            uiState = uiState,
                            cls = cls,
                            photoFileProvider = { sid -> viewModel.photoStorage.photoFile(sid) },
                            onBack = { navController.popBackStack() },
                            onNewShot = {
                                navController.navigate("capture/${cls.id}?chain=false&back=class")
                            },
                            onShootStudent = { sid, chain ->
                                navController.navigate("capture/${cls.id}?studentId=$sid&chain=$chain&back=class")
                            },
                            onRecropStudent = { sid -> viewModel.openRecrop(sid, returnRoute = "class") },
                            onBatchImportUris = { uris -> viewModel.startBatchImport(cls.id, uris) },
                            onImportExcelUri = { uri -> viewModel.parseExcelImport(uri, targetClassId = cls.id) },
                            onOpenReview = { navController.navigate("review/${cls.id}") },
                            onRenameClass = { viewModel.renameClass(cls.id, it) },
                            onUpdateSize = { viewModel.updateClassSize(cls.id, it) },
                            onUpdateRoster = { viewModel.updateClassRoster(cls.id, it) },
                            onDeleteClass = {
                                viewModel.deleteClasses(setOf(cls.id)) {
                                    navController.popBackStack("home", inclusive = false)
                                }
                            },
                            onAddStudent = { no, name -> viewModel.addSingleStudent(cls.id, no, name) },
                            onEditStudent = { sid, no, name -> viewModel.updateStudentDetails(sid, no, name) },
                            onBulkMoveStudents = { ids, dest -> viewModel.bulkMoveStudents(ids, dest) },
                            onBulkSetRoster = { ids, roster -> viewModel.bulkSetRoster(ids, roster) },
                            onBulkDeleteStudents = { ids -> viewModel.bulkDeleteStudents(ids) },
                            onClearFlags = { viewModel.clearWarningFlags(it) },
                            onDeletePhoto = { viewModel.deleteStudentPhoto(it) },
                            onDeleteRecord = { viewModel.deleteMissingRosterEntry(it) },
                            onBuildPreflight = { onlyIds -> viewModel.getPreflightReport(listOf(cls.id), onlyIds) },
                            onExportZip = { onlyIds ->
                                val label = if (onlyIds != null) {
                                    "${viewModel.exportLabelForClass(cls)}-secili-${onlyIds.size}"
                                } else {
                                    viewModel.exportLabelForClass(cls)
                                }
                                viewModel.exportZip(listOf(cls.id), label, onlyIds)
                            },
                            onExportPdf = {
                                viewModel.exportPdf(listOf(cls.id), viewModel.exportLabelForClass(cls))
                            }
                        )
                    }
                }

                composable("missing") {
                    MissingScreen(
                        uiState = uiState,
                        photoFileProvider = { sid -> viewModel.photoStorage.photoFile(sid) },
                        onBack = { navController.popBackStack() },
                        onShootStudent = { cid, sid ->
                            navController.navigate("capture/$cid?studentId=$sid&chain=false&back=missing")
                        },
                        onRecropStudent = { sid -> viewModel.openRecrop(sid, returnRoute = "missing") },
                        onEditStudent = { sid, no, name -> viewModel.updateStudentDetails(sid, no, name) },
                        onClearFlags = { viewModel.clearWarningFlags(it) },
                        onDeletePhoto = { viewModel.deleteStudentPhoto(it) },
                        onDeleteRecord = { viewModel.deleteMissingRosterEntry(it) }
                    )
                }

                composable(
                    route = "review/{classId}",
                    arguments = listOf(navArgument("classId") { type = NavType.StringType })
                ) { entry ->
                    val cid = entry.arguments?.getString("classId").orEmpty()
                    val cls = uiState.classById(cid)
                    if (cls == null) {
                        LaunchedEffect(Unit) { navController.popBackStack() }
                    } else {
                        ReviewScreen(
                            uiState = uiState,
                            cls = cls,
                            photoFileProvider = { sid -> viewModel.photoStorage.photoFile(sid) },
                            onBack = { navController.popBackStack() },
                            onRecropStudent = { sid -> viewModel.openRecrop(sid, returnRoute = "review") },
                            onShootStudent = { sid ->
                                navController.navigate("capture/${cls.id}?studentId=$sid&chain=false&back=review")
                            },
                            onEditStudent = { sid, no, name -> viewModel.updateStudentDetails(sid, no, name) },
                            onClearFlags = { viewModel.clearWarningFlags(it) },
                            onDeletePhoto = { viewModel.deleteStudentPhoto(it) },
                            onDeleteRecord = { viewModel.deleteMissingRosterEntry(it) }
                        )
                    }
                }

                composable(
                    route = "capture/{classId}?studentId={studentId}&chain={chain}&back={back}",
                    arguments = listOf(
                        navArgument("classId") { type = NavType.StringType },
                        navArgument("studentId") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                        navArgument("chain") {
                            type = NavType.BoolType
                            defaultValue = false
                        },
                        navArgument("back") {
                            type = NavType.StringType
                            defaultValue = "class"
                        }
                    )
                ) { entry ->
                    val cid = entry.arguments?.getString("classId").orEmpty()
                    val sid = entry.arguments?.getString("studentId")
                    val chain = entry.arguments?.getBoolean("chain") ?: false
                    val back = entry.arguments?.getString("back") ?: "class"
                    val cls = uiState.classById(cid)
                    if (cls == null) {
                        LaunchedEffect(Unit) { navController.popBackStack() }
                    } else {
                        val queueState by viewModel.captureQueueState.collectAsStateWithLifecycle()
                        LaunchedEffect(Unit) { viewModel.warmUpCamera() }
                        CaptureScreen(
                            uiState = uiState,
                            queueState = queueState,
                            cls = cls,
                            targetStudent = sid?.let { uiState.studentById(it) },
                            onBack = { navController.popBackStack() },
                            onCreateSpoolFile = { viewModel.photoStorage.createSpoolFile(java.util.UUID.randomUUID().toString()) },
                            onBurstCaptureSpool = { student, spoolFile, rotDeg, isFront, allowOverwrite ->
                                viewModel.enqueueBurstCapture(
                                    classId = cid,
                                    student = student,
                                    spoolFile = spoolFile,
                                    rotationDegrees = rotDeg,
                                    isFront = isFront,
                                    allowOverwrite = allowOverwrite
                                )
                            },
                            onRetryFailed = { jobId -> viewModel.retryFailedCapture(jobId) },
                            onRetryAllFailed = { viewModel.retryAllFailedCaptures() },
                            onDismissFailed = { jobId -> viewModel.dismissFailedCapture(jobId) },
                            onCapturedBitmap = { bmp, autoSave, activeSid ->
                                viewModel.openEditorFromBitmap(
                                    bitmap = bmp,
                                    classId = cid,
                                    studentId = activeSid ?: sid,
                                    chainMissing = chain,
                                    returnRoute = back,
                                    autoSaveIfGood = autoSave
                                )
                            },
                            onQuickSaveBitmap = { bmp, activeSid, onSaved ->
                                viewModel.saveDirectFromCapture(bmp, cid, activeSid) { saved ->
                                    if (!bmp.isRecycled) bmp.recycle()
                                    onSaved(saved)
                                }
                            },
                            onPickedUri = { uri, activeSid ->
                                viewModel.openEditorFromUri(
                                    uri = uri,
                                    classId = cid,
                                    studentId = activeSid ?: sid,
                                    chainMissing = chain,
                                    returnRoute = back
                                )
                            },
                            onFlipCamera = { viewModel.updateRules { it.copy(useFrontCamera = !it.useFrontCamera) } },
                            onToggleAutoShoot = { viewModel.updateRules { it.copy(autoShoot = !it.autoShoot) } },
                            onToggleBurstMode = { viewModel.updateRules { it.copy(burstMode = !it.burstMode) } },
                            onSelectPreset = { preset -> viewModel.applyPreset(preset) }
                        )
                    }
                }

                composable("editor") {
                    val session = editorSession
                    if (session == null) {
                        LaunchedEffect(Unit) { navController.popBackStack() }
                    } else {
                        EditorScreen(
                            uiState = uiState,
                            session = session,
                            suggestedNo = viewModel.suggestNextNumber(session.classId),
                            onCancel = {
                                viewModel.closeEditor()
                                navController.popBackStack()
                            },
                            onUpdateParams = { viewModel.updateEditorParams(it) },
                            onRotate90 = { viewModel.rotateEditor90(it) },
                            onAutoStraighten = { viewModel.autoStraightenEditor() },
                            onResetRotation = { viewModel.resetEditorRotation() },
                            onSave = { no, name -> viewModel.saveCurrentEdit(no, name) }
                        )
                    }
                }

                composable(
                    route = "import/{classId}",
                    arguments = listOf(navArgument("classId") { type = NavType.StringType })
                ) {
                    val session = importSession
                    if (session == null) {
                        LaunchedEffect(Unit) { navController.popBackStack() }
                    } else {
                        ImportScreen(
                            uiState = uiState,
                            session = session,
                            onNumberChange = { viewModel.updateImportNo(it) },
                            onSkip = { viewModel.skipCurrentImportItem() },
                            onEdit = { viewModel.openEditorForCurrentImport() },
                            onSaveAndNext = { viewModel.saveCurrentImportItem() },
                            onCancel = { viewModel.cancelBatchImport() }
                        )
                    }
                }

                composable("settings") {
                    SettingsScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onApplyPreset = { viewModel.applyPreset(it) },
                        onUpdateRules = { viewModel.updateRules(it) },
                        onResetRules = { viewModel.resetRules() },
                        onRebuildAll = { viewModel.rebuildAllFromOriginals() },
                        onSetPin = { viewModel.setPin(it) },
                        onRemovePin = { viewModel.removePin() },
                        onLockNow = { viewModel.lockNow() },
                        onCleanOriginals = { viewModel.cleanDeliveredOriginals() },
                        onExportBackup = { withOrig -> viewModel.exportBackup(withOrig) },
                        onRestoreBackup = { uri, replace -> viewModel.restoreBackup(uri, replace) },
                        onRestoreLocalBackup = { file, replace -> viewModel.restoreLocalBackup(file, replace) },
                        onWipeAll = { viewModel.wipeAllData() }
                    )
                }
            }
        }

        // Global busy overlay during face analysis / exports / rebuilds
        uiState.busyMessage?.let { msg ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 6.dp
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(msg, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp)
        )
    }

    if (showFirstRunGuide) {
        GuideSheet(
            onDismiss = {
                showFirstRunGuide = false
                viewModel.markGuideSeen()
            }
        )
    }

    uiState.excelPreview?.let { preview ->
        val fallbackId = uiState.excelTargetClassId
        val fallbackName = fallbackId?.let { uiState.classById(it)?.name }
        ExcelImportPreviewDialog(
            preview = preview,
            targetClassName = fallbackName,
            onConfirm = { viewModel.confirmExcelImport(fallbackId) },
            onDismiss = { viewModel.dismissExcelPreview() }
        )
    }
}
