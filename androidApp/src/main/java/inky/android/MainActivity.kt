package inky.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import inky.android.presentation.InkyGameScreen
import inky.android.ui.InkyTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            InkyTheme {
                InkyGameScreen()
            }
        }
    }
}