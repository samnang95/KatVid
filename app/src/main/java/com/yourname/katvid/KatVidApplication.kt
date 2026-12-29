package com.yourname.katvid

import android.app.Application
import com.yourname.katvid.di.AppContainer

class KatVidApplication : Application() {
    val container by lazy { AppContainer(this) }
}
