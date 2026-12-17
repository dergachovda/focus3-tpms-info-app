package io.github.dergachovda.focus3tpms

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.dergachovda.focus3tpms.ui.Focus3TpmsApp
import io.github.dergachovda.focus3tpms.ui.theme.Focus3TpmsTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            Focus3TpmsTheme(darkTheme = true, dynamicColor = false) {
                Focus3TpmsApp()
            }
        }
    }
}
