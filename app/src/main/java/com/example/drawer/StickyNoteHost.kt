package com.example.drawer

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

object StickyNoteHost {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var noteView: LinearLayout? = null
    private var windowManager: WindowManager? = null
    private var draft: String = ""

    fun showing(): Boolean = noteView != null

    fun show(context: Context) {
        val app = context.applicationContext
        val work = Runnable { showNow(app) }
        if (Looper.myLooper() == Looper.getMainLooper()) work.run() else mainHandler.post(work)
    }

    fun dismiss() {
        val work = Runnable { dismissNow() }
        if (Looper.myLooper() == Looper.getMainLooper()) work.run() else mainHandler.post(work)
    }

    private fun showNow(context: Context) {
        if (!Settings.canDrawOverlays(context)) {
            DrawerActions.toast(context, "Turn on overlay permission for sticky notes")
            return
        }
        if (noteView != null) return
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val editor = EditText(context).apply {
            hint = "Write a note"
            setText(draft)
            setTextColor(Color.parseColor("#FF1C1C1E"))
            setHintTextColor(Color.parseColor("#FF8E8E93"))
            textSize = 16f
            minLines = 4
            maxLines = 8
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            gravity = Gravity.TOP or Gravity.START
            background = null
            setPadding(0, dp(8), 0, 0)
        }
        val dismiss = TextView(context).apply {
            text = "Dismiss"
            textSize = 14f
            setTextColor(Color.parseColor("#FF1C1C1E"))
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setOnClickListener {
                draft = editor.text?.toString().orEmpty()
                dismissNow()
            }
        }
        val title = TextView(context).apply {
            text = "Sticky note"
            textSize = 14f
            setTextColor(Color.parseColor("#FF1C1C1E"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(title)
            addView(dismiss)
        }
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FFFFF3A0"))
                cornerRadius = dp(16).toFloat()
            }
            setPadding(dp(16), dp(12), dp(16), dp(14))
            addView(header)
            addView(
                editor,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
        val params = WindowManager.LayoutParams(
            dp(280),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(96)
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        val added = runCatching { wm.addView(card, params) }.isSuccess
        if (!added) {
            DrawerActions.toast(context, "Could not put the sticky note on screen")
            return
        }
        windowManager = wm
        noteView = card
        editor.requestFocus()
    }

    private fun dismissNow() {
        val view = noteView ?: return
        val editor = (0 until view.childCount)
            .map { view.getChildAt(it) }
            .filterIsInstance<EditText>()
            .firstOrNull()
        if (editor != null) draft = editor.text?.toString().orEmpty()
        windowManager?.let { wm -> runCatching { wm.removeView(view) } }
        noteView = null
        windowManager = null
    }
}
