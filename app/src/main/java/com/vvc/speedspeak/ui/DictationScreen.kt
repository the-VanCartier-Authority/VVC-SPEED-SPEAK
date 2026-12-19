package com.vvc.speedspeak.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.PersistableBundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vvc.speedspeak.BuildConfig
import com.vvc.speedspeak.asr.ParakeetModel
import com.vvc.speedspeak.viewmodel.DictationStatus
import com.vvc.speedspeak.viewmodel.DictationViewModel

@Composable
fun DictationScreen(viewModel: DictationViewModel) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    var copied by remember(state.text) { mutableStateOf(false) }
    val modelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::importModel)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.start() else viewModel.permissionDenied()
    }
    val status = when (state.status) {
        DictationStatus.READY -> when {
            state.modelInstalled -> "Listo para dictar"
            BuildConfig.BUNDLED_MODEL -> "No se pudo preparar el dictado local"
            else -> "Modelo pendiente de instalar"
        }
        DictationStatus.IMPORTING -> if (BuildConfig.BUNDLED_MODEL) {
            "Preparando el dictado local por primera vez…"
        } else {
            "Verificando e instalando el modelo…"
        }
        DictationStatus.PREPARING -> "Preparando el reconocimiento local…"
        DictationStatus.LISTENING -> "Micrófono activo. Puedes hablar."
        DictationStatus.FINISHING -> "Finalizando la transcripción…"
    }
    val canStop = state.status == DictationStatus.LISTENING || state.status == DictationStatus.PREPARING
    val idle = state.status == DictationStatus.READY
    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = status,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
        state.message?.let {
            Text(it, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        if (!state.modelInstalled && idle) {
            if (BuildConfig.BUNDLED_MODEL) {
                OutlinedButton(
                    onClick = viewModel::prepareBundledModel,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("Reintentar preparación")
                }
            } else {
                Text("Selecciona el archivo ${ParakeetModel.FILE_NAME} (615 MB).")
                OutlinedButton(
                    onClick = { modelPicker.launch(arrayOf("*/*")) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("Instalar modelo local")
                }
            }
        }
        OutlinedTextField(
            value = state.text,
            onValueChange = viewModel::edit,
            readOnly = !idle,
            label = { Text("Transcripción") },
            minLines = 5,
            maxLines = 10,
            modifier = Modifier.fillMaxWidth()
        )
        if (state.text.isNotBlank()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val clipboard = context.getSystemService(ClipboardManager::class.java)
                        val clip = ClipData.newPlainText("Dictado VVC", state.text)
                        clip.description.extras = PersistableBundle().apply {
                            putBoolean("android.content.extra.IS_SENSITIVE", true)
                        }
                        clipboard.setPrimaryClip(clip)
                        copied = true
                    },
                    enabled = idle,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(if (copied) "Texto copiado" else "Copiar texto")
                }
                OutlinedButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, state.text)
                        }
                        context.startActivity(Intent.createChooser(intent, "Compartir transcripción"))
                    },
                    enabled = idle,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Compartir")
                }
            }
        }
        if (state.partial.isNotBlank()) {
            Text("Parcial", style = MaterialTheme.typography.labelLarge)
            Text(state.partial, style = MaterialTheme.typography.bodyLarge)
        }
        Button(
            onClick = {
                if (canStop) {
                    viewModel.stop()
                } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                ) {
                    viewModel.start()
                } else {
                    permission.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            enabled = canStop || (idle && state.modelInstalled),
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
        ) {
            Text(if (canStop) "Detener dictado" else "Iniciar dictado")
        }
    }
}
