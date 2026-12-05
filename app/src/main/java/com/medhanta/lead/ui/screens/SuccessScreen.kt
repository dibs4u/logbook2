package com.medhanta.lead.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medhanta.lead.AppViewModel
import com.medhanta.lead.ui.components.SectionCard
import com.medhanta.lead.ui.components.StatusChip
import com.medhanta.lead.ui.components.Tone
import com.medhanta.lead.ui.theme.*
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun SavedLogScreen(vm: AppViewModel, onViewLogbook: (Long) -> Unit, onHome: () -> Unit) {
    val saved = vm.lastSaved
    val scale = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
    }
    val time = saved?.savedAt?.atZone(ZoneId.systemDefault())
        ?.format(DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm")) ?: ""

    Column(
        Modifier.fillMaxSize().background(Surface).statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(Modifier.height(24.dp))
        Surface(color = Ok, shape = CircleShape, modifier = Modifier.size(96.dp).scale(scale.value)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(56.dp))
            }
        }
        Text("Log saved", fontWeight = FontWeight.Bold, fontSize = 24.sp, color = Ink)
        Text("Recorded and signed in the Medhanta portal.", color = Muted)

        if (saved != null) {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(saved.code, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(saved.name, fontSize = 13.sp)
                        if (saved.location.isNotBlank()) Text(saved.location, color = Muted, fontSize = 12.sp)
                    }
                    if (saved.needsVerification) StatusChip("Awaiting verification", Tone.WARN)
                    else StatusChip("Signed", Tone.OK)
                }
                HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Border)
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text("Activity", color = Muted, modifier = Modifier.weight(1f)); Text(saved.activity, fontWeight = FontWeight.Medium)
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text("Saved", color = Muted, modifier = Modifier.weight(1f)); Text(time, fontWeight = FontWeight.Medium)
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text("Signed by", color = Muted, modifier = Modifier.weight(1f)); Text(vm.me?.fullName ?: "—", fontWeight = FontWeight.Medium)
                }
                if (saved.text.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text("Remarks", color = Muted, fontSize = 12.sp)
                    Surface(color = SurfaceTint, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(saved.text, modifier = Modifier.padding(12.dp))
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Button(onClick = { saved?.let { onViewLogbook(it.equipmentId) } ?: onHome() },
            modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp)) {
            Text("View equipment logbook", fontWeight = FontWeight.SemiBold)
        }
        OutlinedButton(onClick = onHome, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(14.dp)) {
            Text("Back to equipment list")
        }
    }
}
