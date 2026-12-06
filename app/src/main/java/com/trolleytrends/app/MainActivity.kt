package com.trolleytrends.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.trolleytrends.app.ui.TrolleyApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { TrolleyApp() }
        // Start the browser engine early, once the first screen is up, so opening a
        // supermarket's sign-in later doesn't pay that cost.
        window.decorView.postDelayed({ runCatching { android.webkit.WebView(this).destroy() } }, 1500)
    }
}
