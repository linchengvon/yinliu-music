package com.yinliu.music

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import com.yinliu.music.ui.MusicApp
import com.yinliu.music.ui.theme.YinLiuTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 音流只有深色界面：系统栏始终透明、使用浅色图标，内容绘制到系统栏后方。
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
            YinLiuTheme { MusicApp() }
        }
    }
}
