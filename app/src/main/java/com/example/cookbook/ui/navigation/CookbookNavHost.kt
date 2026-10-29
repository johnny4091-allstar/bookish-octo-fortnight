package com.example.cookbook.ui.navigation

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.cookbook.ui.ai.AiScreen
import com.example.cookbook.ui.cooking.CookingScreen
import com.example.cookbook.ui.planner.PlannerScreen
import com.example.cookbook.ui.recipes.RecipeDetailScreen
import com.example.cookbook.ui.recipes.RecipeEditScreen
import com.example.cookbook.ui.recipes.RecipeListScreen
import com.example.cookbook.ui.settings.SettingsScreen
import com.example.cookbook.ui.shopping.ShoppingScreen
import kotlin.reflect.KClass

private data class TopLevel(val label: String, val icon: ImageVector, val route: Any, val routeClass: KClass<*>)

private val topLevel = listOf(
    TopLevel("Recipes", Icons.Filled.MenuBook, RecipesRoute, RecipesRoute::class),
    TopLevel("Planner", Icons.Filled.CalendarMonth, PlannerRoute, PlannerRoute::class),
    TopLevel("Shopping", Icons.Filled.ShoppingCart, ShoppingRoute, ShoppingRoute::class),
    TopLevel("Ideas", Icons.Filled.AutoAwesome, AiRoute, AiRoute::class),
    TopLevel("Settings", Icons.Filled.Settings, SettingsRoute, SettingsRoute::class),
)

@Composable
fun CookbookNavHost() {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val destination = backStack?.destination
    val showBottomBar = topLevel.any { item -> destination?.hasRoute(item.routeClass) == true }

    fun goToTopLevel(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    topLevel.forEach { item ->
                        val selected = destination?.hierarchy?.any { it.hasRoute(item.routeClass) } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = { goToTopLevel(item.route) },
                            icon = { Icon(item.icon, contentDescription = null) },
                            label = { Text(item.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = RecipesRoute,
            modifier = Modifier
                .padding(bottom = padding.calculateBottomPadding())
                .consumeWindowInsets(padding),
        ) {
            composable<RecipesRoute> {
                RecipeListScreen(
                    onOpenRecipe = { navController.navigate(RecipeDetailRoute(it)) },
                    onAddRecipe = { navController.navigate(RecipeEditRoute()) },
                )
            }
            composable<RecipeDetailRoute> {
                RecipeDetailScreen(
                    onBack = { navController.popBackStack() },
                    onEdit = { id -> navController.navigate(RecipeEditRoute(id)) },
                    onStartCooking = { id, servings -> navController.navigate(CookingRoute(id, servings)) },
                )
            }
            composable<RecipeEditRoute> {
                RecipeEditScreen(
                    onBack = { navController.popBackStack() },
                    onSaved = { id, isNew ->
                        navController.popBackStack()
                        if (isNew) navController.navigate(RecipeDetailRoute(id))
                    },
                )
            }
            composable<CookingRoute> {
                CookingScreen(onClose = { navController.popBackStack() })
            }
            composable<PlannerRoute> {
                PlannerScreen(onOpenRecipe = { navController.navigate(RecipeDetailRoute(it)) })
            }
            composable<ShoppingRoute> { ShoppingScreen() }
            composable<AiRoute> {
                AiScreen(
                    onOpenRecipe = { navController.navigate(RecipeDetailRoute(it)) },
                    onOpenSettings = { goToTopLevel(SettingsRoute) },
                    onOpenPlanner = { goToTopLevel(PlannerRoute) },
                )
            }
            composable<SettingsRoute> { SettingsScreen() }
        }
    }
}
