package com.medhanta.lead.ui.screens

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
import com.medhanta.lead.data.LogbookType
import com.medhanta.lead.data.Repo
import com.medhanta.lead.net.ApiException
import com.medhanta.lead.ui.components.*
import com.medhanta.lead.ui.theme.Danger
import com.medhanta.lead.ui.theme.Muted
import com.medhanta.lead.ui.theme.Surface
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewLogScreen(vm: AppViewModel, id: Long, onDone: () -> Unit, onBack: () -> Unit) {
    val eq = remember(id) { vm.selected?.takeIf { it.id == id } ?: vm.list.value.equipment.firstOrNull { it.id == id } }
    val scope = rememberCoroutineScope()

    val options = remember(eq) { eq?.let { vm.recordableTypes(it.kind) } ?: emptyList() }
    val voiceText = remember { vm.pendingVoiceText.also { vm.pendingVoiceText = null } }

    var type by remember {
        mutableStateOf(
            if (voiceText != null) options.firstOrNull { it.key == "general_log" } ?: options.firstOrNull()
            else options.firstOrNull()
        )
    }
    var typeMenu by remember { mutableStateOf(false) }

    // form state
    val checklist = remember(type) { mutableStateMapOf<String, Boolean>().apply { type?.checklist?.forEach { put(it, false) } } }
    var remarks by remember { mutableStateOf(voiceText ?: "") }
    var cleaningType by remember(type) { mutableStateOf("batch_to_batch") }
    var result by remember(type) { mutableStateOf("Pass") }
    var nextDue by remember(type) { mutableStateOf("") }
    var certRef by remember(type) { mutableStateOf("") }
    var lateReason by remember { mutableStateOf("") }
    var needLateReason by remember { mutableStateOf(false) }

    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showSign by remember { mutableStateOf(false) }

    fun buildBody(forCheck: Boolean): JSONObject {
        val now = Instant.now().toString()
        val data = JSONObject()
        data.put("remarks", remarks)
        if (checklist.isNotEmpty()) {
            val cl = JSONObject(); checklist.forEach { (k, v) -> cl.put(k, v) }; data.put("checklist", cl)
        }
        when (type?.key) {
            "equipment_cleaning", "area_cleaning" -> data.put("cleaningType", cleaningType)
            "calibration" -> { data.put("result", result); if (nextDue.isNotBlank()) data.put("nextDue", nextDue); if (certRef.isNotBlank()) data.put("certificateRef", certRef) }
        }
        return JSONObject().apply {
            put("activityStart", now)
            put("activityEnd", now)
            put("logbookType", type?.key)
            put("data", data)
            if (lateReason.isNotBlank()) put("lateReason", lateReason)
            if (forCheck) put("check", true)
        }
    }

    suspend fun validateThenSign() {
        error = null; busy = true
        try {
            Repo.submitEntry(id, buildBody(true))
            busy = false; showSign = true
        } catch (e: ApiException) {
            busy = false
            if (e.message?.contains("late", true) == true) { needLateReason = true; error = "This entry is backdated — add a reason." }
            else error = e.message
        } catch (e: Exception) { busy = false; error = e.message }
    }

    fun commit(proof: String) {
        scope.launch {
            busy = true; error = null
            try {
                val body = buildBody(false).put("signature", JSONObject().put("proof", proof))
                Repo.submitEntry(id, body)
                busy = false; onDone()
            } catch (e: Exception) { busy = false; error = e.message }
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
            // activity picker
            ExposedDropdownMenuBox(expanded = typeMenu, onExpandedChange = { typeMenu = it }) {
                OutlinedTextField(
                    value = type?.label ?: "Choose activity", onValueChange = {}, readOnly = true,
                    label = { Text("Activity") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeMenu) },
                    modifier = Modifier.menuAnchor().fillMaxWidth(), shape = RoundedCornerShape(12.dp)
                )
                ExposedDropdownMenu(expanded = typeMenu, onDismissRequest = { typeMenu = false }) {
                    options.forEach { t ->
                        DropdownMenuItem(text = { Text(t.label) }, onClick = { type = t; typeMenu = false })
                    }
                }
            }
            type?.sopRef?.let { Text("SOP $it", color = Muted) }

            // cleaning type
            if (type?.key == "equipment_cleaning" || type?.key == "area_cleaning") {
                LabeledChoice("Cleaning type",
                    listOf("batch_to_batch" to "Batch to batch", "product_change" to "Product changeover", "major" to "Major"),
                    cleaningType) { cleaningType = it }
            }
            // calibration fields
            if (type?.key == "calibration") {
                LabeledChoice("Result", listOf("Pass" to "Pass", "Fail" to "Fail"), result) { result = it }
                OutlinedTextField(nextDue, { nextDue = it }, label = { Text("Next due (YYYY-MM-DD)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                OutlinedTextField(certRef, { certRef = it }, label = { Text("Certificate ref") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
            }

            // checklist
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

            OutlinedTextField(
                remarks, { remarks = it }, label = { Text("Remarks") },
                minLines = 3, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)
            )
            if (needLateReason) {
                OutlinedTextField(lateReason, { lateReason = it }, label = { Text("Reason for late entry") },
                    minLines = 2, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
            }

            error?.let { Text(it, color = Danger) }
            type?.let {
                if (it.alwaysVerified) Text("This entry will need a second-person verification in the portal.", color = Muted)
            }

            PrimaryButton(
                text = "Sign and save",
                enabled = type != null && remarks.isNotBlank(),
                loading = busy
            ) { scope.launch { validateThenSign() } }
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
private fun LabeledChoice(label: String, options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Column {
        Text(label, color = Muted, modifier = Modifier.padding(bottom = 4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (value, text) ->
                FilterChip(selected = selected == value, onClick = { onSelect(value) }, label = { Text(text) })
            }
        }
    }
}
