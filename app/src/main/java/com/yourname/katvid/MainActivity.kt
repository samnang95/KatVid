package com.yourname.katvid

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.yourname.katvid.navigation.KatVidNavHost
import com.yourname.katvid.ui.theme.KatVidTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KatVidTheme {
                KatVidNavHost()
            }
        }
    }
}
