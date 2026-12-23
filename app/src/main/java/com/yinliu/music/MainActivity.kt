package com.yinliu.music

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Composable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.luminance
import androidx.hilt.navigation.compose.hiltViewModel
import com.yinliu.music.ui.theme.WoleTheme
import com.yinliu.music.ui.MusicApp
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // “心乐”支持浅色、深色与跟随系统：先设置透明系统栏，主题切换时再同步图标明暗。
        val transparentDarkBars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = transparentDarkBars, navigationBarStyle = transparentDarkBars)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // 避免三键导航的手势条/对比度蒙层变成白底，盖住迷你播放器。
            window.isNavigationBarContrastEnforced = false
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        setContent {
            WoleRoot()
        }
    }
}

/** 观察已保存的浅色 / 深色 / 跟随系统偏好，并同步状态栏和系统导航栏图标明暗。 */
@Composable
private fun WoleRoot(vm: MainViewModel = hiltViewModel()) {
    val mode by vm.themeMode.collectAsState()
    WoleTheme(mode) {
        val view = LocalView.current
        val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
            @Suppress("DEPRECATION")
            window.statusBarColor = Color.TRANSPARENT
            @Suppress("DEPRECATION")
            window.navigationBarColor = Color.TRANSPARENT
        }
        MusicApp(vm)
    }
}
