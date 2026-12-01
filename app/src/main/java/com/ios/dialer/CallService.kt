package com.ios.dialer

import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Black capsule overlay at the top of the screen for calls (no full-screen call UI). */
class CallService : InCallService() {
    private val h = Handler(Looper.getMainLooper())
    private var call: Call? = null
    private var root: View? = null
    private var title: TextView? = null
    private var sub: TextView? = null
    private var photo: ImageView? = null
    private var spkBg: GradientDrawable? = null
    private val wm get() = getSystemService(WINDOW_SERVICE) as WindowManager

    private val tick = object : Runnable {
        override fun run() { refresh(); h.postDelayed(this, 1000) }
    }
    private val cb = object : Call.Callback() {
        override fun onStateChanged(c: Call, state: Int) = refresh()
    }

    override fun onCallAdded(c: Call) {
        if (call != null) return
        call = c
        c.registerCallback(cb)
        show(c)
    }

    override fun onCallRemoved(c: Call) {
        if (c != call) return
        c.unregisterCallback(cb)
        h.removeCallbacks(tick)
        root?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        root = null; call = null
    }

    override fun onCallAudioStateChanged(a: CallAudioState) {
        spkBg?.setColor(if (a.route == CallAudioState.ROUTE_SPEAKER) 0xFF34C759.toInt() else 0xFF3A3A3C.toInt())
    }

    private fun refresh() {
        val c = call ?: return
        sub?.text = when (c.state) {
            Call.STATE_RINGING -> "Incoming call · tap to answer"
            Call.STATE_DIALING, Call.STATE_CONNECTING -> "Calling…"
            Call.STATE_ACTIVE -> {
                val s = ((System.currentTimeMillis() - c.details.connectTimeMillis) / 1000).coerceAtLeast(0)
                "%d:%02d".format(s / 60, s % 60)
            }
            Call.STATE_HOLDING -> "On hold"
            else -> "Ended"
        }
    }

    private fun show(c: Call) {
        if (!Settings.canDrawOverlays(this)) return
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        fun btn(icon: Int, color: Int, onClick: () -> Unit): Pair<ImageView, GradientDrawable> {
            val bg = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }
            val v = ImageView(this).apply {
                setImageResource(icon); setPadding(dp(11), dp(11), dp(11), dp(11)); background = bg
                setOnClickListener { onClick() }
                layoutParams = LinearLayout.LayoutParams(dp(46), dp(46)).apply { marginStart = dp(10) }
            }
            return v to bg
        }

        val (spk, bg) = btn(R.drawable.ic_speaker, 0xFF3A3A3C.toInt()) {
            val on = callAudioState?.route == CallAudioState.ROUTE_SPEAKER
            setAudioRoute(if (on) CallAudioState.ROUTE_EARPIECE else CallAudioState.ROUTE_SPEAKER)
        }
        spkBg = bg
        val (end, _) = btn(R.drawable.ic_call_end, 0xFFFF3B30.toInt()) {
            if (c.state == Call.STATE_RINGING) c.reject(false, null) else c.disconnect()
        }

        title = TextView(this).apply {
            setTextColor(Color.WHITE); textSize = 16f; setTypeface(typeface, Typeface.BOLD)
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
        }
        sub = TextView(this).apply { setTextColor(0xFF9A9AA0.toInt()); textSize = 12f; maxLines = 1 }
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(12); marginEnd = dp(4) }
            addView(title); addView(sub)
        }
        photo = ImageView(this).apply {
            setImageResource(R.drawable.ic_person); scaleType = ImageView.ScaleType.CENTER_CROP
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFF636366.toInt()) }
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) = o.setOval(0, 0, v.width, v.height)
            }
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(dp(52), dp(52))
        }

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply { setColor(0xEB0C0C0E.toInt()); cornerRadius = dp(40).toFloat(); setStroke(dp(1), 0x33FFFFFF) }
            addView(photo); addView(texts); addView(spk); addView(end)
            setOnClickListener { if (c.state == Call.STATE_RINGING) c.answer(VideoProfile.STATE_AUDIO_ONLY) }
        }

        val lp = WindowManager.LayoutParams(
            resources.displayMetrics.widthPixels - dp(24), WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(10)
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        root = bar
        wm.addView(bar, lp)

        val number = c.details.handle?.schemeSpecificPart ?: ""
        title?.text = c.details.callerDisplayName?.takeIf { it.isNotBlank() } ?: number.ifBlank { "Unknown" }
        refresh(); h.post(tick)

        Thread {
            val (name, uri) = lookup(this, number)
            val bmp = uri?.let { try { contentResolver.openInputStream(it)?.use(BitmapFactory::decodeStream) } catch (_: Exception) { null } }
            h.post {
                name?.let { title?.text = it }
                bmp?.let { photo?.setPadding(0, 0, 0, 0); photo?.setImageBitmap(it) }
            }
        }.start()
    }
}
