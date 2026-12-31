package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.APP_VERSION
import com.example.data.AppRules
import com.example.data.PhotoPreset
import com.example.domain.TurkishLocale
import com.example.domain.formatDateShort
import com.example.domain.formatMb
import com.example.ui.MainUiState
import com.example.ui.components.AboutSheet
import com.example.ui.components.BackupSheet
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.GuideSheet
import com.example.ui.components.PinSetupDialog
import com.example.ui.theme.JetBrainsMono

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onApplyPreset: (PhotoPreset) -> Unit,
    onUpdateRules: ((AppRules) -> AppRules) -> Unit,
    onResetRules: () -> Unit,
    onRebuildAll: () -> Unit,
    onSetPin: (String) -> Unit,
    onRemovePin: () -> Unit,
    onLockNow: () -> Unit,
    onCleanOriginals: () -> Unit,
    onExportBackup: (includeOriginals: Boolean) -> Unit,
    onRestoreBackup: (android.net.Uri, replaceAll: Boolean) -> Unit,
    onRestoreLocalBackup: (java.io.File, replaceAll: Boolean) -> Unit,
    onWipeAll: () -> Unit
) {
    val rules = uiState.rules
    var showPinDialog by remember { mutableStateOf(false) }
    var showClearPinConfirm by remember { mutableStateOf(false) }
    var showRebuildConfirm by remember { mutableStateOf(false) }
    var showCleanConfirm by remember { mutableStateOf(false) }
    var showBackupSheet by remember { mutableStateOf(false) }
    var pendingRestoreUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var showReplaceConfirm by remember { mutableStateOf(false) }
    var showWipeDialog by remember { mutableStateOf(false) }
    var showGuide by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }

    var widthText by remember(rules.width) { mutableStateOf(rules.width.toString()) }
    var heightText by remember(rules.height) { mutableStateOf(rules.height.toString()) }
    var minKbText by remember(rules.minKB) { mutableStateOf(rules.minKB.toString()) }
    var maxKbText by remember(rules.maxKB) { mutableStateOf(rules.maxKB.toString()) }

    val restorePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) pendingRestoreUri = uri
    }

    val deliveredClasses = uiState.classes.filter { it.deliveredAt != null }.joinToString(", ") { it.name }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                title = { Text(stringResource(R.string.title_settings), style = MaterialTheme.typography.titleLarge) }
            )
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // e-Okul Photo Rules
                item {
                    SettingsCard(
                        title = "e-Okul fotoğraf ayarları (yapılandırılabilir)",
                        subtitle = "Varsayılan örnek değerler: 133×171 px, 20–150 KB, JPEG. Güncel resmî gereksinimleri e-Okul yükleme ekranından doğrulayarak gerekirse buradan güncelleyin. Değişiklikte tüm fotoğraflar yeniden denetlenir."
                    ) {
                        PhotoPreset.ALL.forEach { preset ->
                            val active = rules.width == preset.width && rules.height == preset.height &&
                                rules.minKB == preset.minKB && rules.maxKB == preset.maxKB
                            OutlinedButton(
                                onClick = { onApplyPreset(preset) },
                                border = BorderStroke(
                                    if (active) 2.dp else 1.dp,
                                    if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "${preset.name} · ${preset.width}×${preset.height} px · ${preset.minKB}–${preset.maxKB} KB",
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                                )
                                if (active) {
                                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        Spacer(Modifier.height(4.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = widthText,
                                onValueChange = {
                                    widthText = it.filter(Char::isDigit).take(4)
                                    val v = widthText.toIntOrNull()
                                    if (v != null && v in 20..4000) onUpdateRules { r -> r.copy(width = v) }
                                },
                                label = { Text("Genişlik (px)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = heightText,
                                onValueChange = {
                                    heightText = it.filter(Char::isDigit).take(4)
                                    val v = heightText.toIntOrNull()
                                    if (v != null && v in 20..4000) onUpdateRules { r -> r.copy(height = v) }
                                },
                                label = { Text("Yükseklik (px)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = minKbText,
                                onValueChange = {
                                    minKbText = it.filter(Char::isDigit).take(4)
                                    val v = minKbText.toIntOrNull()
                                    if (v != null) onUpdateRules { r -> r.copy(minKB = v) }
                                },
                                label = { Text("En az (KB)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = maxKbText,
                                onValueChange = {
                                    maxKbText = it.filter(Char::isDigit).take(4)
                                    val v = maxKbText.toIntOrNull()
                                    if (v != null && v >= 1) onUpdateRules { r -> r.copy(maxKB = v) }
                                },
                                label = { Text("En çok (KB)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        ToggleRow(
                            title = "JPEG boyut tamamlama",
                            subtitle = "Dosya alt sınırın altındaysa görüntü bozulmadan görünmez boşluk ekler.",
                            checked = rules.padJpeg,
                            onCheckedChange = { on -> onUpdateRules { it.copy(padJpeg = on) } }
                        )
                        ToggleRow(
                            title = "Sadece rakamlı numara",
                            subtitle = "Öğrenci numaraları yalnızca rakamlardan oluşsun.",
                            checked = rules.numericNo,
                            onCheckedChange = { on -> onUpdateRules { it.copy(numericNo = on) } }
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { showRebuildConfirm = true },
                                enabled = uiState.totalPhotos > 0,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Yeniden oluştur", maxLines = 1)
                            }
                            TextButton(onClick = onResetRules) {
                                Text("Varsayılana dön")
                            }
                        }
                    }
                }

                // Capture & Export preferences
                item {
                    SettingsCard(title = "Çekim ve dışa aktarma") {
                        ToggleRow(
                            title = "Ön kamerayla başla",
                            checked = rules.useFrontCamera,
                            onCheckedChange = { on -> onUpdateRules { it.copy(useFrontCamera = on) } }
                        )
                        ToggleRow(
                            title = "Otomatik ışık ve kontrast",
                            checked = rules.autoLight,
                            onCheckedChange = { on -> onUpdateRules { it.copy(autoLight = on) } }
                        )
                        ToggleRow(
                            title = "Orijinal fotoğrafı sakla",
                            subtitle = "Kalite kaybı olmadan sonradan kırpma ve yeniden oluşturma sağlar.",
                            checked = rules.keepOriginal,
                            onCheckedChange = { on -> onUpdateRules { it.copy(keepOriginal = on) } }
                        )
                        ToggleRow(
                            title = "Otomatik çekim",
                            subtitle = "Yüz hazır ve kamera sabitken kendiliğinden çeker.",
                            checked = rules.autoShoot,
                            onCheckedChange = { on -> onUpdateRules { it.copy(autoShoot = on) } }
                        )
                        ToggleRow(
                            title = "Hızlı kayıt",
                            subtitle = "Sıralı çekimde net ve yüzlü fotoğrafları doğrudan kaydeder.",
                            checked = rules.quickSave,
                            onCheckedChange = { on -> onUpdateRules { it.copy(quickSave = on) } }
                        )
                        ToggleRow(
                            title = "Klasör adlarını ASCII çevir",
                            subtitle = "ZIP klasörlerinde Türkçe karakterleri dönüştürür (ğ→g, ş→s…).",
                            checked = rules.asciiFolderNames,
                            onCheckedChange = { on -> onUpdateRules { it.copy(asciiFolderNames = on) } }
                        )
                        ToggleRow(
                            title = "EKSIK_LISTESI.csv ekle",
                            checked = rules.includeMissingCsv,
                            onCheckedChange = { on -> onUpdateRules { it.copy(includeMissingCsv = on) } }
                        )
                        ToggleRow(
                            title = "Ultra hızlı seri çekim (arka plan kayıt)",
                            subtitle = "Çekim anında öğrenciyi kaydedip beklemeden sıradakine geçer. Kapatırsanız her çekimde önizleme açılır.",
                            checked = rules.burstMode,
                            onCheckedChange = { on -> onUpdateRules { it.copy(burstMode = on) } }
                        )
                        ToggleRow(
                            title = "Seri çekimde otomatik ilerle",
                            subtitle = "Çekimden sonra otomatik olarak bir sonraki eksik öğrenciye geçer.",
                            checked = rules.serialAdvance,
                            onCheckedChange = { on -> onUpdateRules { it.copy(serialAdvance = on) } }
                        )
                        ToggleRow(
                            title = "Kullanım ipuçlarını göster",
                            checked = rules.showTips,
                            onCheckedChange = { on -> onUpdateRules { it.copy(showTips = on) } }
                        )
                    }
                }

                // Security / PIN
                item {
                    SettingsCard(
                        title = "Güvenlik (PIN kilidi)",
                        subtitle = "Fotoğraflar yalnızca bu cihazda saklanır; hiçbir sunucuya gönderilmez. PIN kilidi PBKDF2-SHA256 ile korunur ve uygulama 1 dk arka planda kalınca otomatik kilitlenir."
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { showPinDialog = true },
                                modifier = Modifier.weight(1f).testTag("settings_pin_btn")
                            ) {
                                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (uiState.pinState != null) "PIN değiştir" else "PIN koy")
                            }
                            if (uiState.pinState != null) {
                                OutlinedButton(onClick = onLockNow) { Text("Kilitle") }
                                TextButton(onClick = { showClearPinConfirm = true }) { Text("Kaldır") }
                            }
                        }
                    }
                }

                // Storage cleanup
                item {
                    val os = uiState.origStats
                    SettingsCard(
                        title = "Depolama temizliği",
                        subtitle = "Toplam uygulama verisi: ${formatMb(uiState.storageUsedBytes)} · Saklanan orijinaller: ${formatMb(os.totalBytes)}." +
                            if (deliveredClasses.isNotBlank()) "\nTeslim edilen sınıflar: $deliveredClasses" else ""
                    ) {
                        OutlinedButton(
                            onClick = { showCleanConfirm = true },
                            enabled = os.deliverableCount > 0,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (os.deliverableCount > 0) "Teslim edilenlerin orijinallerini sil (${formatMb(os.deliverableBytes)})"
                                else "Temizlenecek orijinal yok"
                            )
                        }
                    }
                }

                // Backup & Restore & Wipe
                item {
                    SettingsCard(
                        title = "Veriler ve yedekleme",
                        subtitle = "${uiState.classes.size} sınıf · ${uiState.totalPhotos} fotoğraf\nSon yedek: ${
                            uiState.lastBackupMillis?.let { formatDateShort(it) } ?: "henüz yok"
                        }"
                    ) {
                        ToggleRow(
                            title = "Otomatik yerel yedekleme",
                            subtitle = "Önemli değişikliklerden sonra cihaz içinde son 3 otomatik yedeği saklar (internet kullanılmaz).",
                            checked = rules.autoBackup,
                            onCheckedChange = { on -> onUpdateRules { it.copy(autoBackup = on) } }
                        )
                        if (uiState.autoBackups.isNotEmpty()) {
                            Text(
                                "Otomatik yedekler (${uiState.autoBackups.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            uiState.autoBackups.forEach { file ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "${formatDateShort(file.lastModified())} · ${formatMb(file.length())}",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = { onRestoreLocalBackup(file, false) }) {
                                        Text("Birleştir")
                                    }
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { showBackupSheet = true },
                                enabled = uiState.classes.isNotEmpty(),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Yedek al")
                            }
                            OutlinedButton(
                                onClick = { restorePicker.launch(arrayOf("application/zip", "*/*")) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Geri yükle")
                            }
                        }
                        OutlinedButton(
                            onClick = { showWipeDialog = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Tüm verileri sil")
                        }
                    }
                }

                // Help & About
                item {
                    SettingsCard(title = "Yardım") {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { showGuide = true }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.HelpOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Kılavuz")
                            }
                            OutlinedButton(onClick = { showAbout = true }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Hakkında")
                            }
                        }
                    }
                }

                item {
                    Text(
                        "Okul Foto · Sürüm $APP_VERSION\n© 2026 Alpay ÖZBEK · Tüm hakları saklıdır.",
                        fontFamily = JetBrainsMono,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)
                    )
                }
            }
        }
    }

    if (showPinDialog) {
        PinSetupDialog(
            isChange = uiState.pinState != null,
            onSave = onSetPin,
            onDismiss = { showPinDialog = false }
        )
    }

    if (showClearPinConfirm) {
        ConfirmDialog(
            title = "PIN kaldırılsın mı?",
            message = "Uygulama açılışında artık PIN sorulmayacak.",
            confirmLabel = "Kaldır",
            isDanger = true,
            onConfirm = onRemovePin,
            onDismiss = { showClearPinConfirm = false }
        )
    }

    if (showRebuildConfirm) {
        ConfirmDialog(
            title = "Fotoğraflar yeniden oluşturulsun mu?",
            message = "Orijinali kayıtlı tüm fotoğraflar ${rules.width}×${rules.height} px (${rules.minKB}–${rules.maxKB} KB) olarak güncellenecek.",
            confirmLabel = "Yenile",
            onConfirm = onRebuildAll,
            onDismiss = { showRebuildConfirm = false }
        )
    }

    if (showCleanConfirm) {
        ConfirmDialog(
            title = "Orijinaller silinsin mi?",
            message = "${uiState.origStats.deliverableCount} fotoğrafın orijinali silinecek (${formatMb(uiState.origStats.deliverableBytes)}). Hazır e-Okul fotoğrafları korunur.",
            confirmLabel = "Sil",
            isDanger = true,
            onConfirm = onCleanOriginals,
            onDismiss = { showCleanConfirm = false }
        )
    }

    if (showBackupSheet) {
        BackupSheet(
            originalBytes = uiState.origStats.totalBytes,
            onExportCompact = { onExportBackup(false) },
            onExportFull = { onExportBackup(true) },
            onDismiss = { showBackupSheet = false }
        )
    }

    pendingRestoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingRestoreUri = null },
            title = { Text("Yedekten geri yükle") },
            text = { Text("Mevcut verilerle nasıl birleştirilsin?") },
            confirmButton = {
                Button(onClick = {
                    onRestoreBackup(uri, false)
                    pendingRestoreUri = null
                }) { Text("Birleştir") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { showReplaceConfirm = true }) {
                        Text("Tümünü değiştir", color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = { pendingRestoreUri = null }) { Text("İptal") }
                }
            }
        )
    }

    if (showReplaceConfirm && pendingRestoreUri != null) {
        val uri = pendingRestoreUri!!
        ConfirmDialog(
            title = "Mevcut veriler silinsin mi?",
            message = "Tüm sınıflar ve fotoğraflar silinip yedektekiler yüklenecek.",
            confirmLabel = "Değiştir",
            isDanger = true,
            onConfirm = {
                onRestoreBackup(uri, true)
                pendingRestoreUri = null
            },
            onDismiss = { showReplaceConfirm = false }
        )
    }

    if (showWipeDialog) {
        var confirmText by remember { mutableStateOf("") }
        val match = confirmText.trim().uppercase(TurkishLocale.TR) in setOf("SİL", "SIL")
        AlertDialog(
            onDismissRequest = { showWipeDialog = false },
            title = { Text("Tüm veriler silinsin mi?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Sınıflar, öğrenciler ve tüm fotoğraflar kalıcı olarak silinir. Onaylamak için SİL yazın.")
                    OutlinedTextField(
                        value = confirmText,
                        onValueChange = { confirmText = it },
                        label = { Text("Onay (SİL)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onWipeAll()
                        showWipeDialog = false
                    },
                    enabled = match,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Hepsini sil") }
            },
            dismissButton = {
                TextButton(onClick = { showWipeDialog = false }) { Text("Vazgeç") }
            }
        )
    }

    if (showGuide) GuideSheet(onDismiss = { showGuide = false })
    if (showAbout) AboutSheet(onDismiss = { showAbout = false })
}

@Composable
private fun SettingsCard(
    title: String,
    subtitle: String? = null,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
