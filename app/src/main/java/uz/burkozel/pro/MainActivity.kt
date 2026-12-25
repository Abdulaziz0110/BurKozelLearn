package uz.burkozel.pro

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import uz.burkozel.pro.ui.AppNav
import uz.burkozel.pro.ui.LocalApp
import uz.burkozel.pro.ui.look.BurkozelTheme
import uz.burkozel.pro.ui.look.LocalCardArt

class MainActivity : ComponentActivity() {
    private val toTable = MutableStateFlow(0)
    private val app get() = (application as BurkozelApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) look(intent)
        val app = app
        setContent {
            val options by app.prefs.options.collectAsStateWithLifecycle()
            val dark = when (options.theme) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
            DisposableEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(style, style)
                onDispose {}
            }
            CompositionLocalProvider(LocalApp provides app, LocalCardArt provides app.art) { BurkozelTheme(dark) { AppNav(app, toTable) } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        look(intent)
    }

    private fun look(i: Intent?) {
        if (i?.action == OPEN_TABLE) toTable.value++
    }

    override fun onStart() {
        super.onStart()
        app.shown()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) app.hidden()
    }

    companion object {
        const val OPEN_TABLE = "uz.burkozel.pro.OPEN_TABLE"
    }
}
