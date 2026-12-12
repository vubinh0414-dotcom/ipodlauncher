package com.ipodlauncher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var refresh by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = Prefs(this)
        setContent {
            var apps by remember { mutableStateOf(emptyList<AppInfo>()) }
            val r = refresh
            LaunchedEffect(r) {
                apps = withContext(Dispatchers.Default) { loadApps(this@MainActivity) }
            }
            LauncherRoot(apps, prefs)
        }
    }

    override fun onResume() {
        super.onResume()
        refresh++
    }
}
