package com.medhanta.lead.ui.components

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.medhanta.lead.data.Creds
import com.medhanta.lead.data.Repo
import com.medhanta.lead.data.TEXT_KEYS
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * One tap → validate → e-sign in the background → save.
 * The body is built once so the signed content is exactly what gets committed.
 */
class LogSubmitter(private val scope: CoroutineScope, private val ctx: Context) {
    var busy by mutableStateOf(false); private set
    var status by mutableStateOf<String?>(null); private set
    var error by mutableStateOf<String?>(null)
    var needsLateReason by mutableStateOf(false); private set
    var signing by mutableStateOf(false); private set
    var manualSign by mutableStateOf(false); private set

    private var pending: JSONObject? = null
    private var equipmentId = 0L
    private var onSaved: (() -> Unit)? = null

    fun submit(equipmentId: Long, body: JSONObject, onSaved: () -> Unit) {
        if (busy) return
        this.equipmentId = equipmentId; this.onSaved = onSaved
        error = null; busy = true; status = "Checking…"
        var base = JSONObject(body.toString())
        scope.launch {
            try {
                try {
                    Repo.submitEntry(equipmentId, JSONObject(base.toString()).put("check", true))
                } catch (first: Exception) {
                    // If the portal rejects the extra text keys, retry with "remarks" only.
                    val m = first.message ?: ""
                    if (m.contains("late", ignoreCase = true)) throw first
                    val slim = JSONObject(base.toString())
                    val d = slim.optJSONObject("data") ?: throw first
                    TEXT_KEYS.drop(1).forEach { d.remove(it) }
                    Repo.submitEntry(equipmentId, JSONObject(slim.toString()).put("check", true))
                    base = slim
                }
                pending = base
                status = "Signing…"
                if (Creds.user(ctx) != null && Creds.pass(ctx) != null) signing = true else manualSign = true
            } catch (e: Exception) {
                reset()
                val msg = e.message ?: "Could not save the log."
                if (msg.contains("late", ignoreCase = true)) needsLateReason = true
                error = msg
            }
        }
    }

    fun onProof(proof: String) {
        signing = false; manualSign = false
        val body = pending ?: return reset()
        status = "Saving…"
        scope.launch {
            try {
                Repo.submitEntry(equipmentId, JSONObject(body.toString()).put("signature", JSONObject().put("proof", proof)))
                val cb = onSaved
                reset()
                cb?.invoke()
            } catch (e: Exception) {
                reset(); error = e.message ?: "Could not save the log."
            }
        }
    }

    fun onSignFailed(msg: String) { reset(); error = msg }

    private fun reset() {
        busy = false; status = null; signing = false; manualSign = false; pending = null
    }
}

@Composable
fun rememberLogSubmitter(): LogSubmitter {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    return remember { LogSubmitter(scope, ctx) }
}

/** Place once in a screen: runs the hidden signer (or the fallback dialog) when needed. */
@Composable
fun SignerHost(sub: LogSubmitter) {
    val ctx = LocalContext.current
    if (sub.signing) {
        val u = Creds.user(ctx); val p = Creds.pass(ctx)
        if (u != null && p != null) {
            HiddenSigner("performed", u to p,
                onProof = { sub.onProof(it) },
                onError = { sub.onSignFailed(it) })
        }
    }
    if (sub.manualSign) {
        SignDialog("performed",
            onProof = { sub.onProof(it) },
            onCancel = { sub.onSignFailed("Signature cancelled.") })
    }
}
