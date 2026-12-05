package com.medhanta.lead.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.medhanta.lead.net.Config
import kotlinx.coroutines.delay
import org.json.JSONObject

/**
 * The portal's /sign page confirms the password, then calls
 * window.opener.postMessage({signProof}). Inside the app there is no opener, so we
 * install one *before the page's own scripts run* (document-start script) and route
 * the message to Kotlin. window.close() is also captured.
 */
private val SHIM = """
(function(){
  if (window.__medhantaShim) return; window.__medhantaShim = true;
  function send(d){ try { AndroidSign.onMessage(typeof d === 'string' ? d : JSON.stringify(d)); } catch(e){} }
  var shim = { postMessage: function(data, origin){ send(data); }, closed: false, focus: function(){} };
  try { Object.defineProperty(window, 'opener', { get: function(){ return shim; }, configurable: true }); }
  catch(e) { try { window.opener = shim; } catch(e2){} }
  try { window.close = function(){ try { AndroidSign.onClose(); } catch(e){} }; } catch(e){}
  window.addEventListener('message', function(m){ if (m && m.data) send(m.data); });
})();
""".trimIndent()

/** Fallback: if the proof is embedded in the page, pick it out. */
private val SCAN = """
(function(){
  try {
    var h = document.documentElement.innerHTML;
    var m = h.match(/signProof["']?\s*[:=]\s*["']([^"'\\]+)/);
    if (m) { AndroidSign.onMessage(JSON.stringify({ signProof: m[1] })); return 'found'; }
  } catch(e){}
  return 'none';
})();
""".trimIndent()

/** Fill the first visible text field + the password field, then submit. Returns 'filled' or 'no-form'. */
internal fun fillCredentialsJs(user: String, pass: String): String {
    val u = JSONObject.quote(user)
    val p = JSONObject.quote(pass)
    return """
        (function(){
          var inputs = Array.prototype.slice.call(document.querySelectorAll('input'));
          var pw = inputs.filter(function(i){return i.type==='password';})[0];
          if(!pw) return 'no-form';
          var login = inputs.filter(function(i){return i!==pw && i.type!=='hidden' &&
              (i.type==='text'||i.type==='email'||i.type===''||i.type==null);})[0];
          function setVal(el,v){ if(!el) return; var s=Object.getOwnPropertyDescriptor(
              window.HTMLInputElement.prototype,'value').set; s.call(el,v);
              el.dispatchEvent(new Event('input',{bubbles:true}));
              el.dispatchEvent(new Event('change',{bubbles:true})); }
          if (login && !login.readOnly && !login.disabled) setVal(login, $u);
          setVal(pw, $p);
          var form = pw.form;
          var btn = (form && form.querySelector('button[type=submit],input[type=submit],button'))
                    || document.querySelector('button[type=submit],button');
          setTimeout(function(){ if(btn){btn.click();} else if(form){form.submit();} }, 200);
          return 'filled';
        })();
    """.trimIndent()
}

/** Builds the /sign WebView. With creds it signs on its own; without, the user types. */
@SuppressLint("SetJavaScriptEnabled")
fun createSignWebView(
    ctx: Context,
    meanings: String,
    creds: Pair<String, String>?,
    onProof: (String) -> Unit,
    onError: (String) -> Unit,
): WebView {
    val wv = WebView(ctx)
    CookieManager.getInstance().setAcceptCookie(true)
    CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)
    wv.settings.javaScriptEnabled = true
    wv.settings.domStorageEnabled = true

    var done = false
    fun finish(block: () -> Unit) { if (!done) { done = true; wv.post(block) } }

    wv.addJavascriptInterface(object {
        @JavascriptInterface
        fun onMessage(json: String) {
            try {
                val o = JSONObject(json)
                val p = o.optString("signProof")
                val e = o.optString("signError")
                if (p.isNotBlank()) finish { onProof(p) }
                else if (e.isNotBlank()) finish { onError(e) }
            } catch (_: Exception) {}
        }
        @JavascriptInterface
        fun onClose() { /* the proof has already been posted by now */ }
    }, "AndroidSign")

    if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
        WebViewCompat.addDocumentStartJavaScript(wv, SHIM, setOf("*"))
    }

    var fills = 0
    wv.webViewClient = object : WebViewClient() {
        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            view?.evaluateJavascript(SHIM, null)
        }
        override fun onPageFinished(view: WebView?, url: String?) {
            view?.evaluateJavascript(SHIM, null)
            view?.evaluateJavascript(SCAN, null)
            if (creds != null && fills < 2) {
                view?.evaluateJavascript(fillCredentialsJs(creds.first, creds.second)) { r ->
                    if (r?.contains("filled") == true) fills++
                }
            }
        }
    }
    wv.loadUrl(Config.MEDHANTA + "/sign?meanings=" + meanings)
    return wv
}

/** Invisible signer: completes the e-signature with the stored credentials. */
@Composable
fun HiddenSigner(meanings: String, creds: Pair<String, String>, onProof: (String) -> Unit, onError: (String) -> Unit) {
    val proofCb by rememberUpdatedState(onProof)
    val errCb by rememberUpdatedState(onError)
    var finished by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(35_000)
        if (!finished) { finished = true; errCb("Signing timed out. Check your connection and try again.") }
    }
    AndroidView(
        modifier = Modifier.size(1.dp).alpha(0f),
        factory = { ctx ->
            createSignWebView(ctx, meanings, creds,
                onProof = { p -> if (!finished) { finished = true; proofCb(p) } },
                onError = { e -> if (!finished) { finished = true; errCb(e) } })
        }
    )
}

/** Visible fallback (only used if no stored credentials). */
@Composable
fun SignDialog(meanings: String, onProof: (String) -> Unit, onCancel: () -> Unit) {
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize()) {
            BrandHeader(title = "Confirm your e-signature", onBack = onCancel)
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx -> createSignWebView(ctx, meanings, null, onProof, { onCancel() }) }
            )
        }
    }
}
