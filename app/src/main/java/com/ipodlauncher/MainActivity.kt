package com.ipodlauncher

import android.Manifest
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import android.os.Bundle
import android.view.WindowManager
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

    private val exportLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) writeBackup(uri)
        }

    private val importLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) readBackup(uri)
        }

    fun startBackup() {
        try {
            exportLauncher.launch("ipod-launcher-backup.json")
        } catch (_: Exception) {
        }
    }

    fun startRestore() {
        try {
            importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
        } catch (_: Exception) {
        }
    }

    private fun writeBackup(uri: Uri) {
        try {
            contentResolver.openOutputStream(uri, "wt")?.use {
                it.write(Backup.export(this).toByteArray(Charsets.UTF_8))
            }
            Toast.makeText(this, "Đã sao lưu cài đặt", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Sao lưu thất bại", Toast.LENGTH_SHORT).show()
        }
    }

    private fun readBackup(uri: Uri) {
        val text = try {
            contentResolver.openInputStream(uri)?.use { String(it.readBytes(), Charsets.UTF_8) }
        } catch (e: Exception) {
            null
        }
        Toast.makeText(this, "Đang khôi phục…", Toast.LENGTH_SHORT).show()
        Thread {
            val ok = text != null && Backup.restore(this, text) { id -> widgetMgr.getAppWidgetInfo(id) != null }
            runOnUiThread {
                if (ok) {
                    val rep = Backup.detail.ifEmpty { Backup.report }
                    val b = android.app.AlertDialog.Builder(this)
                        .setTitle("Kết quả khôi phục")
                        .setMessage(rep.ifEmpty { "Đã khôi phục." })
                        .setPositiveButton("Sao chép") { _, _ ->
                            val cm = getSystemService(android.content.ClipboardManager::class.java)
                            cm?.setPrimaryClip(android.content.ClipData.newPlainText("restore", rep))
                            Toast.makeText(this, "Đã sao chép", Toast.LENGTH_SHORT).show()
                        }
                        .setNegativeButton("Đóng", null)
                        .setOnDismissListener { recreate() }
                    b.show()
                } else {
                    Toast.makeText(this, "File sao lưu không hợp lệ", Toast.LENGTH_SHORT).show()
                }
            }
        }.start()
    }

    private val phonePerm =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    fun requestPhonePermission() {
        try {
            phonePerm.launch(Manifest.permission.READ_PHONE_STATE)
        } catch (_: Exception) {
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.attributes = window.attributes.also {
            it.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        widgetMgr = AppWidgetManager.getInstance(this)
        widgetHost = LauncherWidgetHost(applicationContext, 1024)
        enableEdgeToEdge()
        val prefs = Prefs(this)
        NotifStore.initPins(this)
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

    /** Nạp lại danh sách app (sau khi thêm / xoá shortcut). */
    fun reloadApps() {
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
