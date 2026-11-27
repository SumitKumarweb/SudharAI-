package com.sudharai.app.ui.navigation

import com.sudharai.app.core.tr
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.sudharai.app.AppContainer
import com.sudharai.app.SudharApp
import com.sudharai.app.core.SessionEvents
import com.sudharai.app.data.remote.UserDto
import com.sudharai.app.data.repo.TestKind
import com.sudharai.app.ui.auth.*
import com.sudharai.app.ui.components.OfflineBanner
import com.sudharai.app.ui.ca.CurrentAffairsScreen
import com.sudharai.app.ui.ca.CurrentAffairsViewModel
import com.sudharai.app.ui.doubt.DoubtsScreen
import com.sudharai.app.ui.doubt.DoubtsViewModel
import com.sudharai.app.ui.home.*
import com.sudharai.app.ui.launch.LaunchScreen
import com.sudharai.app.ui.launch.LaunchViewModel
import com.sudharai.app.ui.launch.StartDestination
import com.sudharai.app.ui.profile.ProfileScreen
import com.sudharai.app.ui.profile.ProfileViewModel
import com.sudharai.app.ui.profile.SettingsScreen
import com.sudharai.app.ui.test.TestRunnerScreen
import com.sudharai.app.ui.test.TestRunnerViewModel
import com.sudharai.app.ui.theme.AppTheme

@Composable
fun container(): AppContainer = (LocalContext.current.applicationContext as SudharApp).container

@Composable
inline fun <reified VM : ViewModel> appViewModel(key: String? = null, crossinline create: (AppContainer) -> VM): VM {
    val c = container()
    return viewModel(key = key, factory = viewModelFactory { initializer { create(c) } })
}

object Routes {
    const val LAUNCH = "launch"
    const val LOGIN = "login"
    const val ONBOARDING = "onboarding"
    const val NOTIFICATIONS = "notifications"
    const val SETTINGS = "settings"
    const val MAIN = "main?tab={tab}"
    fun main(tab: String = "home") = "main?tab=$tab"
    const val TEST = "test/{kind}?topic={topic}&mockId={mockId}&title={title}"
    fun test(kind: TestKind, topic: String? = null, mockId: String? = null, title: String? = null) =
        "test/${kind.name}?topic=${Uri.encode(topic ?: "")}&mockId=${Uri.encode(mockId ?: "")}&title=${Uri.encode(title ?: "")}"
}

@Composable
fun AppNav(modifier: Modifier = Modifier) {
    val nav = rememberNavController()
    val c = container()
    var loginNotice by remember { mutableStateOf<String?>(null) }
    var softUpdateUrl by remember { mutableStateOf<String?>(null) }
    var examOptions by remember { mutableStateOf(DefaultExams) }

    // Global session events: blocked account / moved to another device / refresh failed.
    LaunchedEffect(Unit) {
        SessionEvents.events.collect { e ->
            c.auth.wipeLocal()
            loginNotice = when (e) {
                SessionEvents.Event.Blocked -> tr("Aapka account block kar diya gaya hai. Help ke liye support@sudharai.com pe likho.", "Your account has been blocked. Write to support@sudharai.com for help.")
                SessionEvents.Event.SessionMoved -> tr("Aapne doosre phone pe login kiya hai. Ek account ek time pe ek hi phone pe chalta hai.", "You logged in on another phone. One account works on one phone at a time.")
                SessionEvents.Event.LoggedOut -> tr("Session expire ho gaya. Dobara login karo.", "Your session expired. Please log in again.")
            }
            nav.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
        }
    }

    fun afterAuth(user: UserDto) {
        val dest = when {
            !user.onboarded -> Routes.ONBOARDING
            !user.diagnosticCompleted -> Routes.test(TestKind.DIAGNOSTIC, title = "10-Min Diagnostic")
            else -> Routes.main()
        }
        nav.navigate(dest) { popUpTo(0) { inclusive = true } }
    }

    NavHost(nav, startDestination = Routes.LAUNCH, modifier = modifier) {
        composable(Routes.LAUNCH) {
            val vm = appViewModel { LaunchViewModel(it) }
            LaunchScreen(
                vm = vm,
                onReady = { dest, soft ->
                    softUpdateUrl = soft
                    vm.config?.exams?.takeIf { it.isNotEmpty() }?.let { examOptions = it }
                    val route = when (dest) {
                        StartDestination.LOGIN -> Routes.LOGIN
                        StartDestination.ONBOARDING -> Routes.ONBOARDING
                        StartDestination.DIAGNOSTIC -> Routes.test(TestKind.DIAGNOSTIC, title = "10-Min Diagnostic")
                        StartDestination.HOME -> Routes.main()
                    }
                    nav.navigate(route) { popUpTo(Routes.LAUNCH) { inclusive = true } }
                },
                onOpenOffline = { nav.navigate(Routes.test(TestKind.DAILY_FIX, title = "Offline Practice")) },
            )
        }
        composable(Routes.LOGIN) {
            val vm = appViewModel { LoginViewModel(it) }
            LoginScreen(vm, loginNotice) { user -> loginNotice = null; afterAuth(user) }
        }
        composable(Routes.ONBOARDING) {
            val vm = appViewModel { OnboardingViewModel(it, examOptions) }
            val user by c.session.userFlow.collectAsState(initial = null)
            OnboardingScreen(vm, user?.name?.substringBefore(' ').orEmpty()) { u -> afterAuth(u) }
        }
        composable(
            Routes.TEST,
            arguments = listOf(
                navArgument("kind") { type = NavType.StringType },
                navArgument("topic") { type = NavType.StringType; defaultValue = "" },
                navArgument("mockId") { type = NavType.StringType; defaultValue = "" },
                navArgument("title") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { entry ->
            val kind = TestKind.valueOf(entry.arguments!!.getString("kind")!!)
            val topic = entry.arguments!!.getString("topic").orEmpty().ifBlank { null }
            val mockId = entry.arguments!!.getString("mockId").orEmpty().ifBlank { null }
            val title = entry.arguments!!.getString("title").orEmpty().ifBlank { "Practice" }
            val vm = appViewModel(key = "${kind}_${topic}_${mockId}") { TestRunnerViewModel(it, kind, topic, mockId) }
            TestRunnerScreen(
                vm, title,
                onExit = {
                    // Diagnostic is often the first screen after onboarding, so always land on Home.
                    if (kind == TestKind.DIAGNOSTIC || !nav.popBackStack()) {
                        nav.navigate(Routes.main()) { popUpTo(0) { inclusive = true } }
                    }
                },
                onUpgrade = { nav.navigate(Routes.main("profile")) { popUpTo(0) { inclusive = true } } },
            )
        }
        composable(Routes.NOTIFICATIONS) {
            NotificationsScreen(
                appViewModel { NotificationsViewModel(it) },
                onBack = { nav.popBackStack() },
                onOpen = { n ->
                    val tab = when (n.type) { "RESULT", "REPORT" -> "practice"; "PRO" -> "profile"; "CA" -> "ca"; else -> "home" }
                    nav.navigate(Routes.main(tab)) { popUpTo(0) { inclusive = true } }
                },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(appViewModel { ProfileViewModel(it) }, onBack = { nav.popBackStack() }) {
                nav.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
            }
        }
        composable(
            Routes.MAIN,
            arguments = listOf(navArgument("tab") { type = NavType.StringType; defaultValue = "home" }),
        ) { entry ->
            MainScaffold(rootNav = nav, softUpdateUrl = softUpdateUrl, startTab = entry.arguments?.getString("tab") ?: "home")
        }
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("home", "Home", Icons.Outlined.Home),
    Tab("practice", "Practice", Icons.Outlined.School),
    Tab("ca", "Daily CA", Icons.Outlined.Newspaper),
    Tab("doubt", "Doubts", Icons.Outlined.Forum),
    Tab("profile", "Profile", Icons.Outlined.Person),
)

@Composable
fun MainScaffold(rootNav: NavHostController, softUpdateUrl: String?, startTab: String = "home") {
    val tabNav = rememberNavController()
    val backStack by tabNav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route
    val ctx = LocalContext.current
    val online by container().connectivity.online.collectAsState(initial = true)
    val colors = AppTheme.colors

    fun goTab(route: String) = tabNav.navigate(route) {
        popUpTo(tabNav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true; restoreState = true
    }
    fun startTest(kind: TestKind, topic: String? = null, mockId: String? = null, title: String) =
        rootNav.navigate(Routes.test(kind, topic, mockId, title))

    Scaffold(
        containerColor = colors.bg,
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            NavigationBar(containerColor = colors.surf, tonalElevation = 0.dp, windowInsets = WindowInsets(0)) {
                tabs.forEach { t ->
                    NavigationBarItem(
                        selected = current == t.route, onClick = { goTab(t.route) },
                        icon = { Icon(t.icon, t.label) }, label = { Text(t.label, maxLines = 1, softWrap = false) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = colors.text, selectedTextColor = colors.text, indicatorColor = colors.priSoft,
                            unselectedIconColor = colors.muted, unselectedTextColor = colors.muted,
                        ),
                    )
                }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (!online) OfflineBanner()
            NavHost(tabNav, startDestination = startTab) {
                composable("home") {
                    DashboardScreen(
                        vm = appViewModel { DashboardViewModel(it) },
                        onStartFix = { t -> startTest(TestKind.DAILY_FIX, t, title = "Today's 10-Min Fix") },
                        onChallenge = { t -> startTest(TestKind.CHALLENGE, t, title = "Daily Challenge") },
                        onDrill = { t -> startTest(TestKind.WEAK_DRILL, t, title = "$t Drill") },
                        onDiagnostic = { startTest(TestKind.DIAGNOSTIC, title = "10-Min Diagnostic") },
                        onMock = { goTab("practice") },
                        onDoubts = { goTab("doubt") },
                        onNotifications = { rootNav.navigate(Routes.NOTIFICATIONS) },
                        onSettings = { rootNav.navigate(Routes.SETTINGS) },
                        softUpdateUrl = softUpdateUrl,
                        onOpenUpdate = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))) },
                        onOpenCa = { goTab("ca") },
                    )
                }
                composable("practice") {
                    PracticeScreen(
                        vm = appViewModel { PracticeViewModel(it) },
                        onDailyFix = { startTest(TestKind.DAILY_FIX, title = "Daily Fix") },
                        onChallenge = { t -> startTest(TestKind.CHALLENGE, t, title = "Daily Challenge") },
                        onDrill = { t -> startTest(TestKind.WEAK_DRILL, t, title = "$t Drill") },
                        onMock = { id, title -> startTest(TestKind.MOCK, mockId = id, title = title) },
                        onUpgrade = { goTab("profile") },
                    )
                }
                composable("ca") {
                    CurrentAffairsScreen(appViewModel { CurrentAffairsViewModel(it) })
                }
                composable("doubt") {
                    DoubtsScreen(appViewModel { DoubtsViewModel(it) }, onUpgrade = { goTab("profile") })
                }
                composable("profile") {
                    ProfileScreen(
                        appViewModel { ProfileViewModel(it) },
                        onSettings = { rootNav.navigate(Routes.SETTINGS) },
                        onNotifications = { rootNav.navigate(Routes.NOTIFICATIONS) },
                    ) { rootNav.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } } }
                }
            }
        }
    }
}
