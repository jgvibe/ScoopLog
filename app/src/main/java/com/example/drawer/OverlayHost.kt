package com.example.drawer

import android.content.BroadcastReceiver
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

object OverlayHost {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var appContext: Context? = null
    private var windowManager: WindowManager? = null
    private var edgeView: View? = null
    private val edgeViews = mutableListOf<View>()
    private var drawerView: View? = null
    private var toggleView: View? = null
    private var pieView: View? = null
    private var followUpView: View? = null
    private var pickerView: View? = null
    private var keepAwakeView: View? = null
    private var screenReceiver: BroadcastReceiver? = null
    private var edgesHiddenByRules = false
    private var selectedTab = Tab.ACTIONS
    private var editingNoteId: String? = null
    private var drawer3InFront = false
    private var clipboardListener: ClipboardManager.OnPrimaryClipChangedListener? = null

    fun start(context: Context) {
        val app = context.applicationContext
        val work = Runnable {
            if (!DrawerStatus.isEnabled(app)) return@Runnable
            if (!DrawerStatus.canDrawOverlays(app)) return@Runnable
            appContext = app
            windowManager = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            watchScreen(app)
            showEdgeHandle()
            listenForClips(app)
        }
        if (Looper.myLooper() == Looper.getMainLooper()) work.run() else mainHandler.post(work)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        DrawerStatus.setEnabled(context, enabled)
        if (enabled) start(context) else stop()
    }

    fun stop() {
        mainHandler.post {
            hidePanels()
            PomodoroHost.shutdown()
            hideEdgeHandle()
            keepAwakeView?.let { view ->
                windowManager?.let { wm -> runCatching { wm.removeView(view) } }
            }
            keepAwakeView = null
            stopListeningForClips()
            stopWatchingScreen()
            windowManager = null
            appContext = null
        }
    }

    fun openDrawer() {
        mainHandler.post { showDrawer() }
    }

    fun openPie() {
        mainHandler.post { showPie() }
    }

    fun openFollowUp() {
        mainHandler.post { showFollowUp() }
    }

    fun isRunning(): Boolean = edgeViews.isNotEmpty()

    data class DrawerPreviewPill(
        val id: String,
        val glyph: String,
        val label: String,
        val iconRes: Int
    )

    fun previewPills(context: Context, surface: DrawerHome): List<DrawerPreviewPill> {
        val tiles = actionTileMap(context) + toggleTileMap(context)
        return DrawerItems.visibleOn(context, surface).mapNotNull { id ->
            tiles[id]?.let { DrawerPreviewPill(id, it.glyph, it.label, it.iconRes) }
        }
    }

    fun refreshOpenDrawers() {
        mainHandler.post {
            if (drawerView != null) showDrawer()
            if (toggleView != null) showToggleDrawer()
        }
    }

    fun reloadHandle() {
        mainHandler.post {
            hideEdgeHandle()
            val context = appContext ?: return@post
            val paused = DrawerEdgeRules.edgesPaused(context)
            edgesHiddenByRules = paused
            if (DrawerStatus.isEnabled(context) && !paused) showEdgeHandle()
        }
    }

    fun noteForeground(packageName: String?, keyboardVisible: Boolean) {
        DrawerEdgeRules.foregroundPackage = packageName
        DrawerEdgeRules.keyboardVisible = keyboardVisible
        val context = appContext ?: return
        val paused = DrawerEdgeRules.edgesPaused(context)
        if (paused == edgesHiddenByRules) return
        reloadHandle()
    }

    fun postToMain(work: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) work() else mainHandler.post(work)
    }

    private fun listenForClips(context: Context) {
        if (clipboardListener != null) return
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val listener = ClipboardManager.OnPrimaryClipChangedListener {
            DrawerActions.pasteText(context)
        }
        clipboard.addPrimaryClipChangedListener(listener)
        clipboardListener = listener
        DrawerActions.pasteText(context)
    }

    private fun stopListeningForClips() {
        val context = appContext ?: return
        val listener = clipboardListener ?: return
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.removePrimaryClipChangedListener(listener)
        clipboardListener = null
    }

    private fun showEdgeHandle() {
        val wm = windowManager ?: return
        val context = appContext ?: return
        if (edgeViews.isNotEmpty()) return

        val metrics = context.resources.displayMetrics
        val markerColor = edgeMarkerColor(context)
        DrawerEntrances.enabled(context).forEach { entrance ->
            val layout = DrawerEdgeLayout.get(context, entrance.edge, entrance.zone)
            val handle = View(context).apply {
                setBackgroundColor(markerColor)
                setOnTouchListener(EntranceListener(entrance))
            }
            val vertical = entrance.edge == DrawerEdge.LEFT || entrance.edge == DrawerEdge.RIGHT
            val edgeLength = if (vertical) metrics.heightPixels else metrics.widthPixels
            val thickness = dp(context, layout.thicknessDp)
            val span = ((edgeLength * layout.lengthPercent) / 100).coerceAtLeast(thickness)
            val start = ((edgeLength * layout.position) / 100).coerceIn(0, (edgeLength - span).coerceAtLeast(0))
            val params = edgeOverlayParams(
                width = if (vertical) thickness else span,
                height = if (vertical) span else thickness
            )
            when (entrance.edge) {
                DrawerEdge.LEFT -> {
                    params.gravity = Gravity.TOP or Gravity.START
                    params.y = start
                }
                DrawerEdge.RIGHT -> {
                    params.gravity = Gravity.TOP or Gravity.END
                    params.y = start
                }
                DrawerEdge.TOP -> {
                    params.gravity = Gravity.TOP or Gravity.START
                    params.x = start
                }
                DrawerEdge.BOTTOM -> {
                    params.gravity = Gravity.BOTTOM or Gravity.START
                    params.x = start
                }
            }
            val edgeWm = edgeWindowManager(wm, params.type)
            runCatching { edgeWm.addView(handle, params) }.onFailure {
                runCatching {
                    wm.addView(handle, overlayParams(params.width, params.height, params.gravity))
                }
            }
            edgeViews.add(handle)
        }
        edgeView = edgeViews.firstOrNull()
    }

    private fun edgeMarkerColor(context: Context): Int {
        val base = runCatching { Color.parseColor(DrawerEdgeRules.markerColor(context)) }
            .getOrDefault(Color.parseColor(DrawerEdgeRules.DEFAULT_COLOR))
        if (DrawerEdgeRules.markersShown(context)) {
            return Color.argb(0x66, Color.red(base), Color.green(base), Color.blue(base))
        }
        return Color.argb(0x01, Color.red(base), Color.green(base), Color.blue(base))
    }

    private fun edgeWindowManager(fallback: WindowManager, type: Int): WindowManager {
        val service = DrawerAccessibilityService.instance
        if (service != null && type == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) {
            return service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        }
        return fallback
    }

    private fun edgeOverlayParams(width: Int, height: Int): WindowManager.LayoutParams {
        val service = DrawerAccessibilityService.instance
        val overKeyboard = appContext?.let { DrawerEdgeRules.edgesOverKeyboard(it) } == true
        val type = if (service != null && overKeyboard) {
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        }
        val flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        return WindowManager.LayoutParams(width, height, type, flags, PixelFormat.TRANSLUCENT)
    }

    private fun watchScreen(context: Context) {
        if (screenReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                reloadHandle()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
        screenReceiver = receiver
    }

    private fun stopWatchingScreen() {
        val context = appContext ?: return
        val receiver = screenReceiver ?: return
        runCatching { context.unregisterReceiver(receiver) }
        screenReceiver = null
    }

    private fun hideEdgeHandle() {
        val managers = mutableListOf<WindowManager>()
        windowManager?.let(managers::add)
        val service = DrawerAccessibilityService.instance
        if (service != null) {
            managers.add(service.getSystemService(Context.WINDOW_SERVICE) as WindowManager)
        }
        edgeViews.forEach { view ->
            managers.forEach { wm -> runCatching { wm.removeView(view) } }
        }
        edgeViews.clear()
        edgeView = null
    }

    private fun showDrawer(focusable: Boolean = false) {
        val wm = windowManager ?: return
        val context = appContext ?: return
        hidePie()
        hideFollowUp()
        hidePicker()
        hideToggleDrawer()
        drawerView?.let { runCatching { wm.removeView(it) } }
        drawerView = null
        DrawerActions.pasteText(context)

        val root = FrameLayout(context).apply {
            setBackgroundColor(Color.parseColor("#66000000"))
            setOnClickListener { hideDrawer() }
        }

        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 16), dp(context, 16), dp(context, 16), dp(context, 12))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F21C1C1E"))
                cornerRadius = dp(context, 28).toFloat()
            }
            setOnClickListener { }
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(context).apply {
            textSize = 22f
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        header.addView(title)
        val count = TextView(context).apply {
            textSize = 12f
            setTextColor(Color.parseColor("#8A8A8E"))
            setPadding(0, 0, dp(context, 8), 0)
        }
        header.addView(count)
        header.addView(
            TextView(context).apply {
                text = "⚙"
                textSize = 18f
                setTextColor(Color.parseColor("#D0D0D0"))
                setPadding(dp(context, 8), dp(context, 4), dp(context, 4), dp(context, 4))
                setOnClickListener {
                    hidePanels()
                    DrawerActions.openDrawerSettings(context)
                }
            }
        )
        panel.addView(header)

        val bodyScroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(context, DRAWER_BODY_HEIGHT_DP)
            )
        }
        val body = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        bodyScroll.addView(body)
        panel.addView(bodyScroll)

        val tabs = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF2A2A2C"))
                cornerRadius = dp(context, 22).toFloat()
            }
            setPadding(dp(context, 6), dp(context, 6), dp(context, 6), dp(context, 6))
        }
        panel.addView(tabs)

        fun render() {
            body.removeAllViews()
            tabs.removeAllViews()
            title.text = "Drawer 1"
            when (selectedTab) {
                Tab.ACTIONS -> {
                    count.text = ""
                    fillActions(context, body)
                }
                Tab.CLIPBOARD -> {
                    val clips = ClipboardStore.list(context)
                    count.text = "${clips.size} saved"
                    fillClipboard(context, body, clips)
                }
                Tab.NOTES -> {
                    count.text = ""
                    fillNotes(context, body)
                }
            }
            tabs.addView(tabChip(context, "Items", selectedTab == Tab.ACTIONS) {
                selectedTab = Tab.ACTIONS
                editingNoteId = null
                render()
            })
            tabs.addView(tabChip(context, "Clipboard", selectedTab == Tab.CLIPBOARD) {
                selectedTab = Tab.CLIPBOARD
                editingNoteId = null
                render()
            })
            tabs.addView(tabChip(context, "Notes", selectedTab == Tab.NOTES) {
                selectedTab = Tab.NOTES
                render()
            })
        }
        render()

        val metrics = context.resources.displayMetrics
        val panelWidth = (metrics.widthPixels * 0.88f).toInt()
        val stack = drawerStack(context, panel, panelWidth)
        root.clipChildren = false
        root.clipToPadding = false
        root.addView(
            stack,
            FrameLayout.LayoutParams(
                panelWidth,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                marginStart = dp(context, 12)
            }
        )

        wm.addView(
            root,
            overlayParams(
                width = WindowManager.LayoutParams.MATCH_PARENT,
                height = WindowManager.LayoutParams.MATCH_PARENT,
                gravity = Gravity.TOP or Gravity.START,
                focusable = focusable
            )
        )
        drawerView = root
    }

    private fun fillActions(context: Context, body: LinearLayout) {
        val grid = GridLayout(context).apply {
            columnCount = 4
            alignmentMode = GridLayout.ALIGN_BOUNDS
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        drawerTiles(context, DrawerHome.TOOL).forEach { tile ->
            grid.addView(actionTile(context, tile, DrawerHome.TOOL))
        }
        body.addView(grid)
    }

    private fun fillClipboard(context: Context, body: LinearLayout, clips: List<DrawerClip>) {
        if (clips.isEmpty()) {
            body.addView(emptyState(context, "No clips yet", "Copy text and it lands here."))
            return
        }
        body.addView(
            TextView(context).apply {
                text = "Clear unpinned"
                textSize = 13f
                setTextColor(Color.parseColor("#8EB4FF"))
                setPadding(dp(context, 4), dp(context, 4), 0, dp(context, 8))
                setOnClickListener {
                    ClipboardStore.clearUnpinned(context)
                    showDrawer()
                }
            }
        )
        clips.forEach { clip ->
            body.addView(clipCard(context, clip))
        }
    }

    private fun fillNotes(context: Context, body: LinearLayout) {
        val notes = NotesStore.list(context)
        val editing = editingNoteId
        if (editing != null || notes.isEmpty() && editingNoteId == "") {
            fillNoteEditor(context, body, editing)
            return
        }
        body.addView(
            TextView(context).apply {
                text = "New note"
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#121417"))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#FF8EB4FF"))
                    cornerRadius = dp(context, 16).toFloat()
                }
                setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10))
                setOnClickListener {
                    editingNoteId = ""
                    showDrawer(focusable = true)
                }
            }
        )
        if (notes.isEmpty()) {
            body.addView(emptyState(context, "No notes yet", "Keep addresses, replies, and anything you type often."))
            return
        }
        notes.forEach { note ->
            body.addView(noteCard(context, note))
        }
    }

    private fun fillNoteEditor(context: Context, body: LinearLayout, noteId: String?) {
        val existing = NotesStore.list(context).firstOrNull { it.id == noteId }
        val editor = EditText(context).apply {
            setText(existing?.text.orEmpty())
            hint = "Note"
            setHintTextColor(Color.parseColor("#8A8A8E"))
            setTextColor(Color.WHITE)
            textSize = 15f
            minLines = 5
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF2C2C2E"))
                cornerRadius = dp(context, 16).toFloat()
            }
            setPadding(dp(context, 12), dp(context, 12), dp(context, 12), dp(context, 12))
        }
        body.addView(editor)
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(context, 10), 0, 0)
        }
        row.addView(smallButton(context, "Save") {
            NotesStore.upsert(context, noteId?.ifBlank { null }, editor.text.toString())
            editingNoteId = null
            showDrawer()
        })
        row.addView(smallButton(context, "Cancel") {
            editingNoteId = null
            showDrawer()
        })
        body.addView(row)
        if (!noteId.isNullOrBlank()) {
            body.addView(
                TextView(context).apply {
                    text = "Delete note"
                    textSize = 13f
                    setTextColor(Color.parseColor("#FF8A80"))
                    setPadding(dp(context, 4), dp(context, 12), 0, 0)
                    setOnClickListener {
                        NotesStore.delete(context, noteId)
                        editingNoteId = null
                        showDrawer()
                    }
                }
            )
        }
        editor.requestFocus()
    }

    private fun clipCard(context: Context, clip: DrawerClip): View {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF2C2C2E"))
                cornerRadius = dp(context, 16).toFloat()
            }
            setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10))
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            params.bottomMargin = dp(context, 8)
            layoutParams = params
            addView(
                TextView(context).apply {
                    text = clip.text
                    textSize = 13f
                    setTextColor(Color.WHITE)
                    maxLines = 4
                }
            )
            addView(
                TextView(context).apply {
                    text = if (clip.pinned) "Pinned · tap to paste" else "Tap to paste · hold to pin"
                    textSize = 11f
                    setTextColor(Color.parseColor("#8A8A8E"))
                    setPadding(0, dp(context, 6), 0, 0)
                }
            )
            setOnClickListener {
                DrawerActions.copyText(context, clip.text)
                hideDrawer()
                DrawerActions.toast(context, "Clip copied")
            }
            setOnLongClickListener {
                ClipboardStore.togglePin(context, clip.id)
                showDrawer()
                true
            }
        }
    }

    private fun noteCard(context: Context, note: DrawerNote): View {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF2C2C2E"))
                cornerRadius = dp(context, 16).toFloat()
            }
            setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10))
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            params.topMargin = dp(context, 8)
            layoutParams = params
            addView(
                TextView(context).apply {
                    text = note.text
                    textSize = 13f
                    setTextColor(Color.WHITE)
                    maxLines = 4
                }
            )
            setOnClickListener {
                editingNoteId = note.id
                showDrawer(focusable = true)
            }
            setOnLongClickListener {
                NotesStore.togglePin(context, note.id)
                showDrawer()
                true
            }
        }
    }

    private fun emptyState(context: Context, title: String, detail: String): View {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(context, 24), 0, dp(context, 12))
            addView(
                TextView(context).apply {
                    text = title
                    textSize = 16f
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                }
            )
            addView(
                TextView(context).apply {
                    text = detail
                    textSize = 13f
                    setTextColor(Color.parseColor("#C7C7CC"))
                    gravity = Gravity.CENTER
                    setPadding(dp(context, 8), dp(context, 8), dp(context, 8), 0)
                }
            )
        }
    }

    private fun actionTile(context: Context, tile: ActionTile, surface: DrawerHome): View {
        val iconSize = dp(context, TILE_ICON_DP)
        val tileHeight = dp(context, TILE_HEIGHT_DP)
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF2C2C2E"))
                cornerRadius = dp(context, 18).toFloat()
            }
            setPadding(dp(context, 8), dp(context, 14), dp(context, 8), dp(context, 12))
            minimumHeight = tileHeight
            tag = tile.id
            layoutParams = GridLayout.LayoutParams().apply {
                width = 0
                height = tileHeight
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(
                    dp(context, TILE_MARGIN_DP),
                    dp(context, TILE_MARGIN_DP),
                    dp(context, TILE_MARGIN_DP),
                    dp(context, TILE_MARGIN_DP)
                )
            }
            if (tile.iconRes != 0) {
                addView(
                    ImageView(context).apply {
                        setImageResource(tile.iconRes)
                        layoutParams = LinearLayout.LayoutParams(iconSize, iconSize)
                    }
                )
            } else {
                addView(
                    TextView(context).apply {
                        text = tile.glyph
                        textSize = TILE_GLYPH_SP
                        setTextColor(Color.WHITE)
                        gravity = Gravity.CENTER
                        layoutParams = LinearLayout.LayoutParams(iconSize, iconSize)
                    }
                )
            }
            addView(
                TextView(context).apply {
                    text = tile.label
                    textSize = 12f
                    setTextColor(Color.parseColor("#E5E5EA"))
                    gravity = Gravity.CENTER
                    maxLines = 2
                    setPadding(0, dp(context, 4), 0, 0)
                }
            )
            setOnClickListener {
                DrawerEdgeHaptics.rumble(context)
                tile.onTap()
            }
            tile.onLongPress?.let { longPress ->
                setOnLongClickListener {
                    DrawerEdgeHaptics.rumble(context)
                    longPress()
                    true
                }
            }
        }
    }

    private fun tabChip(context: Context, label: String, selected: Boolean, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(if (selected) Color.WHITE else Color.parseColor("#C7C7CC"))
            background = GradientDrawable().apply {
                setColor(if (selected) Color.parseColor("#FF3A3A3C") else Color.TRANSPARENT)
                cornerRadius = dp(context, 18).toFloat()
            }
            setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 8))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { onClick() }
        }
    }

    private fun smallButton(context: Context, label: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF3A3A3C"))
                cornerRadius = dp(context, 14).toFloat()
            }
            setPadding(dp(context, 14), dp(context, 10), dp(context, 14), dp(context, 10))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(context, 8)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun hideDrawer() {
        val wm = windowManager ?: return
        drawerView?.let { view -> runCatching { wm.removeView(view) } }
        drawerView = null
        editingNoteId = null
        drawer3InFront = false
    }

    private fun drawerStack(context: Context, drawer1: View, panelWidth: Int): FrameLayout {
        val peek = dp(context, DRAWER3_PEEK_DP)
        val drawer3 = drawer3Sheet(context)
        val stack = FrameLayout(context).apply {
            clipChildren = false
            clipToPadding = false
        }
        stack.addView(
            drawer3,
            FrameLayout.LayoutParams(panelWidth, FrameLayout.LayoutParams.WRAP_CONTENT)
        )
        stack.addView(
            drawer1,
            FrameLayout.LayoutParams(panelWidth, FrameLayout.LayoutParams.WRAP_CONTENT)
        )
        lateinit var hit: View
        val handle = View(context).apply {
            tag = "drawer3-handle"
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FFE5E5EA"))
                cornerRadius = dp(context, 4).toFloat()
            }
            setOnClickListener { swapDrawerStack(stack, drawer1, drawer3, this, hit, peek) }
        }
        hit = View(context).apply {
            tag = "drawer3-hit"
            setOnClickListener { swapDrawerStack(stack, drawer1, drawer3, handle, this, peek) }
        }
        stack.addView(
            handle,
            FrameLayout.LayoutParams(dp(context, 44), dp(context, 6), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
                topMargin = dp(context, 10)
            }
        )
        stack.addView(hit, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, peek, Gravity.TOP))
        stack.post {
            if (drawerView == null) return@post
            val sheetHeight = drawer1.height
            if (sheetHeight <= 0) return@post
            drawer1.layoutParams = FrameLayout.LayoutParams(panelWidth, sheetHeight)
            drawer3.layoutParams = FrameLayout.LayoutParams(panelWidth, sheetHeight)
            stack.layoutParams = (stack.layoutParams as FrameLayout.LayoutParams).apply {
                height = sheetHeight + peek
            }
            placeDrawerStack(drawer1, drawer3, handle, hit, peek, animate = false)
        }
        return stack
    }

    private fun drawer3Sheet(context: Context): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 16), dp(context, 16), dp(context, 16), dp(context, 12))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F21C1C1E"))
                cornerRadius = dp(context, 28).toFloat()
            }
            setOnClickListener { }
            addView(
                TextView(context).apply {
                    text = "Drawer 3"
                    textSize = 22f
                    setTextColor(Color.WHITE)
                }
            )
            addView(
                TextView(context).apply {
                    text = "Placeholder sheet for the peek test."
                    textSize = 14f
                    setTextColor(Color.parseColor("#8A8A8E"))
                    setPadding(0, dp(context, 12), 0, 0)
                }
            )
        }
    }

    private fun swapDrawerStack(
        stack: FrameLayout,
        drawer1: View,
        drawer3: View,
        handle: View,
        hit: View,
        peek: Int
    ) {
        if (stack.tag == true) return
        stack.tag = true
        drawer3InFront = !drawer3InFront
        placeDrawerStack(drawer1, drawer3, handle, hit, peek, animate = true)
        stack.postDelayed({ stack.tag = false }, 180L)
    }

    private fun placeDrawerStack(
        drawer1: View,
        drawer3: View,
        handle: View,
        hit: View,
        peek: Int,
        animate: Boolean
    ) {
        val front = if (drawer3InFront) drawer3 else drawer1
        val back = if (drawer3InFront) drawer1 else drawer3
        val duration = if (animate) 180L else 0L
        back.animate().cancel()
        front.animate().cancel()
        back.elevation = 0f
        front.elevation = dp(front.context, 8).toFloat()
        if (animate) {
            back.animate().translationY(0f).setDuration(duration).start()
            front.animate().translationY(peek.toFloat()).setDuration(duration).withEndAction {
                front.bringToFront()
                handle.bringToFront()
                hit.bringToFront()
            }.start()
        } else {
            back.translationY = 0f
            front.translationY = peek.toFloat()
        }
        front.bringToFront()
        handle.bringToFront()
        hit.bringToFront()
    }

    private fun hidePie() {
        val wm = windowManager ?: return
        pieView?.let { view -> runCatching { wm.removeView(view) } }
        pieView = null
    }

    private fun hideFollowUp() {
        val wm = windowManager ?: return
        followUpView?.let { view -> runCatching { wm.removeView(view) } }
        followUpView = null
    }

    private fun hidePicker() {
        val wm = windowManager ?: return
        pickerView?.let { view -> runCatching { wm.removeView(view) } }
        pickerView = null
    }

    private fun hideToggleDrawer() {
        val wm = windowManager ?: return
        toggleView?.let { view -> runCatching { wm.removeView(view) } }
        toggleView = null
    }

    private fun hidePanels() {
        hideDrawer()
        hideToggleDrawer()
        hidePie()
        hideFollowUp()
        hidePicker()
    }

    private fun peekHandle(context: Context, onTap: () -> Unit): View? {
        if (!DrawerEntrances.peekEnabled(context)) return null
        return View(context).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF8EB4FF"))
                cornerRadius = dp(context, 14).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(context, 18)
            ).apply {
                topMargin = dp(context, 8)
                bottomMargin = dp(context, 4)
            }
            setOnClickListener { onTap() }
        }
    }

    private fun showToggleDrawer() {
        val wm = windowManager ?: return
        val context = appContext ?: return
        hideDrawer()
        hidePie()
        hideFollowUp()
        hidePicker()
        hideToggleDrawer()

        val root = FrameLayout(context).apply {
            setBackgroundColor(Color.parseColor("#66000000"))
            setOnClickListener { hideToggleDrawer() }
        }
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 16), dp(context, 16), dp(context, 16), dp(context, 12))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F21C1C1E"))
                cornerRadius = dp(context, 28).toFloat()
            }
            setOnClickListener { }
        }
        panel.addView(
            TextView(context).apply {
                text = "Drawer 2"
                textSize = 22f
                setTextColor(Color.WHITE)
            }
        )
        peekHandle(context) { showDrawer() }?.let(panel::addView)
        val tiles = drawerTiles(context, DrawerHome.TOGGLE)
        val grid = GridLayout(context).apply {
            columnCount = 4
            alignmentMode = GridLayout.ALIGN_BOUNDS
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        tiles.forEach { tile ->
            grid.addView(actionTile(context, tile, DrawerHome.TOGGLE))
        }
        val rows = (tiles.size + 3) / 4
        if (rows > TILE_VISIBLE_ROWS) {
            panel.addView(
                ScrollView(context).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(context, DRAWER_BODY_HEIGHT_DP)
                    )
                    addView(grid)
                }
            )
        } else {
            panel.addView(grid)
        }

        val metrics = context.resources.displayMetrics
        root.addView(
            panel,
            FrameLayout.LayoutParams(
                (metrics.widthPixels * 0.88f).toInt(),
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.END or Gravity.CENTER_VERTICAL
                marginEnd = dp(context, 12)
            }
        )
        wm.addView(
            root,
            overlayParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                Gravity.TOP or Gravity.START
            )
        )
        toggleView = root
    }

    fun toggleKeepAwake(context: Context) {
        val wm = windowManager ?: return
        if (keepAwakeView != null) {
            runCatching { wm.removeView(keepAwakeView) }
            keepAwakeView = null
            DrawerActions.toast(context, "Keep awake off")
            return
        }
        val view = View(context)
        val params = overlayParams(1, 1, Gravity.TOP or Gravity.START).apply {
            flags = flags or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        }
        wm.addView(view, params)
        keepAwakeView = view
        DrawerActions.toast(context, "Keep awake on")
    }

    private fun showPie() {
        val wm = windowManager ?: return
        val context = appContext ?: return
        if (pieView != null) return
        hideDrawer()
        hideToggleDrawer()
        hideFollowUp()
        hidePicker()

        val root = FrameLayout(context).apply {
            setBackgroundColor(Color.parseColor("#66000000"))
            setOnClickListener { hidePie() }
        }

        val size = dp(context, 220)
        val pie = FrameLayout(context).apply { setOnClickListener { } }
        val slices = listOf(
            ActionTile("B", "Boards") { launchPackage("com.aistudio.boards.kxmrvq") },
            ActionTile("K", "Keith") { launchPackage("com.keith.app") },
            ActionTile("N", "Notes") { launchPackage("com.samsung.android.app.notes") },
            ActionTile("C", "Cadence") { launchPackage("com.aistudio.cadence.mxbqkp") },
            ActionTile("D", "Drawer") { hidePie(); showDrawer() },
            ActionTile("F", "Follow") { hidePie(); showFollowUp() }
        )
        val radius = dp(context, 78)
        val sliceSize = dp(context, 52)
        slices.forEachIndexed { index, tile ->
            val angle = Math.toRadians((-90.0 + index * 60.0))
            val cx = (size / 2 + radius * Math.cos(angle) - sliceSize / 2).toInt()
            val cy = (size / 2 + radius * Math.sin(angle) - sliceSize / 2).toInt()
            pie.addView(
                pieSlice(context, tile),
                FrameLayout.LayoutParams(sliceSize, sliceSize).apply {
                    leftMargin = cx
                    topMargin = cy
                }
            )
        }
        pie.addView(
            TextView(context).apply {
                text = "K"
                textSize = 18f
                gravity = Gravity.CENTER
                setTextColor(Color.parseColor("#121417"))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#FF8EB4FF"))
                }
                setOnClickListener { hidePie(); showDrawer() }
            },
            FrameLayout.LayoutParams(dp(context, 48), dp(context, 48)).apply {
                leftMargin = (size - dp(context, 48)) / 2
                topMargin = (size - dp(context, 48)) / 2
            }
        )

        root.addView(
            pie,
            FrameLayout.LayoutParams(size, size).apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                marginStart = dp(context, 18)
            }
        )
        wm.addView(
            root,
            overlayParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                Gravity.TOP or Gravity.START
            )
        )
        pieView = root
    }

    private fun pieSlice(context: Context, tile: ActionTile): View {
        return TextView(context).apply {
            text = tile.label
            textSize = 10f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#F21C1C1E"))
                setStroke(dp(context, 1), Color.parseColor("#8EB4FF"))
            }
            setOnClickListener { tile.onTap() }
        }
    }

    private fun showFollowUp() {
        val wm = windowManager ?: return
        val context = appContext ?: return
        if (followUpView != null) return
        hideDrawer()
        hideToggleDrawer()
        hidePie()
        hidePicker()

        val root = FrameLayout(context).apply {
            setBackgroundColor(Color.parseColor("#66000000"))
            setOnClickListener { hideFollowUp() }
        }
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 16), dp(context, 16), dp(context, 16), dp(context, 12))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F21C1C1E"))
                cornerRadius = dp(context, 28).toFloat()
            }
            setOnClickListener { }
        }
        panel.addView(
            TextView(context).apply {
                text = "Follow-up"
                textSize = 22f
                setTextColor(Color.WHITE)
                setPadding(0, 0, 0, dp(context, 10))
            }
        )
        listOf(
            ActionTile("☰", "Paste last clip") {
                val text = DrawerActions.pasteText(context)
                hideFollowUp()
                DrawerActions.toast(context, if (text.isNullOrBlank()) "Clipboard empty" else "Clip ready")
            },
            ActionTile("✎", "Notes") {
                selectedTab = Tab.NOTES
                hideFollowUp()
                showDrawer()
            },
            ActionTile("▣", "Screenshot") {
                hideFollowUp()
                mainHandler.postDelayed({ DrawerActions.screenshot(context) {} }, 180)
            },
            ActionTile("B", "Back") {
                hideFollowUp()
                DrawerActions.back()
            },
            ActionTile("H", "Home") {
                hideFollowUp()
                DrawerActions.home()
            },
            ActionTile("D", "Main drawer") { hideFollowUp(); showDrawer() },
            ActionTile("P", "Pie") { hideFollowUp(); showPie() }
        ).forEach { tile ->
            panel.addView(followUpRow(context, tile))
        }

        val metrics = context.resources.displayMetrics
        root.addView(
            panel,
            FrameLayout.LayoutParams(
                (metrics.widthPixels * 0.82f).toInt(),
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                marginStart = dp(context, 12)
            }
        )
        wm.addView(
            root,
            overlayParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                Gravity.TOP or Gravity.START
            )
        )
        followUpView = root
    }

    private fun followUpRow(context: Context, tile: ActionTile): View {
        return TextView(context).apply {
            text = tile.label
            textSize = 15f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#FF2C2C2E"))
                cornerRadius = dp(context, 14).toFloat()
            }
            setPadding(dp(context, 14), dp(context, 12), dp(context, 14), dp(context, 12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(context, 8) }
            setOnClickListener { tile.onTap() }
        }
    }

    private fun showTextPicker() {
        val context = appContext ?: return
        val wm = windowManager ?: return
        hidePanels()
        val hits = DrawerAccessibilityService.instance?.collectScreenText().orEmpty()
        if (hits.isEmpty()) {
            DrawerActions.toast(context, "No on-screen text found")
            return
        }
        var selected = hits.first().text
        val root = FrameLayout(context).apply {
            setBackgroundColor(Color.parseColor("#33000000"))
        }
        hits.take(40).forEach { hit ->
            root.addView(
                View(context).apply {
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#338EB4FF"))
                        setStroke(dp(context, 1), Color.parseColor("#FF8EB4FF"))
                    }
                    setOnClickListener {
                        selected = hit.text
                        DrawerActions.copyText(context, hit.text)
                        DrawerActions.toast(context, "Copied")
                    }
                },
                FrameLayout.LayoutParams(hit.bounds.width(), hit.bounds.height()).apply {
                    leftMargin = hit.bounds.left
                    topMargin = hit.bounds.top
                }
            )
        }
        val rail = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F21C1C1E"))
                cornerRadius = dp(context, 20).toFloat()
            }
            setPadding(dp(context, 8), dp(context, 8), dp(context, 8), dp(context, 8))
        }
        listOf(
            "Copy" to { DrawerActions.copyText(context, selected); DrawerActions.toast(context, "Copied") },
            "Search" to { hidePicker(); DrawerActions.searchText(context, selected) },
            "Translate" to { hidePicker(); DrawerActions.translateText(context, selected) },
            "Share" to { hidePicker(); DrawerActions.shareText(context, selected) },
            "All" to {
                selected = hits.joinToString("\n") { it.text }
                DrawerActions.copyText(context, selected)
                DrawerActions.toast(context, "Copied all")
            },
            "Close" to { hidePicker() }
        ).forEach { (label, tap) ->
            rail.addView(followUpRow(context, ActionTile("", label, onTap = tap)))
        }
        root.addView(
            rail,
            FrameLayout.LayoutParams(dp(context, 120), FrameLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.END or Gravity.CENTER_VERTICAL
                marginEnd = dp(context, 12)
            }
        )
        root.addView(
            TextView(context).apply {
                text = "Tap or drag over text"
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#CC1C1C1E"))
                    cornerRadius = dp(context, 18).toFloat()
                }
                setPadding(dp(context, 16), dp(context, 10), dp(context, 16), dp(context, 10))
            },
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(context, 36)
            }
        )
        wm.addView(
            root,
            overlayParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                Gravity.TOP or Gravity.START
            )
        )
        pickerView = root
    }

    private fun showColorPicker() {
        val context = appContext ?: return
        DrawerActions.captureForPicker { bitmap ->
            if (bitmap == null) {
                DrawerActions.toast(context, "Color picker needs a screenshot")
                return@captureForPicker
            }
            showColorPicker(bitmap)
        }
    }

    private fun showColorPicker(bitmap: Bitmap) {
        val context = appContext ?: return
        val wm = windowManager ?: return
        hidePanels()
        val root = FrameLayout(context)
        val overlay = ColorPickerOverlay(context, bitmap)
        fun copyHex(hex: String, close: Boolean) {
            DrawerActions.copyText(context, hex)
            DrawerActions.toast(context, "$hex copied")
            if (close) root.post { hidePicker() }
        }
        root.addView(
            overlay,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        val hexLabel = TextView(context).apply {
            text = overlay.currentHex()
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(dp(context, 14), dp(context, 10), dp(context, 14), dp(context, 10))
        }
        overlay.onSampleChanged = { hex, color ->
            hexLabel.text = hex
            hexLabel.setTextColor(if (ColorPick.isLight(color)) Color.BLACK else Color.WHITE)
            hexLabel.background = GradientDrawable().apply {
                setColor(color)
                cornerRadius = dp(context, 18).toFloat()
                setStroke(dp(context, 1), Color.WHITE)
            }
        }
        overlay.onSampleChanged?.invoke(overlay.currentHex(), overlay.currentColor())
        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 10), dp(context, 10), dp(context, 10), dp(context, 10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F21C1C1E"))
                cornerRadius = dp(context, 24).toFloat()
            }
        }
        bar.addView(hexLabel)
        bar.addView(pickerChip(context, "Cancel") { root.post { hidePicker() } })
        bar.addView(pickerChip(context, "Copy") { copyHex(overlay.currentHex(), close = false) })
        bar.addView(pickerChip(context, "Confirm") { copyHex(overlay.currentHex(), close = true) })
        root.addView(
            bar,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(context, 36)
            }
        )
        wm.addView(
            root,
            overlayParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                Gravity.TOP or Gravity.START
            )
        )
        pickerView = root
    }

    private fun pickerChip(context: Context, label: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#CC1C1C1E"))
                cornerRadius = dp(context, 18).toFloat()
            }
            setPadding(dp(context, 16), dp(context, 10), dp(context, 16), dp(context, 10))
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(context, 6)
                marginEnd = dp(context, 6)
            }
        }
    }

    private fun showCaptureToggles(kind: CaptureKind) {
        val context = appContext ?: return
        val wm = windowManager ?: return
        hidePanels()
        val toggles = CaptureStore.toggles(context, kind)
        val title = if (kind == CaptureKind.SNIP) "Snip" else "Screenshot"
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 18), dp(context, 16), dp(context, 18), dp(context, 16))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F21C1C1E"))
                cornerRadius = dp(context, 24).toFloat()
            }
        }
        panel.addView(
            TextView(context).apply {
                text = title
                textSize = 18f
                setTextColor(Color.WHITE)
                setPadding(0, 0, 0, dp(context, 10))
            }
        )
        panel.addView(toggleRow(context, "Save", toggles.save) { enabled ->
            CaptureStore.setSave(context, kind, enabled)
        })
        panel.addView(toggleRow(context, "Copy", toggles.copy) { enabled ->
            CaptureStore.setCopy(context, kind, enabled)
        })
        panel.addView(
            TextView(context).apply {
                text = "Close"
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setPadding(0, dp(context, 12), 0, 0)
                setOnClickListener { hidePicker() }
            }
        )
        val root = FrameLayout(context).apply {
            setBackgroundColor(Color.parseColor("#66000000"))
            setOnClickListener { hidePicker() }
            addView(
                panel,
                FrameLayout.LayoutParams(
                    (context.resources.displayMetrics.widthPixels * 0.78f).toInt(),
                    FrameLayout.LayoutParams.WRAP_CONTENT
                ).apply { gravity = Gravity.CENTER }
            )
        }
        wm.addView(
            root,
            overlayParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                Gravity.TOP or Gravity.START,
                focusable = true
            )
        )
        pickerView = root
    }

    private fun toggleRow(
        context: Context,
        label: String,
        checked: Boolean,
        onChange: (Boolean) -> Unit
    ): View {
        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(context, 6), 0, dp(context, 6))
            addView(
                TextView(context).apply {
                    text = label
                    textSize = 15f
                    setTextColor(Color.WHITE)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
            )
            addView(
                Switch(context).apply {
                    isChecked = checked
                    setOnCheckedChangeListener { _, enabled -> onChange(enabled) }
                }
            )
        }
    }

    private fun startSnip() {
        val context = appContext ?: return
        val service = DrawerAccessibilityService.instance
        if (service == null) {
            DrawerActions.toast(context, "Turn on Keith accessibility for snips")
            return
        }
        service.captureScreen { bitmap ->
            if (bitmap == null) {
                DrawerActions.toast(context, "Snip failed")
            } else {
                showSnip(bitmap)
            }
        }
    }

    private fun showSnip(bitmap: Bitmap) {
        val context = appContext ?: return
        val wm = windowManager ?: return
        hidePanels()
        val selection = Rect()
        val overlay = SnipOverlay(context, bitmap, selection)
        val root = FrameLayout(context)
        root.addView(
            overlay,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        root.addView(
            TextView(context).apply {
                text = "Drag to snip  ·  tap to cancel"
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#CC1C1C1E"))
                    cornerRadius = dp(context, 18).toFloat()
                }
                setPadding(dp(context, 16), dp(context, 10), dp(context, 16), dp(context, 10))
                setOnClickListener { hidePicker() }
            },
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(context, 36)
            }
        )
        overlay.onSnip = { viewRect ->
            val mapped = Rect(
                ((viewRect.left / overlay.width.toFloat()) * bitmap.width).toInt(),
                ((viewRect.top / overlay.height.toFloat()) * bitmap.height).toInt(),
                ((viewRect.right / overlay.width.toFloat()) * bitmap.width).toInt(),
                ((viewRect.bottom / overlay.height.toFloat()) * bitmap.height).toInt()
            )
            val cropped = DrawerActions.crop(bitmap, mapped)
            hidePicker()
            if (cropped == null) {
                DrawerActions.toast(context, "Snip too small")
            } else {
                DrawerActions.snip(context, cropped)
            }
        }
        overlay.onCancel = { hidePicker() }
        wm.addView(
            root,
            overlayParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                Gravity.TOP or Gravity.START
            )
        )
        pickerView = root
    }

    private fun launchPackage(packageName: String) {
        val context = appContext ?: return
        DrawerActions.launchPackage(context, packageName)
        hidePanels()
    }

    private fun actionTileMap(context: Context): Map<String, ActionTile> {
        return mapOf(
            DrawerActionId.AI_SELECT to ActionTile("", "AI Select", iconRes = com.example.R.drawable.ic_drawer_ai_select) {
                hidePanels()
                mainHandler.postDelayed({ DrawerActions.openAiSelect(context) }, 180)
            },
            DrawerActionId.SCREENSHOT to ActionTile("", "Screenshot", iconRes = com.example.R.drawable.ic_drawer_screenshot) {
                hidePanels()
                mainHandler.postDelayed({ DrawerActions.screenshot(context) {} }, 180)
            },
            DrawerActionId.SNIP to ActionTile("", "Snip", iconRes = com.example.R.drawable.ic_drawer_snip) {
                hidePanels()
                mainHandler.postDelayed({ startSnip() }, 180)
            },
            DrawerActionId.RECORDER to ActionTile("", "Recorder", iconRes = com.example.R.drawable.ic_drawer_recorder) {
                hidePanels()
                mainHandler.postDelayed({ DrawerActions.openScreenRecorder(context) }, 180)
            },
            DrawerActionId.VOICE to ActionTile(
                "",
                "Voice Recorder",
                iconRes = com.example.R.drawable.ic_drawer_voice,
                onLongPress = {
                    hidePanels()
                    mainHandler.postDelayed({ DrawerActions.openVoiceNotes(context) }, 180)
                }
            ) {
                hidePanels()
                mainHandler.postDelayed({ DrawerActions.openVoiceRecorder(context, autoStart = true) }, 180)
            },
            DrawerActionId.STICKY to ActionTile("", "Sticky Notes", iconRes = com.example.R.drawable.ic_drawer_sticky) {
                hidePanels()
                mainHandler.postDelayed({ StickyNoteHost.show(context) }, 180)
            },
            DrawerActionId.BOARDS to ActionTile("", "Boards", iconRes = com.example.R.drawable.ic_drawer_boards) {
                hidePanels()
                mainHandler.postDelayed({
                    if (!DrawerActions.launchPackage(context, "com.aistudio.boards.kxmrvq")) {
                        DrawerActions.toast(context, "Boards is not installed")
                    }
                }, 180)
            },
            DrawerActionId.TEXT_PICK to ActionTile("", "Text Pick", iconRes = com.example.R.drawable.ic_drawer_text_pick) {
                hidePanels()
                mainHandler.postDelayed({ showTextPicker() }, 180)
            },
            DrawerActionId.FORCE_STOP to ActionTile("", "Force Stop", iconRes = com.example.R.drawable.ic_drawer_force_stop) {
                val pkg = DrawerActions.currentUserPackage(context)
                hidePanels()
                mainHandler.postDelayed({
                    DrawerActions.forceStopCurrentApp(context, pkg, relaunch = false)
                }, 180)
            },
            DrawerActionId.RESTART to ActionTile("", "Restart App", iconRes = com.example.R.drawable.ic_drawer_restart) {
                val pkg = DrawerActions.currentUserPackage(context)
                hidePanels()
                mainHandler.postDelayed({
                    DrawerActions.forceStopCurrentApp(context, pkg, relaunch = true)
                }, 180)
            },
            DrawerActionId.ROTATE to ActionTile("", "Rotate", iconRes = com.example.R.drawable.ic_drawer_rotate) { DrawerActions.toggleAutoRotate(context) },
            DrawerActionId.COLOR to ActionTile("", "Color Picker", iconRes = com.example.R.drawable.ic_drawer_color) {
                hidePanels()
                mainHandler.postDelayed({ showColorPicker() }, 180)
            },
            DrawerActionId.LENS to ActionTile("", "Lens", iconRes = com.example.R.drawable.ic_drawer_lens) {
                hidePanels()
                DrawerActions.openLens(context)
            },
            DrawerActionId.QR to ActionTile(
                "",
                "QR",
                iconRes = com.example.R.drawable.ic_drawer_qr,
                onTap = {
                    hidePanels()
                    DrawerActions.openQrScanner(context)
                }
            ),
            DrawerActionId.KEITH to ActionTile("", "Keith", iconRes = com.example.R.drawable.ic_drawer_keith) { launchPackage("com.keith.app") },
            DrawerActionId.POMODORO to ActionTile("", "Pomodoro", iconRes = com.example.R.drawable.ic_drawer_pomodoro) {
                hidePanels()
                mainHandler.postDelayed({ PomodoroHost.show(context) }, 180)
            }
        ).mapKeys { it.key.name }
    }

    private fun toggleTileMap(context: Context): Map<String, ActionTile> {
        return mapOf(
            DrawerToggleId.FLASHLIGHT to ActionTile("⚡", "Flashlight") {
                DrawerActions.toggleFlashlight(context)
            },
            DrawerToggleId.BRIGHTNESS to ActionTile("☀", "Brightness") {
                DrawerActions.cycleBrightness(context)
            },
            DrawerToggleId.KEEP_AWAKE to ActionTile("◉", "Keep awake") {
                toggleKeepAwake(context)
            },
            DrawerToggleId.VOLUME to ActionTile("♪", "Volume") {
                DrawerActions.showVolume(context)
            },
            DrawerToggleId.WIFI to ActionTile("⌁", "Wi-Fi") {
                hidePanels()
                DrawerActions.openWifiSettings(context)
            },
            DrawerToggleId.BLUETOOTH to ActionTile("Bt", "Bluetooth") {
                hidePanels()
                DrawerActions.openBluetoothSettings(context)
            },
            DrawerToggleId.DND to ActionTile("☾", "DND") {
                hidePanels()
                DrawerActions.openDndSettings(context)
            }
        ).mapKeys { it.key.name }
    }

    private fun drawerTiles(context: Context, surface: DrawerHome): List<ActionTile> {
        val tiles = actionTileMap(context) + toggleTileMap(context)
        return DrawerItems.visibleOn(context, surface).mapNotNull { id -> tiles[id]?.copy(id = id) }
    }

    private fun overlayParams(
        width: Int,
        height: Int,
        gravity: Int,
        focusable: Boolean = false
    ): WindowManager.LayoutParams {
        val flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
            if (focusable) 0 else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        return WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            this.gravity = gravity
            if (focusable) {
                softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            }
        }
    }

    private fun dp(context: Context, value: Int): Int {
        return (value * context.resources.displayMetrics.density).toInt()
    }

    private enum class Tab { ACTIONS, CLIPBOARD, NOTES }

    private data class ActionTile(
        val glyph: String,
        val label: String,
        val onLongPress: (() -> Unit)? = null,
        val iconRes: Int = 0,
        val id: String = "",
        val onTap: () -> Unit
    )

    private class SnipOverlay(
        context: Context,
        private val bitmap: Bitmap,
        private val selection: Rect
    ) : View(context) {
        var onSnip: ((Rect) -> Unit)? = null
        var onCancel: (() -> Unit)? = null
        private val dimPaint = Paint().apply { color = Color.parseColor("#66000000") }
        private val borderPaint = Paint().apply {
            color = Color.parseColor("#FF8EB4FF")
            style = Paint.Style.STROKE
            strokeWidth = 4f
        }
        private var startX = 0f
        private var startY = 0f
        private var dragging = false

        override fun onDraw(canvas: Canvas) {
            canvas.drawBitmap(bitmap, null, Rect(0, 0, width, height), null)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), dimPaint)
            if (!selection.isEmpty) {
                canvas.save()
                canvas.clipRect(selection)
                canvas.drawBitmap(bitmap, null, Rect(0, 0, width, height), null)
                canvas.restore()
                canvas.drawRect(selection, borderPaint)
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.x
                    startY = event.y
                    dragging = false
                    selection.setEmpty()
                    invalidate()
                }
                MotionEvent.ACTION_MOVE -> {
                    dragging = true
                    selection.set(
                        minOf(startX, event.x).toInt(),
                        minOf(startY, event.y).toInt(),
                        maxOf(startX, event.x).toInt(),
                        maxOf(startY, event.y).toInt()
                    )
                    invalidate()
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragging || selection.width() < 16 || selection.height() < 16) {
                        onCancel?.invoke()
                    } else {
                        onSnip?.invoke(Rect(selection))
                    }
                }
            }
            return true
        }
    }

    private class EntranceListener(
        private val entrance: DrawerEntrance
    ) : View.OnTouchListener {
        private var startX = 0f
        private var startY = 0f
        private var downAt = 0L

        override fun onTouch(v: View, event: MotionEvent): Boolean {
            if (event.pointerCount > 1) return true
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.rawX
                    startY = event.rawY
                    downAt = System.currentTimeMillis()
                }
                MotionEvent.ACTION_UP -> {
                    val context = appContext ?: return true
                    if (DrawerEdgeRules.edgesPaused(context)) return true
                    val dx = event.rawX - startX
                    val dy = event.rawY - startY
                    val held = System.currentTimeMillis() - downAt
                    val gesture = DrawerGestureMaps.classify(entrance.edge, dx, dy, held) ?: return true
                    if (gesture == EdgeGesture.TAP) DrawerEdgeHaptics.rumble(context)
                    val action = DrawerGestureMaps.action(context, entrance.edge, entrance.zone, gesture)
                    runAction(action)
                }
            }
            return true
        }

        private fun runAction(action: EdgeAction) {
            when (action) {
                EdgeAction.TOOL -> openDrawer()
                EdgeAction.TOGGLE -> mainHandler.post { showToggleDrawer() }
                EdgeAction.PIE -> openPie()
                EdgeAction.BACK -> DrawerActions.back()
                EdgeAction.HOME -> DrawerActions.home()
                EdgeAction.RECENTS -> DrawerActions.recents()
                EdgeAction.NOTIFICATIONS -> DrawerActions.notifications()
                EdgeAction.QUICK_SETTINGS -> DrawerActions.quickSettings()
                EdgeAction.OFF -> Unit
            }
        }
    }

    internal const val TILE_HEIGHT_DP = 116
    internal const val TILE_ICON_DP = 34
    internal const val TILE_GLYPH_SP = 27f
    internal const val TILE_MARGIN_DP = 5
    internal const val TILE_VISIBLE_ROWS = 4
    internal const val DRAWER_BODY_HEIGHT_DP =
        TILE_VISIBLE_ROWS * (TILE_HEIGHT_DP + TILE_MARGIN_DP * 2)
    private const val DRAWER3_PEEK_DP = 28
}
