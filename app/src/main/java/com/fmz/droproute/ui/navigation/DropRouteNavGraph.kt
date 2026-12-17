package com.fmz.droproute.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.fmz.droproute.ui.active.ActiveDeliveryScreen
import com.fmz.droproute.ui.home.HomeScreen
import com.fmz.droproute.ui.scanner.ScannerScreen

private object Routes {
    const val HOME = "home"
    const val SCANNER = "scanner"
    const val ACTIVE_DELIVERY = "active_delivery"
}

@Composable
fun DropRouteNavGraph(
    incomingSharedText: String?,
    onSharedTextConsumed: () -> Unit
) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = Routes.HOME
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                incomingSharedText = incomingSharedText,
                onSharedTextConsumed = onSharedTextConsumed,
                onOpenScanner = {
                    navController.navigate(Routes.SCANNER)
                },
                onOpenActiveDelivery = {
                    navController.navigate(Routes.ACTIVE_DELIVERY)
                }
            )
        }

        composable(Routes.SCANNER) {
            ScannerScreen(
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.ACTIVE_DELIVERY) {
            ActiveDeliveryScreen(
                onBack = { navController.popBackStack() }
            )
        }
    }
}
