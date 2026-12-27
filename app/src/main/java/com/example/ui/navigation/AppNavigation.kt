package com.example.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Height
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.PrecisionManufacturing
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ui.components.EmergencyStopButton
import com.example.ui.components.GlobalStatusBanners
import com.example.ui.components.LtrText
import com.example.ui.components.StatusPill
import com.example.ui.screens.connection.ConnectionScreen
import com.example.ui.screens.log.LogScreen
import com.example.ui.screens.motion.MotionScreen
import com.example.ui.screens.thermal.BedTestScreen
import com.example.ui.screens.thermal.ExtruderTestScreen
import com.example.ui.screens.upcoming.UpcomingStageScreen
import com.example.ui.state.PrinterViewModel
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.MonoTextStyles
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.launch

object Routes {
    const val CONNECTION = "connection"
    const val MOTION = "motion"
    const val SENSORS = "sensors"
    const val CAL_X = "cal_x"
    const val CAL_Y = "cal_y"
    const val CAL_Z = "cal_z"
    const val CAL_NOZZLE = "cal_nozzle"
    const val CAL_EXTRUDER = "cal_extruder"
    const val MOTION_TUNING = "motion_tuning"
    const val TEST_EXTRUDER = "test_extruder"
    const val TEST_BED = "test_bed"
    const val LOG = "log"
}

private data class NavTabItem(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
    val testTag: String
)

private val primaryTabs = listOf(
    NavTabItem(Routes.CONNECTION, R.string.nav_connection, Icons.Rounded.Usb, "nav_connection"),
    NavTabItem(Routes.MOTION, R.string.nav_motion, Icons.Rounded.Gamepad, "nav_motion"),
    NavTabItem(Routes.SENSORS, R.string.nav_sensors, Icons.Rounded.Sensors, "nav_sensors"),
    NavTabItem(Routes.CAL_X, R.string.nav_cal_x, Icons.Rounded.SwapHoriz, "nav_cal_x"),
    NavTabItem(Routes.CAL_Y, R.string.nav_cal_y, Icons.Rounded.SwapVert, "nav_cal_y"),
    NavTabItem(Routes.CAL_Z, R.string.nav_cal_z, Icons.Rounded.Height, "nav_cal_z"),
    NavTabItem(Routes.CAL_NOZZLE, R.string.nav_cal_nozzle, Icons.Rounded.LinearScale, "nav_cal_nozzle"),
    NavTabItem(Routes.CAL_EXTRUDER, R.string.nav_cal_extruder, Icons.Rounded.PrecisionManufacturing, "nav_cal_extruder"),
    NavTabItem(Routes.MOTION_TUNING, R.string.nav_motion_tuning, Icons.Rounded.Speed, "nav_motion_tuning"),
    NavTabItem(Routes.TEST_EXTRUDER, R.string.nav_test_extruder, Icons.Rounded.Thermostat, "nav_test_extruder"),
    NavTabItem(Routes.TEST_BED, R.string.nav_test_bed, Icons.Rounded.GridOn, "nav_test_bed"),
    NavTabItem(Routes.LOG, R.string.nav_log, Icons.Rounded.Terminal, "nav_log")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MakerTuneAppShell(viewModel: PrinterViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.CONNECTION
    val snackbarHostState = remember { SnackbarHostState() }
    val statusColors = LocalStatusColors.current

    var showAboutDialog by remember { mutableStateOf(false) }
    var pendingLeaveRoute by remember { mutableStateOf<String?>(null) }
    var pendingHeaterShutdownKind by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val performNavigation: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(Routes.CONNECTION) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // Safety rule: prompt to turn off heaters when leaving thermal test screens
    val navigateTab: (String) -> Unit = { route ->
        if (route == currentRoute) {
            // no-op
        } else if (currentRoute == Routes.TEST_EXTRUDER && (uiState.hotendCommandedTargetC ?: 0.0) > 0.0) {
            pendingLeaveRoute = route
            pendingHeaterShutdownKind = "hotend"
        } else if (currentRoute == Routes.TEST_BED && (uiState.bedCommandedTargetC ?: 0.0) > 0.0) {
            pendingLeaveRoute = route
            pendingHeaterShutdownKind = "bed"
        } else {
            performNavigation(route)
        }
    }

    if (showAboutDialog) {
        AboutMeDialog(onDismiss = { showAboutDialog = false })
    }

    if (pendingLeaveRoute != null && pendingHeaterShutdownKind != null) {
        val isHotend = pendingHeaterShutdownKind == "hotend"
        AlertDialog(
            onDismissRequest = {
                pendingLeaveRoute = null
                pendingHeaterShutdownKind = null
            },
            title = { Text(if (isHotend) "هیتر اکسترودر هنوز روشن است" else "هیتر صفحه داغ هنوز روشن است") },
            text = {
                Text("آیا مایلید پیش از خروج از این صفحه، هیتر خاموش شود؟")
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isHotend) viewModel.setHotendTarget(0.0) else viewModel.setBedTarget(0.0)
                        val dest = pendingLeaveRoute
                        pendingLeaveRoute = null
                        pendingHeaterShutdownKind = null
                        if (dest != null) performNavigation(dest)
                    },
                    modifier = Modifier.testTag("leave_turn_off_heater_button")
                ) {
                    Text("خاموش کردن و خروج")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        val dest = pendingLeaveRoute
                        pendingLeaveRoute = null
                        pendingHeaterShutdownKind = null
                        if (dest != null) performNavigation(dest)
                    },
                    modifier = Modifier.testTag("leave_keep_heater_button")
                ) {
                    Text("روشن بماند و خروج")
                }
            }
        )
    }

    val screenTitle = when (currentRoute) {
        Routes.CONNECTION -> stringResource(R.string.app_name)
        Routes.MOTION -> stringResource(R.string.nav_motion)
        Routes.SENSORS -> stringResource(R.string.nav_sensors)
        Routes.CAL_X -> stringResource(R.string.title_cal_x)
        Routes.CAL_Y -> stringResource(R.string.title_cal_y)
        Routes.CAL_Z -> stringResource(R.string.title_cal_z)
        Routes.CAL_NOZZLE -> stringResource(R.string.title_cal_nozzle)
        Routes.CAL_EXTRUDER -> stringResource(R.string.title_cal_extruder)
        Routes.MOTION_TUNING -> stringResource(R.string.title_motion_tuning)
        Routes.TEST_EXTRUDER -> stringResource(R.string.title_test_extruder)
        Routes.TEST_BED -> stringResource(R.string.title_test_bed)
        Routes.LOG -> stringResource(R.string.nav_log)
        else -> stringResource(R.string.app_name)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    title = {
                        Column {
                            Text(
                                text = screenTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val pillLabel = when {
                                uiState.isEmergencyStopped -> "M112"
                                uiState.isConnected -> stringResource(R.string.real_usb_badge)
                                else -> stringResource(R.string.status_disconnected)
                            }
                            val pillDot = when {
                                uiState.isEmergencyStopped -> statusColors.emergency
                                uiState.isConnected -> statusColors.ok
                                else -> MaterialTheme.colorScheme.outline
                            }
                            StatusPill(
                                text = pillLabel,
                                dotColor = pillDot,
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                val next = if (statusColors.isDark) ThemeMode.LIGHT else ThemeMode.DARK
                                viewModel.setThemeMode(next)
                            },
                            modifier = Modifier.testTag("theme_quick_toggle")
                        ) {
                            Icon(
                                imageVector = if (statusColors.isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = stringResource(R.string.cd_theme_toggle)
                            )
                        }
                        IconButton(
                            onClick = { showAboutDialog = true },
                            modifier = Modifier.testTag("open_about_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = stringResource(R.string.cd_about)
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        EmergencyStopButton(
                            onClick = { viewModel.triggerEmergencyStop() },
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    ScrollableBottomTabBar(
                        tabs = primaryTabs,
                        currentRoute = currentRoute,
                        onSelectTab = navigateTab
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    ScrollableSideRail(
                        tabs = primaryTabs,
                        currentRoute = currentRoute,
                        onSelectTab = navigateTab
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    GlobalStatusBanners(
                        isEmergencyStopped = uiState.isEmergencyStopped,
                        onResetEmergency = { viewModel.resetAfterEmergencyStop() }
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = Routes.CONNECTION,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            composable(Routes.CONNECTION) {
                                ConnectionScreen(
                                    uiState = uiState,
                                    onRefreshUsb = viewModel::refreshUsbDevices,
                                    onSelectUsbDevice = viewModel::selectUsbDevice,
                                    onSelectBaudRate = viewModel::setBaudRate,
                                    onToggleAutoConnect = viewModel::setAutoConnectUsb,
                                    onConnectUsb = { viewModel.connectToUsbDevice() },
                                    onDisconnect = { viewModel.disconnect() },
                                    onSelectProfile = viewModel::setFirmwareProfile
                                )
                            }

                            composable(Routes.MOTION) {
                                MotionScreen(
                                    uiState = uiState,
                                    onSelectStep = viewModel::setJogStep,
                                    onJog = viewModel::jogAxis,
                                    onHomeAxis = viewModel::homeAxis,
                                    onDisableSteppers = viewModel::disableAllSteppers,
                                    onRefreshPosition = viewModel::refreshPosition,
                                    onConfirmZWarning = viewModel::confirmPendingZMove,
                                    onDismissZWarning = viewModel::dismissPendingZMove,
                                    onOpenConnection = { navigateTab(Routes.CONNECTION) }
                                )
                            }

                            composable(Routes.SENSORS) {
                                UpcomingStageScreen(
                                    stageLabel = "مرحله بعد",
                                    title = "سنسورها و BLTouch",
                                    description = "نمایش زنده وضعیت Endstopها (M119)، ترمیستورها، تست راهنمای تحریک دستی و تست کامل BLTouch (Deploy، Stow، Self-test، ریست آلارم و M48).",
                                    icon = Icons.Rounded.Sensors,
                                    plannedItems = listOf(
                                        "چراغ وضعیت زنده همه Endstopها (M119)",
                                        "تست راهنمای تحریک دستی و تأیید سنسور",
                                        "کنترل کامل BLTouch و تست تکرارپذیری M48"
                                    ),
                                    onGoToConnection = { navigateTab(Routes.CONNECTION) }
                                )
                            }

                            composable(Routes.CAL_X) {
                                UpcomingStageScreen(
                                    stageLabel = "مرحله بعد",
                                    title = stringResource(R.string.title_cal_x),
                                    description = "ویزارد محاسبه دقیق steps/mm محور X با حرکت مشخص و ورود مقدار اندازه‌گیری‌شده، بررسی جهت موتور و طول مفید حرکت.",
                                    icon = Icons.Rounded.SwapHoriz,
                                    plannedItems = listOf(
                                        "حرکت مرجع و ورود اندازه واقعی با کولیس",
                                        "محاسبه خودکار مقدار جدید M92 X",
                                        "بررسی جهت موتور و محدوده مفید محور X"
                                    ),
                                    onGoToConnection = { navigateTab(Routes.CONNECTION) }
                                )
                            }

                            composable(Routes.CAL_Y) {
                                UpcomingStageScreen(
                                    stageLabel = "مرحله بعد",
                                    title = stringResource(R.string.title_cal_y),
                                    description = "ویزارد محاسبه دقیق steps/mm محور Y تسمه‌ای، بررسی جهت موتور و طول مفید حرکت.",
                                    icon = Icons.Rounded.SwapVert,
                                    plannedItems = listOf(
                                        "حرکت مرجع و ورود اندازه واقعی محور Y",
                                        "محاسبه خودکار مقدار جدید M92 Y",
                                        "بررسی کشش تسمه، جهت و طول مفید"
                                    ),
                                    onGoToConnection = { navigateTab(Routes.CONNECTION) }
                                )
                            }

                            composable(Routes.CAL_Z) {
                                UpcomingStageScreen(
                                    stageLabel = "مرحله بعد",
                                    title = stringResource(R.string.title_cal_z),
                                    description = "کالیبراسیون steps/mm محور Z با اندازه‌گیری ارتفاع، محدوده حرکت و نقطه Safe Home.",
                                    icon = Icons.Rounded.Height,
                                    plannedItems = listOf(
                                        "محاسبه دقیق M92 Z بر اساس ارتفاع واقعی",
                                        "بررسی محدوده حرکت و نقطه Safe Home",
                                        "آزمایش جهت، روانی و رفت‌وبرگشت موتور Z"
                                    ),
                                    onGoToConnection = { navigateTab(Routes.CONNECTION) }
                                )
                            }

                            composable(Routes.CAL_NOZZLE) {
                                UpcomingStageScreen(
                                    stageLabel = "مرحله بعد",
                                    title = stringResource(R.string.title_cal_nozzle),
                                    description = "تنظیم افست Z نازل با روش کاغذ مرحله‌به‌مرحله (گام‌های 0.05 و 0.01 mm)، نمایش مقدار قبلی و جدید، ثبت M851 و تنظیم افست X/Y سنسور BLTouch.",
                                    icon = Icons.Rounded.LinearScale,
                                    plannedItems = listOf(
                                        "روش کاغذ مرحله‌به‌مرحله با گام‌های دقیق 0.05 و 0.01",
                                        "ثبت افست با M851 و بازخوانی برای تأیید",
                                        "بررسی قرار داشتن نقطه Probe داخل شیشه 200×200"
                                    ),
                                    onGoToConnection = { navigateTab(Routes.CONNECTION) }
                                )
                            }

                            composable(Routes.CAL_EXTRUDER) {
                                UpcomingStageScreen(
                                    stageLabel = "مرحله بعد",
                                    title = stringResource(R.string.title_cal_extruder),
                                    description = "کالیبراسیون E-steps موتور اکسترودر تنها بالای حداقل دمای ایمن نازل، با اندازه‌گیری طول فیلامنت اکسترودشده.",
                                    icon = Icons.Rounded.PrecisionManufacturing,
                                    plannedItems = listOf(
                                        "قفل ایمنی دما پیش از هرگونه اکسترود",
                                        "فرمان اکسترود 100mm و محاسبه M92 E جدید",
                                        "ذخیره و بازخوانی جهت تأیید مقدار E"
                                    ),
                                    onGoToConnection = { navigateTab(Routes.CONNECTION) }
                                )
                            }

                            composable(Routes.MOTION_TUNING) {
                                UpcomingStageScreen(
                                    stageLabel = "مرحله بعد",
                                    title = stringResource(R.string.title_motion_tuning),
                                    description = "تنظیم سرعت بیشینه (M203)، شتاب (M201/M204) و Jerk/Junction Deviation (M205) همراه با تست رفت‌وبرگشت پله‌ای و امتیازدهی لرزش و صدا.",
                                    icon = Icons.Rounded.Speed,
                                    plannedItems = listOf(
                                        "خواندن و ویرایش M201، M203، M204 و M205",
                                        "تست رفت‌وبرگشت پله‌ای با امتیازدهی صدا و لرزش",
                                        "ذخیره بهترین پروفایل و بازگشت به مقادیر قبلی"
                                    ),
                                    onGoToConnection = { navigateTab(Routes.CONNECTION) }
                                )
                            }

                            composable(Routes.TEST_EXTRUDER) {
                                ExtruderTestScreen(
                                    uiState = uiState,
                                    onRefreshTemp = viewModel::refreshTemperatures,
                                    onSetHotendTarget = viewModel::setHotendTarget,
                                    onToggleHotend200 = viewModel::toggleHotend200,
                                    onToggleColdExtrusion = viewModel::setAllowColdExtrusion,
                                    onSelectExtrudeStep = viewModel::setExtrudeStep,
                                    onMoveFilament = viewModel::moveFilament,
                                    onOpenConnection = { navigateTab(Routes.CONNECTION) }
                                )
                            }

                            composable(Routes.TEST_BED) {
                                BedTestScreen(
                                    uiState = uiState,
                                    onRefreshTemp = viewModel::refreshTemperatures,
                                    onSetBedTarget = viewModel::setBedTarget,
                                    onToggleBed60 = viewModel::toggleBed60,
                                    onOpenConnection = { navigateTab(Routes.CONNECTION) }
                                )
                            }

                            composable(Routes.LOG) {
                                LogScreen(
                                    uiState = uiState,
                                    onSearchChange = viewModel::updateLogSearch,
                                    onFilterChange = viewModel::updateLogFilter,
                                    onToggleAutoScroll = viewModel::toggleLogAutoScroll,
                                    onSendManualCommand = viewModel::sendManualCommand,
                                    onClearLogs = viewModel::clearLogs,
                                    onShareLogs = viewModel::shareLogs
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutMeDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Image(
                painter = painterResource(id = R.drawable.ic_launcher_art_1798385190790),
                contentDescription = stringResource(R.string.app_name),
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(14.dp))
            )
        },
        title = {
            Text(
                text = stringResource(R.string.about_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.about_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.about_version_label),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LtrText(
                                text = "1.0.0",
                                style = MonoTextStyles.codeSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.about_hw_label),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LtrText(
                                text = "MW-X1 / STM32F407",
                                style = MonoTextStyles.codeSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.about_developer_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.testTag("about_dialog_close_button")
            ) {
                Text(stringResource(R.string.close))
            }
        }
    )
}

@Composable
private fun ScrollableBottomTabBar(
    tabs: List<NavTabItem>,
    currentRoute: String,
    onSelectTab: (String) -> Unit
) {
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val activeIndex = tabs.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)

    LaunchedEffect(activeIndex) {
        listState.animateScrollToItem(activeIndex)
    }

    // In RTL LazyRow: backward = physical RIGHT edge (start), forward = physical LEFT edge (end)
    val canScrollRight by remember { derivedStateOf { listState.canScrollBackward } }
    val canScrollLeft by remember { derivedStateOf { listState.canScrollForward } }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 66.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Start edge (Physical RIGHT in RTL) — scroll back indicator
                ScrollArrowButton(
                    icon = Icons.Rounded.ChevronRight,
                    contentDescription = "اسکرول به راست",
                    enabled = canScrollRight,
                    testTag = "bottom_bar_arrow_right",
                    onClick = {
                        coroutineScope.launch {
                            val target = (listState.firstVisibleItemIndex - 2).coerceAtLeast(0)
                            listState.animateScrollToItem(target)
                        }
                    }
                )

                LazyRow(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    itemsIndexed(tabs, key = { _, item -> item.route }) { _, tab ->
                        val selected = tab.route == currentRoute
                        val pillBg by animateColorAsState(
                            targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                            label = "tab_pill_bg"
                        )
                        val contentTint by animateColorAsState(
                            targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            label = "tab_content_tint"
                        )
                        Column(
                            modifier = Modifier
                                .heightIn(min = 52.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectTab(tab.route) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag(tab.testTag),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(pillBg)
                                    .padding(horizontal = 12.dp, vertical = 3.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = stringResource(tab.labelRes),
                                    tint = contentTint,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(tab.labelRes),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = contentTint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                // End edge (Physical LEFT in RTL) — scroll forward indicator
                ScrollArrowButton(
                    icon = Icons.Rounded.ChevronLeft,
                    contentDescription = "اسکرول به چپ",
                    enabled = canScrollLeft,
                    testTag = "bottom_bar_arrow_left",
                    onClick = {
                        coroutineScope.launch {
                            val target = (listState.firstVisibleItemIndex + 2).coerceAtMost(tabs.lastIndex)
                            listState.animateScrollToItem(target)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun ScrollArrowButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .width(34.dp)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.22f)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun ScrollableSideRail(
    tabs: List<NavTabItem>,
    currentRoute: String,
    onSelectTab: (String) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxHeight()
            .width(108.dp)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentPadding = PaddingValues(vertical = 8.dp, horizontal = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                itemsIndexed(tabs, key = { _, item -> item.route }) { _, tab ->
                    val selected = tab.route == currentRoute
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .clickable { onSelectTab(tab.route) }
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                            .testTag(tab.testTag),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = stringResource(tab.labelRes),
                            tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(tab.labelRes),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}
