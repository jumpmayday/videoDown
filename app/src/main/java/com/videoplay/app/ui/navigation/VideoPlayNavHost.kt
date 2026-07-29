package com.videoplay.app.ui.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.videoplay.app.ui.detail.VideoDetailScreen
import com.videoplay.app.ui.download.DownloadTasksScreen
import com.videoplay.app.ui.folder.FolderScreen
import com.videoplay.app.ui.home.HomeScreen
import com.videoplay.app.ui.permission.PermissionGate
import com.videoplay.app.ui.player.PlayerScreen
import com.videoplay.app.ui.settings.SettingsScreen
import com.videoplay.app.ui.sniff.SniffScreen

object Routes {
    const val HOME = "home"
    const val FOLDER = "folder/{bucketId}/{bucketName}"
    const val SETTINGS = "settings"
    const val SNIFF = "sniff"
    const val TASKS = "tasks"
    const val PLAYER = "player/{videoId}"
    const val DETAIL = "detail/{videoId}"

    fun folder(bucketId: String, bucketName: String): String {
        return "folder/${Uri.encode(bucketId)}/${Uri.encode(bucketName)}"
    }

    fun player(videoId: Long): String = "player/$videoId"
    fun detail(videoId: Long): String = "detail/$videoId"
}

@Composable
fun VideoPlayNavHost() {
    PermissionGate {
        val navController = rememberNavController()
        NavHost(navController = navController, startDestination = Routes.HOME) {
            composable(Routes.HOME) {
                HomeScreen(
                    onOpenFolder = { id, name ->
                        navController.navigate(Routes.folder(id, name))
                    },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    onOpenSniff = { navController.navigate(Routes.SNIFF) },
                    onOpenVideo = { videoId ->
                        navController.navigate(Routes.player(videoId))
                    }
                )
            }
            composable(
                route = Routes.FOLDER,
                arguments = listOf(
                    navArgument("bucketId") { type = NavType.StringType },
                    navArgument("bucketName") { type = NavType.StringType }
                )
            ) { entry ->
                val bucketId = Uri.decode(entry.arguments?.getString("bucketId").orEmpty())
                FolderScreen(
                    bucketId = bucketId,
                    onBack = { navController.popBackStack() },
                    onOpenVideo = { videoId ->
                        navController.navigate(Routes.player(videoId))
                    },
                    onOpenDetail = { videoId ->
                        navController.navigate(Routes.detail(videoId))
                    }
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.SNIFF) {
                SniffScreen(
                    onBack = { navController.popBackStack() },
                    onOpenTasks = { navController.navigate(Routes.TASKS) }
                )
            }
            composable(Routes.TASKS) {
                DownloadTasksScreen(onBack = { navController.popBackStack() })
            }
            composable(
                route = Routes.PLAYER,
                arguments = listOf(navArgument("videoId") { type = NavType.LongType })
            ) { entry ->
                val videoId = entry.arguments?.getLong("videoId") ?: 0L
                PlayerScreen(
                    videoId = videoId,
                    onBack = { navController.popBackStack() },
                    onOpenDownloads = {
                        navController.navigate(Routes.TASKS) {
                            launchSingleTop = true
                        }
                    }
                )
            }
            composable(
                route = Routes.DETAIL,
                arguments = listOf(navArgument("videoId") { type = NavType.LongType })
            ) { entry ->
                val videoId = entry.arguments?.getLong("videoId") ?: 0L
                VideoDetailScreen(
                    videoId = videoId,
                    onBack = { navController.popBackStack() },
                    onPlay = { navController.navigate(Routes.player(videoId)) }
                )
            }
        }
    }
}
