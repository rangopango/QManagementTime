package com.sabil.qnow.ui.business

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.sabil.qnow.ui.auth.SplashScreen
import com.sabil.qnow.ui.i18n.Text
import com.sabil.qnow.ui.navigation.DashboardRoute
import com.sabil.qnow.ui.navigation.EditBusinessRoute
import com.sabil.qnow.ui.navigation.DisplayRoute
import com.sabil.qnow.ui.navigation.PosterRoute

@Composable
fun BusinessApp(onSignOut: () -> Unit, vm: MyBusinessViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    when (state) {
        MyBusinessState.Loading -> SplashScreen()
        // Registration finishes by writing the business doc, which flips this to Registered.
        MyBusinessState.NotRegistered -> BusinessFormScreen(onClose = null, onSaved = {})
        is MyBusinessState.Registered -> {
            val nav = rememberNavController()
            NavHost(nav, startDestination = DashboardRoute) {
                composable<DashboardRoute> {
                    SellerHome(
                        onEdit = { nav.navigate(EditBusinessRoute) },
                        onSignOut = onSignOut,
                        onDisplay = { nav.navigate(DisplayRoute) },
                        onPoster = { nav.navigate(PosterRoute) },
                    )
                }
                composable<DisplayRoute> { DisplayScreen(onClose = nav::popBackStack) }
                composable<PosterRoute> { PosterScreen(onClose = nav::popBackStack) }
                composable<EditBusinessRoute>(
                    enterTransition = { slideInVertically { it } + fadeIn() },
                    popExitTransition = { slideOutVertically { it } + fadeOut() },
                ) {
                    BusinessFormScreen(onClose = nav::popBackStack, onSaved = { nav.popBackStack() })
                }
            }
        }
    }
}

private enum class SellerTab(val label: String, val icon: ImageVector) {
    QUEUE("Queue", Icons.Rounded.FormatListNumbered),
    SUMMARY("Summary", Icons.Rounded.BarChart),
    OFFERS("Offers", Icons.Rounded.Campaign),
    STAFF("Staff", Icons.Rounded.Group),
    PROFILE("Profile", Icons.Rounded.AccountCircle),
}

/** The seller's four tabs: live queue, summary & earnings, offers, and staff. */
@Composable
private fun SellerHome(onEdit: () -> Unit, onSignOut: () -> Unit, onDisplay: () -> Unit, onPoster: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Scaffold(
        // Each tab draws its own coloured header behind the status bar.
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            NavigationBar {
                SellerTab.entries.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(t.icon, null) },
                        label = { Text(t.label) },
                    )
                }
            }
        },
    ) { inner ->
        Box(Modifier.fillMaxSize().padding(inner).consumeWindowInsets(inner)) {
            when (SellerTab.entries[tab]) {
                SellerTab.QUEUE -> DashboardScreen(onEdit = onEdit, onSignOut = onSignOut, onDisplay = onDisplay, onPoster = onPoster)
                SellerTab.SUMMARY -> SummaryScreen()
                SellerTab.OFFERS -> OffersScreen()
                SellerTab.STAFF -> StaffScreen()
                SellerTab.PROFILE -> SellerProfileScreen(onEdit = onEdit, onPoster = onPoster, onDisplay = onDisplay)
            }
        }
    }
}
