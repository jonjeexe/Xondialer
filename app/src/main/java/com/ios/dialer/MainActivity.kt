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
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat

class MainActivity : ComponentActivity() {
    private var version by mutableIntStateOf(0)
    private var themeMode by mutableIntStateOf(0) // 0 = System, 1 = Light, 2 = Dark
    private var navPad by mutableIntStateOf(6)
    private var notifOn by mutableStateOf(true)

    private fun notifGranted() =
        Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED

    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        notifOn = notifGranted()
    }

    private fun onNotifClick() {
        if (!notifGranted()) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        else startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
    }

    override fun onResume() {
        super.onResume()
        notifOn = notifGranted()
    }

    private val perms = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        version++
        askRole()
    }
    private val role = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { askOverlay() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val prefs = getSharedPreferences("prefs", MODE_PRIVATE)
        themeMode = prefs.getInt("theme", 0)
        navPad = prefs.getInt("navPad", 6)
        notifOn = notifGranted()
        val req = mutableListOf(
            Manifest.permission.CALL_PHONE, Manifest.permission.READ_CONTACTS,
            Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.ANSWER_PHONE_CALLS
        )
        if (Build.VERSION.SDK_INT >= 33) req += Manifest.permission.POST_NOTIFICATIONS
        perms.launch(req.toTypedArray())
        setContent {
            App(
                version, themeMode,
                onTheme = { themeMode = it; prefs.edit().putInt("theme", it).apply() },
                navPad = navPad,
                onNavPad = { navPad = it; prefs.edit().putInt("navPad", it).apply() },
                notifOn = notifOn,
                onNotif = { onNotifClick() }
            )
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
