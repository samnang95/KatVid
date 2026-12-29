package com.yourname.katvid

import com.yourname.katvid.route.KatVidNavHost
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.yourname.katvid.core.designsystem.theme.KatVidTheme
import com.yourname.katvid.data.settings.DeviceLanguageRepository

class MainActivity : ComponentActivity() {
    // Applies the language chosen in Settings on Android 12 and older.
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(DeviceLanguageRepository.localized(newBase))
    }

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
