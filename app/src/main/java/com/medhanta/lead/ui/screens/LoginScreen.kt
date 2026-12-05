package com.medhanta.lead.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.medhanta.lead.data.Repo
import com.medhanta.lead.net.Config
import com.medhanta.lead.ui.components.BrandHeader
import kotlinx.coroutines.delay

/**
 * Medhanta SSO login in a WebView. We poll /api/session; once a user is present,
 * the shared cookie jar is authenticated for the native API calls too.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginScreen(onLoggedIn: () -> Unit) {
    var checking by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1500)
            checking = true
            val ok = try { Repo.me() != null } catch (_: Exception) { false }
            checking = false
            if (ok) { onLoggedIn(); break }
        }
    }

    Column(Modifier.fillMaxSize()) {
        BrandHeader(title = "Sign in")
        if (checking) LinearProgressIndicator(Modifier.fillMaxWidth())
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                CookieManager.getInstance().setAcceptCookie(true)
                WebView(ctx).apply {
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = WebViewClient()
                    loadUrl(Config.MEDHANTA + "/login")
                }
            }
        )
    }
}
