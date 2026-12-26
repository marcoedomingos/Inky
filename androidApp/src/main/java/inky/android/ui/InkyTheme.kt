package inky.android.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable
fun InkyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF79CFFF),
            secondary = Color(0xFFFFC363),
            background = Color(0xFF101A32),
            surface = Color(0xFF101A32),
        ),
        content = content,
    )
}