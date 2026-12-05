package com.medhanta.lead.data

import org.json.JSONArray
import org.json.JSONObject

data class Me(val id: Long, val username: String, val fullName: String, val permissions: List<String>)

data class Equipment(
    val id: Long,
    val code: String,
    val name: String,
    val kind: String,
    val location: String,
    val room: String?,
    val qrUrl: String?,
    val needsCalibration: Boolean,
    val active: Boolean,
    val group: String?,
) {
    companion object {
        fun from(o: JSONObject) = Equipment(
            id = o.optLong("id"),
            code = o.optString("code"),
            name = o.optString("name"),
            kind = o.optString("kind"),
            location = o.optString("location"),
            room = o.optStringOrNull("room"),
            qrUrl = o.optStringOrNull("qrUrl"),
            needsCalibration = o.optBoolean("needsCalibration"),
            active = o.optBoolean("active", true),
            group = o.optStringOrNull("group"),
        )
    }
}

data class Due(val kind: String, val due: String?, val frequency: String?, val overdue: Boolean, val soon: Boolean)

data class Status(
    val equipmentId: Long,
    val state: String,
    val blockers: List<String>,
    val warnings: List<String>,
    val cleanUntil: String?,
    val calibrationDue: String?,
    val qualification: String?,
    val room: String?,
    val dues: List<Due>,
    val deadlineOverdue: Boolean,
) {
    val fitForUse: Boolean get() = blockers.isEmpty()
    companion object {
        fun from(o: JSONObject) = Status(
            equipmentId = o.optLong("equipmentId"),
            state = o.optString("state"),
            blockers = o.optStringList("blockers"),
            warnings = o.optStringList("warnings"),
            cleanUntil = o.optStringOrNull("cleanUntil"),
            calibrationDue = o.optStringOrNull("calibrationDue"),
            qualification = o.optStringOrNull("qualification"),
            room = o.optStringOrNull("room"),
            dues = (o.optJSONArray("dues") ?: JSONArray()).objs().map {
                Due(it.optString("kind"), it.optStringOrNull("due"), it.optStringOrNull("frequency"),
                    it.optBoolean("overdue"), it.optBoolean("soon"))
            },
            deadlineOverdue = o.optJSONObject("deadline")?.optBoolean("overdue") ?: false,
        )
    }
}

data class PressurePoint(val name: String, val min: Double?, val max: Double?, val unit: String?)

data class LogbookType(
    val key: String,
    val label: String,
    val appliesTo: List<String>,
    val alwaysVerified: Boolean,
    val mayRecord: Boolean,
    val sopRef: String?,
    val checklist: List<String>,
    val pressurePoints: List<PressurePoint>,
) {
    companion object {
        fun from(o: JSONObject): LogbookType {
            val versions = o.optJSONArray("versions") ?: JSONArray()
            val latest = if (versions.length() > 0) versions.optJSONObject(versions.length() - 1) else null
            val settings = latest?.optJSONObject("settings")
            return LogbookType(
                key = o.optString("key"),
                label = o.optString("label"),
                appliesTo = o.optStringList("appliesTo"),
                alwaysVerified = o.optBoolean("alwaysVerified"),
                mayRecord = o.optBoolean("mayRecord"),
                sopRef = settings?.optStringOrNull("sopRef"),
                checklist = settings?.optStringList("checklist") ?: emptyList(),
                pressurePoints = (settings?.optJSONArray("pressurePoints") ?: JSONArray()).objs().map {
                    PressurePoint(it.optString("name"), it.optDoubleOrNull("min"), it.optDoubleOrNull("max"), it.optStringOrNull("unit"))
                },
            )
        }
    }
}

data class Entry(
    val entryId: Long,
    val version: Int,
    val logbookType: String,
    val change: String,
    val activityStart: String,
    val activityEnd: String?,
    val productCode: String?,
    val batch: String?,
    val data: JSONObject,
    val enteredBy: String,
    val enteredAt: String,
    val late: Boolean,
    val signed: List<String>,
    val awaitingVerification: Boolean,
) {
    val remarks: String? get() = TEXT_KEYS.firstNotNullOfOrNull { data.optStringOrNull(it) }
    companion object {
        fun from(o: JSONObject) = Entry(
            entryId = o.optLong("entryId"),
            version = o.optInt("version"),
            logbookType = o.optString("logbookType"),
            change = o.optString("change"),
            activityStart = o.optString("activityStart"),
            activityEnd = o.optStringOrNull("activityEnd"),
            productCode = o.optStringOrNull("productCode") ?: o.optStringOrNull("product"),
            batch = o.optStringOrNull("batch"),
            data = o.optJSONObject("data") ?: JSONObject(),
            enteredBy = o.optString("enteredBy"),
            enteredAt = o.optString("enteredAt"),
            late = o.optBoolean("late"),
            signed = (o.optJSONArray("signatures") ?: JSONArray()).objs().map { it.optString("meaning") },
            awaitingVerification = o.optBoolean("awaitingVerification"),
        )
    }
}

// ---- small JSON helpers -----------------------------------------------------
fun JSONObject.optStringOrNull(k: String): String? =
    if (isNull(k) || !has(k)) null else optString(k).ifBlank { null }
fun JSONObject.optDoubleOrNull(k: String): Double? = if (isNull(k) || !has(k)) null else optDouble(k)
fun JSONObject.optStringList(k: String): List<String> {
    val a = optJSONArray(k) ?: return emptyList()
    return (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() }
}
fun JSONArray.objs(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }


/** Free-text keys used by the portal's different log forms. The portal keeps only the
 *  keys its form for that log type knows, so the text is sent under each of them. */
val TEXT_KEYS = listOf("remarks", "comment", "notes", "description", "workDone")

fun org.json.JSONObject.putLogText(text: String): org.json.JSONObject {
    TEXT_KEYS.forEach { put(it, text) }
    return this
}
