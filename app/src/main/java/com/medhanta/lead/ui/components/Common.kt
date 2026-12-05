package com.medhanta.lead.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.medhanta.lead.ui.theme.*

/** The Medhanta mark rendered from the bundled SVG. */
@Composable
fun LeadMark(size: Int = 40, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    AsyncImage(
        model = ImageRequest.Builder(ctx).data("file:///android_asset/lead-mark.svg").build(),
        contentDescription = "Medhanta LEAD",
        modifier = modifier.size(size.dp),
    )
}

/** Brand gradient top bar with the logo + wordmark and an optional back button. */
@Composable
fun BrandHeader(
    title: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Surface(shadowElevation = 3.dp) {
        Box(
            Modifier
                .fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(BrandDeep, Brand, Amber)))
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
                    }
                    Spacer(Modifier.width(2.dp))
                }
                Surface(color = Color.White, shape = RoundedCornerShape(10.dp)) {
                    LeadMark(size = 30, modifier = Modifier.padding(4.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Medhanta", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 18.sp)
                    Text(title ?: "LEAD", color = Color.White.copy(alpha = 0.92f), fontSize = 12.sp, lineHeight = 13.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                actions()
            }
        }
    }
}

/** A colored status pill. */
@Composable
fun StatusChip(text: String, tone: Tone) {
    val (fg, bg) = when (tone) {
        Tone.OK -> Ok to OkTint
        Tone.DANGER -> Danger to DangerTint
        Tone.WARN -> Warn to WarnTint
        Tone.INFO -> Info to InfoTint
        Tone.NEUTRAL -> Muted to Border
    }
    Surface(color = bg, shape = RoundedCornerShape(50)) {
        Text(text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

enum class Tone { OK, DANGER, WARN, INFO, NEUTRAL }

fun toneForState(state: String, fit: Boolean): Pair<String, Tone> {
    val s = state.lowercase()
    return when {
        s.contains("available") && fit -> "Available" to Tone.OK
        s.contains("use") -> "In use" to Tone.INFO
        s.contains("dirty") || s.contains("overdue") || s.contains("expired") -> prettify(state) to Tone.DANGER
        s.contains("out") || s.contains("breakdown") -> prettify(state) to Tone.DANGER
        s.contains("clean") -> prettify(state) to Tone.OK
        !fit -> prettify(state) to Tone.WARN
        else -> prettify(state) to Tone.NEUTRAL
    }
}

fun prettify(s: String) = s.replace('_', ' ').replaceFirstChar { it.uppercase() }

@Composable
fun SectionCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, Border),
        shape = RoundedCornerShape(16.dp),
    ) { Column(Modifier.padding(16.dp), content = content) }
}

@Composable
fun PrimaryButton(text: String, enabled: Boolean = true, loading: Boolean = false, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = enabled && !loading,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(14.dp),
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
        else Text(text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
    }
}

@Composable
fun LoadingBox(label: String = "Loading…") {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = Brand)
            Spacer(Modifier.height(12.dp)); Text(label, color = Muted)
        }
    }
}

@Composable
fun ErrorBox(message: String, onRetry: (() -> Unit)? = null) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("⚠", fontSize = 34.sp)
            Spacer(Modifier.height(8.dp))
            Text(message, color = Ink); Spacer(Modifier.height(16.dp))
            if (onRetry != null) OutlinedButton(onClick = onRetry) { Text("Retry") }
        }
    }
}

/** Fade + rise-in wrapper for list items / sections. */
@Composable
fun AppearOnce(visibleDelayMs: Int = 0, content: @Composable () -> Unit) {
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (visibleDelayMs > 0) kotlinx.coroutines.delay(visibleDelayMs.toLong()); show = true }
    AnimatedVisibility(visible = show, enter = fadeIn(tween(300)) + slideInVertically(tween(300)) { it / 6 }) {
        content()
    }
}
