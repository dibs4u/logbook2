package com.medhanta.lead.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medhanta.lead.AppViewModel
import com.medhanta.lead.SavedLog
import com.medhanta.lead.data.*
import com.medhanta.lead.ui.components.*
import com.medhanta.lead.ui.theme.Danger
import com.medhanta.lead.ui.theme.Muted
import com.medhanta.lead.ui.theme.Surface
import java.time.Instant
import java.time.LocalDate

/**
 * New log entry: choose the activity first (same list as the portal), then fill the
 * fields that activity needs. Every text box has a mic button for voice input.
 */
@Composable
fun LogFormScreen(vm: AppViewModel, id: Long, onDone: () -> Unit, onBack: () -> Unit) {
    val eq = remember(id) { vm.selected?.takeIf { it.id == id } ?: vm.list.value.equipment.firstOrNull { it.id == id } }
    val sub = rememberLogSubmitter()

    var schema by remember { mutableStateOf(vm.schema) }
    var lookups by remember { mutableStateOf<Lookups?>(null) }
    var loading by remember { mutableStateOf(true) }
    var loadWarning by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(id) {
        try {
            if (schema == null) { schema = Repo.activitySchema(); vm.schema = schema }
        } catch (e: Exception) { loadWarning = "Field list from the server is unavailable (${e.message}). Using defaults." }
        try { lookups = Repo.lookups(id) } catch (e: Exception) {
            loadWarning = (loadWarning?.let { "$it\n" } ?: "") + "Batch, room and people lists are unavailable (${e.message})."
        }
        loading = false
    }

    // Activities the portal allows for this equipment kind and user.
    val activities = remember(eq, vm.types) {
        val kind = eq?.kind ?: ""
        ACTIVITIES.mapNotNull { a ->
            val t = a.typeKeys.firstOrNull { k ->
                val lt = vm.typeFor(k)
                lt == null || (lt.mayRecord && (lt.appliesTo.isEmpty() || kind in lt.appliesTo))
            } ?: return@mapNotNull null
            a to t
        }
    }

    var chosen by remember { mutableStateOf<Pair<ActivityDef, String>?>(null) }
    val values = remember { mutableStateMapOf<String, Any?>() }
    val checklist = remember { mutableStateMapOf<String, Boolean>() }
    var lateReason by remember { mutableStateOf("") }
    var delayReason by remember { mutableStateOf("") }
    var missing by remember { mutableStateOf<String?>(null) }

    fun choose(p: Pair<ActivityDef, String>) {
        chosen = p; values.clear(); checklist.clear(); missing = null; sub.error = null
        val now = Instant.now()
        p.first.fields.forEach { f ->
            when (f.kind) {
                Kind.START, Kind.END, Kind.DATETIME -> values[f.id] = now
                Kind.TEXT -> if (f.id == "reportedBy") values[f.id] = vm.me?.fullName ?: ""
                Kind.PARTS -> values[f.id] = emptyList<Part>()
                else -> f.default?.let { values[f.id] = it }
            }
        }
        vm.typeFor(p.second)?.checklist?.forEach { checklist[it] = false }
    }

    val ctx = FormCtx(values, lookups)
    val ts = chosen?.let { schema?.get(it.second) }

    fun validate(): Boolean {
        val a = chosen?.first ?: return false
        val miss = a.fields.filter { f -> f.required && (f.showIf?.invoke(ctx) ?: true) }.filter { f ->
            when (val v = values[f.id]) {
                null -> true
                is String -> v.isBlank()
                is BatchValue -> v.batch.isBlank()
                else -> false
            }
        }.map { it.label }
        if (a.id == "requalification" && isEquip(values["source"])) {
            missing = "Choose \"Written by hand\" to record a requalification in the app."; return false
        }
        missing = if (miss.isEmpty()) null else "Please fill in: " + miss.joinToString(", ")
        return miss.isEmpty()
    }

    fun save() {
        val (a, typeKey) = chosen ?: return
        if (!validate()) return
        val body = buildEntryBody(a, typeKey, values.toMap(), ts, checklist.toMap(), lateReason, delayReason)
        val lt = vm.typeFor(typeKey)
        sub.submit(id, body) {
            vm.lastSaved = SavedLog(
                equipmentId = id, code = eq?.code ?: "", name = eq?.name ?: "", location = eq?.location ?: "",
                activity = a.label, text = summaryText(values.toMap()), savedAt = Instant.now(),
                needsVerification = lt?.alwaysVerified ?: false,
            )
            onDone()
        }
    }

    Scaffold(containerColor = Surface, topBar = { BrandHeader(title = "New log entry · ${eq?.code ?: ""}", onBack = onBack) }) { pad ->
        if (loading) { Box(Modifier.padding(pad)) { LoadingBox("Loading activity forms…") }; return@Scaffold }
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            eq?.let { Text(it.name, fontWeight = FontWeight.SemiBold, fontSize = 17.sp) }
            loadWarning?.let { Text(it, color = Muted, fontSize = 12.sp) }

            SelectField(
                label = "Activity", options = activities, selected = chosen,
                text = { it.first.label }, onSelect = { choose(it) },
                emptyText = "Choose the activity…", searchable = false,
            )
            if (activities.isEmpty()) Text("You can't record any activity for this equipment.", color = Danger)

            val current = chosen
            AnimatedVisibility(visible = current != null) {
                if (current != null) {
                    SectionCard {
                        val lt = vm.typeFor(current.second)
                        Text("New: ${current.first.label} · ${eq?.code ?: ""}", fontWeight = FontWeight.SemiBold)
                        lt?.sopRef?.let { Text("SOP $it", color = Muted, fontSize = 13.sp) }
                        Spacer(Modifier.height(4.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            current.first.fields.forEach { f ->
                                if (f.showIf?.invoke(ctx) == false) return@forEach
                                FieldView(f, values, checklist, lookups, ts, typed = values["batchTyped"] == true)
                            }
                            if (sub.needsDelayReason) VoiceTextField(delayReason, { delayReason = it }, "Reason for delay", multiline = true)
                            if (sub.needsLateReason) VoiceTextField(lateReason, { lateReason = it }, "Reason for late entry", multiline = true)
                        }
                    }
                }
            }

            missing?.let { Text(it, color = Danger) }
            sub.error?.let { Text(it, color = Danger) }
            if (current != null) {
                PrimaryButton(text = "Sign and save", loading = sub.busy) { save() }
                Text("Your electronic signature is applied in the background with your Medhanta login.",
                    color = Muted, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
            }
            sub.status?.let { Text(it, color = Muted, modifier = Modifier.align(Alignment.CenterHorizontally)) }
            Spacer(Modifier.height(8.dp))
            SignerHost(sub)
        }
    }
}

@Composable
private fun FieldView(
    f: Field, values: MutableMap<String, Any?>, checklist: MutableMap<String, Boolean>,
    lookups: Lookups?, ts: TypeSchema?, typed: Boolean,
) {
    val label = if (f.required) "${f.label} *" else f.label
    when (f.kind) {
        Kind.TEXT -> VoiceTextField((values[f.id] as? String) ?: "", { values[f.id] = it }, label, voice = f.voice)
        Kind.AREA -> VoiceTextField((values[f.id] as? String) ?: "", { values[f.id] = it }, label, multiline = true, voice = f.voice)
        Kind.SELECT -> {
            val opts = Resolve.options(f, ts)
            if (opts.isEmpty()) VoiceTextField((values[f.id] as? String) ?: "", { values[f.id] = it }, label)
            else {
                val raw = values[f.id] as? String
                val i = f.options.indexOfFirst { it.first == raw }
                val sel = if (i >= 0) opts.getOrNull(i) else opts.firstOrNull { it.first == raw }
                SelectField(label, opts, sel, { it.second }, { o ->
                    val j = opts.indexOf(o)
                    values[f.id] = f.options.getOrNull(j)?.first ?: o.first
                })
            }
        }
        Kind.RADIO -> {
            val opts = Resolve.options(f, ts)
            val raw = values[f.id] as? String
            val i = f.options.indexOfFirst { it.first == raw }
            val sel = if (i >= 0) opts.getOrNull(i)?.first else raw
            RadioGroup(label, opts, sel) { v ->
                val j = opts.indexOfFirst { it.first == v }
                values[f.id] = f.options.getOrNull(j)?.first ?: v
            }
        }
        Kind.CHECK -> CheckRow(f.label, values[f.id] == true) { values[f.id] = it }
        Kind.TYPED_TOGGLE -> CheckRow(f.label, values[f.id] == true) { values[f.id] = it; values.remove("batch"); values.remove("fromBatch"); values.remove("toBatch") }
        Kind.DATE -> DateField(label, values[f.id] as? LocalDate) { values[f.id] = it }
        Kind.DATETIME, Kind.START, Kind.END -> DateTimeField(label, values[f.id] as? Instant) { values[f.id] = it }
        Kind.CHECKLIST -> if (checklist.isNotEmpty()) {
            Column {
                Text("Checklist", color = Muted)
                checklist.keys.toList().forEach { item -> CheckRow(item, checklist[item] == true) { checklist[item] = it } }
            }
        }
        Kind.PERSON -> SelectField(label, lookups?.people.orEmpty(), values[f.id] as? Person, { it.name }, { values[f.id] = it })
        Kind.ROOM -> SelectField(label, lookups?.rooms.orEmpty(), values[f.id] as? Room, { it.label }, { values[f.id] = it },
            emptyText = "Choose the room…")
        Kind.PARTS -> {
            @Suppress("UNCHECKED_CAST")
            PartsEditor(f.label, (values[f.id] as? List<Part>).orEmpty()) { values[f.id] = it }
        }
        Kind.INFO -> when (f.id) {
            "fromRoom" -> Text("From room: ${lookups?.roomCode ?: lookups?.location ?: "no room"}", fontWeight = FontWeight.Medium)
            else -> Text(f.label, color = Muted, fontSize = 13.sp)
        }
        Kind.HIDDEN -> {}
        Kind.BATCH -> BatchField(f, label, values, lookups, typed)
    }
}

@Composable
private fun BatchField(f: Field, label: String, values: MutableMap<String, Any?>, lookups: Lookups?, typed: Boolean) {
    val cur = values[f.id] as? BatchValue
    if (typed) {
        VoiceTextField(cur?.batch ?: "", { values[f.id] = BatchValue(it, cur?.product) }, "$label (typed by hand)", voice = false)
        SelectField("Product", lookups?.products.orEmpty(), cur?.product, { it.label },
            { values[f.id] = BatchValue(cur?.batch ?: "", it) }, emptyText = "Choose the product…")
        return
    }
    val all = lookups?.batches.orEmpty()
    val opts = if (f.batchRole == "from") all.filter { it.usedHere } else all
    if (f.batchRole == "from" && opts.isEmpty()) {
        Text("$label: no batch has used this item in the batch records", color = Muted, fontSize = 13.sp)
        return
    }
    SelectField(label, opts, opts.firstOrNull { it.batch == cur?.batch },
        { b -> b.batch + (b.productCode?.let { " · $it" } ?: "") },
        { b -> values[f.id] = BatchValue(b.batch, b.productId?.let { pid ->
            lookups?.products?.firstOrNull { it.id == pid } ?: Product(pid, b.productCode ?: "", b.productName ?: "") }) },
        emptyText = "Choose the batch…")
    if (f.batchRole == "use") Text("Product: ${cur?.product?.label ?: "—"}", color = Muted, fontSize = 13.sp)
}
