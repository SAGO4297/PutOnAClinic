package com.putonaclinic.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.putonaclinic.app.ui.ClinicNavHost
import com.putonaclinic.app.ui.theme.ClinicTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ClinicTheme { ClinicNavHost() }
        }
    }
}
