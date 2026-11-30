package app.focuser

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.focuser.ui.navigation.FocuserNavHost
import app.focuser.ui.theme.FocuserTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onStart() {
        super.onStart()
        val container = (application as FocuserApp).container
        container.appScope.launch { container.cycleController.reconcile() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FocuserTheme {
                FocuserNavHost()
            }
        }
    }
}
