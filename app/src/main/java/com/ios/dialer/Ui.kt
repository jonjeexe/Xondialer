package com.ios.dialer

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.CallLog
import android.text.format.DateUtils
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Green = Color(0xFF34C759)
private val Blue = Color(0xFF007AFF)

private val LocalDark = compositionLocalOf { false }

// ---- "Fake frosted glass" palette: translucent fills + light borders over a soft gradient backdrop ----
private fun fillOf(d: Boolean) = if (d) Color(0x2EFFFFFF) else Color(0x99FFFFFF)
private fun strokeOf(d: Boolean) = if (d) Color(0x26FFFFFF) else Color(0xCCFFFFFF)
private fun textOf(d: Boolean) = if (d) Color.White else Color.Black
private fun subOf(d: Boolean) = if (d) Color(0xFF9A9AA0) else Color(0xFF6B6B70)

private fun Modifier.glass(d: Boolean, shape: Shape): Modifier =
    this.clip(shape).background(fillOf(d)).border(1.dp, strokeOf(d), shape)

fun placeCall(c: Context, num: String) {
    if (num.isBlank()) return
    try { c.startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:" + Uri.encode(num)))) } catch (_: Exception) {}
}

/** theme: 0 = System (default), 1 = Light, 2 = Dark */
@Composable
fun App(
    version: Int, theme: Int, onTheme: (Int) -> Unit,
    navPad: Int, onNavPad: (Int) -> Unit,
    notifOn: Boolean, onNotif: () -> Unit
) {
    val dark = when (theme) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val view = LocalView.current
    SideEffect {
        val w = (view.context as Activity).window
        w.statusBarColor = android.graphics.Color.TRANSPARENT
        w.navigationBarColor = android.graphics.Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= 29) w.isNavigationBarContrastEnforced = false
        val ic = WindowCompat.getInsetsController(w, view)
        ic.isAppearanceLightStatusBars = !dark
        ic.isAppearanceLightNavigationBars = !dark
    }
    CompositionLocalProvider(LocalDark provides dark) {
        MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
            Backdrop(dark) { Shell(version, theme, onTheme, navPad, onNavPad, notifOn, onNotif) }
        }
    }
}

@Composable
private fun Backdrop(dark: Boolean, content: @Composable BoxScope.() -> Unit) {
    if (dark) {
        Box(Modifier.fillMaxSize().background(Color.Black), content = content)
        return
    }
    val a = Color(0x80A5C8FF)
    val b = Color(0x80F5B8E0)
    val c = Color(0x80B8F0D0)
    Box(
        Modifier.fillMaxSize().background(Color(0xFFF2F2F7)).drawBehind {
            val r = size.width * 0.85f
            fun blob(col: Color, cx: Float, cy: Float) = drawCircle(
                Brush.radialGradient(listOf(col, Color.Transparent), center = Offset(cx, cy), radius = r),
                radius = r, center = Offset(cx, cy)
            )
            blob(a, size.width * 0.1f, size.height * 0.08f)
            blob(b, size.width * 0.95f, size.height * 0.45f)
            blob(c, size.width * 0.2f, size.height * 0.95f)
        },
        content = content
    )
}

@Composable
private fun Shell(
    version: Int, theme: Int, onTheme: (Int) -> Unit,
    navPad: Int, onNavPad: (Int) -> Unit,
    notifOn: Boolean, onNotif: () -> Unit
) {
    val dark = LocalDark.current
    var tab by remember { mutableIntStateOf(0) }
    val items = listOf(
        "Keypad" to Icons.Filled.Dialpad, "Recents" to Icons.Filled.History,
        "Contacts" to Icons.Filled.Person, "Settings" to Icons.Filled.Settings
    )
    val barColor = if (dark) Color(0xCC000000) else Color(0xB3F7F7F9)
    val line = strokeOf(dark)
    Scaffold(
        containerColor = Color.Transparent,
        contentColor = textOf(dark),
        bottomBar = {
            val shape = RoundedCornerShape(percent = 20)
            Box(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    Modifier.fillMaxWidth(0.9f)
                        .clip(shape).background(barColor).border(1.dp, line, shape)
                        .padding(top = navPad.dp, bottom = 6.dp)
                ) {
                    items.forEachIndexed { i, (label, icon) ->
                        val col = if (tab == i) Blue else subOf(dark)
                        Column(
                            Modifier.weight(1f).clickable { tab = i }.padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(icon, label, tint = col)
                            Text(label, fontSize = 10.sp, color = col)
                        }
                    }
                }
            }
        }
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(top = pad.calculateTopPadding())) {
            when (tab) {
                0 -> Keypad(pad)
                1 -> Recents(version, pad)
                2 -> Contacts(version, pad)
                else -> SettingsPage(theme, onTheme, navPad, onNavPad, notifOn, onNotif, pad)
            }
        }
    }
}

private val keys = listOf(
    "1" to "", "2" to "ABC", "3" to "DEF", "4" to "GHI", "5" to "JKL", "6" to "MNO",
    "7" to "PQRS", "8" to "TUV", "9" to "WXYZ", "*" to "", "0" to "+", "#" to ""
)

@Composable
fun Keypad(pad: PaddingValues) {
    val ctx = LocalContext.current
    val dark = LocalDark.current
    var num by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.weight(1f))
        Text(num, fontSize = 36.sp, maxLines = 1, color = textOf(dark), modifier = Modifier.height(52.dp))
        Spacer(Modifier.height(12.dp))
        keys.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                row.forEach { (d, l) ->
                    Column(
                        Modifier.size(78.dp).glass(dark, CircleShape).clickable { num += d },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                    ) {
                        Text(d, fontSize = 32.sp, color = textOf(dark))
                        if (l.isNotEmpty()) Text(l, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = subOf(dark))
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(78.dp).clip(CircleShape).background(Green).clickable { placeCall(ctx, num) },
                contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Call, null, tint = Color.White, modifier = Modifier.size(34.dp))
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                if (num.isNotEmpty()) Icon(Icons.AutoMirrored.Filled.Backspace, null, tint = subOf(dark),
                    modifier = Modifier.size(30.dp).clickable { num = num.dropLast(1) })
            }
        }
    }
}

@Composable
fun Avatar(uri: String?, size: Dp) {
    val ctx = LocalContext.current
    val dark = LocalDark.current
    var bmp by remember(uri) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(uri) {
        bmp = if (uri == null) null else withContext(Dispatchers.IO) { loadPhoto(ctx, uri) }
    }
    Box(
        Modifier.size(size).clip(CircleShape).background(if (dark) Color(0xFF48484A) else Color(0xFFC7C7CC)),
        contentAlignment = Alignment.Center
    ) {
        val b = bmp
        if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(Icons.Filled.Person, null, tint = Color.White, modifier = Modifier.size(size * 0.62f))
    }
}

@Composable
fun Recents(version: Int, pad: PaddingValues) {
    val ctx = LocalContext.current
    val dark = LocalDark.current
    var list by remember { mutableStateOf(emptyList<Entry>()) }
    LaunchedEffect(version) { list = withContext(Dispatchers.IO) { loadRecents(ctx) } }
    Column {
        Title("Recents")
        LazyColumn(contentPadding = PaddingValues(bottom = pad.calculateBottomPadding() + 8.dp)) {
            items(list) { e ->
                val missed = e.type == CallLog.Calls.MISSED_TYPE
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
                        .glass(dark, RoundedCornerShape(18.dp))
                        .clickable { placeCall(ctx, e.number) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Avatar(e.photo, 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(e.name, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                            color = if (missed) Color(0xFFFF3B30) else textOf(dark))
                        Text(if (e.type == CallLog.Calls.OUTGOING_TYPE) "outgoing" else "mobile", fontSize = 13.sp, color = subOf(dark))
                    }
                    val f = if (DateUtils.isToday(e.date)) "h:mm a" else "d/M/yy"
                    Text(SimpleDateFormat(f, Locale.getDefault()).format(Date(e.date)), fontSize = 14.sp, color = subOf(dark))
                }
            }
        }
    }
}

@Composable
fun Contacts(version: Int, pad: PaddingValues) {
    val ctx = LocalContext.current
    val dark = LocalDark.current
    var list by remember { mutableStateOf(emptyList<Entry>()) }
    var q by remember { mutableStateOf("") }
    LaunchedEffect(version) { list = withContext(Dispatchers.IO) { loadContacts(ctx) } }
    val groups = remember(list, q) {
        val s = q.trim()
        val digits = s.filter { it.isDigit() }
        val filtered = if (s.isEmpty()) list else list.filter {
            it.name.contains(s, ignoreCase = true) ||
                (digits.isNotEmpty() && it.number.filter { ch -> ch.isDigit() }.contains(digits))
        }
        filtered.sortedBy { it.name.trim().lowercase() }
            .groupBy {
                val ch = it.name.trim().firstOrNull()?.uppercaseChar()
                if (ch != null && ch.isLetter()) ch.toString() else "#"
            }
            .toSortedMap(compareBy<String> { it == "#" }.thenBy { it })
    }
    Column {
        Title("Contacts")
        GlassSearch(q) { q = it }
        LazyColumn(contentPadding = PaddingValues(top = 6.dp, bottom = pad.calculateBottomPadding() + 8.dp)) {
            groups.forEach { (letter, entries) ->
                item(key = "h$letter") {
                    Text(letter, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = subOf(dark),
                        modifier = Modifier.padding(start = 24.dp, top = 10.dp, bottom = 2.dp))
                }
                items(entries) { e ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
                            .glass(dark, RoundedCornerShape(18.dp))
                            .clickable { placeCall(ctx, e.number) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Avatar(e.photo, 44.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(e.name, fontSize = 17.sp, maxLines = 1, color = textOf(dark))
                            Text(e.number, fontSize = 13.sp, maxLines = 1, color = subOf(dark))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassSearch(value: String, onChange: (String) -> Unit) {
    val dark = LocalDark.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
            .glass(dark, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Search, null, tint = subOf(dark), modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text("Search", fontSize = 17.sp, color = subOf(dark))
            BasicTextField(
                value = value, onValueChange = onChange, singleLine = true,
                textStyle = TextStyle(color = textOf(dark), fontSize = 17.sp),
                cursorBrush = SolidColor(Blue), modifier = Modifier.fillMaxWidth()
            )
        }
        if (value.isNotEmpty()) Icon(Icons.Filled.Close, null, tint = subOf(dark),
            modifier = Modifier.size(20.dp).clickable { onChange("") })
    }
}

@Composable
private fun SettingsPage(
    theme: Int, onTheme: (Int) -> Unit,
    navPad: Int, onNavPad: (Int) -> Unit,
    notifOn: Boolean, onNotif: () -> Unit,
    pad: PaddingValues
) {
    val dark = LocalDark.current
    Column(Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding())) {
        Title("Settings")
        Row(
            Modifier.padding(horizontal = 12.dp).fillMaxWidth()
                .glass(dark, RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(if (dark) Icons.Filled.DarkMode else Icons.Filled.LightMode, null, tint = textOf(dark))
            Spacer(Modifier.width(12.dp))
            Text("Dark Mode", fontSize = 17.sp, color = textOf(dark), modifier = Modifier.weight(1f))
            Switch(
                checked = dark,
                onCheckedChange = { onTheme(if (it) 2 else 1) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White, checkedTrackColor = Green,
                    uncheckedThumbColor = Color.White, uncheckedTrackColor = Color(0xFF8E8E93),
                    uncheckedBorderColor = Color.Transparent
                )
            )
        }
        Spacer(Modifier.height(10.dp))
        Column(
            Modifier.padding(horizontal = 12.dp).fillMaxWidth()
                .glass(dark, RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Navbar top padding", fontSize = 17.sp, color = textOf(dark), modifier = Modifier.weight(1f))
                Text("${navPad}dp", fontSize = 15.sp, color = subOf(dark))
            }
            Slider(
                value = navPad.toFloat(), onValueChange = { onNavPad(it.toInt()) },
                valueRange = 0f..24f,
                colors = SliderDefaults.colors(thumbColor = Blue, activeTrackColor = Blue)
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.padding(horizontal = 12.dp).fillMaxWidth()
                .glass(dark, RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Notifications, null, tint = textOf(dark))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Notifications", fontSize = 17.sp, color = textOf(dark))
                Text(if (notifOn) "Allowed" else "Not allowed", fontSize = 13.sp, color = subOf(dark))
            }
            TextButton(onClick = onNotif) { Text(if (notifOn) "Manage" else "Allow", color = Blue) }
        }
    }
}

@Composable
private fun Title(t: String) = Text(t, fontSize = 34.sp, fontWeight = FontWeight.Bold,
    color = textOf(LocalDark.current),
    modifier = Modifier.padding(start = 20.dp, top = 24.dp, bottom = 8.dp))
