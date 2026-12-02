package app.vent

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.vent.data.initializeVentSessionStorage
import app.vent.data.initializeVentSessionStorage

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        initializeVentSessionStorage(applicationContext)
        initializeVentSessionStorage(applicationContext)
        setContent { VentApp() }
    }
}
