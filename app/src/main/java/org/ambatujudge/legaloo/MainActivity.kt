package org.ambatujudge.legaloo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.ambatujudge.legaloo.data.ThemeMode
import org.ambatujudge.legaloo.data.ThemeStore
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import org.ambatujudge.legaloo.data.AvatarStore
import org.ambatujudge.legaloo.data.CoinWallet
import org.ambatujudge.legaloo.data.StudyLog
import org.ambatujudge.legaloo.notifications.ReminderScheduler
import org.ambatujudge.legaloo.ui.components.CoinRewardOverlay
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import org.ambatujudge.legaloo.data.SessionStore
import org.ambatujudge.legaloo.data.LegalooRepository
import org.ambatujudge.legaloo.data.SyncWorker
import org.ambatujudge.legaloo.data.Connectivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.ambatujudge.legaloo.data.local.LocalStore
import coil.imageLoader
import coil.request.ImageRequest
import org.ambatujudge.legaloo.navigation.AppNavGraph
import org.ambatujudge.legaloo.navigation.Routes
import org.ambatujudge.legaloo.ui.components.LegalooBottomBar
import org.ambatujudge.legaloo.ui.theme.LegalooTheme
import org.ambatujudge.legaloo.viewmodel.CourseViewModel
import org.ambatujudge.legaloo.viewmodel.HomeViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SessionStore.init(this)
        ThemeStore.init(this)
        AvatarStore.init(this)
        LocalStore.init(this)
        CoinWallet.init(this)
        StudyLog.init(this)
        // Re-arms the study reminder (it is one-shot and was lost if the app was force-stopped or updated).
        ReminderScheduler.reschedule(this)
        val app = applicationContext
        // Offline-first: prefetch lesson pictures into Coil's disk cache, and sync queued results when online.
        LegalooRepository.imagePrefetcher = { urls -> urls.forEach { app.imageLoader.enqueue(ImageRequest.Builder(app).data(it).build()) } }
        LegalooRepository.onQueued = { SyncWorker.schedule(app) }
        if (SessionStore.isLoggedIn) SyncWorker.schedule(app)
        // Connection state for the sync status chip. Back online with results waiting: make sure a sync is scheduled
        // (WorkManager already waits for a network; this also covers a run that stopped without retrying).
        Connectivity.init(app)
        lifecycleScope.launch {
            combine(Connectivity.online, LegalooRepository.pendingCount) { online, pending -> online && pending > 0 }
                .distinctUntilChanged()
                .collect { shouldSync -> if (shouldSync && SessionStore.isLoggedIn) SyncWorker.schedule(app) }
        }
        enableEdgeToEdge()
        setContent {
            val mode by ThemeStore.mode.collectAsState()
            val darkTheme = when (mode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // Status/navigation bar icons follow the app's theme, not only the phone's setting.
            DisposableEffect(darkTheme) {
                val transparent = Color.Transparent.toArgb()
                val lightScrim = Color(0xE6FFFFFF).toArgb() // the same scrims enableEdgeToEdge() uses by default
                val darkScrim = Color(0x801B1B1B).toArgb()
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(transparent, transparent) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(lightScrim, darkScrim) { darkTheme },
                )
                onDispose {}
            }
            LegalooTheme(darkTheme = darkTheme) { LegalooApp() }
        }
    }
}

@Composable
fun LegalooApp() {
    val navController = rememberNavController()
    val courseViewModel: CourseViewModel = viewModel()
    val homeViewModel: HomeViewModel = viewModel()
    val startDestination = remember { if (SessionStore.isLoggedIn) Routes.appStart(SessionStore.needsEducationLevel) else Routes.WELCOME }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    // Any 401 clears the token; send the user back to the login screen.
    LaunchedEffect(navController) {
        SessionStore.expired.collect {
            navController.navigate(Routes.LOGIN) { popUpTo(navController.graph.id) { inclusive = true } }
        }
    }

    // The server says the account has no jenjang (409): pick one before going on.
    LaunchedEffect(navController) {
        SessionStore.educationLevelRequired.collect {
            if (navController.currentDestination?.route != Routes.EDUCATION_LEVEL) {
                navController.navigate(Routes.EDUCATION_LEVEL) { popUpTo(navController.graph.id) { inclusive = true } }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background, bottomBar = {
        if (currentRoute != null && currentRoute !in Routes.FULL_SCREEN_ROUTES) {
            LegalooBottomBar(currentRoute = currentRoute, onItemClick = { route ->
                navController.navigate(route) {
                    popUpTo(Routes.HOME)
                    launchSingleTop = true
                }
            })
        }
    }) { innerPadding ->
        AppNavGraph(
            navController = navController,
            courseViewModel = courseViewModel,
            homeViewModel = homeViewModel,
            startDestination = startDestination,
            modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding),
        )
    }
    // Coins earned anywhere fly into the wallet on top of every screen.
    CoinRewardOverlay()
    }
}
