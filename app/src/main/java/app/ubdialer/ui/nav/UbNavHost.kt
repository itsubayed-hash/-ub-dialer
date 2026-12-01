@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.ubdialer.ui.nav

import android.net.Uri
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.ubdialer.data.AppContainer
import app.ubdialer.ui.ContactsViewModel
import app.ubdialer.ui.DialerViewModel
import app.ubdialer.ui.HistoryViewModel
import app.ubdialer.ui.IdentityViewModel
import app.ubdialer.ui.LookupViewModel
import app.ubdialer.ui.SettingsViewModel
import app.ubdialer.ui.components.UbLogo
import app.ubdialer.ui.screens.AboutScreen
import app.ubdialer.ui.screens.BlockListScreen
import app.ubdialer.ui.screens.ContactDetailScreen
import app.ubdialer.ui.screens.ContactsScreen
import app.ubdialer.ui.screens.DialerScreen
import app.ubdialer.ui.screens.HistoryScreen
import app.ubdialer.ui.screens.HomeScreen
import app.ubdialer.ui.screens.LookupScreen
import app.ubdialer.ui.screens.PrivacyScreen
import app.ubdialer.ui.screens.ReportsScreen
import app.ubdialer.ui.screens.SettingsScreen
import app.ubdialer.ui.screens.SourcesScreen

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val TABS = listOf(
    Tab("home", "Home", Icons.Filled.Home),
    Tab("dial", "Keypad", Icons.Filled.Dialpad),
    Tab("contacts", "Contacts", Icons.Filled.Contacts),
    Tab("history", "History", Icons.Filled.History)
)

private fun title(route: String?): String = when {
    route == null -> "UB Dialer"
    route.startsWith("lookup") -> "Number lookup"
    route.startsWith("contact/") -> "Contact"
    else -> when (route) {
        "home" -> "UB Dialer"; "dial" -> "Keypad"; "contacts" -> "Contacts"; "history" -> "History"
        "settings" -> "Settings"; "blocklist" -> "Block list"; "reports" -> "My reports"
        "sources" -> "Spam database"; "privacy" -> "Privacy and permissions"; "about" -> "About"
        else -> "UB Dialer"
    }
}

@Composable
fun UbNavHost(container: AppContainer, dialNumber: String?, onDialConsumed: () -> Unit) {
    val nav = rememberNavController()
    val contacts: ContactsViewModel = viewModel(factory = viewModelFactory { initializer { ContactsViewModel(container) } })
    val history: HistoryViewModel = viewModel(factory = viewModelFactory { initializer { HistoryViewModel(container) } })
    val dialer: DialerViewModel = viewModel(factory = viewModelFactory { initializer { DialerViewModel(container, contacts) } })
    val lookup: LookupViewModel = viewModel(factory = viewModelFactory { initializer { LookupViewModel(container) } })
    val settings: SettingsViewModel = viewModel(factory = viewModelFactory { initializer { SettingsViewModel(container) } })
    val ids: IdentityViewModel = viewModel(factory = viewModelFactory { initializer { IdentityViewModel(container) } })
    val s by settings.settings.collectAsState()

    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val isTab = route in TABS.map { it.route }

    var dialArg: String? = null
    LaunchedEffect(dialNumber) {
        if (!dialNumber.isNullOrEmpty()) {
            nav.navigate("dial") { popUpTo(nav.graph.findStartDestination().id); launchSingleTop = true }
        }
    }
    dialArg = dialNumber

    fun openLookup(number: String) = nav.navigate("lookup?number=${Uri.encode(number)}")

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (route == "home") { UbLogo(24.dp); androidx.compose.foundation.layout.Spacer(Modifier.padding(4.dp)) }
                        Text(title(route))
                    }
                },
                navigationIcon = {
                    if (!isTab && route != null) IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    if (isTab) {
                        IconButton(onClick = { nav.navigate("lookup") }) { Icon(Icons.Filled.Search, "Number lookup") }
                        IconButton(onClick = { nav.navigate("settings") }) { Icon(Icons.Filled.Settings, "Settings") }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.background)
            )
        },
        bottomBar = {
            if (isTab) NavigationBar {
                TABS.forEach { t ->
                    NavigationBarItem(
                        selected = route == t.route,
                        onClick = {
                            nav.navigate(t.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true; restoreState = true
                            }
                        },
                        icon = { Icon(t.icon, t.label) }, label = { Text(t.label) }
                    )
                }
            }
        }
    ) { pad ->
        NavHost(nav, startDestination = "home", modifier = Modifier.padding(pad)) {
            composable("home") {
                HomeScreen(
                    contacts, history, ids, settings,
                    onOpenContact = { nav.navigate("contact/$it") },
                    onLookup = ::openLookup,
                    onBlock = { settings.blockWithDefaultRegion(it) },
                    onSeeHistory = { nav.navigate("history") { launchSingleTop = true } },
                    onOpenSources = { nav.navigate("sources") }
                )
            }
            composable("dial") {
                DialerScreen(dialer, s.defaultSimId, dialArg)
                LaunchedEffect(dialArg) { if (dialArg != null) onDialConsumed() }
            }
            composable("contacts") { ContactsScreen(contacts, { nav.navigate("contact/$it") }, s.defaultSimId) }
            composable("history") { HistoryScreen(history, ids, s.defaultSimId, ::openLookup) { settings.blockWithDefaultRegion(it) } }
            composable("contact/{id}", listOf(navArgument("id") { type = NavType.LongType })) { e ->
                ContactDetailScreen(contacts, e.arguments?.getLong("id") ?: -1L, s.defaultSimId, { nav.popBackStack() }, ::openLookup)
            }
            composable(
                "lookup?number={number}",
                listOf(navArgument("number") { type = NavType.StringType; nullable = true; defaultValue = null })
            ) { e -> LookupScreen(lookup, e.arguments?.getString("number"), s.defaultSimId) }
            composable("settings") { SettingsScreen(settings) { nav.navigate(it) } }
            composable("blocklist") { BlockListScreen(settings) }
            composable("reports") { ReportsScreen(settings) }
            composable("sources") { SourcesScreen(settings) }
            composable("privacy") { PrivacyScreen(settings) }
            composable("about") { AboutScreen() }
        }
    }
}

