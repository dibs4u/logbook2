package com.medhanta.lead.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medhanta.lead.AppViewModel
import com.medhanta.lead.data.Entry
import com.medhanta.lead.data.Equipment
import com.medhanta.lead.data.Repo
import com.medhanta.lead.data.Status
import com.medhanta.lead.ui.components.*
import com.medhanta.lead.ui.theme.*

@Composable
fun DetailScreen(vm: AppViewModel, id: Long, onNewLog: () -> Unit, onVoice: () -> Unit, onBack: () -> Unit) {
    val eq = remember(id, vm.list.value.equipment) {
        vm.selected?.takeIf { it.id == id } ?: vm.list.value.equipment.firstOrNull { it.id == id }
    }
    var status by remember { mutableStateOf<Status?>(null) }
    var entries by remember { mutableStateOf<List<Entry>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(id) {
        try {
            status = Repo.status(id)
            entries = Repo.entries(id).sortedByDescending { it.activityStart }
        } catch (e: Exception) { error = e.message }
    }

    Scaffold(
        containerColor = Surface,
        topBar = { BrandHeader(title = eq?.code ?: "Equipment", onBack = onBack) },
        bottomBar = {
            Surface(shadowElevation = 8.dp) {
                Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onVoice, modifier = Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(14.dp)) {
                        Icon(Icons.Default.Mic, null); Spacer(Modifier.width(8.dp)); Text("Voice log")
                    }
                    Button(onClick = onNewLog, modifier = Modifier.weight(1f).height(50.dp), shape = RoundedCornerShape(14.dp)) {
                        Icon(Icons.AutoMirrored.Filled.NoteAdd, null); Spacer(Modifier.width(8.dp)); Text("New log")
                    }
                }
            }
        }
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (eq != null) {
                Text(eq.name, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Text("${eq.location} · ${prettify(eq.kind)}", color = Muted)
            }
            when {
                error != null -> Text(error!!, color = Danger)
                status == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                else -> StatusCards(status!!)
            }

            Text("Recent log entries", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
            when {
                entries == null && error == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                entries.isNullOrEmpty() -> Text("No entries yet.", color = Muted)
                else -> entries!!.take(25).forEach { EntryRow(it, vm) }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun StatusCards(s: Status) {
    val (label, tone) = toneForState(s.state, s.fitForUse)
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Status", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            StatusChip(label, tone)
        }
        if (s.blockers.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            s.blockers.forEach { Text("• $it", color = Danger, fontSize = 13.sp) }
        }
        if (s.warnings.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            s.warnings.forEach { Text("• $it", color = Warn, fontSize = 13.sp) }
        }
        Spacer(Modifier.height(10.dp))
        s.calibrationDue?.let { KeyVal("Calibration due", it) }
        s.cleanUntil?.let { KeyVal("Clean until", it.take(10)) }
        s.qualification?.let { KeyVal("Qualification", it) }
        s.dues.forEach { d ->
            KeyVal(prettify(d.kind) + (if (d.overdue) " (overdue)" else ""), (d.due ?: "") + "  " + (d.frequency ?: ""))
        }
    }
}

@Composable
private fun KeyVal(k: String, v: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(k, color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(v, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun EntryRow(e: Entry, vm: AppViewModel) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(vm.typeFor(e.logbookType)?.label ?: prettify(e.logbookType),
                fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (e.awaitingVerification) StatusChip("Awaiting verification", Tone.WARN)
            else if (e.signed.contains("verified")) StatusChip("Verified", Tone.OK)
            else StatusChip(prettify(e.change), Tone.INFO)
        }
        Spacer(Modifier.height(4.dp))
        e.remarks?.let { Text(it, fontSize = 13.sp) }
        Spacer(Modifier.height(4.dp))
        Text("${e.enteredBy} · ${e.activityStart.replace('T', ' ').take(16)}", color = Muted, fontSize = 12.sp)
    }
}
