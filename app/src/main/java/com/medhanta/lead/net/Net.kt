package com.medhanta.lead.net

import android.webkit.CookieManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/** Endpoints. Change BACKEND to your own API host if it moves. */
object Config {
    const val MEDHANTA = "https://logbook.demo.187-126-126-5.sslip.io"
    const val BACKEND = "https://taxizee.com/lb/api"   // our PHP API (voice endpoint)
}

/** Share the WebView login session with OkHttp so native calls are authenticated. */
class WebViewCookieJar : CookieJar {
    private val cm = CookieManager.getInstance()
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        cookies.forEach { cm.setCookie(url.toString(), it.toString()) }
        cm.flush()
    }
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val raw = cm.getCookie(url.toString()) ?: return emptyList()
        return raw.split("; ").mapNotNull { Cookie.parse(url, it) }
    }
}

class ApiException(val status: Int, msg: String) : Exception(msg)

object Net {
    val client: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(WebViewCookieJar())
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    private val JSON = "application/json; charset=utf-8".toMediaType()

    suspend fun get(base: String, path: String): String = withContext(Dispatchers.IO) {
        exec(Request.Builder().url(base + path).header("Accept", "application/json").get().build())
    }

    suspend fun postJson(base: String, path: String, json: String): String = withContext(Dispatchers.IO) {
        exec(
            Request.Builder().url(base + path)
                .header("Accept", "application/json")
                .post(json.toRequestBody(JSON))
                .build()
        )
    }

    /** Upload a recorded WAV to our backend; forwards the Medhanta cookie for auth. */
    suspend fun postVoice(bytes: ByteArray): String = withContext(Dispatchers.IO) {
        val cookie = CookieManager.getInstance().getCookie(Config.MEDHANTA) ?: ""
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart(
                "audio", "note.wav",
                bytes.toRequestBody("audio/wav".toMediaType())
            ).build()
        exec(
            Request.Builder().url(Config.BACKEND + "/voice/transcribe")
                .header("Accept", "application/json")
                .header("X-Medhanta-Cookie", cookie)
                .post(body).build()
        )
    }

    private fun exec(req: Request): String {
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string() ?: ""
            if (!resp.isSuccessful) throw ApiException(resp.code, friendly(text, resp.code))
            return text
        }
    }

    private fun friendly(body: String, code: Int): String {
        return try {
            val o = org.json.JSONObject(body)
            val e = o.optJSONObject("error")
            e?.optString("message")?.takeIf { it.isNotBlank() } ?: o.optString("message").ifBlank { "Request failed ($code)" }
        } catch (_: Exception) { "Request failed ($code)" }
    }
}
