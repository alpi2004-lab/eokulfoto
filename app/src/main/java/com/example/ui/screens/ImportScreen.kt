package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.ImportSession
import com.example.ui.MainUiState
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.OkulFotoThemeTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen(
    uiState: MainUiState,
    session: ImportSession,
    onNumberChange: (String) -> Unit,
    onSkip: () -> Unit,
    onEdit: () -> Unit,
    onSaveAndNext: () -> Unit,
    onCancel: () -> Unit
) {
    val sc = OkulFotoThemeTokens.status
    val total = session.items.size.coerceAtLeast(1)
    val currentIdx = (session.currentIndex + 1).coerceAtMost(total)
    val currentItem = session.items.getOrNull(session.currentIndex)
    val missingRoster = uiState.studentsFor(session.classId)
        .filter { it.isRoster && !it.hasPhoto }
        .map { it.studentNo }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                title = {
                    Column {
                        Text(stringResource(R.string.title_import), style = MaterialTheme.typography.titleLarge)
                        Text(
                            "$currentIdx / $total · ${session.savedCount} kaydedildi",
                            fontFamily = JetBrainsMono,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            LinearProgressIndicator(
                progress = { session.currentIndex.toFloat() / total.toFloat() },
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp))
            )

            if (session.isLoadingItem || session.currentPreview == null) {
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator()
                        Text("Yüz algılanıyor ve kırpılıyor…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else {
                val borderColor = if (session.currentFlags.isNotEmpty()) sc.warn else sc.ok
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .width(220.dp)
                        .aspectRatio(uiState.rules.aspectRatio.coerceIn(0.4f, 2f))
                        .clip(RoundedCornerShape(12.dp))
                        .border(3.dp, borderColor, RoundedCornerShape(12.dp))
                ) {
                    Image(
                        bitmap = session.currentPreview.asImageBitmap(),
                        contentDescription = "İçe aktarma önizlemesi",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                val metaText = buildString {
                    if (session.currentFlags.isNotEmpty()) append("${session.currentFlags.joinToString(", ")} · ")
                    if (currentItem != null) append(currentItem.displayName)
                }
                Text(
                    metaText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (session.currentFlags.isNotEmpty()) sc.warn else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                OutlinedTextField(
                    value = session.currentNo,
                    onValueChange = { raw ->
                        val v = if (uiState.rules.numericNo) raw.filter(Char::isDigit) else raw
                        if (v.length <= 12) onNumberChange(v)
                    },
                    label = { Text("Öğrenci numarası") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (uiState.rules.numericNo) KeyboardType.Number else KeyboardType.Text
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("import_number_input")
                )

                if (missingRoster.isNotEmpty()) {
                    Text(
                        "Eksik numaralar: ${missingRoster.take(12).joinToString(", ")}" +
                            if (missingRoster.size > 12) "…" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(Modifier.weight(1f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = onSkip, modifier = Modifier.weight(1f)) {
                        Text("Atla")
                    }
                    OutlinedButton(onClick = onEdit, modifier = Modifier.weight(1f)) {
                        Text("Düzenle")
                    }
                    Button(
                        onClick = onSaveAndNext,
                        modifier = Modifier.weight(1.4f).testTag("import_save_next_btn")
                    ) {
                        Text("Kaydet")
                    }
                }
            }
        }
    }
}
