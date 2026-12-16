package com.fatih.photoeditor.ui.navigation

import android.net.Uri
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.fatih.photoeditor.ui.collage.CollageScreen
import com.fatih.photoeditor.ui.editor.EditorScreen
import com.fatih.photoeditor.ui.editor.EditorViewModel
import com.fatih.photoeditor.ui.gallery.GalleryScreen
import com.fatih.photoeditor.ui.home.HomeScreen

private object Routes {
    const val HOME = "home"
    const val GALLERY = "gallery"
    const val COLLAGE = "collage"
    const val EDITOR = "editor/{${EditorViewModel.URI_ARGUMENT}}"

    fun editor(uri: Uri): String = "editor/${Uri.encode(uri.toString())}"
}

private const val ENTER_MILLIS = 240
private const val EXIT_MILLIS = 160

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    val openEditor: (Uri) -> Unit = { uri ->
        navController.navigate(Routes.editor(uri)) { launchSingleTop = true }
    }

    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
        enterTransition = {
            fadeIn(tween(ENTER_MILLIS)) + slideInHorizontally(tween(ENTER_MILLIS)) { it / 12 }
        },
        exitTransition = { fadeOut(tween(EXIT_MILLIS)) },
        popEnterTransition = { fadeIn(tween(ENTER_MILLIS)) },
        popExitTransition = {
            fadeOut(tween(EXIT_MILLIS)) + slideOutHorizontally(tween(EXIT_MILLIS)) { it / 12 }
        },
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                onOpenPhoto = openEditor,
                onOpenGallery = {
                    navController.navigate(Routes.GALLERY) { launchSingleTop = true }
                },
                onOpenCollage = {
                    navController.navigate(Routes.COLLAGE) { launchSingleTop = true }
                },
            )
        }
        composable(Routes.COLLAGE) {
            CollageScreen(onBack = { navController.goBack() }, onOpenEditor = openEditor)
        }
        composable(Routes.GALLERY) {
            GalleryScreen(onBack = { navController.goBack() }, onOpenPhoto = openEditor)
        }
        composable(
            route = Routes.EDITOR,
            arguments = listOf(
                navArgument(EditorViewModel.URI_ARGUMENT) { type = NavType.StringType },
            ),
        ) {
            EditorScreen(onBack = { navController.goBack() })
        }
    }
}

/** Ignores a second tap on "back" that would otherwise leave a blank window. */
private fun NavHostController.goBack() {
    if (previousBackStackEntry != null) popBackStack()
}
