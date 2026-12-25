package uz.burkozel.pro

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import uz.burkozel.pro.ui.AppNav
import uz.burkozel.pro.ui.BurkozelTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as BurkozelApp).container
        setContent {
            BurkozelTheme {
                AppNav(container)
            }
        }
    }
}
