package com.goelinfosys.tuitionmanager.ui.nav

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import com.goelinfosys.tuitionmanager.data.settings.Settings
import com.goelinfosys.tuitionmanager.feature.classes.TimetableTab
import com.goelinfosys.tuitionmanager.feature.fees.FeesScreen
import com.goelinfosys.tuitionmanager.feature.home.HomeScreen
import com.goelinfosys.tuitionmanager.feature.settings.SettingsScreen
import com.goelinfosys.tuitionmanager.feature.students.EnrolScreen
import com.goelinfosys.tuitionmanager.feature.students.StudentEditScreen
import com.goelinfosys.tuitionmanager.feature.students.StudentProfileScreen
import com.goelinfosys.tuitionmanager.feature.students.StudentsScreen
import com.goelinfosys.tuitionmanager.ui.AppViewModel

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("home", "Home", Icons.Default.Home),
    Tab("students", "Students", Icons.Default.Groups),
    Tab("timetable", "Timetable", Icons.Default.CalendarMonth),
    Tab("fees", "Fees", Icons.Default.CurrencyRupee),
    Tab("settings", "Settings", Icons.Default.Settings),
)

private val titles = mapOf(
    "student/{id}" to "Student", "studentEdit?id={id}" to "Student details", "enrol/{sid}?eid={eid}" to "Course and schedule", "summary" to "Monthly summary", "reports" to "Reports",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNav(vm: AppViewModel, snap: Snapshot, settings: Settings) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: "home"
    val isTab = tabs.any { it.route == route }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    // F11: reminders are on from the start, so ask for notification permission (Android 13+) when the app opens.
    // Android itself stops asking after the teacher says no twice.
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val notifPerm = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { }
    LaunchedEffect(Unit) {
        if (settings.remindersOn && android.os.Build.VERSION.SDK_INT >= 33 && !com.goelinfosys.tuitionmanager.work.Notifier.canPost(ctx)) {
            notifPerm.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val pending by vm.pendingRoute.collectAsState()
    LaunchedEffect(pending) {
        val r = pending ?: return@LaunchedEffect
        vm.pendingRoute.value = null
        if (r == "home") nav.popBackStack(nav.graph.findStartDestination().id, false)
        else nav.navigate(r) { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true }
    }

    fun go(r: String) = nav.navigate(r) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true; restoreState = true
    }

    // From Home, Fees always opens on the Dues tab, even if Payments was open last (no restoreState).
    fun openDues() = nav.navigate("fees") {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
    }

    Scaffold(
        topBar = {
            if (!isTab) TopAppBar(
                title = { Text(titles[route] ?: "") },
                navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.background),
            ) else if (route != "home") TopAppBar(title = { Text(tabs.first { it.route == route }.label) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.background))
        },
        bottomBar = {
            AnimatedVisibility(isTab, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
                NavigationBar {
                    tabs.forEach { t ->
                        NavigationBarItem(selected = route == t.route, onClick = { go(t.route) },
                            icon = { Icon(t.icon, null) }, label = { Text(t.label) })
                    }
                }
            }
        },
        floatingActionButton = {
            AnimatedVisibility(route == "students" || route == "home", enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                ExtendedFloatingActionButton(
                    onClick = { nav.navigate("studentEdit") },
                    icon = { Icon(Icons.Default.PersonAdd, null) }, text = { Text("Add student") },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        NavHost(
            nav, startDestination = "home",
            enterTransition = { fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 8 } },
            exitTransition = { fadeOut(tween(180)) },
            popEnterTransition = { fadeIn(tween(220)) },
            popExitTransition = { fadeOut(tween(180)) + slideOutHorizontally(tween(260)) { it / 8 } },
        ) {
            composable("home") { HomeScreen(vm, snap, settings, padding, openStudent = { nav.navigate("student/$it") }, openFees = { openDues() }, openSummary = { nav.navigate("summary") }) }
            composable("students") { StudentsScreen(vm, snap, settings, padding) { nav.navigate("student/$it") } }
            composable("timetable") { TimetableTab(vm, snap, padding) { nav.navigate("student/$it") } }
            composable("fees") { FeesScreen(vm, snap, padding) { nav.navigate("student/$it") } }
            composable("summary") { com.goelinfosys.tuitionmanager.feature.summary.SummaryScreen(snap, padding, openReports = { nav.navigate("reports") }) }
            composable("settings") { SettingsScreen(vm, settings, padding, openReports = { nav.navigate("reports") }) }
            composable("reports") { com.goelinfosys.tuitionmanager.feature.reports.ReportsScreen(vm, snap, settings, padding) }
            composable("student/{id}") { e ->
                val id = e.arguments?.getString("id") ?: return@composable
                StudentProfileScreen(vm, snap, id, padding,
                    edit = { nav.navigate("studentEdit?id=$id") },
                    enrol = { eid -> nav.navigate("enrol/$id" + (eid?.let { "?eid=$it" } ?: "")) })
            }
            composable("studentEdit?id={id}") { e ->
                val id = e.arguments?.getString("id")
                StudentEditScreen(vm, snap, id, padding, deleted = {
                    // Back past the edit screen and the deleted student's page.
                    nav.popBackStack(); nav.popBackStack()
                }) { savedId ->
                    nav.popBackStack()
                    // A new student goes straight on to their first course; Back lands on their profile.
                    if (id == null) { nav.navigate("student/$savedId"); nav.navigate("enrol/$savedId") }
                }
            }
            composable("enrol/{sid}?eid={eid}") { e ->
                val sid = e.arguments?.getString("sid") ?: return@composable
                EnrolScreen(vm, snap, sid, e.arguments?.getString("eid"), padding) { nav.popBackStack() }
            }
        }
    }
}
