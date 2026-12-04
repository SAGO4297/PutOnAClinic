package com.putonaclinic.app.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Biotech
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.putonaclinic.app.ui.calendar.CalendarScreen
import com.putonaclinic.app.ui.dashboard.DashboardScreen
import com.putonaclinic.app.ui.finance.FinanceScreen
import com.putonaclinic.app.ui.labs.LabDetailScreen
import com.putonaclinic.app.ui.labs.LabEditScreen
import com.putonaclinic.app.ui.labs.LabsScreen
import com.putonaclinic.app.ui.patients.ImportContactsScreen
import com.putonaclinic.app.ui.patients.PatientEditScreen
import com.putonaclinic.app.ui.patients.PatientsScreen
import com.putonaclinic.app.ui.settings.SettingsScreen
import com.putonaclinic.app.ui.specialists.SpecialistDetailScreen
import com.putonaclinic.app.ui.specialists.SpecialistEditScreen

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("dashboard", "Home", Icons.Filled.Dashboard),
    Tab("calendar", "Calendar", Icons.Filled.CalendarMonth),
    Tab("patients", "Patients", Icons.Filled.People),
    Tab("labs", "Partners", Icons.Filled.Biotech),
    Tab("finance", "Finance", Icons.Filled.AccountBalanceWallet),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClinicNavHost() {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBar = tabs.any { it.route == currentRoute }

    fun goTab(route: String) = nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    Scaffold(
        bottomBar = {
            if (showBar) {
                NavigationBar {
                    tabs.forEach { t ->
                        NavigationBarItem(
                            selected = currentRoute == t.route,
                            onClick = { goTab(t.route) },
                            icon = { Icon(t.icon, contentDescription = null) },
                            label = { Text(t.label) },
                        )
                    }
                }
            }
        },
    ) { inner ->
        NavHost(nav, startDestination = "dashboard", modifier = Modifier.padding(inner).consumeWindowInsets(inner)) {
            composable("dashboard") {
                DashboardScreen(onOpenSettings = { nav.navigate("settings") }, onOpenCalendar = { goTab("calendar") })
            }
            composable("calendar") { CalendarScreen() }
            composable("patients") {
                PatientsScreen(
                    onAdd = { nav.navigate("patient/0") },
                    onEdit = { nav.navigate("patient/$it") },
                    onImport = { nav.navigate("patients/import") },
                )
            }
            composable("patient/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                PatientEditScreen(it.arguments?.getLong("id") ?: 0L, onDone = { nav.popBackStack() })
            }
            composable("patients/import") { ImportContactsScreen(onDone = { nav.popBackStack() }) }
            composable("labs") {
                LabsScreen(
                    onAddLab = { nav.navigate("lab/edit/0") },
                    onOpenLab = { nav.navigate("lab/$it") },
                    onAddSpecialist = { nav.navigate("specialist/edit/0") },
                    onOpenSpecialist = { nav.navigate("specialist/$it") },
                )
            }
            composable("lab/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                val id = it.arguments?.getLong("id") ?: 0L
                LabDetailScreen(id, onBack = { nav.popBackStack() }, onEdit = { nav.navigate("lab/edit/$id") })
            }
            composable("lab/edit/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                LabEditScreen(it.arguments?.getLong("id") ?: 0L, onDone = { nav.popBackStack() })
            }
            composable("specialist/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                val id = it.arguments?.getLong("id") ?: 0L
                SpecialistDetailScreen(id, onBack = { nav.popBackStack() }, onEdit = { nav.navigate("specialist/edit/$id") })
            }
            composable("specialist/edit/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                SpecialistEditScreen(it.arguments?.getLong("id") ?: 0L, onDone = { nav.popBackStack() })
            }
            composable("finance") { FinanceScreen() }
            composable("settings") { SettingsScreen(onBack = { nav.popBackStack() }) }
        }
    }
}
