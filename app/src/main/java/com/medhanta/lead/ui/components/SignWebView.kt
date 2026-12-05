package com.medhanta.lead.ui.components

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.medhanta.lead.net.Config
import org.json.JSONObject

/**
 * Shows the Medhanta /sign page (password re-auth). When the user signs, the page
 * calls window.opener.postMessage({signProof}); we shim window.opener to capture it.
 * meanings: e.g. "performed", "corrected", "verified".
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SignDialog(meanings: String, onProof: (String) -> Unit, onCancel: () -> Unit) {
    val injected = """
        (function(){
          function send(d){ try { AndroidSign.onMessage(JSON.stringify(d)); } catch(e){} }
          var shim = { postMessage: function(data, origin){ send(data); } };
          try { Object.defineProperty(window, 'opener', { get: function(){ return shim; }, configurable: true }); }
          catch(e) { try { window.opener = shim; } catch(e2){} }
          window.addEventListener('message', function(m){ if (m && m.data) send(m.data); });
        })();
    """.trimIndent()

    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize()) {
            BrandHeader(title = "Confirm your e-signature", onBack = onCancel)
            Text(
                "Enter your password to sign. Your e-signature is legally binding.",
                modifier = Modifier.padding(16.dp)
            )
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        addJavascriptInterface(object {
                            @JavascriptInterface
                            fun onMessage(json: String) {
                                try {
                                    val o = JSONObject(json)
                                    val proof = o.optString("signProof")
                                    val err = o.optString("signError")
                                    post {
                                        if (proof.isNotBlank()) onProof(proof)
                                        else if (err.isNotBlank()) onCancel()
                                    }
                                } catch (_: Exception) {}
                            }
                        }, "AndroidSign")
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                view?.evaluateJavascript(injected, null)
                            }
                            override fun onPageFinished(view: WebView?, url: String?) {
                                view?.evaluateJavascript(injected, null)
                            }
                        }
                        loadUrl(Config.MEDHANTA + "/sign?meanings=" + meanings)
                    }
                }
            )
        }
    }
}
