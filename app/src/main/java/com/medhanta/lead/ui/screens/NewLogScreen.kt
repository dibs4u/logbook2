package com.medhanta.lead.ui.screens

import com.medhanta.lead.data.putLogText
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.medhanta.lead.AppViewModel
import com.medhanta.lead.SavedLog
import com.medhanta.lead.ui.components.*
import com.medhanta.lead.ui.theme.Danger
import com.medhanta.lead.ui.theme.Muted
import com.medhanta.lead.ui.theme.Surface
import org.json.JSONObject
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewLogScreen(vm: AppViewModel, id: Long, onDone: () -> Unit, onBack: () -> Unit) {
    val eq = remember(id) { vm.selected?.takeIf { it.id == id } ?: vm.list.value.equipment.firstOrNull { it.id == id } }
    val options = remember(eq) { eq?.let { vm.recordableTypes(it.kind) } ?: emptyList() }
    val sub = rememberLogSubmitter()

    var type by remember(options) { mutableStateOf(options.firstOrNull()) }
    var typeMenu by remember { mutableStateOf(false) }
    val checklist = remember(type) { mutableStateMapOf<String, Boolean>().apply { type?.checklist?.forEach { put(it, false) } } }
    var remarks by remember { mutableStateOf("") }
    var cleaningType by remember(type) { mutableStateOf("batch_to_batch") }
    var result by remember(type) { mutableStateOf("Pass") }
    var nextDue by remember(type) { mutableStateOf("") }
    var certRef by remember(type) { mutableStateOf("") }
    var lateReason by remember { mutableStateOf("") }

    fun body(): JSONObject {
        val now = Instant.now().toString()
        val data = JSONObject().putLogText(remarks.trim())
        if (checklist.isNotEmpty()) {
            val cl = JSONObject(); checklist.forEach { (k, v) -> cl.put(k, v) }; data.put("checklist", cl)
        }
        when (type?.key) {
            "equipment_cleaning", "area_cleaning" -> data.put("cleaningType", cleaningType)
            "calibration" -> {
                data.put("result", result)
                if (nextDue.isNotBlank()) data.put("nextDue", nextDue.trim())
                if (certRef.isNotBlank()) data.put("certificateRef", certRef.trim())
            }
        }
        return JSONObject().put("activityStart", now).put("activityEnd", now)
            .put("logbookType", type?.key).put("data", data)
            .apply { if (lateReason.isNotBlank()) put("lateReason", lateReason.trim()) }
    }

    fun save() {
        val t = type ?: return
        sub.submit(id, body()) {
            vm.lastSaved = SavedLog(
                equipmentId = id, code = eq?.code ?: "", name = eq?.name ?: "", location = eq?.location ?: "",
                activity = t.label, text = remarks.trim(), savedAt = Instant.now(), needsVerification = t.alwaysVerified
            )
            onDone()
        }
    }

    Scaffold(
        containerColor = Surface,
        topBar = { BrandHeader(title = "New log · ${eq?.code ?: ""}", onBack = onBack) }
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ExposedDropdownMenuBox(expanded = typeMenu, onExpandedChange = { if (!sub.busy) typeMenu = it }) {
                OutlinedTextField(
                    value = type?.label ?: "No activities available", onValueChange = {}, readOnly = true,
                    label = { Text("Activity") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeMenu) },
                    modifier = Modifier.menuAnchor().fillMaxWidth(), shape = RoundedCornerShape(12.dp)
                )
                ExposedDropdownMenu(expanded = typeMenu, onDismissRequest = { typeMenu = false }) {
                    options.forEach { t -> DropdownMenuItem(text = { Text(t.label) }, onClick = { type = t; typeMenu = false }) }
                }
            }
            type?.sopRef?.let { Text("SOP $it", color = Muted) }

            if (type?.key == "equipment_cleaning" || type?.key == "area_cleaning") {
                Choice("Cleaning type",
                    listOf("batch_to_batch" to "Batch to batch", "product_change" to "Product changeover", "major" to "Major"),
                    cleaningType) { cleaningType = it }
            }
            if (type?.key == "calibration") {
                Choice("Result", listOf("Pass" to "Pass", "Fail" to "Fail"), result) { result = it }
                OutlinedTextField(nextDue, { nextDue = it }, label = { Text("Next due (YYYY-MM-DD)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                OutlinedTextField(certRef, { certRef = it }, label = { Text("Certificate ref") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
            }
            if (!type?.checklist.isNullOrEmpty()) {
                SectionCard {
                    Text("Checklist", fontWeight = FontWeight.SemiBold)
                    type!!.checklist.forEach { item ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Checkbox(checked = checklist[item] ?: false, onCheckedChange = { checklist[item] = it })
                            Text(item, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            OutlinedTextField(remarks, { remarks = it }, label = { Text("Remarks") },
                minLines = 3, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))

            if (sub.needsLateReason) {
                OutlinedTextField(lateReason, { lateReason = it }, label = { Text("Reason for late entry") },
                    minLines = 2, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
            }
            sub.error?.let { Text(it, color = Danger) }

            PrimaryButton(text = "Save log", enabled = type != null && remarks.isNotBlank(), loading = sub.busy) { save() }
            sub.status?.let { Text(it, color = Muted, modifier = Modifier.align(Alignment.CenterHorizontally)) }
            Spacer(Modifier.height(8.dp))
            SignerHost(sub)
        }
    }
}

@Composable
private fun Choice(label: String, options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Column {
        Text(label, color = Muted, modifier = Modifier.padding(bottom = 4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (value, text) ->
                FilterChip(selected = selected == value, onClick = { onSelect(value) }, label = { Text(text) })
            }
        }
    }
}
