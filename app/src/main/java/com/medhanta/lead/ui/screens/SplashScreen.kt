package com.medhanta.lead.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medhanta.lead.data.Repo
import com.medhanta.lead.ui.components.LeadMark
import com.medhanta.lead.ui.theme.Amber
import com.medhanta.lead.ui.theme.Brand
import com.medhanta.lead.ui.theme.BrandDeep
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(vm: com.medhanta.lead.AppViewModel, onResult: (Boolean) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scale = remember { Animatable(0.7f) }
    LaunchedEffect(Unit) {
        scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
    }
    LaunchedEffect(Unit) {
        val u = com.medhanta.lead.data.Creds.user(ctx)
        val p = com.medhanta.lead.data.Creds.pass(ctx)
        val loggedIn = if (u != null && p != null) {
            try {
                if (Repo.me() != null) { vm.setMe(Repo.loginBackend(u, p)); true } else false
            } catch (_: Exception) { false }
        } else false
        delay(900)
        onResult(loggedIn)
    }
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(BrandDeep, Brand, Amber))),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.scale(scale.value)) {
            androidx.compose.material3.Surface(color = Color.White, shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)) {
                LeadMark(size = 96, modifier = Modifier.padding(18.dp))
            }
            Spacer(Modifier.height(20.dp))
            Text("Medhanta", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 30.sp)
            Text("LEAD · Equipment Logbook", color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp)
        }
    }
}
