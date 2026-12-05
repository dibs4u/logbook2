package com.medhanta.lead.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate

/*
 * Activity forms that mirror the Medhanta portal's "New entry" pop-ups.
 *
 * Each activity lists its fields in the portal's order. A field names one or more
 * candidate JSON keys; at run time the app asks our API (GET /activity-schema) which
 * keys the portal actually stores for that logbook type, learned from the logbook
 * database, and sends the value under the first candidate that is in use. Pick-list
 * values (failure category, result, source …) are matched the same way.
 */

enum class Kind { TEXT, AREA, SELECT, RADIO, CHECK, DATE, DATETIME, START, END, CHECKLIST,
    BATCH, ROOM, PERSON, PARTS, INFO, TYPED_TOGGLE, HIDDEN }

enum class EndMode { SAME, RANGE, OPEN, OPTIONAL }

class FormCtx(val values: Map<String, Any?>, val lookups: Lookups?)

data class Field(
    val id: String,
    val kind: Kind,
    val label: String,
    val keys: List<String> = listOf(id),
    val options: List<Pair<String, String>> = emptyList(),
    val required: Boolean = false,
    val default: Any? = null,
    val batchRole: String? = null,          // use | from | to
    val voice: Boolean = true,
    val showIf: ((FormCtx) -> Boolean)? = null,
)

data class ActivityDef(
    val id: String,
    val label: String,
    val typeKeys: List<String>,            // logbook types, first that applies to the equipment kind wins
    val end: EndMode,
    val fields: List<Field>,
)

// ---- shared field builders --------------------------------------------------
private fun remarks() = Field("remarks", Kind.AREA, "Remarks", listOf("remarks"))
private fun checklist() = Field("checklist", Kind.CHECKLIST, "Checklist", listOf("checklist"))
private fun at(label: String = "Date and time") = Field("start", Kind.START, label, emptyList())
private val failed: (FormCtx) -> Boolean = { true }
private val passFail = listOf("pass" to "Pass", "fail" to "Fail")

private fun maintenanceTail() = listOf(
    Field("workDone", Kind.AREA, "Work done", listOf("workDone")),
    Field("parts", Kind.PARTS, "Parts / spares used", listOf("parts", "partsUsed"),
        showIf = { it.values["partsNone"] != true }),
    Field("partsNone", Kind.CHECK, "No parts used", listOf("partsNone")),
    Field("toolsUsed", Kind.TEXT, "Tools, consumables or lubricants used", listOf("toolsUsed", "tools")),
    Field("doneBy", Kind.PERSON, "Done by", listOf("doneBy")),
    Field("deviationRef", Kind.TEXT, "Deviation reference", listOf("deviationRef")),
    Field("postRepairChecks", Kind.AREA, "Post-repair checks done (e.g. test run)", listOf("postRepairChecks")),
    Field("recalibrationNeeded", Kind.CHECK, "Re-calibration needed before use", listOf("recalibrationNeeded")),
)

val ACTIVITIES: List<ActivityDef> = listOf(
    ActivityDef("use", "Operation (use)", listOf("equipment_use"), EndMode.OPEN, listOf(
        Field("batchTyped", Kind.TYPED_TOGGLE, "Batch not in the list: type it by hand", listOf("batchTyped")),
        Field("batch", Kind.BATCH, "Batch", emptyList(), batchRole = "use", required = true),
        at("Start of use"),
        Field("stage", Kind.TEXT, "Stage", listOf("stage")),
        remarks(),
    )),
    ActivityDef("cleaning", "Cleaning", listOf("equipment_cleaning", "area_cleaning"), EndMode.RANGE, listOf(
        at("Start"),
        Field("end", Kind.END, "End", emptyList()),
        Field("cleaningType", Kind.SELECT, "Cleaning type", listOf("cleaningType"),
            listOf("batch_to_batch" to "Batch to batch", "product_change" to "Product change", "major" to "Major"),
            default = "batch_to_batch"),
        Field("agent", Kind.SELECT, "Cleaning / disinfecting agent", listOf("agent"),
            showIf = { it.lookups?.sterile == true }),
        Field("disinfectantLot", Kind.TEXT, "Disinfectant lot", listOf("disinfectantLot"),
            showIf = { it.lookups?.sterile == true }),
        Field("sporicidal", Kind.CHECK, "Sporicidal agent used", listOf("sporicidal"),
            showIf = { it.lookups?.sterile == true }),
        checklist(),
        remarks(),
    )),
    ActivityDef("change_over", "Change over", listOf("change_over"), EndMode.SAME, listOf(
        Field("batchTyped", Kind.TYPED_TOGGLE, "Batch not in the list: type it by hand", listOf("batchTyped")),
        Field("fromBatch", Kind.BATCH, "From batch", listOf("fromBatch"), batchRole = "from"),
        Field("toBatch", Kind.BATCH, "To batch", listOf("toBatch"), batchRole = "to", required = true),
        at(),
        checklist(),
        remarks(),
    )),
    ActivityDef("breakdown", "Breakdown", listOf("maintenance"), EndMode.OPTIONAL, listOf(
        Field("mType", Kind.HIDDEN, "Type", listOf("kind", "type", "maintenanceType"), default = "breakdown"),
        Field("occurredAt", Kind.DATETIME, "Breakdown occurred at", listOf("occurredAt"), required = true),
        Field("reportedBy", Kind.TEXT, "Reported by", listOf("reportedBy"), voice = false),
        Field("failureCategory", Kind.SELECT, "Failure category", listOf("failureCategory"),
            listOf("mechanical" to "Mechanical", "electrical" to "Electrical",
                "instrumentation" to "Instrumentation / control", "utility" to "Utility",
                "operator" to "Operator error", "other" to "Other"), required = true),
        Field("description", Kind.AREA, "Failure / symptom", listOf("description", "symptom"), required = true),
        at("Repair start"),
        Field("finished", Kind.CHECK, "Repair finished (untick to report an open breakdown)", emptyList(), default = true),
        Field("end", Kind.END, "Repair end", emptyList(), showIf = { it.values["finished"] == true }),
        Field("rootCause", Kind.AREA, "Root cause", listOf("rootCause")),
    ) + maintenanceTail()),
    ActivityDef("preventive", "Preventive maintenance", listOf("maintenance"), EndMode.RANGE, listOf(
        Field("mType", Kind.HIDDEN, "Type", listOf("kind", "type", "maintenanceType"), default = "preventive"),
        Field("description", Kind.AREA, "What happened / what is planned", listOf("description"), required = true),
        at("Start"),
        Field("end", Kind.END, "End", emptyList()),
    ) + maintenanceTail()),
    ActivityDef("calibration", "Calibration", listOf("calibration"), EndMode.SAME, listOf(
        at(),
        Field("result", Kind.SELECT, "Result", listOf("result"), passFail, default = "pass", required = true),
        Field("nextDue", Kind.DATE, "Next due", listOf("nextDue")),
        Field("certificateRef", Kind.TEXT, "Certificate / report reference", listOf("certificateRef")),
        remarks(),
        Field("comment", Kind.AREA, "Comment (needed if failed)", listOf("comment"), showIf = failed),
        Field("deviationRef", Kind.TEXT, "Deviation reference (needed if failed)", listOf("deviationRef"), showIf = failed),
    )),
    ActivityDef("requalification", "Requalification", listOf("requalification"), EndMode.SAME, listOf(
        at(),
        Field("source", Kind.RADIO, "Source", listOf("source"),
            listOf("equip" to "From a protocol in EQUIP", "manual" to "Written by hand (e.g. done by a vendor)"),
            default = "manual"),
        Field("equipNote", Kind.INFO, "EQUIP protocols can't be listed in the app yet. Choose \"Written by hand\", or record this one in the portal.",
            emptyList(), showIf = { isEquip(it.values["source"]) }),
        Field("protocolNumber", Kind.TEXT, "Protocol number", listOf("protocolNumber"), required = true),
        Field("reportRef", Kind.TEXT, "Report reference", listOf("reportRef")),
        Field("outcome", Kind.SELECT, "Outcome", listOf("outcome"), passFail, default = "pass"),
        remarks(),
        Field("comment", Kind.AREA, "Comment (needed if failed)", listOf("comment")),
        Field("deviationRef", Kind.TEXT, "Deviation reference (needed if failed)", listOf("deviationRef")),
    )),
    ActivityDef("general", "Others (general log)", listOf("general_log"), EndMode.SAME, listOf(
        at(),
        Field("notes", Kind.AREA, "Notes", listOf("notes", "remarks"), required = true),
    )),
    ActivityDef("room_move", "Move to another room", listOf("room_move"), EndMode.SAME, listOf(
        at(),
        Field("fromRoom", Kind.INFO, "From room", emptyList()),
        Field("toRoom", Kind.ROOM, "To room", listOf("toRoom", "room", "toRoomCode", "roomCode", "to"), required = true),
        Field("reason", Kind.AREA, "Why it is moved", listOf("reason", "why", "remarks"), required = true),
    )),
)

// ---- server-learned schema --------------------------------------------------
data class KeyInfo(val type: String?, val n: Int, val values: List<String>, val sample: Any?)
data class TypeSchema(val settings: JSONObject?, val keys: Map<String, KeyInfo>)

fun parseSchema(o: JSONObject): Map<String, TypeSchema> {
    val types = o.optJSONObject("types") ?: return emptyMap()
    return types.keys().asSequence().associateWith { t ->
        val ts = types.optJSONObject(t) ?: JSONObject()
        val keys = ts.optJSONObject("keys") ?: JSONObject()
        TypeSchema(
            settings = ts.optJSONObject("settings"),
            keys = keys.keys().asSequence().associateWith { k ->
                val ki = keys.optJSONObject(k) ?: JSONObject()
                KeyInfo(ki.optStringOrNull("type"), ki.optInt("n"), ki.optStringList("values"), ki.opt("sample"))
            }
        )
    }
}

// ---- pick-lists ---------------------------------------------------------------
data class Product(val id: Long, val code: String, val name: String) { val label get() = "$code · $name" }
data class BatchOpt(val batch: String, val productId: Long?, val productCode: String?, val productName: String?, val usedHere: Boolean)
data class Room(val id: Long, val code: String, val name: String) { val label get() = "$code · $name" }
data class Person(val id: Long, val name: String)
data class Part(val name: String, val qty: String)

data class Lookups(
    val sterile: Boolean,
    val roomCode: String?,
    val location: String?,
    val products: List<Product>,
    val batches: List<BatchOpt>,
    val rooms: List<Room>,
    val people: List<Person>,
) {
    companion object {
        fun from(o: JSONObject): Lookups {
            val eq = o.optJSONObject("equipment") ?: JSONObject()
            return Lookups(
                sterile = eq.optBoolean("sterile"),
                roomCode = eq.optStringOrNull("room_code"),
                location = eq.optStringOrNull("location"),
                products = (o.optJSONArray("products") ?: JSONArray()).objs()
                    .map { Product(it.optLong("id"), it.optString("code"), it.optString("name")) },
                batches = (o.optJSONArray("batches") ?: JSONArray()).objs().map {
                    BatchOpt(it.optString("batch"), if (it.isNull("product_id")) null else it.optLong("product_id"),
                        it.optStringOrNull("product_code"), it.optStringOrNull("product_name"), it.optBoolean("used_here"))
                },
                rooms = (o.optJSONArray("rooms") ?: JSONArray()).objs()
                    .map { Room(it.optLong("id"), it.optString("code"), it.optString("name")) },
                people = (o.optJSONArray("people") ?: JSONArray()).objs()
                    .map { Person(it.optLong("id"), it.optString("name")) },
            )
        }
    }
}

/** A batch field's value: a picked batch, or a typed one with a chosen product. */
data class BatchValue(val batch: String, val product: Product?)

// ---- resolving keys and values --------------------------------------------------
object Resolve {
    fun key(f: Field, s: TypeSchema?): String? =
        f.keys.firstOrNull { s?.keys?.containsKey(it) == true } ?: f.keys.firstOrNull()

    /** Map our option values to the spellings the portal stores; with no defaults, use what it stores. */
    fun options(f: Field, s: TypeSchema?): List<Pair<String, String>> {
        val k = key(f, s) ?: return f.options
        val seen = s?.keys?.get(k)?.values.orEmpty()
        if (f.options.isEmpty()) return seen.map { it to pretty(it) }
        if (seen.isEmpty()) return f.options
        return f.options.map { (v, l) -> (match(v, l, seen) ?: v) to l }
    }

    fun constant(f: Field, s: TypeSchema?): String {
        val v = f.default?.toString() ?: ""
        val k = key(f, s) ?: return v
        return match(v, v, s?.keys?.get(k)?.values.orEmpty()) ?: v
    }

    private fun match(v: String, l: String, seen: List<String>): String? =
        seen.firstOrNull { it.equals(v, true) || it.equals(l, true) }
            ?: seen.firstOrNull { it.contains(v, true) || v.contains(it, true) }

    fun pretty(s: String) = s.replace('_', ' ').replaceFirstChar { it.uppercase() }

    private fun typeOf(k: String, s: TypeSchema?) = s?.keys?.get(k)?.type

    fun person(p: Person, k: String, s: TypeSchema?): Any = when (typeOf(k, s)) {
        "number" -> p.id
        "object" -> JSONObject().put("id", p.id).put("name", p.name)
        else -> p.name
    }

    fun product(p: Product, k: String, s: TypeSchema?): Any = when (typeOf(k, s)) {
        "number" -> p.id
        "object" -> JSONObject().put("id", p.id).put("code", p.code).put("name", p.name)
        else -> p.code
    }

    fun room(r: Room, k: String, s: TypeSchema?): Any = when (typeOf(k, s)) {
        "number" -> r.id
        "object" -> JSONObject().put("id", r.id).put("code", r.code).put("name", r.name)
        else -> r.code
    }

    /** Parts in the shape the portal stores (learned from a sample), else [{name, qty}]. */
    fun parts(list: List<Part>, k: String, s: TypeSchema?): JSONArray {
        val sample = s?.keys?.get(k)?.sample as? JSONArray
        val first = sample?.opt(0)
        val arr = JSONArray()
        if (first is String) {
            list.forEach { arr.put(if (it.qty.isBlank()) it.name else "${it.name} × ${it.qty}") }
            return arr
        }
        var nameKey = "name"; var qtyKey = "qty"
        if (first is JSONObject) {
            val ks = first.keys().asSequence().toList()
            ks.firstOrNull { first.opt(it) is String }?.let { nameKey = it }
            ks.firstOrNull { first.opt(it) is Number }?.let { qtyKey = it }
                ?: ks.firstOrNull { it.contains("q", true) && it != nameKey }?.let { qtyKey = it }
        }
        val qtyIsNumber = (first as? JSONObject)?.opt(qtyKey) is Number || first == null
        list.forEach {
            val o = JSONObject().put(nameKey, it.name)
            if (it.qty.isNotBlank()) o.put(qtyKey, if (qtyIsNumber) (it.qty.toDoubleOrNull() ?: it.qty) else it.qty)
            arr.put(o)
        }
        return arr
    }
}

/** Builds the POST body for /api/equipment/{id}/entries from the form values. */
fun buildEntryBody(
    a: ActivityDef, typeKey: String, values: Map<String, Any?>, s: TypeSchema?,
    checklist: Map<String, Boolean>, lateReason: String, delayReason: String,
): JSONObject {
    val data = JSONObject()
    val top = JSONObject().put("logbookType", typeKey)
    val start = (values["start"] as? Instant) ?: Instant.now()
    top.put("activityStart", start.toString())
    when (a.end) {
        EndMode.SAME -> top.put("activityEnd", start.toString())
        EndMode.RANGE -> top.put("activityEnd", ((values["end"] as? Instant) ?: start).toString())
        EndMode.OPEN -> {}
        EndMode.OPTIONAL -> if (values["finished"] == true) top.put("activityEnd", ((values["end"] as? Instant) ?: start).toString())
    }
    val typed = values["batchTyped"] == true

    for (f in a.fields) {
        val k = Resolve.key(f, s)
        val v = values[f.id]
        when (f.kind) {
            Kind.TEXT, Kind.AREA ->
                (v as? String)?.trim()?.takeIf { it.isNotEmpty() }?.let { if (k != null) data.put(k, it) }
            Kind.SELECT, Kind.RADIO -> (v as? String)?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
                val i = f.options.indexOfFirst { it.first == raw }
                val out = if (i >= 0) Resolve.options(f, s).getOrNull(i)?.first ?: raw else raw
                if (k != null) data.put(k, out)
            }
            Kind.CHECK -> if (k != null) data.put(k, v == true)
            Kind.TYPED_TOGGLE -> if (typed && k != null) data.put(k, true)
            Kind.DATE -> (v as? LocalDate)?.let { if (k != null) data.put(k, it.toString()) }
            Kind.DATETIME -> (v as? Instant)?.let { if (k != null) data.put(k, it.toString()) }
            Kind.HIDDEN -> if (k != null) data.put(k, Resolve.constant(f, s))
            Kind.CHECKLIST -> if (checklist.isNotEmpty()) {
                val o = JSONObject(); checklist.forEach { (lbl, b) -> o.put(lbl, b) }; data.put("checklist", o)
            }
            Kind.PERSON -> (v as? Person)?.let { if (k != null) data.put(k, Resolve.person(it, k, s)) }
            Kind.ROOM -> (v as? Room)?.let { if (k != null) data.put(k, Resolve.room(it, k, s)) }
            Kind.PARTS -> if (k != null && values["partsNone"] != true) {
                @Suppress("UNCHECKED_CAST")
                val parts = (v as? List<Part>).orEmpty().filter { it.name.isNotBlank() }
                if (parts.isNotEmpty()) data.put(k, Resolve.parts(parts, k, s))
            }
            Kind.BATCH -> (v as? BatchValue)?.takeIf { it.batch.isNotBlank() }?.let { b ->
                when (f.batchRole) {
                    "use" -> {
                        top.put("batch", b.batch.trim())
                        b.product?.let { top.put("productId", it.id) }
                    }
                    else -> {
                        if (k != null) data.put(k, b.batch.trim())
                        val pk = if (f.batchRole == "from") "fromProduct" else "toProduct"
                        b.product?.let { data.put(pk, Resolve.product(it, pk, s)) }
                    }
                }
            }
            Kind.START, Kind.END, Kind.INFO -> {}
        }
    }
    if (delayReason.isNotBlank()) data.put("delayReason", delayReason.trim())
    top.put("data", data)
    if (lateReason.isNotBlank()) top.put("lateReason", lateReason.trim())
    return top
}

/** The free text to show on the "Log saved" page. */
fun summaryText(values: Map<String, Any?>): String =
    listOf("notes", "remarks", "description", "workDone", "reason")
        .firstNotNullOfOrNull { (values[it] as? String)?.trim()?.takeIf { s -> s.isNotEmpty() } } ?: ""

/** True when the requalification source is "from a protocol in EQUIP". */
fun isEquip(v: Any?): Boolean = (v as? String)?.let { it.contains("equip", true) || it.contains("protocol", true) } == true
