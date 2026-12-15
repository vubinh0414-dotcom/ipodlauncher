package com.ipodlauncher

import android.app.Activity
import android.content.pm.LauncherApps
import android.os.Bundle
import android.widget.Toast

/** Hệ thống gửi yêu cầu ghim shortcut (Chrome, app Thư mục bảo mật...) tới launcher mặc định: nhận và lưu lại. */
class PinShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        var msg: String? = null
        try {
            val la = getSystemService(LauncherApps::class.java)
            val req = la?.getPinItemRequest(intent)
            if (req != null && req.isValid && req.requestType == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT) {
                val si = req.shortcutInfo
                if (si != null && req.accept()) {
                    val uid = uidOf(this, si.userHandle)
                    val label = (si.shortLabel ?: si.id).toString()
                    ShortcutStore.add(this, SavedShortcut(si.getPackage(), si.id, uid, label))
                    msg = "Đã thêm \"" + label + "\" vào launcher"
                }
            }
        } catch (_: Exception) {
        }
        if (msg != null) Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        finish()
    }
}
