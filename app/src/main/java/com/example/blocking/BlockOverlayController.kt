package com.example.blocking

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import com.example.MainActivity
import com.example.R

/**
 * Displays a calm, non-deceptive full-screen overlay when the user opens a blocked social app
 * before completing today's Bible reading goal.
 */
class BlockOverlayController(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var overlayView: View? = null
    @Volatile var currentBlockedPackage: String? = null
        private set

    fun isShowing(): Boolean = overlayView != null

    fun show(
        blockedPackage: String,
        appLabel: String,
        passageSummary: String,
    ) {
        if (overlayView != null && currentBlockedPackage == blockedPackage) return
        dismiss()

        val layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_FULLSCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.CENTER
        }

        val view = LayoutInflater.from(context).inflate(R.layout.overlay_block_screen, null)
        view.findViewById<TextView>(R.id.overlay_blocked_app_title).text =
            context.getString(R.string.overlay_app_paused_format, appLabel)
        view.findViewById<TextView>(R.id.overlay_passage_preview).text =
            context.getString(R.string.overlay_todays_passage_format, passageSummary)

        view.findViewById<Button>(R.id.overlay_btn_read_now).setOnClickListener {
            dismiss()
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                action = MainActivity.ACTION_OPEN_TODAY_READER
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }
            context.startActivity(launchIntent)
        }

        view.findViewById<Button>(R.id.overlay_btn_go_home).setOnClickListener {
            dismiss()
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(homeIntent)
        }

        runCatching {
            windowManager.addView(view, layoutParams)
            overlayView = view
            currentBlockedPackage = blockedPackage
        }
    }

    fun dismiss() {
        val v = overlayView ?: return
        overlayView = null
        currentBlockedPackage = null
        runCatching { windowManager.removeViewImmediate(v) }
    }
}
