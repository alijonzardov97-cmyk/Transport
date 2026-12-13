package com.transport.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.transport.app.R
import com.transport.app.data.Repository
import com.transport.app.data.Role

object Routes {
    const val LOGIN = "login"
    const val ORDERS = "orders"
    const val NEW_ORDER = "newOrder"
    const val ORDER = "order/{id}"
    const val FEED = "feed"
    const val MY_BIDS = "myBids"
    const val PROFILE = "profile"
    const val SHIPMENT = "shipment/{id}"
    const val INVENTORY = "inventory/{id}"
    const val CHAT = "chat/{id}"
    fun order(id: String) = "order/$id"
    fun shipment(id: String) = "shipment/$id"
    fun inventory(id: String) = "inventory/$id"
    fun chat(id: String) = "chat/$id"
}

@Composable
fun AppNav(repo: Repository) {
    val nav = rememberNavController()
    var role by rememberSaveable { mutableStateOf(Role.SENDER) }
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    val tabs = if (role == Role.SENDER) listOf(Routes.ORDERS to R.string.orders, Routes.PROFILE to R.string.profile)
    else listOf(Routes.FEED to R.string.feed, Routes.MY_BIDS to R.string.my_bids, Routes.PROFILE to R.string.profile)

    Scaffold(bottomBar = {
        if (route in tabs.map { it.first }) NavigationBar {
            tabs.forEach { (r, label) ->
                NavigationBarItem(
                    selected = route == r,
                    onClick = { nav.navigate(r) { launchSingleTop = true; popUpTo(nav.graph.startDestinationId) } },
                    icon = {}, label = { Text(stringResource(label)) }
                )
            }
        }
    }) { pad ->
        NavHost(nav, startDestination = Routes.LOGIN, modifier = Modifier.padding(pad)) {
            composable(Routes.LOGIN) {
                LoginScreen { picked ->
                    role = picked
                    nav.navigate(if (picked == Role.SENDER) Routes.ORDERS else Routes.FEED) { popUpTo(Routes.LOGIN) { inclusive = true } }
                }
            }
            composable(Routes.ORDERS) { OrdersScreen(repo, onNew = { nav.navigate(Routes.NEW_ORDER) }, onOpen = { nav.navigate(Routes.order(it)) }) }
            composable(Routes.NEW_ORDER) { NewOrderScreen(repo, onDone = { nav.popBackStack() }) }
            composable(Routes.ORDER) { e ->
                val id = e.arguments?.getString("id").orEmpty()
                OrderDetailScreen(repo, id, role,
                    onShipment = { nav.navigate(Routes.shipment(id)) })
            }
            composable(Routes.FEED) { FeedScreen(repo, onOpen = { nav.navigate(Routes.order(it)) }) }
            composable(Routes.MY_BIDS) { MyBidsScreen(repo, onOpen = { nav.navigate(Routes.shipment(it)) }) }
            composable(Routes.PROFILE) { ProfileScreen(repo, role) }
            composable(Routes.SHIPMENT) { e ->
                val id = e.arguments?.getString("id").orEmpty()
                ShipmentScreen(repo, id, onInventory = { nav.navigate(Routes.inventory(id)) }, onChat = { nav.navigate(Routes.chat(id)) })
            }
            composable(Routes.INVENTORY) { e -> InventoryScreen(repo, e.arguments?.getString("id").orEmpty(), role) }
            composable(Routes.CHAT) { e -> ChatScreen(repo, e.arguments?.getString("id").orEmpty()) }
        }
    }
}
