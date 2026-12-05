package com.medhanta.lead.data

import com.medhanta.lead.net.Config
import com.medhanta.lead.net.Net
import org.json.JSONArray
import org.json.JSONObject

/** All data access. Reads + writes go to Medhanta; voice + token login go to our backend. */
object Repo {

    /** Sign in to our API; stores the JWT (used for the voice endpoint). Throws on bad credentials. */
    suspend fun loginBackend(user: String, pass: String): Me {
        val body = JSONObject().put("login", user).put("password", pass).toString()
        val o = JSONObject(Net.backendPost("/login", body))
        Net.jwt = o.optString("token")
        val emp = o.optJSONObject("employee") ?: JSONObject()
        return Me(
            id = emp.optLong("id"),
            username = emp.optString("login"),
            fullName = emp.optString("name"),
            permissions = o.optStringList("permissions"),
        )
    }

    suspend fun me(): Me? {
        val o = JSONObject(Net.get(Config.MEDHANTA, "/api/session"))
        val m = o.optJSONObject("me") ?: return null
        return Me(
            id = m.optLong("id"),
            username = m.optString("username"),
            fullName = m.optString("fullName"),
            permissions = m.optStringList("permissions"),
        )
    }

    suspend fun equipment(): List<Equipment> =
        JSONArray(Net.get(Config.MEDHANTA, "/api/equipment")).objs().map { Equipment.from(it) }

    suspend fun statuses(): Map<Long, Status> =
        JSONArray(Net.get(Config.MEDHANTA, "/api/equipment/status")).objs()
            .map { Status.from(it) }.associateBy { it.equipmentId }

    suspend fun status(id: Long): Status =
        Status.from(JSONObject(Net.get(Config.MEDHANTA, "/api/equipment/$id/status")))

    suspend fun entries(id: Long): List<Entry> =
        JSONArray(Net.get(Config.MEDHANTA, "/api/equipment/$id/entries")).objs().map { Entry.from(it) }

    suspend fun logbookTypes(): List<LogbookType> =
        JSONArray(Net.get(Config.MEDHANTA, "/api/logbook-types")).objs().map { LogbookType.from(it) }

    /** Validate (check=true) or commit an entry. Returns nothing on success, throws ApiException on failure. */
    suspend fun submitEntry(equipmentId: Long, body: JSONObject) {
        Net.postJson(Config.MEDHANTA, "/api/equipment/$equipmentId/entries", body.toString())
    }

    /** Which data keys / values the portal stores per logbook type (learned from the DB). */
    suspend fun activitySchema(): Map<String, TypeSchema> =
        parseSchema(JSONObject(Net.backendGet("/activity-schema")))

    /** Pick-lists (batches, products, rooms, people) for one equipment. */
    suspend fun lookups(equipmentId: Long): Lookups =
        Lookups.from(JSONObject(Net.backendGet("/lookups?equipment_id=$equipmentId")))

    /** Voice -> English text via our backend + Sarvam. */
    suspend fun transcribe(wav: ByteArray): String {
        val o = JSONObject(Net.postVoice(wav))
        return o.optString("text")
    }

    /** Resolve a scanned QR (a /e/<token> URL) to an equipment, from the cached list. */
    fun resolveQr(scanned: String, list: List<Equipment>): Equipment? {
        val s = scanned.trim()
        list.firstOrNull { it.qrUrl != null && it.qrUrl == s }?.let { return it }
        val token = s.substringAfterLast("/e/", "").substringBefore('?').ifBlank { null }
        if (token != null) {
            list.firstOrNull { it.qrUrl?.contains(token) == true }?.let { return it }
        }
        // fall back to a code typed/scanned directly
        return list.firstOrNull { it.code.equals(s, ignoreCase = true) }
    }
}
