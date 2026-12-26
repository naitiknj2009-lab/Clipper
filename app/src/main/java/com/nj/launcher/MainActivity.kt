package com.nj.launcher

import android.app.*
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.graphics.drawable.LayerDrawable
import org.json.JSONArray
import org.json.JSONObject
import android.content.*
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.BatteryManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.*
import android.view.inputmethod.InputMethodManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Calendar
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin
import android.widget.*

data class App(val id: String, val name: String)

class MainActivity : Activity() {
    private var apps = listOf<App>()
    private var shown = listOf<App>()
    private val icons = HashMap<String, Drawable>()
    private val prefs by lazy { getSharedPreferences("home", MODE_PRIVATE) }
    private lateinit var search: EditText
    private lateinit var dock: LinearLayout
    private lateinit var root: LinearLayout
    private lateinit var grid: GridView
    private lateinit var widgetRow: LinearLayout
    private val host by lazy { AppWidgetHost(this, 1) }
    private val widgets by lazy { AppWidgetManager.getInstance(this) }

    private lateinit var dockBox: HorizontalScrollView
    private lateinit var clockCard: AnalogClockView
    private lateinit var dateCard: LinearLayout
    private lateinit var batteryCard: LinearLayout
    private lateinit var weekdayLine: TextView
    private lateinit var dayLine: TextView
    private lateinit var monthLine: TextView
    private lateinit var batteryLine: TextView
    private lateinit var batteryLabel: TextView
    private lateinit var controlsBtn: Button
    private lateinit var doneBtn: Button
    private lateinit var searchRow: LinearLayout
    private lateinit var searchPill: Button
    private lateinit var cancelBtn: Button
    private var editing = false
    private var lastPerPage = 1
    private var page = 0
    private var pages = 1
    private lateinit var dots: TextView
    private val accents = intArrayOf(0x66FFFFFF, 0xFF4A9BFF.toInt(), 0xFFB57BFF.toInt(), 0xFF4FD1A5.toInt())
    private var swiped = false
    private val swipes by lazy {
        GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(a: MotionEvent?, b: MotionEvent, vx: Float, vy: Float): Boolean {
                if (a == null || Math.abs(vx) < Math.abs(vy) * 1.5f) return false
                val box = android.graphics.Rect()
                grid.getGlobalVisibleRect(box)
                if (!box.contains(a.rawX.toInt(), a.rawY.toInt())) return false
                val next = (page + if (vx < 0) 1 else -1).coerceIn(0, pages - 1)
                if (next == page) return false
                page = next
                swiped = true
                render()
                grid.translationX = 0f
                grid.alpha = 1f
                if (!noAnim()) when (prefs.getInt("trans", 0).coerceIn(0, 2)) {
                    0 -> {
                        grid.translationX = if (vx < 0) dp(80).toFloat() else -dp(80).toFloat()
                        grid.animate().translationX(0f).setDuration(animMs()).start()
                    }
                    1 -> {
                        grid.alpha = 0f
                        grid.animate().alpha(1f).setDuration(animMs()).start()
                    }
                }
                return true
            }
        })
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        swiped = false
        swipes.onTouchEvent(event)
        if (swiped) event.action = MotionEvent.ACTION_CANCEL
        return super.dispatchTouchEvent(event)
    }

    private fun light(): Boolean {
        val theme = prefs.getInt("theme", 0)
        if (theme != 0) return theme == 1
        val night = resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
        return night != android.content.res.Configuration.UI_MODE_NIGHT_YES
    }

    // Background presets ("bg"): 0 Teal (default), 1 system wallpaper,
    // 2 Aurora, 3 Sunset, 4 Nebula, 5 Graphite, 6 Pastel. Presets are
    // original generated gradients (no copied artwork), drawn once into a
    // bitmap: a diagonal base plus large soft radial glow blobs, like iOS
    // abstract wallpapers.
    private fun bg() = prefs.getInt("bg", 0).coerceIn(0, 6)

    private fun onGradient() = bg() != 1

    private fun pastel() = bg() == 6

    // Pastel is a light wallpaper, so text goes dark on it; the other
    // presets are dark, so text stays white regardless of theme.
    private fun fg() = when {
        pastel() -> 0xFF1C1C1E.toInt()
        onGradient() || !light() -> Color.WHITE
        else -> Color.BLACK
    }

    private var cachedWallpaper: Pair<Int, Bitmap>? = null

    // Base gradient stops and glow blobs (x, y, radius as fractions of
    // width/height/max-dimension, then an ARGB colour) per preset.
    private fun wallpaperPalette(preset: Int): Pair<IntArray, List<Pair<FloatArray, Int>>> =
        when (preset) {
            2 -> intArrayOf(0xFF06281F.toInt(), 0xFF0B4F3A.toInt(), 0xFF123B6D.toInt()) to listOf(
                floatArrayOf(0.18f, 0.16f, 0.55f) to 0x663DFFA8,
                floatArrayOf(0.85f, 0.30f, 0.50f) to 0x4D2EE6C8,
                floatArrayOf(0.55f, 0.85f, 0.60f) to 0x402E7BE6,
                floatArrayOf(0.08f, 0.78f, 0.42f) to 0x337CFFB2)
            3 -> intArrayOf(0xFF2B1055.toInt(), 0xFF93386B.toInt(), 0xFFE86A4A.toInt()) to listOf(
                floatArrayOf(0.82f, 0.14f, 0.55f) to 0x66FF9A5C,
                floatArrayOf(0.15f, 0.38f, 0.50f) to 0x4DFF5C8A,
                floatArrayOf(0.60f, 0.88f, 0.58f) to 0x59FFC46B,
                floatArrayOf(0.92f, 0.72f, 0.40f) to 0x40B45CFF)
            4 -> intArrayOf(0xFF0B0620.toInt(), 0xFF2A1458.toInt(), 0xFF4A1E7A.toInt()) to listOf(
                floatArrayOf(0.20f, 0.18f, 0.55f) to 0x598A5CFF,
                floatArrayOf(0.85f, 0.35f, 0.50f) to 0x4DFF5CE1,
                floatArrayOf(0.50f, 0.88f, 0.60f) to 0x403D7BFF,
                floatArrayOf(0.70f, 0.08f, 0.38f) to 0x335CC8FF)
            5 -> intArrayOf(0xFF0A0A0C.toInt(), 0xFF1C1C22.toInt(), 0xFF2E2E38.toInt()) to listOf(
                floatArrayOf(0.18f, 0.15f, 0.55f) to 0x335C7BFF,
                floatArrayOf(0.85f, 0.32f, 0.50f) to 0x2E9AA3B5,
                floatArrayOf(0.55f, 0.88f, 0.58f) to 0x264A5C8A,
                floatArrayOf(0.08f, 0.80f, 0.40f) to 0x1FFFFFFF)
            6 -> intArrayOf(0xFFCFE8F5.toInt(), 0xFFE8DFF5.toInt(), 0xFFFBE3EC.toInt()) to listOf(
                floatArrayOf(0.16f, 0.14f, 0.55f) to 0x80FFFFFF.toInt(),
                floatArrayOf(0.86f, 0.28f, 0.52f) to 0x66FFC7DD,
                floatArrayOf(0.52f, 0.88f, 0.60f) to 0x59B7D9FF,
                floatArrayOf(0.08f, 0.76f, 0.42f) to 0x4DD9C7FF)
            else -> intArrayOf(0xFF1B7F8E.toInt(), 0xFF1D4E9E.toInt(), 0xFF123A7A.toInt()) to listOf(
                floatArrayOf(0.16f, 0.14f, 0.55f) to 0x5938E0D4,
                floatArrayOf(0.86f, 0.30f, 0.50f) to 0x405C9BFF,
                floatArrayOf(0.55f, 0.88f, 0.60f) to 0x402E5CE6,
                floatArrayOf(0.08f, 0.78f, 0.42f) to 0x337CFFD4)
        }

    private fun wallpaperBitmap(preset: Int, w: Int, h: Int): Bitmap {
        val (base, blobs) = wallpaperPalette(preset)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), base, null,
            Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        val unit = maxOf(w, h).toFloat()
        blobs.forEach { (pos, color) ->
            val cx = pos[0] * w
            val cy = pos[1] * h
            val radius = pos[2] * unit
            paint.shader = RadialGradient(cx, cy, radius,
                intArrayOf(color, color and 0x00FFFFFF), null, Shader.TileMode.CLAMP)
            canvas.drawCircle(cx, cy, radius, paint)
        }
        return bitmap
    }

    // Fixed-size bitmap stretched to fill; cached so applySettings() and
    // rotation do not redraw it. Slight stretch on other aspect ratios.
    private fun wallpaperDrawable(preset: Int): Drawable {
        val cached = cachedWallpaper
        val bitmap = if (cached != null && cached.first == preset) cached.second
            else wallpaperBitmap(preset, 1600, 1000).also { cachedWallpaper = preset to it }
        return BitmapDrawable(resources, bitmap).apply { gravity = Gravity.FILL }
    }

    // Sets the current preset as the device wallpaper too (lock screen and
    // other launchers), generated larger than the home bitmap.
    private fun applySystemWallpaper() {
        val preset = bg()
        if (preset == 1) return toast("Pick a wallpaper preset first")
        Thread {
            val ok = try {
                WallpaperManager.getInstance(this)
                    .setBitmap(wallpaperBitmap(preset, 1920, 1200))
                true
            } catch (e: Exception) { false }
            runOnUiThread {
                toast(if (ok) "System wallpaper set" else "Could not set system wallpaper")
            }
        }.start()
    }

    private val adapter = object : BaseAdapter() {
        override fun getCount() = shown.size
        override fun getItem(i: Int) = shown[i]
        override fun getItemId(i: Int) = i.toLong()
        override fun getView(i: Int, v: View?, p: ViewGroup?) = cell(shown[i], false)
    }

    private val packages = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { icons.clear(); load() }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun perf() = prefs.getInt("perf", 0).coerceIn(0, 2)

    // Reduced motion, or battery performance mode, disables page/app-open animation.
    private fun noAnim() = prefs.getBoolean("still", false) || perf() == 1

    // Battery mode also forces the lowest glass alpha.
    private fun effectiveGlass() = if (perf() == 1) 0 else prefs.getInt("glass", 1).coerceIn(0, 2)

    private fun animMs() = when (prefs.getInt("anim", 1).coerceIn(0, 2)) {
        0 -> 120L
        2 -> 320L
        else -> 180L
    }

    private fun glass(radiusDp: Int = 24) = GradientDrawable().apply {
        // Pastel counts as light; the other presets use the fainter
        // gradient alphas; system wallpaper follows the theme.
        val alpha = when {
            pastel() || (bg() == 1 && light()) -> intArrayOf(0x40, 0x66, 0x99)[effectiveGlass()]
            onGradient() -> intArrayOf(0x1F, 0x33, 0x4D)[effectiveGlass()]
            else -> intArrayOf(0x1A, 0x26, 0x40)[effectiveGlass()]
        }
        val accent = prefs.getInt("accent", 0).coerceIn(0, 3)
        val stroke = if (accent == 0) (if (pastel()) 0x26000000
            else if (onGradient() || light()) 0x66FFFFFF else 0x40FFFFFF) else accents[accent]
        setColor(Color.argb(alpha, 255, 255, 255)); cornerRadius = dp(radiusDp).toFloat()
        setStroke(dp(1), stroke)
    }

    private fun pill() = glass(28)

    // Extra-translucent dock, like the iPadOS 26 reference.
    private fun dockBg() = GradientDrawable().apply {
        setColor(Color.argb(if (onGradient() && !pastel()) 0x33 else 0x40, 255, 255, 255))
        cornerRadius = dp(36).toFloat()
        setStroke(dp(1), if (pastel()) 0x40000000 else 0x80FFFFFF.toInt())
    }

    // Opaque glass panel for dialogs/popovers (readable over any wallpaper).
    private fun panelBg() = GradientDrawable().apply {
        setColor(if (light()) 0xE6FFFFFF.toInt() else 0xE61C1C1E.toInt())
        cornerRadius = dp(28).toFloat()
        setStroke(dp(1), if (light()) 0x66FFFFFF else 0x40FFFFFF)
    }

    private fun dialogBuilder() = AlertDialog.Builder(this,
        if (light()) android.R.style.Theme_Material_Light_Dialog_Alert
        else android.R.style.Theme_Material_Dialog_Alert)

    private fun updateDate() {
        val now = Date()
        weekdayLine.text = SimpleDateFormat("EEEE", Locale.getDefault()).format(now).uppercase()
        dayLine.text = SimpleDateFormat("d", Locale.getDefault()).format(now)
        monthLine.text = SimpleDateFormat("MMMM", Locale.getDefault()).format(now)
        val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        batteryLine.text = if (level >= 0 && scale > 0) "${level * 100 / scale}%" else "--%"
        batteryLabel.text = if (status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL) "Battery · charging" else "Battery"
        clockCard.invalidate()
    }

    private fun openAppNamed(name: String) {
        val app = apps.firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?: apps.firstOrNull { it.name.contains(name, ignoreCase = true) }
        if (app != null) launch(app, root) else toast("No $name app found")
    }

    private fun showSearch() {
        searchRow.visibility = View.VISIBLE
        searchPill.visibility = View.GONE
        search.requestFocus()
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
            .showSoftInput(search, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun hideSearch() {
        search.text.clear()
        searchRow.visibility = View.GONE
        searchPill.visibility = View.VISIBLE
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(search.windowToken, 0)
    }

    private fun editMode(on: Boolean) {
        editing = on
        doneBtn.visibility = if (on) View.VISIBLE else View.GONE
        render()
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            fitsSystemWindows = false
            setPadding(dp(16), dp(36), dp(16), dp(12))
        }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        fun cardParams() = LinearLayout.LayoutParams(dp(110), dp(110)).apply {
            setMargins(0, 0, dp(12), 0)
        }
        clockCard = AnalogClockView().apply {
            background = glass()
            contentDescription = "Clock. Long press to edit home screen"
            setOnClickListener { openAppNamed("Clock") }
            setOnLongClickListener { editMode(true); true }
        }
        top.addView(clockCard, cardParams())
        weekdayLine = TextView(this).apply {
            textSize = 11f; setTextColor(fg()); setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        dayLine = TextView(this).apply {
            textSize = 40f; setTextColor(fg()); setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        monthLine = TextView(this).apply {
            textSize = 13f; setTextColor(fg()); gravity = Gravity.CENTER
        }
        dateCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = glass()
            setPadding(dp(10), dp(10), dp(10), dp(10))
            contentDescription = "Date widget. Long press to edit home screen"
            addView(weekdayLine)
            addView(dayLine)
            addView(monthLine)
            setOnClickListener { openAppNamed("Calendar") }
            setOnLongClickListener { editMode(true); true }
        }
        top.addView(dateCard, cardParams())
        batteryLine = TextView(this).apply {
            textSize = 32f; setTextColor(fg()); setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        batteryLabel = TextView(this).apply {
            textSize = 12f; setTextColor(fg()); gravity = Gravity.CENTER
        }
        batteryCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = glass()
            setPadding(dp(10), dp(10), dp(10), dp(10))
            contentDescription = "Battery. Long press to edit home screen"
            addView(batteryLine)
            addView(batteryLabel)
            setOnClickListener {
                try { startActivity(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) }
                catch (e: Exception) { open(Intent(Settings.ACTION_SETTINGS)) }
            }
            setOnLongClickListener { editMode(true); true }
        }
        top.addView(batteryCard, cardParams())
        top.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        doneBtn = Button(this).apply {
            text = "Done"; isAllCaps = false; background = pill(); setTextColor(fg())
            setPadding(dp(18), dp(8), dp(18), dp(8))
            visibility = View.GONE
            setOnClickListener { editMode(false) }
        }
        top.addView(doneBtn)
        controlsBtn = Button(this).apply {
            text = "•••"; isAllCaps = false; background = glass(28); setTextColor(fg())
            textSize = 18f
            contentDescription = "Controls"
            minimumWidth = dp(52); minimumHeight = dp(52)
            setPadding(dp(10), dp(6), dp(10), dp(10))
            setOnClickListener { controls() }
        }
        top.addView(controlsBtn)
        root.addView(top, LinearLayout.LayoutParams(-1, -2))

        search = EditText(this).apply {
            hint = "Search apps"; setSingleLine(); background = pill()
            setTextColor(fg()); setHintTextColor(Color.LTGRAY)
            setPadding(dp(20), dp(10), dp(20), dp(10))
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { page = 0; render() }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        cancelBtn = Button(this).apply {
            text = "Cancel"; isAllCaps = false; background = pill(); setTextColor(fg())
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setOnClickListener { hideSearch() }
        }
        searchRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(0, dp(8), 0, 0)
            addView(search, LinearLayout.LayoutParams(0, -2, 1f))
            addView(cancelBtn)
        }
        root.addView(searchRow, LinearLayout.LayoutParams(-1, -2))

        widgetRow = LinearLayout(this)
        root.addView(HorizontalScrollView(this).apply { addView(widgetRow) }, LinearLayout.LayoutParams(-1, -2))

        grid = GridView(this).apply {
            numColumns = GridView.AUTO_FIT; verticalSpacing = dp(14); horizontalSpacing = dp(8)
            adapter = this@MainActivity.adapter
        }
        root.addView(grid, LinearLayout.LayoutParams(-1, 0, 1f))

        dots = TextView(this).apply {
            gravity = Gravity.CENTER; setTextColor(fg())
            setOnLongClickListener { editMode(true); true }
        }
        root.addView(dots, LinearLayout.LayoutParams(-1, -2))
        searchPill = Button(this).apply {
            text = "⌕  Search"; isAllCaps = false; background = pill(); setTextColor(fg())
            setPadding(dp(18), dp(4), dp(18), dp(4))
            contentDescription = "Open search"
            setOnClickListener { showSearch() }
        }
        root.addView(searchPill, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL })
        grid.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) grid.post { render() }
        }

        dock = LinearLayout(this).apply {
            background = dockBg(); gravity = Gravity.CENTER
            minimumHeight = dp(76); minimumWidth = dp(200)
            setPadding(dp(16), dp(10), dp(16), dp(10))
            setOnDragListener { _, e ->
                if (e.action == DragEvent.ACTION_DROP) pin(e.localState as String, null)
                true
            }
        }
        dockBox = HorizontalScrollView(this).apply { addView(dock) }
        root.addView(dockBox, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL })
        setContentView(root)

        registerReceiver(packages, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        })
        applySettings()
        showWidgets()
        load()
    }

    override fun onStart() {
        super.onStart(); host.startListening(); updateDate()
        if (apps.isNotEmpty() && icons.isEmpty()) load()
    }
    override fun onStop() {
        if (perf() == 2) icons.clear()
        host.stopListening(); super.onStop()
    }

    override fun onRequestPermissionsResult(request: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(request, permissions, results)
        if (request != 5) return
        val granted = results.isNotEmpty() &&
            results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED
        prefs.edit().putBoolean("contacts", granted).apply()
        if (granted) render() else toast("Contacts permission denied")
    }

    override fun onDestroy() { unregisterReceiver(packages); super.onDestroy() }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); page = 0; hideSearch(); render() }
    override fun onBackPressed() { if (searchRow.visibility == View.VISIBLE) hideSearch() else search.text.clear() }

    // Uniform iOS-style tile. Icon style: 0 = color squircle on solid backing,
    // 1 = glass (default: translucent backing, partly desaturated icon),
    // 2 = clear (fully desaturated, like iPadOS 26 clear icons).
    private fun squircle(icon: Drawable): Drawable {
        val style = prefs.getInt("iconStyle", 1).coerceIn(0, 2)
        val size = 144
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val path = Path().apply {
            addRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()),
                size * 0.22f, size * 0.22f, Path.Direction.CW)
        }
        if (style == 0) {
            canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (pastel() || light()) Color.WHITE else 0xFF2C2C2E.toInt()
            })
        } else {
            val backing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, 0f, size.toFloat(),
                    if (style == 1) 0x59FFFFFF else 0x33FFFFFF,
                    if (style == 1) 0x26FFFFFF else 0x1AFFFFFF,
                    Shader.TileMode.CLAMP)
            }
            canvas.drawPath(path, backing)
        }
        canvas.save()
        canvas.clipPath(path)
        val inset = (size * 0.06f).toInt()
        icon.setBounds(inset, inset, size - inset, size - inset)
        if (style == 0) {
            icon.draw(canvas)
        } else {
            // Draw the icon through a desaturating, slightly transparent layer.
            val layerPaint = Paint().apply {
                alpha = if (style == 1) 200 else 160
                colorFilter = ColorMatrixColorFilter(ColorMatrix().apply {
                    setSaturation(if (style == 1) 0.35f else 0f)
                })
            }
            val layer = canvas.saveLayer(null, layerPaint)
            icon.draw(canvas)
            canvas.restoreToCount(layer)
        }
        canvas.restore()
        if (style != 0) {
            canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = 2f
                color = 0x80FFFFFF.toInt()
            })
        }
        return BitmapDrawable(resources, bitmap)
    }

    // First run only: give the dock sensible apps instead of an empty pill.
    // The "seeded" flag means emptying the dock later never reseeds it.
    private fun seedDock() {
        if (prefs.getBoolean("seeded", false) || apps.isEmpty()) return
        if (prefs.contains("dock")) {
            prefs.edit().putBoolean("seeded", true).apply(); return
        }
        val slots = listOf(listOf("chrome", "brows"), listOf("camera"),
            listOf("gallery", "photos"), listOf("files"), listOf("settings"))
        val picked = mutableListOf<String>()
        slots.forEach { keys ->
            apps.firstOrNull { app ->
                app.id !in picked && keys.any { app.name.contains(it, ignoreCase = true) }
            }?.let { picked.add(it.id) }
        }
        apps.forEach { if (picked.size < 5 && it.id !in picked) picked.add(it.id) }
        save("dock", picked.take(5))
        prefs.edit().putBoolean("seeded", true).apply()
    }

    private fun load() {
        val known = HashSet(icons.keys)
        Thread {
            val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val fresh = HashMap<String, Drawable>()
            val list = packageManager.queryIntentActivities(query, 0)
                .filter { it.activityInfo.packageName != packageName }
                .map {
                    val id = ComponentName(it.activityInfo.packageName, it.activityInfo.name).flattenToString()
                    if (id !in known) fresh[id] = squircle(it.loadIcon(packageManager))
                    App(id, it.loadLabel(packageManager).toString())
                }.sortedBy { it.name.lowercase() }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                icons.putAll(fresh); apps = list; seedDock(); render()
            }
        }.start()
    }

    private fun read(key: String) = prefs.getString(key, "")!!.split("\n").filter { it.isNotEmpty() }
    private fun save(key: String, list: Collection<String>) = prefs.edit().putString(key, list.joinToString("\n")).apply()

    private fun ordered(list: List<App> = apps + folders().keys.map { App("folder:$it", it) }): List<App> {
        val order = read("order").withIndex().associate { it.value to it.index }
        return list.sortedBy { order[it.id] ?: Int.MAX_VALUE }
    }

    // Exactly the tiles render() slices into pages when not searching.
    // moveToPage() uses this too, so the two can never disagree.
    private fun homeTiles(): List<App> {
        val hidden = read("hidden").toSet()
        val folders = folders()
        val inFolder = folders.values.flatten().toSet()
        val tiles = folders.keys.map { App("folder:$it", it) }
        return ordered(tiles + apps.filter { it.id !in inFolder && it.id !in hidden })
    }

    private fun settingTiles(q: String): List<App> = listOf(
        "wifi" to "Wi-Fi", "bluetooth" to "Bluetooth", "airplane" to "Airplane mode",
        "display" to "Display", "wallpaper" to "Wallpaper", "home" to "Default home app",
        "android" to "Android settings", "library" to "App Library",
        "launcher" to "Launcher settings", "controls" to "Controls"
    ).filter { it.second.contains(q, ignoreCase = true) }.map { App("setting:" + it.first, it.second) }

    // Opt-in only: needs the setting on AND the permission granted, checked every search.
    // Synchronous query, capped at 8 rows, only for queries of 2+ characters.
    private fun contactTiles(q: String): List<App> {
        if (q.length < 2 || !prefs.getBoolean("contacts", false)) return emptyList()
        if (checkSelfPermission(android.Manifest.permission.READ_CONTACTS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED) return emptyList()
        val found = mutableListOf<App>()
        try {
            val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI.buildUpon()
                .appendQueryParameter("limit", "8").build()
            contentResolver.query(uri,
                arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER),
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
                arrayOf("%$q%"),
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC")?.use { cursor ->
                while (cursor.moveToNext()) {
                    val name = cursor.getString(0) ?: "Contact"
                    val number = cursor.getString(1) ?: continue
                    found.add(App("contact:$number", name))
                }
            }
        } catch (e: Exception) { return emptyList() }
        return found
    }

    private fun render() {
        updateDate()
        val hidden = read("hidden").toSet()
        val q = search.text.toString().trim()
        val all = if (q.isEmpty()) homeTiles()
            else apps.sortedBy { it.name.lowercase() }
                .filter { it.id !in hidden && it.name.contains(q, ignoreCase = true) } +
                contactTiles(q) + settingTiles(q)
        val cols = prefs.getInt("cols", 0).coerceIn(0, 12)
        val columns = if (cols > 0) cols else maxOf(1, grid.width / dp(iconSize() + 52))
        val rows = maxOf(1, grid.height / dp(iconSize() + 52))
        val perPage = if (grid.height == 0) maxOf(1, all.size) else columns * rows
        lastPerPage = perPage
        pages = maxOf(1, (all.size + perPage - 1) / perPage)
        page = page.coerceIn(0, pages - 1)
        shown = all.drop(page * perPage).take(perPage)
        dots.text = if (q.isNotEmpty() || !prefs.getBoolean("dots", true) || pages < 2) ""
            else (0 until pages).joinToString(" ") { if (it == page) "●" else "○" }
        adapter.notifyDataSetChanged()
        dock.removeAllViews()
        val dockIds = read("dock").filter { it !in hidden }.toMutableList()
        if (prefs.getBoolean("dockRecent", false)) {
            read("recent").filter { it !in dockIds && it !in hidden && apps.any { a -> a.id == it } }
                .take(3).forEach { dockIds.add(it) }
        }
        dockIds.forEach { id ->
            apps.find { it.id == id }?.let { dock.addView(cell(it, true), LinearLayout.LayoutParams(dp(dockSize() + 32), -2)) }
        }
        if (dock.childCount == 0) dock.addView(TextView(this).apply {
            text = "Drag apps here"; setTextColor(fg()); gravity = Gravity.CENTER
            setPadding(dp(16), dp(16), dp(16), dp(16))
        })
    }

    private fun moveToPage(app: App, delta: Int) {
        val tiles = homeTiles().map { it.id }.toMutableList()
        val from = tiles.indexOf(app.id)
        if (from < 0 || lastPerPage < 1) return
        val target = (page + delta).coerceIn(0, pages - 1)
        if (target == page) return
        tiles.removeAt(from)
        // Previous page: start of that page. Next page: its last slot
        // (clamped, so a short last page still receives the app).
        val insert = if (delta < 0) target * lastPerPage
            else minOf((target + 1) * lastPerPage - 1, tiles.size)
        tiles.add(insert.coerceIn(0, tiles.size), app.id)
        // Keep saved positions of apps not currently on the home screen.
        save("order", tiles + read("order").filter { it !in tiles })
        page = target
        render()
    }

    private fun cell(app: App, inDock: Boolean): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        setPadding(dp(8), dp(10), dp(8), dp(10))
        contentDescription = app.name
        addView(ImageView(context).apply { setImageDrawable(iconFor(app.id)) }, LinearLayout.LayoutParams(dp(if (inDock) dockSize() else iconSize()), dp(if (inDock) dockSize() else iconSize())))
        if (prefs.getBoolean(if (inDock) "dockLabels" else "labels", !inDock)) addView(TextView(context).apply {
            text = app.name; setSingleLine(); gravity = Gravity.CENTER; textSize = 12f
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextColor(fg()); setShadowLayer(6f, 0f, 1.5f, if (fg() == Color.WHITE) Color.BLACK else Color.WHITE)
        })
        setOnClickListener { if (editing && !inDock) menu(app) else launch(app, it) }
        setOnLongClickListener { it.startDragAndDrop(null, View.DragShadowBuilder(it), app.id, 0) }
        if (editing && !inDock && !noAnim()) {
            val jiggle = android.animation.ObjectAnimator.ofFloat(this, "rotation", -2f, 2f).apply {
                duration = 180
                repeatMode = android.animation.ValueAnimator.REVERSE
                repeatCount = android.animation.ValueAnimator.INFINITE
            }
            addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) { if (!jiggle.isStarted) jiggle.start() }
                override fun onViewDetachedFromWindow(v: View) { jiggle.cancel(); v.rotation = 0f }
            })
        }
        if (inDock && prefs.getBoolean("dockMag", true) && perf() != 2 && !noAnim()) {
            setOnTouchListener { v, e ->
                when (e.action) {
                    MotionEvent.ACTION_DOWN ->
                        v.animate().scaleX(1.18f).scaleY(1.18f).setDuration(120).start()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                        v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                }
                false
            }
        }
        setOnDragListener { _, e ->
            if (e.action == DragEvent.ACTION_DROP) {
                val from = e.localState as String
                when {
                    from == app.id -> menu(app)
                    inDock -> pin(from, app.id)
                    else -> move(from, app.id)
                }
            }
            true
        }
    }

    private fun move(from: String, to: String) {
        if (from.startsWith("contact:") || from.startsWith("setting:") ||
            to.startsWith("contact:") || to.startsWith("setting:")) return
        val list = ordered().map { it.id }.toMutableList()
        val target = list.indexOf(to)
        if (target < 0 || !list.remove(from)) return
        list.add(target, from)
        save("order", list); render()
    }

    private fun pin(id: String, before: String?) {
        if (id.startsWith("contact:") || id.startsWith("setting:"))
            return toast("Search results can't go in the dock")
        if (id.startsWith("folder:")) return toast("Folders stay on the home screen")
        val list = read("dock").filter { d -> apps.any { it.id == d } }.toMutableList()
        val target = before?.let { list.indexOf(it) } ?: -1
        if (id !in list && list.size >= 8) return toast("Dock is full")
        list.remove(id)
        if (target < 0) list.add(id) else list.add(minOf(target, list.size), id)
        save("dock", list); render()
    }

    private fun dispatchSetting(key: String) {
        when (key) {
            "wifi" -> open(Intent(Settings.ACTION_WIFI_SETTINGS))
            "bluetooth" -> open(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            "airplane" -> open(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS))
            "display" -> open(Intent(Settings.ACTION_DISPLAY_SETTINGS))
            "wallpaper" -> open(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Wallpaper"))
            "home" -> open(Intent(Settings.ACTION_HOME_SETTINGS))
            "android" -> open(Intent(Settings.ACTION_SETTINGS))
            "library" -> library()
            "launcher" -> settings()
            "controls" -> controls()
        }
    }

    private fun launch(app: App, v: View) {
        if (app.id.startsWith("folder:")) return openFolder(app.name)
        if (app.id.startsWith("contact:"))
            return open(Intent(Intent.ACTION_DIAL,
                Uri.parse("tel:" + app.id.removePrefix("contact:").replace(" ", ""))))
        if (app.id.startsWith("setting:")) return dispatchSetting(app.id.removePrefix("setting:"))
        val query = search.text.toString().trim()
        if (query.isNotEmpty()) save("searches", (listOf(query) + (read("searches") - query)).take(8))
        save("recent", (listOf(app.id) + (read("recent") - app.id)).take(12))
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName.unflattenFromString(app.id))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        open(i, if (noAnim()) null else ActivityOptions.makeScaleUpAnimation(v, 0, 0, v.width, v.height).toBundle())
    }

    private fun open(i: Intent, options: Bundle? = null) {
        try { startActivity(i, options) } catch (e: Exception) { toast("Can't open this") }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun choose(title: String, items: List<Pair<String, () -> Unit>>) {
        val dialog = dialogBuilder().setTitle(title)
            .setItems(items.map { it.first }.toTypedArray()) { _, n -> items[n].second() }.create()
        dialog.window?.setBackgroundDrawable(panelBg())
        if (!noAnim()) dialog.window?.setWindowAnimations(android.R.style.Animation_Dialog)
        dialog.show()
    }

    private fun menu(app: App) {
        if (app.id.startsWith("folder:")) return openFolder(app.name)
        if (app.id.startsWith("contact:") || app.id.startsWith("setting:")) return launch(app, root)
        val pkg = Uri.parse("package:" + ComponentName.unflattenFromString(app.id)!!.packageName)
        val docked = app.id in read("dock")
        val items = mutableListOf<Pair<String, () -> Unit>>(
            (if (docked) "Remove from dock" else "Add to dock") to {
                if (docked) { save("dock", read("dock") - app.id); render() } else pin(app.id, null)
            }
        )
        if (pages > 1 && search.text.toString().trim().isEmpty() &&
            homeTiles().any { it.id == app.id }) {
            if (page > 0) items.add("Move to previous page" to { moveToPage(app, -1) })
            if (page < pages - 1) items.add("Move to next page" to { moveToPage(app, 1) })
        }
        items.addAll(listOf(
            "Move to folder" to { pickFolder(app.id) },
            "Hide" to { save("hidden", read("hidden") + app.id); render() },
            "App info" to { open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)) },
            "Uninstall" to { open(Intent(Intent.ACTION_DELETE, pkg)) }
        ))
        choose(app.name, items)
    }

    private fun more() {
        fun go(action: String): () -> Unit = { open(Intent(action)) }
        choose("More", listOf(
            "Wi-Fi" to go(Settings.ACTION_WIFI_SETTINGS),
            "Bluetooth" to go(Settings.ACTION_BLUETOOTH_SETTINGS),
            "Airplane mode" to go(Settings.ACTION_AIRPLANE_MODE_SETTINGS),
            "Brightness and rotation" to go(Settings.ACTION_DISPLAY_SETTINGS),
            "Volume" to {
                (getSystemService(AUDIO_SERVICE) as AudioManager)
                    .adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
            },
            "Wallpaper" to { open(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Wallpaper")) },
            "Default home app" to go(Settings.ACTION_HOME_SETTINGS),
            "Android settings" to go(Settings.ACTION_SETTINGS),
            "App Library" to { library() },
            "Add widget" to { addWidget() },
            "Manage widgets" to { manageWidgets() },
            "Launcher settings" to { settings() },
            "Edit home screen" to { editMode(true) },
            "Hidden apps" to { hiddenApps() }
        ))
    }

    private fun hiddenApps() {
        val list = read("hidden").mapNotNull { id -> apps.find { it.id == id } }
        if (list.isEmpty()) return toast("No hidden apps")
        choose("Hidden apps", list.map { a ->
            a.name to { save("hidden", read("hidden") - a.id); render() }
        } + listOf<Pair<String, () -> Unit>>(
            "Unhide all apps" to { save("hidden", emptyList()); render() }
        ))
    }

    private fun folders(): LinkedHashMap<String, List<String>> {
        val json = JSONObject(prefs.getString("folders", "{}")!!)
        val map = LinkedHashMap<String, List<String>>()
        json.keys().forEach { name ->
            val a = json.getJSONArray(name)
            map[name] = (0 until a.length()).map { a.getString(it) }
        }
        return map
    }

    private fun saveFolders(map: Map<String, List<String>>) {
        val json = JSONObject()
        map.filterValues { it.isNotEmpty() }.forEach { (k, v) -> json.put(k, JSONArray(v)) }
        prefs.edit().putString("folders", json.toString()).apply()
        render()
    }

    private fun assign(id: String, folder: String?) {
        val map = folders()
        map.keys.toList().forEach { map[it] = map.getValue(it) - id }
        if (folder != null) map[folder] = (map[folder] ?: emptyList()) + id
        saveFolders(map)
    }

    private fun askName(title: String, done: (String) -> Unit) {
        val input = EditText(this).apply { setSingleLine() }
        val dialog = dialogBuilder().setTitle(title).setView(input)
            .setPositiveButton("OK") { _, _ -> input.text.toString().trim().takeIf { it.isNotEmpty() }?.let(done) }
            .setNegativeButton("Cancel", null).create()
        dialog.window?.setBackgroundDrawable(panelBg())
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.isAllCaps = false
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.isAllCaps = false
    }

    private fun pickFolder(id: String) {
        choose("Move to folder", folders().keys.map { name -> name to { assign(id, name) } } +
            listOf<Pair<String, () -> Unit>>("New folder" to { askName("Folder name") { assign(id, it) } }))
    }

    private fun openFolder(name: String) {
        val members = folders()[name].orEmpty().mapNotNull { id -> apps.find { it.id == id } }
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = panelBg()
            setPadding(dp(20), dp(18), dp(20), dp(14))
        }
        panel.addView(TextView(this).apply {
            text = name; textSize = 20f; setTypeface(typeface, Typeface.BOLD)
            setTextColor(fg()); gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(10))
        })
        if (members.isEmpty()) {
            panel.addView(TextView(this).apply {
                text = "No apps in this folder"; setTextColor(fg()); gravity = Gravity.CENTER
                setPadding(0, dp(12), 0, dp(12))
            })
        } else {
            val rows = (members.size + 3) / 4
            val folderGrid = GridView(this).apply {
                numColumns = 4
                adapter = object : BaseAdapter() {
                    override fun getCount() = members.size
                    override fun getItem(i: Int) = members[i]
                    override fun getItemId(i: Int) = i.toLong()
                    override fun getView(i: Int, v: View?, p: ViewGroup?): View {
                        val app = members[i]
                        return cell(app, false).apply {
                            setOnClickListener { dialog.dismiss(); launch(app, it) }
                        }
                    }
                }
            }
            panel.addView(folderGrid,
                LinearLayout.LayoutParams(-1, minOf(dp(rows * 104), dp(420))))
        }
        val actions = LinearLayout(this).apply { gravity = Gravity.CENTER }
        fun action(label: String, run: () -> Unit) = actions.addView(Button(this).apply {
            text = label; isAllCaps = false; background = pill(); setTextColor(fg())
            setPadding(dp(14), dp(6), dp(14), dp(6))
            setOnClickListener { dialog.dismiss(); run() }
        })
        action("Rename") {
            askName("New name") { new ->
                val map = folders()
                if (new in map) toast("That name is taken")
                else { map[new] = map.remove(name).orEmpty(); saveFolders(map) }
            }
        }
        action("Take out") {
            if (members.isEmpty()) toast("Folder is empty")
            else choose("Take out", members.map { a -> a.name to { assign(a.id, null) } })
        }
        action("Delete") { val map = folders(); map.remove(name); saveFolders(map) }
        panel.addView(actions)
        dialog.setContentView(panel)
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        if (!noAnim()) dialog.window?.setWindowAnimations(android.R.style.Animation_Dialog)
        dialog.show()
        val widthDp = (resources.displayMetrics.widthPixels / resources.displayMetrics.density).toInt()
        dialog.window?.setLayout(dp(minOf(520, (widthDp * 0.85f).toInt())),
            ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun iconFor(id: String): Drawable? {
        if (id.startsWith("contact:") || id.startsWith("setting:")) return glass(14)
        if (!id.startsWith("folder:")) return icons[id]
        val parts = folders()[id.removePrefix("folder:")].orEmpty()
            .mapNotNull { icons[it]?.constantState?.newDrawable() }.take(4)
        val layers = LayerDrawable((listOf<Drawable>(glass(14)) + parts).toTypedArray())
        val size = dp(iconSize())
        val pad = size / 10
        val half = size / 2
        parts.indices.forEach { n ->
            val x = n % 2
            val y = n / 2
            layers.setLayerInset(n + 1, if (x == 0) pad else half, if (y == 0) pad else half,
                if (x == 0) half else pad, if (y == 0) half else pad)
        }
        return layers
    }

    private fun iconSize() = prefs.getInt("icon", 64)

    private fun applySettings() {
        if (onGradient()) {
            root.background = wallpaperDrawable(bg())
        } else {
            val c = if (light()) 255 else 0
            root.setBackgroundColor(Color.argb(prefs.getInt("dim", 24), c, c, c))
        }
        grid.columnWidth = dp(iconSize() + 52)
        val cols = prefs.getInt("cols", 0).coerceIn(0, 12)
        grid.numColumns = if (cols > 0) cols else GridView.AUTO_FIT
        // Refresh glass surfaces and text colors live (theme/glass/perf changes).
        search.background = pill()
        dock.background = dockBg()
        clockCard.background = glass()
        dateCard.background = glass()
        batteryCard.background = glass()
        controlsBtn.background = glass(28)
        doneBtn.background = pill()
        searchPill.background = pill()
        cancelBtn.background = pill()
        weekdayLine.setTextColor(fg())
        dayLine.setTextColor(fg())
        monthLine.setTextColor(fg())
        batteryLine.setTextColor(fg())
        batteryLabel.setTextColor(fg())
        clockCard.invalidate()
        dots.setTextColor(fg())
        search.setTextColor(fg())
        controlsBtn.setTextColor(fg())
        doneBtn.setTextColor(fg())
        searchPill.setTextColor(fg())
        cancelBtn.setTextColor(fg())
        updateDate()
        root.removeView(dockBox)
        root.addView(dockBox, if (prefs.getBoolean("dockTop", false)) 1 else root.childCount, LinearLayout.LayoutParams(-2, -2))
        render()
    }

    private fun setting(key: String, value: Int) { prefs.edit().putInt(key, value).apply(); applySettings() }

    // Icons are masked and cached at load time, so a style change reloads them.
    private fun iconStyle(value: Int) {
        prefs.edit().putInt("iconStyle", value).apply()
        icons.clear()
        applySettings()
        load()
    }

    private fun settings() {
        choose("Launcher settings", listOf(
            "Small icons" to { setting("icon", 48) },
            "Medium icons" to { setting("icon", 60) },
            "Large icons" to { setting("icon", 76) },
            "Show or hide labels" to { prefs.edit().putBoolean("labels", !prefs.getBoolean("labels", true)).apply(); render() },
            "No wallpaper dimming" to { setting("dim", 0) },
            "Light dimming" to { setting("dim", 24) },
            "Strong dimming" to { setting("dim", 128) },
            "Theme: automatic" to { theme(0) },
            "Theme: light" to { theme(1) },
            "Theme: dark" to { theme(2) },
            "Next accent color" to { prefs.edit().putInt("accent", (prefs.getInt("accent", 0) + 1) % 4).apply(); recreate() },
            "Small dock" to { setting("dockIcon", 48) },
            "Medium dock" to { setting("dockIcon", 60) },
            "Large dock" to { setting("dockIcon", 76) },
            "Move dock to top or bottom" to { flip("dockTop", false) },
            "Show or hide dock labels" to { flip("dockLabels", false) },
            "Grid: automatic columns" to { setting("cols", 0) },
            "Grid: 4 columns" to { setting("cols", 4) },
            "Grid: 5 columns" to { setting("cols", 5) },
            "Grid: 6 columns" to { setting("cols", 6) },
            "Grid: 7 columns" to { setting("cols", 7) },
            "Grid: 8 columns" to { setting("cols", 8) },
            "Glass: low" to { setting("glass", 0) },
            "Glass: medium" to { setting("glass", 1) },
            "Glass: high" to { setting("glass", 2) },
            "Wallpaper: Teal" to { setting("bg", 0) },
            "Wallpaper: Aurora" to { setting("bg", 2) },
            "Wallpaper: Sunset" to { setting("bg", 3) },
            "Wallpaper: Nebula" to { setting("bg", 4) },
            "Wallpaper: Graphite" to { setting("bg", 5) },
            "Wallpaper: Pastel" to { setting("bg", 6) },
            "Wallpaper: System wallpaper" to { setting("bg", 1) },
            "Apply as system wallpaper" to { applySystemWallpaper() },
            "Icons: color" to { iconStyle(0) },
            "Icons: glass" to { iconStyle(1) },
            "Icons: clear" to { iconStyle(2) },
            "Animation speed: fast" to { setting("anim", 0) },
            "Animation speed: normal" to { setting("anim", 1) },
            "Animation speed: slow" to { setting("anim", 2) },
            "Page transition: slide" to { setting("trans", 0) },
            "Page transition: fade" to { setting("trans", 1) },
            "Page transition: none" to { setting("trans", 2) },
            "Reduced motion on or off" to { flip("still", false) },
            "Performance: balanced" to { setting("perf", 0) },
            "Performance: battery (no page/open animation, low glass)" to { setting("perf", 1) },
            "Performance: memory (clear icon cache, no dock magnification)" to { setting("perf", 2) },
            "Dock magnification on or off" to { flip("dockMag", true) },
            "Recent apps in dock on or off" to { flip("dockRecent", false) },
            "Page indicators on or off" to { flip("dots", true) },
            ("Contacts in search: " + if (prefs.getBoolean("contacts", false)) "on" else "off") to { toggleContacts() },
            "Choose wallpaper" to { open(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Wallpaper")) },
            "Edit home screen" to { editMode(true) },
            "Export backup" to { document(Intent.ACTION_CREATE_DOCUMENT, 3) },
            "Import backup" to { document(Intent.ACTION_OPEN_DOCUMENT, 4) },
            "Reset app order, dock and folders" to {
                prefs.edit().remove("order").remove("dock").remove("folders").remove("hidden").apply(); render()
            },
            "Reset all launcher settings" to { resetAll() }
        ))
    }

    private fun toggleContacts() {
        if (prefs.getBoolean("contacts", false)) {
            prefs.edit().putBoolean("contacts", false).apply(); render()
        } else if (checkSelfPermission(android.Manifest.permission.READ_CONTACTS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED) {
            prefs.edit().putBoolean("contacts", true).apply(); render()
        } else {
            requestPermissions(arrayOf(android.Manifest.permission.READ_CONTACTS), 5)
        }
    }

    private fun resetAll() {
        val dialog = dialogBuilder()
            .setTitle("Reset all launcher settings?")
            .setMessage("Layout, dock, folders, widgets and every setting go back to defaults.")
            .setPositiveButton("Reset") { _, _ ->
                read("widgets").forEach { entry ->
                    entry.substringBefore(":").toIntOrNull()?.let { host.deleteAppWidgetId(it) }
                }
                prefs.edit().clear().apply()
                recreate()
            }
            .setNegativeButton("Cancel", null)
            .create()
        dialog.window?.setBackgroundDrawable(panelBg())
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.isAllCaps = false
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.isAllCaps = false
    }

    private fun addWidget() {
        val id = host.allocateAppWidgetId()
        prefs.edit().putInt("pending", id).apply()
        try {
            startActivityForResult(Intent(AppWidgetManager.ACTION_APPWIDGET_PICK)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id), 1)
        } catch (e: Exception) { host.deleteAppWidgetId(id); toast("No widget picker on this device") }
    }

    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        super.onActivityResult(request, result, data)
        if (request == 3 || request == 4) {
            val uri = data?.data
            if (result == RESULT_OK && uri != null) backup(uri, request == 3)
            return
        }
        val id = prefs.getInt("pending", -1)
        if (id == -1 || (request != 1 && request != 2)) return
        if (result != RESULT_OK) return host.deleteAppWidgetId(id)
        val info = widgets.getAppWidgetInfo(id) ?: return host.deleteAppWidgetId(id)
        if (request == 1 && info.configure != null) {
            try { host.startAppWidgetConfigureActivityForResult(this, id, 0, 2, null) }
            catch (e: Exception) { host.deleteAppWidgetId(id); toast("Can't set up this widget") }
            return
        }
        saveWidgets(read("widgets") + "$id:280:160")
    }

    private fun saveWidgets(list: List<String>) { save("widgets", list); showWidgets() }

    // "id:width:height", or null if the saved entry is malformed.
    private fun parseWidget(entry: String): Triple<Int, Int, Int>? {
        val parts = entry.split(":")
        if (parts.size != 3) return null
        val id = parts[0].toIntOrNull() ?: return null
        val w = parts[1].toIntOrNull() ?: return null
        val h = parts[2].toIntOrNull() ?: return null
        return Triple(id, w, h)
    }

    private fun showWidgets() {
        widgetRow.removeAllViews()
        read("widgets").forEach { entry ->
            val (id, w, h) = parseWidget(entry) ?: return@forEach
            val info = widgets.getAppWidgetInfo(id) ?: return@forEach
            val view = host.createView(applicationContext, id, info)
            view.updateAppWidgetSize(null, w, h, w, h)
            widgetRow.addView(view, LinearLayout.LayoutParams(dp(w), dp(h)))
        }
    }

    private fun manageWidgets() {
        val list = read("widgets")
        choose("Widgets", list.mapIndexed { n, entry ->
            val id = entry.substringBefore(":").toIntOrNull()
            val label = id?.let { widgets.getAppWidgetInfo(it)?.loadLabel(packageManager) }
                ?: "Unavailable widget"
            "${n + 1}. $label" to { editWidget(n) }
        })
    }

    private fun editWidget(n: Int) {
        val list = read("widgets").toMutableList()
        if (n !in list.indices) return
        val parsed = parseWidget(list[n])
        if (parsed == null) {
            list.removeAt(n); saveWidgets(list); toast("Removed a broken widget entry"); return
        }
        val (id, w, h) = parsed
        fun size(nw: Int, nh: Int): () -> Unit = {
            list[n] = "$id:${nw.coerceIn(120, 720)}:${nh.coerceIn(80, 400)}"; saveWidgets(list)
        }
        choose("Edit widget", listOf(
            "Wider" to size(w + 80, h),
            "Narrower" to size(w - 80, h),
            "Taller" to size(w, h + 40),
            "Shorter" to size(w, h - 40),
            "Move left" to { if (n > 0) { list.add(n - 1, list.removeAt(n)); saveWidgets(list) } },
            "Remove" to { host.deleteAppWidgetId(id); list.removeAt(n); saveWidgets(list) }
        ))
    }

    private fun theme(value: Int) { prefs.edit().putInt("theme", value).apply(); recreate() }

    private fun document(action: String, request: Int) {
        val intent = Intent(action).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
            .putExtra(Intent.EXTRA_TITLE, "nj-launcher-backup.json")
        try { startActivityForResult(intent, request) } catch (e: Exception) { toast("No file picker found") }
    }

    private fun backup(uri: Uri, export: Boolean) {
        val texts = listOf("order", "dock", "hidden", "folders")
        val numbers = listOf("icon", "dim", "theme", "accent", "dockIcon",
            "cols", "glass", "anim", "trans", "perf", "bg", "iconStyle")
        val flags = listOf("labels", "dockTop", "dockLabels", "still",
            "contacts", "dockMag", "dockRecent", "dots", "seeded")
        try {
            if (export) {
                val json = JSONObject()
                (texts + numbers + flags).forEach { key -> prefs.all[key]?.let { json.put(key, it) } }
                contentResolver.openOutputStream(uri, "wt")!!.use { it.write(json.toString().toByteArray()) }
                toast("Backup saved")
            } else {
                val json = JSONObject(contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() })
                require(json.length() > 0 && json.keys().asSequence().all { it in texts || it in numbers || it in flags })
                if (json.has("folders")) JSONObject(json.getString("folders"))
                val edit = prefs.edit()
                texts.forEach { if (json.has(it)) edit.putString(it, json.getString(it)) }
                numbers.forEach { if (json.has(it)) edit.putInt(it, json.getInt(it)) }
                flags.forEach { if (json.has(it)) edit.putBoolean(it, json.getBoolean(it)) }
                edit.apply()
                recreate()
            }
        } catch (e: Exception) { toast("Backup failed: not a valid file or no access") }
    }

    private fun library() {
        val hidden = read("hidden").toSet()
        val visible = apps.filter { it.id !in hidden }
        fun info(app: App) = try {
            packageManager.getPackageInfo(ComponentName.unflattenFromString(app.id)!!.packageName, 0)
        } catch (e: Exception) { null }
        fun show(title: String, list: List<App>): () -> Unit = {
            if (list.isEmpty()) toast("Nothing here yet")
            else choose(title, list.map { a -> a.name to { launch(a, root) } })
        }
        val groups = visible.groupBy { app ->
            when (info(app)?.applicationInfo?.category) {
                0 -> "Games"
                1, 2, 3 -> "Media"
                4 -> "Social"
                5 -> "News"
                6 -> "Maps"
                7 -> "Productivity"
                else -> "Other"
            }
        }
        choose("App Library", listOf(
            "All apps A to Z" to show("All apps", visible),
            "Recently installed" to show("Recently installed",
                visible.sortedByDescending { info(it)?.firstInstallTime ?: 0L }.take(12)),
            "Recently opened here" to show("Recently opened",
                read("recent").mapNotNull { id -> visible.find { it.id == id } }),
            "Recent searches" to {
                val past = read("searches")
                if (past.isEmpty()) toast("No recent searches")
                else choose("Recent searches", past.map { q -> q to { showSearch(); search.setText(q) } } +
                    listOf<Pair<String, () -> Unit>>("Clear search history" to { save("searches", emptyList()) }))
            }
        ) + groups.toSortedMap().map { (name, list) -> "$name (${list.size})" to show(name, list) })
    }

    private fun dockSize() = prefs.getInt("dockIcon", 60)

    private fun flip(key: String, default: Boolean) {
        prefs.edit().putBoolean(key, !prefs.getBoolean(key, default)).apply(); applySettings()
    }

    private fun slider(max: Int, value: Int, changed: (Int) -> Unit) = SeekBar(this).apply {
        this.max = max
        progress = value
        setPadding(dp(16), dp(8), dp(16), dp(16))
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, p: Int, fromUser: Boolean) { if (fromUser) changed(p) }
            override fun onStartTrackingTouch(bar: SeekBar) {}
            override fun onStopTrackingTouch(bar: SeekBar) {}
        })
    }

    private fun controls() {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
            background = GradientDrawable().apply {
                setColor(0xE6202434.toInt()); cornerRadius = dp(28).toFloat(); setStroke(dp(1), 0x66FFFFFF)
            }
        }
        fun label(t: String) = panel.addView(TextView(this).apply { text = t; setTextColor(Color.WHITE) })
        fun button(t: String, action: () -> Unit) = panel.addView(Button(this).apply {
            text = t; isAllCaps = false; setOnClickListener { dialog.dismiss(); action() }
        })
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager
        label("Media volume")
        panel.addView(slider(audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC), audio.getStreamVolume(AudioManager.STREAM_MUSIC)) {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, it, 0)
        })
        if (Settings.System.canWrite(this)) {
            label("Brightness")
            panel.addView(slider(254, Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) - 1) {
                Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, it + 1)
            })
            val auto = Settings.System.getInt(contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
            button(if (auto) "Lock screen rotation" else "Turn on auto-rotate") {
                Settings.System.putInt(contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (auto) 0 else 1)
            }
        } else button("Allow brightness and rotation control") {
            open(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
        }
        listOf("Wi-Fi settings" to Settings.ACTION_WIFI_SETTINGS,
            "Bluetooth settings" to Settings.ACTION_BLUETOOTH_SETTINGS,
            "Airplane mode settings" to Settings.ACTION_AIRPLANE_MODE_SETTINGS,
            "System display and dark mode" to Settings.ACTION_DISPLAY_SETTINGS
        ).forEach { (name, action) -> button(name) { open(Intent(action)) } }
        button("Launcher light or dark") { theme(if (light()) 2 else 1) }
        button("Android settings") { open(Intent(Settings.ACTION_SETTINGS)) }
        button("Edit home screen") { editMode(true) }
        button("Library, widgets and more") { more() }
        dialog.setContentView(ScrollView(this).apply { addView(panel) })
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setGravity(Gravity.TOP or Gravity.END)
        }
        dialog.show()
        dialog.window?.setLayout(dp(360), ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    // Analog clock widget card, drawn by hand (no assets). Redraws every
    // 30 seconds while attached; second hand is minute-accurate enough.
    private inner class AnalogClockView : View(this@MainActivity) {
        private val tick = object : Runnable {
            override fun run() {
                invalidate()
                postDelayed(this, 30_000)
            }
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            postDelayed(tick, 30_000)
        }

        override fun onDetachedFromWindow() {
            removeCallbacks(tick)
            super.onDetachedFromWindow()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val radius = minOf(width, height) / 2f - dp(14)
            val face = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = dp(2).toFloat()
                color = fg()
                alpha = 160
            }
            canvas.drawCircle(cx, cy, radius, face)
            val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = fg(); strokeWidth = dp(2).toFloat(); strokeCap = Paint.Cap.ROUND
            }
            for (i in 0 until 12) {
                val angle = Math.toRadians(i * 30.0 - 90)
                val inner = radius - dp(if (i % 3 == 0) 10 else 6)
                canvas.drawLine(
                    cx + (inner * cos(angle)).toFloat(), cy + (inner * sin(angle)).toFloat(),
                    cx + (radius - dp(2)) * cos(angle).toFloat(),
                    cy + (radius - dp(2)) * sin(angle).toFloat(), tickPaint
                )
            }
            val now = Calendar.getInstance()
            val minute = now.get(Calendar.MINUTE) + now.get(Calendar.SECOND) / 60f
            val hour = now.get(Calendar.HOUR) % 12 + minute / 60f
            fun hand(angleDeg: Double, length: Float, widthDp: Int, color: Int) {
                val angle = Math.toRadians(angleDeg - 90)
                canvas.drawLine(cx, cy,
                    cx + (length * cos(angle)).toFloat(),
                    cy + (length * sin(angle)).toFloat(),
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.color = color
                        strokeWidth = dp(widthDp).toFloat()
                        strokeCap = Paint.Cap.ROUND
                    })
            }
            hand(hour * 30.0, radius * 0.55f, 5, fg())
            hand(minute * 6.0, radius * 0.8f, 3, fg())
            hand(now.get(Calendar.SECOND) * 6.0, radius * 0.85f, 1, 0xFFFF9500.toInt())
            canvas.drawCircle(cx, cy, dp(3).toFloat(),
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fg() })
        }
    }
}
