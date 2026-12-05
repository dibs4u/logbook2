package com.medhanta.lead

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.medhanta.lead.ui.screens.*
import com.medhanta.lead.ui.theme.MedhantaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { MedhantaTheme { AppNav() } }
    }
}

@Composable
fun AppNav() {
    val nav = rememberNavController()
    val vm: AppViewModel = viewModel()

    NavHost(navController = nav, startDestination = "splash") {
        composable("splash") {
            SplashScreen(vm, onResult = { loggedIn ->
                nav.navigate(if (loggedIn) "list" else "login") {
                    popUpTo("splash") { inclusive = true }
                }
            })
        }
        composable("login") {
            LoginScreen(vm, onLoggedIn = {
                nav.navigate("list") { popUpTo("login") { inclusive = true } }
            })
        }
        composable("list") {
            EquipmentListScreen(vm,
                onOpen = { id -> nav.navigate("detail/$id") },
                onScan = { nav.navigate("scan") },
                onProfile = { nav.navigate("profile") })
        }
        composable("profile") {
            ProfileScreen(vm, onBack = { nav.popBackStack() },
                onLoggedOut = { nav.navigate("login") { popUpTo(0) { inclusive = true } } })
        }
        composable("scan") {
            ScanScreen(vm,
                onResolved = { id -> nav.navigate("detail/$id") { popUpTo("list") } },
                onBack = { nav.popBackStack() })
        }
        composable("detail/{id}", listOf(navArgument("id") { type = NavType.LongType })) { e ->
            val id = e.arguments!!.getLong("id")
            DetailScreen(vm, id,
                onNewLog = { nav.navigate("newlog/$id") },
                onVoice = { nav.navigate("voice/$id") },
                onBack = { nav.popBackStack() })
        }
        composable("newlog/{id}", listOf(navArgument("id") { type = NavType.LongType })) { e ->
            val id = e.arguments!!.getLong("id")
            NewLogScreen(vm, id,
                onDone = { nav.navigate("success") { popUpTo("detail/$id") } },
                onBack = { nav.popBackStack() })
        }
        composable("voice/{id}", listOf(navArgument("id") { type = NavType.LongType })) { e ->
            val id = e.arguments!!.getLong("id")
            VoiceLogScreen(vm, id,
                onDone = { nav.navigate("success") { popUpTo("detail/$id") } },
                onBack = { nav.popBackStack() })
        }
        composable("success") {
            SavedLogScreen(vm,
                onViewLogbook = { eid -> nav.navigate("detail/$eid") { popUpTo("list") } },
                onHome = { nav.navigate("list") { popUpTo("list") { inclusive = true } } })
        }
    }
}
