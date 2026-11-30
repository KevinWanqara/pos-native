package com.wanqara.posnative.printers.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.wanqara.posnative.R
import com.wanqara.posnative.printers.DiagnosticsScreen
import com.wanqara.posnative.printers.data.AppStorage
import com.wanqara.posnative.printers.ui.screens.add.AddPrinterScreen
import com.wanqara.posnative.printers.ui.screens.configure.ConfigurePrinterScreen
import com.wanqara.posnative.printers.ui.screens.edit.EditPrinterScreen
import com.wanqara.posnative.printers.ui.screens.list.ListPrintersScreen
import com.wanqara.posnative.printers.ui.screens.tests.PrinterTestScreen
import com.wanqara.posnative.printers.ui.theme.Primary
import com.wanqara.posnative.printers.ui.theme.PrintersWanqaraTestTheme

/**
 * "Impresoras": the Wanqara printers app inside the POS.
 *
 * Printers app: `MainActivity` (Scaffold + NavHost after login). Same routes and
 * screens: list_printers (start, "+" adds), add_printer, edit_printer/{id},
 * configure_printer and diagnostics. There is no login, domain validation or
 * onboarding: the section uses the POS session (token, tenant, host and
 * company settings, see [AppStorage]). Back on the list returns to the POS.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrintersSection(onExit: () -> Unit) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val route = backStack?.destination?.route

    // Printers app MainActivity.maybeRequestNotificationPermission: the queue reports in notifications.
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val atStart = route == null || route == ROUTE_LIST
    BackHandler { if (atStart) onExit() else navController.popBackStack() }

    PrintersWanqaraTestTheme {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        when (route) {
                            "add_printer" -> Text("Agregar", color = Color.White)
                            "edit_printer/{printerId}" -> Text("Actualizar", color = Color.White)
                            "configure_printer" -> Text("Configuraciones", color = Color.White)
                            "diagnostics" -> Text("Diagnosticar impresora", color = Color.White)
                            else -> Column(horizontalAlignment = Alignment.Start) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        painterResource(id = R.drawable.ic_wanqara_logo_foreground),
                                        contentDescription = null,
                                        modifier = Modifier.size(28.dp),
                                        tint = Color.White,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Impresoras", color = Color.White)
                                }
                                AppStorage.getRuc(context)?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = Color.White)
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = Primary,
                        navigationIconContentColor = Color.White,
                        actionIconContentColor = Color.White,
                        titleContentColor = Color.White,
                    ),
                    navigationIcon = {
                        IconButton(onClick = { if (atStart) onExit() else navController.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = if (atStart) "Volver al punto de venta" else "Volver")
                        }
                    },
                    actions = {
                        if (atStart) {
                            IconButton(onClick = { navController.navigate("configure_printer") }) {
                                Icon(Icons.Filled.Settings, contentDescription = "Configuraciones")
                            }
                            IconButton(onClick = { navController.navigate("diagnostics") }) {
                                Icon(Icons.Filled.BugReport, contentDescription = "Diagnosticar impresora")
                            }
                        }
                    },
                )
            },
            floatingActionButton = {
                if (atStart) {
                    FloatingActionButton(
                        onClick = { navController.navigate("add_printer") },
                        containerColor = Primary,
                        contentColor = Color.White,
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Agregar impresora")
                    }
                }
            },
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = ROUTE_LIST,
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                enterTransition = { slideInHorizontally(initialOffsetX = { it }, animationSpec = tween(250)) },
                exitTransition = { slideOutHorizontally(targetOffsetX = { -it }, animationSpec = tween(250)) },
                popEnterTransition = { slideInHorizontally(initialOffsetX = { -it }, animationSpec = tween(250)) },
                popExitTransition = { slideOutHorizontally(targetOffsetX = { it }, animationSpec = tween(250)) },
            ) {
                composable(ROUTE_LIST) { ListPrintersScreen(navController) }
                composable("add_printer") { AddPrinterScreen(navController) }
                composable("edit_printer/{printerId}") { entry ->
                    EditPrinterScreen(entry.arguments?.getString("printerId"), navController)
                }
                composable("configure_printer") { ConfigurePrinterScreen() }
                composable("diagnostics") { DiagnosticsScreen(navController) }
                composable("printer_test") { PrinterTestScreen() }
            }
        }
    }
}

private const val ROUTE_LIST = "list_printers"
