package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.screens.BenchmarkScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.PoolAndEarningsScreen
import com.example.ui.screens.SystemNoticesScreen
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.GraphiteBlack
import com.example.ui.theme.MyMinerTheme
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.MainViewModel
import kotlinx.coroutines.launch

object Routes {
  const val DASHBOARD = "dashboard"
  const val BENCHMARK = "benchmark"
  const val POOL = "pool"
  const val SYSTEM = "system"
}

private data class NavItem(
  val route: String,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
)

private val navItems =
  listOf(
    NavItem(Routes.DASHBOARD, "Dashboard", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
    NavItem(Routes.BENCHMARK, "Benchmark", Icons.Rounded.Speed, Icons.Outlined.Speed, "nav_benchmark"),
    NavItem(Routes.POOL, "Pool", Icons.Rounded.Dns, Icons.Outlined.Dns, "nav_pool"),
    NavItem(Routes.SYSTEM, "System", Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_system"),
  )

class MainActivity : ComponentActivity() {
  private val viewModel: MainViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    )
    setContent {
      MyMinerTheme {
        MyMinerApp(viewModel = viewModel)
      }
    }
  }
}

@Composable
private fun MyMinerApp(viewModel: MainViewModel) {
  val context = LocalContext.current
  val navController = rememberNavController()
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()

  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = backStackEntry?.destination?.route ?: Routes.DASHBOARD

  val engineInfo by viewModel.nativeEngineInfo.collectAsStateWithLifecycle()
  val hardware by viewModel.hardwareReport.collectAsStateWithLifecycle()
  val telemetry by viewModel.liveTelemetry.collectAsStateWithLifecycle()
  val settings by viewModel.settings.collectAsStateWithLifecycle()
  val checks by viewModel.compatibilityChecks.collectAsStateWithLifecycle()
  val isBenchmarkRunning by viewModel.isBenchmarkRunning.collectAsStateWithLifecycle()
  val benchmarkMessage by viewModel.benchmarkMessage.collectAsStateWithLifecycle()
  val benchmarks by viewModel.benchmarks.collectAsStateWithLifecycle()
  val poolValidation by viewModel.poolValidation.collectAsStateWithLifecycle()
  val poolConnection by viewModel.poolConnection.collectAsStateWithLifecycle()
  val earnings by viewModel.earnings.collectAsStateWithLifecycle()
  val sessions by viewModel.sessions.collectAsStateWithLifecycle()
  val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

  LaunchedEffect(snackbarMessage) {
    val msg = snackbarMessage ?: return@LaunchedEffect
    snackbarHostState.showSnackbar(msg)
    viewModel.clearSnackbar()
  }

  // Android 13+ POST_NOTIFICATIONS runtime permission flow for foreground mining notification
  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        viewModel.startMining()
      } else {
        scope.launch {
          snackbarHostState.showSnackbar(
            "Notification permission denied. Foreground mining requires an active notification on Android 13+."
          )
        }
      }
    }

  val onStartMiningWithPermission: () -> Unit = {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      if (granted) {
        viewModel.startMining()
      } else {
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
      }
    } else {
      viewModel.startMining()
    }
  }

  val navigateTo: (String) -> Unit = { route ->
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  BoxWithConstraints(
    modifier = Modifier.fillMaxSize().background(GraphiteBlack)
  ) {
    val useNavRail = maxWidth >= 600.dp

    Scaffold(
      containerColor = GraphiteBlack,
      contentWindowInsets = WindowInsets.statusBars,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      bottomBar = {
        if (!useNavRail) {
          NavigationBar(
            containerColor = CharcoalSurface,
            tonalElevation = 0.dp,
            windowInsets = WindowInsets.navigationBars,
          ) {
            navItems.forEach { item ->
              val selected = currentRoute == item.route
              NavigationBarItem(
                selected = selected,
                onClick = { navigateTo(item.route) },
                icon = {
                  Icon(
                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                    contentDescription = item.label,
                  )
                },
                label = { Text(item.label) },
                colors =
                  NavigationBarItemDefaults.colors(
                    selectedIconColor = EmeraldBright,
                    selectedTextColor = EmeraldBright,
                    indicatorColor = EmeraldContainer,
                    unselectedIconColor = TextSecondary,
                    unselectedTextColor = TextSecondary,
                  ),
                modifier = Modifier.testTag(item.testTag),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(
        modifier = Modifier.fillMaxSize().padding(innerPadding)
      ) {
        if (useNavRail) {
          NavigationRail(
            containerColor = CharcoalSurface,
            modifier = Modifier.fillMaxHeight().windowInsetsPadding(WindowInsets.navigationBars),
          ) {
            navItems.forEach { item ->
              val selected = currentRoute == item.route
              NavigationRailItem(
                selected = selected,
                onClick = { navigateTo(item.route) },
                icon = {
                  Icon(
                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                    contentDescription = item.label,
                  )
                },
                label = { Text(item.label) },
                colors =
                  NavigationRailItemDefaults.colors(
                    selectedIconColor = EmeraldBright,
                    selectedTextColor = EmeraldBright,
                    indicatorColor = EmeraldContainer,
                    unselectedIconColor = TextSecondary,
                    unselectedTextColor = TextSecondary,
                  ),
                modifier = Modifier.testTag(item.testTag),
              )
            }
          }
        }

        Box(modifier = Modifier.weight(1f).fillMaxHeight().background(Color.Transparent)) {
          NavHost(
            navController = navController,
            startDestination = Routes.DASHBOARD,
          ) {
            composable(Routes.DASHBOARD) {
              DashboardScreen(
                engineInfo = engineInfo,
                hardware = hardware,
                telemetry = telemetry,
                settings = settings,
                onStartMining = onStartMiningWithPermission,
                onStopMining = viewModel::stopMining,
                onPauseMining = viewModel::pauseMining,
                onResumeMining = viewModel::resumeMining,
                onSelectThreads = viewModel::setThreadCount,
                onToggleLowPerf = viewModel::setLowPerformanceMode,
                onRefresh = viewModel::refreshDiagnostics,
              )
            }
            composable(Routes.BENCHMARK) {
              BenchmarkScreen(
                checks = checks,
                settings = settings,
                isRunning = isBenchmarkRunning,
                statusMessage = benchmarkMessage,
                history = benchmarks,
                onSelectDuration = viewModel::setBenchmarkDuration,
                onRunBenchmark = viewModel::runBenchmark,
                onDeleteResult = viewModel::deleteBenchmark,
                onClearHistory = viewModel::clearBenchmarks,
              )
            }
            composable(Routes.POOL) {
              PoolAndEarningsScreen(
                savedConfig = settings.poolConfig,
                validation = poolValidation,
                connectionResult = poolConnection,
                earnings = earnings,
                onSavePool = viewModel::validateAndSavePool,
                onTestConnection = viewModel::testPoolConnection,
              )
            }
            composable(Routes.SYSTEM) {
              SystemNoticesScreen(
                hardware = hardware,
                engineInfo = engineInfo,
                settings = settings,
                sessions = sessions,
                onTogglePauseCharging = viewModel::setPauseWhileCharging,
                onToggleThermalPause = viewModel::setThermalPauseEnabled,
                onBatteryCutoffChange = viewModel::setCriticalBatteryCutoff,
                onDeleteSession = viewModel::deleteSession,
                onClearSessions = viewModel::clearSessions,
              )
            }
          }
        }
      }
    }
  }
}
