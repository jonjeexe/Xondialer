package com.ios.dialer

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat

class MainActivity : ComponentActivity() {
    private var version by mutableIntStateOf(0)
    private var theme by mutableIntStateOf(0) // 0 = System, 1 = Light, 2 = Dark

    private val perms = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        version++
        askRole()
    }
    private val role = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { askOverlay() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val prefs = getSharedPreferences("prefs", MODE_PRIVATE)
        theme = prefs.getInt("theme", 0)
        perms.launch(arrayOf(
            Manifest.permission.CALL_PHONE, Manifest.permission.READ_CONTACTS,
            Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.ANSWER_PHONE_CALLS
        ))
        setContent {
            App(version, theme) {
                theme = it
                prefs.edit().putInt("theme", it).apply()
            }
        }
    }

    private fun askRole() {
        val rm = getSystemService(RoleManager::class.java)
        if (rm.isRoleAvailable(RoleManager.ROLE_DIALER) && !rm.isRoleHeld(RoleManager.ROLE_DIALER))
            role.launch(rm.createRequestRoleIntent(RoleManager.ROLE_DIALER))
        else askOverlay()
    }

    private fun askOverlay() {
        if (!Settings.canDrawOverlays(this))
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
    }
}
