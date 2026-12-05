package com.medhanta.lead.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.medhanta.lead.AppViewModel
import com.medhanta.lead.data.LogbookType
import com.medhanta.lead.data.Repo
import com.medhanta.lead.data.WavRecorder
import com.medhanta.lead.net.ApiException
import com.medhanta.lead.ui.components.*
import com.medhanta.lead.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.Instant

private enum class Rec { IDLE, RECORDING, TRANSCRIBING }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceLogScreen(vm: AppViewModel, id: Long, onDone: () -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val eq = remember(id) { vm.selected?.takeIf { it.id == id } ?: vm.list.value.equipment.firstOrNull { it.id == id } }
    val options = remember(eq) { eq?.let { vm.recordableTypes(it.kind) } ?: emptyList() }

    val recorder = remember { WavRecorder() }
    var rec by remember { mutableStateOf(Rec.IDLE) }
    var seconds by remember { mutableStateOf(0) }
    var text by remember { mutableStateOf("") }
    var type by remember(options) { mutableStateOf(options.firstOrNull()) }
    var typeMenu by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showSign by remember { mutableStateOf(false) }

    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }

    // recording timer
    LaunchedEffect(rec) {
        if (rec == Rec.RECORDING) { seconds = 0; while (rec == Rec.RECORDING) { delay(1000); seconds++ } }
    }

    fun toggleRecord() {
        when (rec) {
            Rec.IDLE -> {
                if (!granted) { permLauncher.launch(Manifest.permission.RECORD_AUDIO); return }
                error = null; recorder.start(); rec = Rec.RECORDING
            }
            Rec.RECORDING -> {
                val wav = recorder.stop(); rec = Rec.TRANSCRIBING
                scope.launch {
                    try {
                        val t = withContext(Dispatchers.IO) { Repo.transcribe(wav) }
                        text = if (text.isBlank()) t else (text.trimEnd() + " " + t)
                    } catch (e: Exception) { error = e.message ?: "Could not transcribe the recording." }
                    rec = Rec.IDLE
                }
            }
            Rec.TRANSCRIBING -> {}
        }
    }

    fun body(check: Boolean): JSONObject {
        val now = Instant.now().toString()
        val data = JSONObject().put("remarks", text)
        type?.checklist?.takeIf { it.isNotEmpty() }?.let { cl ->
            val c = JSONObject(); cl.forEach { c.put(it, true) }; data.put("checklist", c)
        }
        if (type?.key == "equipment_cleaning" || type?.key == "area_cleaning") data.put("cleaningType", "batch_to_batch")
        return JSONObject().put("activityStart", now).put("activityEnd", now)
            .put("logbookType", type?.key).put("data", data).apply { if (check) put("check", true) }
    }

    fun commit(proof: String) = scope.launch {
        busy = true; error = null
        try {
            Repo.submitEntry(id, body(false).put("signature", JSONObject().put("proof", proof)))
            busy = false; onDone()
        } catch (e: Exception) { busy = false; error = e.message }
    }

    fun submit() = scope.launch {
        error = null; busy = true
        try { Repo.submitEntry(id, body(true)); busy = false; showSign = true }
        catch (e: ApiException) { busy = false; error = e.message }
        catch (e: Exception) { busy = false; error = e.message }
    }

    Scaffold(
        containerColor = Surface,
        topBar = { BrandHeader(title = "Voice log · ${eq?.code ?: ""}", onBack = onBack) }
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Record in any language, or type below.", color = Muted, textAlign = TextAlign.Center)

            MicButton(state = rec, seconds = seconds) { toggleRecord() }
            Text(
                when (rec) {
                    Rec.RECORDING -> "Recording… tap to stop"
                    Rec.TRANSCRIBING -> "Transcribing…"
                    Rec.IDLE -> "Tap to record"
                }, color = Muted
            )

            if (options.size > 1) {
                ExposedDropdownMenuBox(expanded = typeMenu, onExpandedChange = { typeMenu = it }, modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = type?.label ?: "", onValueChange = {}, readOnly = true,
                        label = { Text("Activity") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeMenu) },
                        modifier = Modifier.menuAnchor().fillMaxWidth(), shape = RoundedCornerShape(12.dp)
                    )
                    ExposedDropdownMenu(expanded = typeMenu, onDismissRequest = { typeMenu = false }) {
                        options.forEach { t -> DropdownMenuItem(text = { Text(t.label) }, onClick = { type = t; typeMenu = false }) }
                    }
                }
            }

            OutlinedTextField(
                value = text, onValueChange = { text = it },
                label = { Text("Log text (English)") },
                minLines = 4, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)
            )

            error?.let { Text(it, color = Danger, textAlign = TextAlign.Center) }

            PrimaryButton(text = "Sign and save", enabled = type != null && text.isNotBlank(), loading = busy) { submit() }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showSign) {
        SignDialog(meanings = "performed",
            onProof = { proof -> showSign = false; commit(proof) },
            onCancel = { showSign = false })
    }
}

@Composable
private fun MicButton(state: Rec, seconds: Int, onClick: () -> Unit) {
    val recording = state == Rec.RECORDING
    val pulse = rememberInfiniteTransition(label = "pulse")
    val s by pulse.animateFloat(
        initialValue = 1f, targetValue = if (recording) 1.12f else 1f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "s"
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick, shape = CircleShape,
            color = if (recording) Danger else Brand,
            modifier = Modifier.size(116.dp).scale(if (recording) s else 1f)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (state == Rec.TRANSCRIBING) CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp)
                else Icon(if (recording) Icons.Default.Stop else Icons.Default.Mic, "Record",
                    tint = Color.White, modifier = Modifier.size(50.dp))
            }
        }
        if (recording) {
            Spacer(Modifier.height(10.dp))
            Text("%02d:%02d".format(seconds / 60, seconds % 60),
                fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Danger)
        }
    }
}
