package io.github.dergachovda.focus3tpms

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.dergachovda.focus3tpms.ui.Focus3TpmsApp
import io.github.dergachovda.focus3tpms.ui.theme.Focus3TpmsTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Focus3TpmsTheme {
                Focus3TpmsApp()
            }
        }
    }
}
