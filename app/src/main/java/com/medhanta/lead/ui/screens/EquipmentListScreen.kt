package com.medhanta.lead.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.medhanta.lead.AppViewModel
import com.medhanta.lead.data.Equipment
import com.medhanta.lead.data.Status
import com.medhanta.lead.ui.components.*
import com.medhanta.lead.ui.theme.Border
import com.medhanta.lead.ui.theme.Muted
import com.medhanta.lead.ui.theme.Surface

@Composable
fun EquipmentListScreen(vm: AppViewModel, onOpen: (Long) -> Unit, onScan: () -> Unit, onProfile: () -> Unit) {
    val ui by vm.list.collectAsState()
    var query by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { if (ui.equipment.isEmpty()) vm.loadAll() }

    val filtered = remember(ui.equipment, query, kind) {
        ui.equipment.filter { e ->
            (kind == null || e.kind == kind) &&
            (query.isBlank() ||
                e.code.contains(query, true) || e.name.contains(query, true) || e.location.contains(query, true))
        }
    }

    Scaffold(
        containerColor = Surface,
        topBar = {
            BrandHeader(title = "Equipment & areas") {
                IconButton(onClick = onProfile) {
                    Icon(Icons.Default.AccountCircle, "Profile", tint = androidx.compose.ui.graphics.Color.White)
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onScan,
                icon = { Icon(Icons.Default.QrCodeScanner, null) },
                text = { Text("Scan QR") },
            )
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text("Search by code, name or location") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)
            )
            Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KindChip("All", kind == null) { kind = null }
                KindChip("Equipment", kind == "equipment") { kind = "equipment" }
                KindChip("Instruments", kind == "instrument") { kind = "instrument" }
                KindChip("Areas", kind == "area") { kind = "area" }
            }
            Spacer(Modifier.height(6.dp))

            when {
                ui.loading -> LoadingBox("Loading equipment…")
                ui.error != null -> ErrorBox(ui.error!!) { vm.loadAll() }
                else -> {
                    Text(
                        "${filtered.size} of ${ui.equipment.size}",
                        color = Muted, fontSize = 12.sp,
                        modifier = Modifier.padding(start = 18.dp, top = 2.dp, bottom = 4.dp)
                    )
                    LazyColumn(
                        contentPadding = PaddingValues(14.dp, 4.dp, 14.dp, 90.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filtered, key = { it.id }) { e ->
                            EquipmentRow(e, ui.statuses[e.id]) { vm.select(e); onOpen(e.id) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KindChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
}

@Composable
private fun EquipmentRow(e: Equipment, status: Status?, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Border),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(e.code, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(e.name, fontSize = 13.sp, maxLines = 2)
                Text(e.location, color = Muted, fontSize = 12.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                if (status != null) {
                    val (label, tone) = toneForState(status.state, status.fitForUse)
                    StatusChip(label, tone)
                }
                if (e.needsCalibration) {
                    Spacer(Modifier.height(6.dp))
                    Text("cal", color = Muted, fontSize = 10.sp)
                }
            }
        }
    }
}
