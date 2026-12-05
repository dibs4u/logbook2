package com.medhanta.lead.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.medhanta.lead.AppViewModel
import com.medhanta.lead.data.Repo
import com.medhanta.lead.net.Config
import com.medhanta.lead.ui.components.LeadMark
import com.medhanta.lead.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Native sign-in: just Login ID + Password. We authenticate with our API (for the
 * token the voice feature uses) and, in a hidden WebView, establish the Medhanta
 * session needed to sign and save logs — so no portal page or extra field is shown.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginScreen(vm: AppViewModel, onLoggedIn: () -> Unit) {
    val scope = rememberCoroutineScope()
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var creds by remember { mutableStateOf<Pair<String, String>?>(null) } // set after our-API login OK → drives hidden WebView

    fun signIn() {
        if (user.isBlank() || pass.isBlank()) { error = "Enter your login ID and password."; return }
        error = null; busy = true
        scope.launch {
            try {
                vm.setMe(Repo.loginBackend(user.trim(), pass))   // validates + stores JWT
                creds = user.trim() to pass                      // kick off hidden Medhanta login
                // Wait for the Medhanta session (needed to sign/save).
                var ok = false
                for (i in 0 until 30) {
                    delay(800)
                    if (runCatching { Repo.me() != null }.getOrDefault(false)) { ok = true; break }
                }
                busy = false
                if (ok) onLoggedIn()
                else error = "Signed in, but couldn't reach the Medhanta session. Check your connection and try again."
            } catch (e: Exception) {
                busy = false
                error = e.message ?: "Sign-in failed. Check your login ID and password."
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Surface)) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(36.dp))
            Surface(
                color = Color.White, shape = RoundedCornerShape(24.dp), shadowElevation = 3.dp,
                modifier = Modifier
            ) {
                Box(Modifier.background(Brush.linearGradient(listOf(BrandDeep, Brand, Amber))).padding(16.dp)) {
                    LeadMark(size = 64)
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("Medhanta LEAD", fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Ink)
            Text("Equipment Logbook", color = Muted)
            Spacer(Modifier.height(28.dp))

            OutlinedTextField(
                value = user, onValueChange = { user = it },
                label = { Text("Login ID") }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next, keyboardType = KeyboardType.Text),
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = pass, onValueChange = { pass = it },
                label = { Text("Password") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)
            )
            Spacer(Modifier.height(10.dp))
            error?.let {
                Text(it, color = Danger, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { signIn() }, enabled = !busy,
                modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp)
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
                else Text("Sign in", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            }
            Spacer(Modifier.height(16.dp))
            Text("One Medhanta login for every application.", color = Muted, fontSize = 12.sp)
        }

        // Hidden WebView performs the real Medhanta sign-in (OIDC) using the same
        // credentials, so cookies/redirects are handled for us. 1px, invisible.
        creds?.let { (u, p) ->
            AndroidView(
                modifier = Modifier.size(1.dp).alpha(0f),
                factory = { ctx ->
                    CookieManager.getInstance().setAcceptCookie(true)
                    WebView(ctx).apply {
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        var attempts = 0
                        val js = buildFillJs(u, p)
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (attempts < 2) { attempts++; view?.evaluateJavascript(js, null) }
                            }
                        }
                        loadUrl(Config.MEDHANTA + "/login")
                    }
                }
            )
        }
    }
}

/** Generic autofill: find the password field + the first non-hidden text field, fill, submit. */
private fun buildFillJs(user: String, pass: String): String {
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
          setVal(login, $u); setVal(pw, $p);
          var form = pw.form;
          var btn = (form && form.querySelector('button[type=submit],input[type=submit],button'))
                    || document.querySelector('button[type=submit],button');
          setTimeout(function(){ if(btn){btn.click();} else if(form){form.submit();} }, 200);
          return 'filled';
        })();
    """.trimIndent()
}
