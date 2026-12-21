package com.musicwallah.core.widgets

import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView

/**
 * Floating Mini-Player Bubble Overlay for gaming & multitasking (requires SYSTEM_ALERT_WINDOW).
 */
class FloatingBubbleService : Service() {

    private var windowManager: WindowManager? = null
    private var bubbleView: View? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            136,
            136,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 24
            y = 320
        }

        val bubble = TextView(this).apply {
            text = "♪"
            textSize = 24f
            gravity = Gravity.CENTER
            setTextColor(0xFF252A45.toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(0xFFED9BB0.toInt())
                setStroke(4, 0xFF252A45.toInt())
            }
            setOnClickListener {
                packageManager.getLaunchIntentForPackage(packageName)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }?.let(::startActivity)
            }
            var initX = 0; var initY = 0; var touchX = 0f; var touchY = 0f
            setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initX = params.x; initY = params.y
                        touchX = event.rawX; touchY = event.rawY; false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        params.x = initX - (event.rawX - touchX).toInt()
                        params.y = initY + (event.rawY - touchY).toInt()
                        windowManager?.updateViewLayout(this, params); true
                    }
                    else -> false
                }
            }
        }
        bubbleView = bubble
        windowManager?.addView(bubble, params)
    }

    override fun onDestroy() {
        bubbleView?.let { runCatching { windowManager?.removeView(it) } }
        bubbleView = null
        super.onDestroy()
    }
}
