package com.mimi.manager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.mimi.manager.ui.screens.AboutScreen
import com.mimi.manager.ui.screens.AllowlistScreen
import com.mimi.manager.ui.screens.HomeScreen
import com.mimi.manager.ui.screens.LogScreen
import com.mimi.manager.ui.theme.MimiTheme

/**
 * 单 Activity 入口。
 * 使用 Material 3 的 Scaffold + NavigationBar 实现四个底部 Tab，
 * 页面内容由 Navigation Compose 管理。
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 全面屏边到边显示，内边距交给 Scaffold 处理
        enableEdgeToEdge()
        setContent {
            MimiTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MimiApp()
                }
            }
        }
    }
}

/** 根据 Tab 返回底部导航图标。 */
private fun iconFor(tab: MimiTab): ImageVector = when (tab) {
    MimiTab.HOME -> Icons.Filled.Home
    MimiTab.ALLOWLIST -> Icons.AutoMirrored.Filled.List
    MimiTab.LOG -> Icons.Filled.Info
    MimiTab.ABOUT -> Icons.Filled.Settings
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MimiApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Mimi Manager") })
        },
        bottomBar = {
            // Material 3 的 NavigationBar 是 BottomNavigation 的对应组件
            NavigationBar {
                MimiTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentRoute == tab.route,
                        onClick = {
                            if (currentRoute != tab.route) {
                                navController.navigate(tab.route) {
                                    // 回到起始页并保留各 Tab 的状态
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        },
                        icon = { Icon(iconFor(tab), contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = MimiTab.HOME.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(MimiTab.HOME.route) { HomeScreen() }
            composable(MimiTab.ALLOWLIST.route) { AllowlistScreen() }
            composable(MimiTab.LOG.route) { LogScreen() }
            composable(MimiTab.ABOUT.route) { AboutScreen() }
        }
    }
}
