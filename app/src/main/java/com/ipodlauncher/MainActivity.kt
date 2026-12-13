package com.ipodlauncher

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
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
    var homeTick by mutableIntStateOf(0)

    lateinit var widgetHost: LauncherWidgetHost
    lateinit var widgetMgr: AppWidgetManager
    var onWidgetReady: ((Int) -> Unit)? = null
    private var pendingId = -1
    private var pendingInfo: AppWidgetProviderInfo? = null

    private val bindLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
            if (r.resultCode == RESULT_OK) proceedConfigure() else cancelPending()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetMgr = AppWidgetManager.getInstance(this)
        widgetHost = LauncherWidgetHost(applicationContext, 1024)
        enableEdgeToEdge()
        val prefs = Prefs(this)
        setContent {
            var apps by remember { mutableStateOf(emptyList<AppInfo>()) }
            val r = refresh
            LaunchedEffect(r) {
                apps = withContext(Dispatchers.Default) { loadApps(this@MainActivity) }
            }
            LauncherRoot(apps, prefs, this@MainActivity)
        }
    }

    override fun onStart() {
        super.onStart()
        try {
            widgetHost.startListening()
        } catch (_: Exception) {
        }
    }

    override fun onStop() {
        super.onStop()
        try {
            widgetHost.stopListening()
        } catch (_: Exception) {
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            homeTick++
        }
    }

    override fun onResume() {
        super.onResume()
        refresh++
    }

    // ---- thêm widget: cấp id -> bind (xin quyền nếu cần) -> cấu hình (nếu có) -> xong ----
    fun startAddWidget(info: AppWidgetProviderInfo) {
        val id = widgetHost.allocateAppWidgetId()
        pendingId = id
        pendingInfo = info
        if (widgetMgr.bindAppWidgetIdIfAllowed(id, info.provider)) {
            proceedConfigure()
        } else {
            val i = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            try {
                bindLauncher.launch(i)
            } catch (e: Exception) {
                cancelPending()
            }
        }
    }

    private fun proceedConfigure() {
        val info = pendingInfo ?: return
        if (info.configure != null) {
            try {
                widgetHost.startAppWidgetConfigureActivityForResult(this, pendingId, 0, REQ_CONFIGURE, null)
            } catch (e: Exception) {
                finishAdd()
            }
        } else {
            finishAdd()
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_CONFIGURE) {
            if (resultCode == RESULT_OK) finishAdd() else cancelPending()
        }
    }

    private fun finishAdd() {
        val id = pendingId
        pendingId = -1
        pendingInfo = null
        if (id >= 0) onWidgetReady?.invoke(id)
    }

    private fun cancelPending() {
        if (pendingId >= 0) widgetHost.deleteAppWidgetId(pendingId)
        pendingId = -1
        pendingInfo = null
    }

    companion object {
        private const val REQ_CONFIGURE = 2001
    }
}
