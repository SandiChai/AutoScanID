package com.santech.autoscanid

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import com.santech.autoscanid.ui.AutoScanApp
import com.santech.autoscanid.ui.AutoScanTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Android 15+ (target API 35/36) selalu edge-to-edge; Scaffold menangani inset.
        enableEdgeToEdge()
        // Layar tetap menyala selama diagnosa
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            AutoScanTheme {
                AutoScanApp()
            }
        }
    }
}
