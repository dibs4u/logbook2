package com.medhanta.lead.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.medhanta.lead.AppViewModel
import com.medhanta.lead.data.Repo
import com.medhanta.lead.data.WavRecorder
import com.medhanta.lead.ui.components.*
import com.medhanta.lead.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class VState { IDLE, RECORDING, TRANSCRIBING, REVIEW }

@Composable
fun VoiceLogScreen(vm: AppViewModel, id: Long, onContinue: () -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val recorder = remember { WavRecorder() }
    var state by remember { mutableStateOf(VState.IDLE) }
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }

    fun stopAndSend() {
        val wav = recorder.stop()
        state = VState.TRANSCRIBING; error = null
        scope.launch {
            try {
                val t = withContext(Dispatchers.IO) { Repo.transcribe(wav) }
                text = t; state = VState.REVIEW
            } catch (e: Exception) { error = e.message; state = VState.IDLE }
        }
    }

    Scaffold(
        containerColor = Surface,
        topBar = { BrandHeader(title = "Voice log", onBack = onBack) }
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                "Speak in any language. We'll convert it to an English log entry.",
                textAlign = TextAlign.Center, color = Muted
            )

            when (state) {
                VState.IDLE, VState.RECORDING -> {
                    Spacer(Modifier.height(20.dp))
                    MicButton(recording = state == VState.RECORDING) {
                        if (!granted) { permLauncher.launch(Manifest.permission.RECORD_AUDIO); return@MicButton }
                        if (state == VState.RECORDING) stopAndSend()
                        else { recorder.start(); state = VState.RECORDING }
                    }
                    Text(
                        if (state == VState.RECORDING) "Listening… tap to stop" else "Tap to record",
                        color = Muted
                    )
                }
                VState.TRANSCRIBING -> {
                    Spacer(Modifier.height(30.dp)); CircularProgressIndicator(color = Brand)
                    Text("Transcribing & translating…", color = Muted)
                }
                VState.REVIEW -> {
                    OutlinedTextField(
                        value = text, onValueChange = { text = it },
                        label = { Text("English log text (edit if needed)") },
                        minLines = 4, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { state = VState.IDLE; text = "" }, modifier = Modifier.weight(1f)) { Text("Re-record") }
                        Button(
                            onClick = { vm.pendingVoiceText = text; onContinue() },
                            enabled = text.isNotBlank(), modifier = Modifier.weight(1f)
                        ) { Text("Use in log") }
                    }
                }
            }
            error?.let { Text(it, color = Danger, textAlign = TextAlign.Center) }
        }
    }
}

@Composable
private fun MicButton(recording: Boolean, onClick: () -> Unit) {
    val pulse = rememberInfiniteTransition(label = "pulse")
    val s by pulse.animateFloat(
        initialValue = 1f, targetValue = if (recording) 1.15f else 1f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "s"
    )
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (recording) Danger else Brand,
        modifier = Modifier.size(120.dp).scale(if (recording) s else 1f)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                if (recording) Icons.Default.Stop else Icons.Default.Mic,
                contentDescription = "Record", tint = Color.White, modifier = Modifier.size(52.dp)
            )
        }
    }
}
