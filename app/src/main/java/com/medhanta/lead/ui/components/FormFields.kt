package com.medhanta.lead.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.medhanta.lead.data.Part
import com.medhanta.lead.data.Repo
import com.medhanta.lead.data.WavRecorder
import com.medhanta.lead.ui.theme.Danger
import com.medhanta.lead.ui.theme.Muted
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.*
import java.time.format.DateTimeFormatter

private val FieldShape = RoundedCornerShape(12.dp)

private enum class Rec { IDLE, RECORDING, CONVERTING }

/**
 * Text box with a mic button. Tap the mic to record in any language, tap again to stop;
 * the English text from Sarvam is added to whatever is already typed.
 */
@Composable
fun VoiceTextField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    multiline: Boolean = false,
    voice: Boolean = true,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val recorder = remember { WavRecorder() }
    var rec by remember { mutableStateOf(Rec.IDLE) }
    var seconds by remember { mutableStateOf(0) }
    var err by remember { mutableStateOf<String?>(null) }
    val latest by rememberUpdatedState(value)
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        if (ok) { err = null; recorder.start(); rec = Rec.RECORDING }
    }
    LaunchedEffect(rec) {
        if (rec == Rec.RECORDING) { seconds = 0; while (rec == Rec.RECORDING) { delay(1000); seconds++ } }
    }
    DisposableEffect(Unit) { onDispose { if (recorder.isRecording) recorder.stop() } }

    fun mic() {
        when (rec) {
            Rec.IDLE -> if (!granted) perm.launch(Manifest.permission.RECORD_AUDIO) else { err = null; recorder.start(); rec = Rec.RECORDING }
            Rec.RECORDING -> {
                val wav = recorder.stop(); rec = Rec.CONVERTING
                scope.launch {
                    try {
                        val t = Repo.transcribe(wav).trim()
                        if (t.isNotEmpty()) onChange(if (latest.isBlank()) t else latest.trimEnd() + " " + t)
                    } catch (e: Exception) { err = e.message ?: "Could not convert the recording." }
                    rec = Rec.IDLE
                }
            }
            Rec.CONVERTING -> {}
        }
    }

    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) },
        enabled = enabled && rec != Rec.CONVERTING,
        singleLine = !multiline, minLines = if (multiline) 3 else 1,
        shape = FieldShape, modifier = modifier.fillMaxWidth(),
        trailingIcon = if (!voice) null else {
            {
                when (rec) {
                    Rec.IDLE -> IconButton(onClick = { mic() }, enabled = enabled) {
                        Icon(Icons.Default.Mic, "Speak", tint = MaterialTheme.colorScheme.primary)
                    }
                    Rec.RECORDING -> IconButton(onClick = { mic() }) { Icon(Icons.Default.StopCircle, "Stop", tint = Danger) }
                    Rec.CONVERTING -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                }
            }
        },
        supportingText = when {
            rec == Rec.RECORDING -> { { Text("Recording %d:%02d · tap stop when done".format(seconds / 60, seconds % 60), color = Danger) } }
            rec == Rec.CONVERTING -> { { Text("Converting to English…", color = Muted) } }
            err != null -> { { Text(err!!, color = Danger) } }
            else -> null
        },
    )
}

private val dtFmt = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a")
private val dFmt = DateTimeFormatter.ofPattern("dd MMM yyyy")

/** Read-only box that opens a picker when tapped. */
@Composable
private fun PickerBox(label: String, text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Box {
        OutlinedTextField(value = text, onValueChange = {}, readOnly = true, label = { Text(label) },
            trailingIcon = { Icon(icon, null) }, shape = FieldShape, modifier = Modifier.fillMaxWidth())
        Box(Modifier.matchParentSize().clickable(remember { MutableInteractionSource() }, null) { onClick() })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateTimeField(label: String, value: Instant?, onChange: (Instant) -> Unit) {
    val zone = ZoneId.systemDefault()
    var step by remember { mutableStateOf(0) }       // 0 closed, 1 date, 2 time
    var date by remember { mutableStateOf<LocalDate?>(null) }
    val local = value?.atZone(zone)
    PickerBox(label, local?.format(dtFmt) ?: "", Icons.Default.Event) { step = 1 }

    if (step == 1) {
        val st = rememberDatePickerState(
            initialSelectedDateMillis = (local?.toLocalDate() ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(onDismissRequest = { step = 0 },
            confirmButton = { TextButton(onClick = {
                date = st.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                step = 2 }) { Text("Next") } },
            dismissButton = { TextButton(onClick = { step = 0 }) { Text("Cancel") } }) { DatePicker(st) }
    }
    if (step == 2) {
        val t = local?.toLocalTime() ?: LocalTime.now()
        val st = rememberTimePickerState(t.hour, t.minute, is24Hour = false)
        AlertDialog(onDismissRequest = { step = 0 },
            confirmButton = { TextButton(onClick = {
                val d = date ?: LocalDate.now()
                onChange(LocalDateTime.of(d, LocalTime.of(st.hour, st.minute)).atZone(zone).toInstant())
                step = 0 }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { step = 0 }) { Text("Cancel") } },
            text = { TimePicker(st) })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, value: LocalDate?, onChange: (LocalDate?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    PickerBox(label, value?.format(dFmt) ?: "", Icons.Default.CalendarMonth) { open = true }
    if (open) {
        val st = rememberDatePickerState(initialSelectedDateMillis =
            (value ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(onDismissRequest = { open = false },
            confirmButton = { TextButton(onClick = {
                onChange(st.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() })
                open = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { onChange(null); open = false }) { Text("Clear") } }) { DatePicker(st) }
    }
}

/** Drop-down with a search box; good for long lists such as batches. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> SelectField(
    label: String, options: List<T>, selected: T?, text: (T) -> String, onSelect: (T) -> Unit,
    emptyText: String = "Choose…", searchable: Boolean = options.size > 8,
) {
    var open by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it; if (it) q = "" }) {
        OutlinedTextField(
            value = if (open && searchable) q else selected?.let(text) ?: "",
            onValueChange = { q = it }, readOnly = !(open && searchable),
            label = { Text(label) }, placeholder = { Text(if (open && searchable) "Search" else emptyText) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
            singleLine = true, shape = FieldShape,
            modifier = Modifier.menuAnchor().fillMaxWidth())
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val shown = options.filter { q.isBlank() || text(it).contains(q, true) }.take(150)
            if (shown.isEmpty()) DropdownMenuItem(text = { Text("No matches", color = Muted) }, onClick = {}, enabled = false)
            shown.forEach { o -> DropdownMenuItem(text = { Text(text(o)) }, onClick = { onSelect(o); open = false }) }
        }
    }
}

@Composable
fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) }) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(label, modifier = Modifier.weight(1f))
    }
}

@Composable
fun RadioGroup(label: String, options: List<Pair<String, String>>, selected: String?, onSelect: (String) -> Unit) {
    Column {
        Text(label, color = Muted)
        options.forEach { (v, l) ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { onSelect(v) }) {
                RadioButton(selected = selected == v, onClick = { onSelect(v) }); Text(l)
            }
        }
    }
}

@Composable
fun PartsEditor(label: String, parts: List<Part>, onChange: (List<Part>) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = Muted)
        parts.forEachIndexed { i, p ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(p.name, { v -> onChange(parts.toMutableList().also { it[i] = p.copy(name = v) }) },
                    label = { Text("Part") }, singleLine = true, shape = FieldShape, modifier = Modifier.weight(1f))
                OutlinedTextField(p.qty, { v -> onChange(parts.toMutableList().also { it[i] = p.copy(qty = v) }) },
                    label = { Text("Qty") }, singleLine = true, shape = FieldShape, modifier = Modifier.width(84.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                IconButton(onClick = { onChange(parts.toMutableList().also { it.removeAt(i) }) }) { Icon(Icons.Default.Close, "Remove") }
            }
        }
        OutlinedButton(onClick = { onChange(parts + Part("", "")) }, shape = FieldShape) {
            Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("Add part")
        }
    }
}
