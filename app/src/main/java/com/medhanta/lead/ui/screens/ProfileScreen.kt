package com.medhanta.lead.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medhanta.lead.AppViewModel
import com.medhanta.lead.ui.components.BrandHeader
import com.medhanta.lead.ui.components.SectionCard
import com.medhanta.lead.ui.theme.*

@Composable
fun ProfileScreen(vm: AppViewModel, onBack: () -> Unit, onLoggedOut: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val me = vm.me
    val initials = (me?.fullName ?: me?.username ?: "?")
        .split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }

    Scaffold(
        containerColor = Surface,
        topBar = { BrandHeader(title = "Profile", onBack = onBack) }
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(Modifier.height(12.dp))
            Surface(color = Brand, shape = CircleShape, modifier = Modifier.size(88.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Text(initials, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 30.sp)
                }
            }
            Text(me?.fullName ?: "—", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Ink)
            Text("@${me?.username ?: "—"}", color = Muted)

            SectionCard {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text("Login ID", color = Muted, modifier = Modifier.weight(1f))
                    Text(me?.username ?: "—", fontWeight = FontWeight.Medium)
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text("Logbook permissions", color = Muted, modifier = Modifier.weight(1f))
                    Text("${me?.permissions?.size ?: 0}", fontWeight = FontWeight.Medium)
                }
            }

            Spacer(Modifier.weight(1f))
            OutlinedButton(
                onClick = { vm.logout(); com.medhanta.lead.data.Creds.clear(ctx); onLoggedOut() },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Danger)
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, null); Spacer(Modifier.width(8.dp)); Text("Log out")
            }
            Text("Medhanta LEAD · v${com.medhanta.lead.BuildConfig.VERSION_NAME}", color = Muted, fontSize = 12.sp)
        }
    }
}
