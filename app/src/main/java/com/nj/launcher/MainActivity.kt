package com.nj.launcher

import android.app.*
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.graphics.drawable.LayerDrawable
import org.json.JSONArray
import org.json.JSONObject
import android.content.*
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.*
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
                grid.translationX = if (vx < 0) dp(80).toFloat() else -dp(80).toFloat()
                grid.animate().translationX(0f).setDuration(180).start()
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

    private fun fg() = if (light()) Color.BLACK else Color.WHITE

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

    private fun glass() = GradientDrawable().apply {
        setColor(if (light()) 0x99FFFFFF.toInt() else 0x40FFFFFF); cornerRadius = dp(28).toFloat(); setStroke(dp(1), accents[prefs.getInt("accent", 0).coerceIn(0, 3)])
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            fitsSystemWindows = true
            setPadding(dp(16), dp(8), dp(16), dp(12))
        }
        root.addView(TextClock(this).apply { textSize = 32f; setTextColor(fg()); gravity = Gravity.CENTER })

        search = EditText(this).apply {
            hint = "Search apps"; setSingleLine(); background = glass()
            setTextColor(fg()); setHintTextColor(Color.LTGRAY)
            setPadding(dp(20), dp(10), dp(20), dp(10))
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { page = 0; render() }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        val top = LinearLayout(this)
        top.addView(search, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(Button(this).apply { text = "Controls"; background = glass(); setTextColor(fg()); setOnClickListener { controls() } })
        root.addView(top, LinearLayout.LayoutParams(-1, -2))

        widgetRow = LinearLayout(this)
        root.addView(HorizontalScrollView(this).apply { addView(widgetRow) }, LinearLayout.LayoutParams(-1, -2))

        grid = GridView(this).apply {
            numColumns = GridView.AUTO_FIT; verticalSpacing = dp(8)
            adapter = this@MainActivity.adapter
        }
        root.addView(grid, LinearLayout.LayoutParams(-1, 0, 1f))

        dots = TextView(this).apply { gravity = Gravity.CENTER; setTextColor(fg()) }
        root.addView(dots, LinearLayout.LayoutParams(-1, -2))
        grid.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) grid.post { render() }
        }

        dock = LinearLayout(this).apply {
            background = glass(); gravity = Gravity.CENTER
            minimumHeight = dp(88); minimumWidth = dp(240)
            setPadding(dp(12), 0, dp(12), 0)
            setOnDragListener { _, e ->
                if (e.action == DragEvent.ACTION_DROP) pin(e.localState as String, null)
                true
            }
        }
        root.addView(HorizontalScrollView(this).apply { addView(dock) }, LinearLayout.LayoutParams(-2, -2))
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

    override fun onStart() { super.onStart(); host.startListening() }
    override fun onStop() { host.stopListening(); super.onStop() }

    override fun onDestroy() { unregisterReceiver(packages); super.onDestroy() }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); page = 0; search.text.clear(); render() }
    override fun onBackPressed() { search.text.clear() }

    private fun load() {
        val known = HashSet(icons.keys)
        Thread {
            val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val fresh = HashMap<String, Drawable>()
            val list = packageManager.queryIntentActivities(query, 0)
                .filter { it.activityInfo.packageName != packageName }
                .map {
                    val id = ComponentName(it.activityInfo.packageName, it.activityInfo.name).flattenToString()
                    if (id !in known) fresh[id] = it.loadIcon(packageManager)
                    App(id, it.loadLabel(packageManager).toString())
                }.sortedBy { it.name.lowercase() }
            runOnUiThread { icons.putAll(fresh); apps = list; render() }
        }.start()
    }

    private fun read(key: String) = prefs.getString(key, "")!!.split("\n").filter { it.isNotEmpty() }
    private fun save(key: String, list: Collection<String>) = prefs.edit().putString(key, list.joinToString("\n")).apply()

    private fun ordered(list: List<App> = apps + folders().keys.map { App("folder:$it", it) }): List<App> {
        val order = read("order").withIndex().associate { it.value to it.index }
        return list.sortedBy { order[it.id] ?: Int.MAX_VALUE }
    }

    private fun render() {
        val hidden = read("hidden").toSet()
        val q = search.text.toString().trim()
        val folders = folders()
        val inFolder = folders.values.flatten().toSet()
        val tiles = folders.keys.map { App("folder:$it", it) }
        val all = if (q.isEmpty()) ordered(tiles + apps.filter { it.id !in inFolder && it.id !in hidden })
            else apps.sortedBy { it.name.lowercase() }.filter { it.id !in hidden && it.name.contains(q, ignoreCase = true) }
        val columns = maxOf(1, grid.width / dp(iconSize() + 52))
        val rows = maxOf(1, grid.height / dp(iconSize() + 52))
        val perPage = if (grid.height == 0) maxOf(1, all.size) else columns * rows
        pages = maxOf(1, (all.size + perPage - 1) / perPage)
        page = page.coerceIn(0, pages - 1)
        shown = all.drop(page * perPage).take(perPage)
        dots.text = if (pages < 2) "" else (0 until pages).joinToString(" ") { if (it == page) "●" else "○" }
        adapter.notifyDataSetChanged()
        dock.removeAllViews()
        read("dock").filter { it !in hidden }.forEach { id ->
            apps.find { it.id == id }?.let { dock.addView(cell(it, true), LinearLayout.LayoutParams(dp(iconSize() + 32), -2)) }
        }
    }

    private fun cell(app: App, inDock: Boolean): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
        setPadding(dp(8), dp(10), dp(8), dp(10))
        contentDescription = app.name
        addView(ImageView(context).apply { setImageDrawable(iconFor(app.id)) }, LinearLayout.LayoutParams(dp(iconSize()), dp(iconSize())))
        if (!inDock && prefs.getBoolean("labels", true)) addView(TextView(context).apply {
            text = app.name; setSingleLine(); gravity = Gravity.CENTER
            setTextColor(fg()); setShadowLayer(4f, 0f, 1f, if (light()) Color.WHITE else Color.BLACK)
        })
        setOnClickListener { launch(app, it) }
        setOnLongClickListener { it.startDragAndDrop(null, View.DragShadowBuilder(it), app.id, 0) }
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
        val list = ordered().map { it.id }.toMutableList()
        val target = list.indexOf(to)
        if (target < 0 || !list.remove(from)) return
        list.add(target, from)
        save("order", list); render()
    }

    private fun pin(id: String, before: String?) {
        if (id.startsWith("folder:")) return toast("Folders stay on the home screen")
        val list = read("dock").filter { d -> apps.any { it.id == d } }.toMutableList()
        val target = before?.let { list.indexOf(it) } ?: -1
        if (id !in list && list.size >= 8) return toast("Dock is full")
        list.remove(id)
        if (target < 0) list.add(id) else list.add(minOf(target, list.size), id)
        save("dock", list); render()
    }

    private fun launch(app: App, v: View) {
        if (app.id.startsWith("folder:")) return openFolder(app.name)
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName.unflattenFromString(app.id))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        open(i, ActivityOptions.makeScaleUpAnimation(v, 0, 0, v.width, v.height).toBundle())
    }

    private fun open(i: Intent, options: Bundle? = null) {
        try { startActivity(i, options) } catch (e: Exception) { toast("Can't open this") }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun choose(title: String, items: List<Pair<String, () -> Unit>>) {
        AlertDialog.Builder(this).setTitle(title)
            .setItems(items.map { it.first }.toTypedArray()) { _, n -> items[n].second() }.show()
    }

    private fun menu(app: App) {
        if (app.id.startsWith("folder:")) return openFolder(app.name)
        val pkg = Uri.parse("package:" + ComponentName.unflattenFromString(app.id)!!.packageName)
        val docked = app.id in read("dock")
        choose(app.name, listOf(
            (if (docked) "Remove from dock" else "Add to dock") to {
                if (docked) { save("dock", read("dock") - app.id); render() } else pin(app.id, null)
            },
            "Move to folder" to { pickFolder(app.id) },
            "Hide" to { save("hidden", read("hidden") + app.id); render() },
            "App info" to { open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)) },
            "Uninstall" to { open(Intent(Intent.ACTION_DELETE, pkg)) }
        ))
    }

    private fun controls() {
        fun go(action: String): () -> Unit = { open(Intent(action)) }
        choose("Controls", listOf(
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
            "Add widget" to { addWidget() },
            "Manage widgets" to { manageWidgets() },
            "Launcher settings" to { settings() },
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
        AlertDialog.Builder(this).setTitle(title).setView(input)
            .setPositiveButton("OK") { _, _ -> input.text.toString().trim().takeIf { it.isNotEmpty() }?.let(done) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun pickFolder(id: String) {
        choose("Move to folder", folders().keys.map { name -> name to { assign(id, name) } } +
            listOf<Pair<String, () -> Unit>>("New folder" to { askName("Folder name") { assign(id, it) } }))
    }

    private fun openFolder(name: String) {
        val members = folders()[name].orEmpty().mapNotNull { id -> apps.find { it.id == id } }
        val open = members.map { a -> a.name to { launch(a, root) } }
        choose(name, open + listOf<Pair<String, () -> Unit>>(
            "Take an app out" to { choose("Take out", members.map { a -> a.name to { assign(a.id, null) } }) },
            "Rename folder" to { askName("New name") { new ->
                val map = folders()
                if (new in map) toast("That name is taken") else { map[new] = map.remove(name).orEmpty(); saveFolders(map) }
            } },
            "Delete folder" to { val map = folders(); map.remove(name); saveFolders(map) }
        ))
    }

    private fun iconFor(id: String): Drawable? {
        if (!id.startsWith("folder:")) return icons[id]
        val parts = folders()[id.removePrefix("folder:")].orEmpty()
            .mapNotNull { icons[it]?.constantState?.newDrawable() }.take(4)
        val layers = LayerDrawable((listOf<Drawable>(glass()) + parts).toTypedArray())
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

    private fun iconSize() = prefs.getInt("icon", 60)

    private fun applySettings() {
        val c = if (light()) 255 else 0
        root.setBackgroundColor(Color.argb(prefs.getInt("dim", 50), c, c, c))
        grid.columnWidth = dp(iconSize() + 52)
        render()
    }

    private fun setting(key: String, value: Int) { prefs.edit().putInt(key, value).apply(); applySettings() }

    private fun settings() {
        choose("Launcher settings", listOf(
            "Small icons" to { setting("icon", 48) },
            "Medium icons" to { setting("icon", 60) },
            "Large icons" to { setting("icon", 76) },
            "Show or hide labels" to { prefs.edit().putBoolean("labels", !prefs.getBoolean("labels", true)).apply(); render() },
            "No wallpaper dimming" to { setting("dim", 0) },
            "Light dimming" to { setting("dim", 50) },
            "Strong dimming" to { setting("dim", 128) },
            "Theme: automatic" to { theme(0) },
            "Theme: light" to { theme(1) },
            "Theme: dark" to { theme(2) },
            "Next accent color" to { prefs.edit().putInt("accent", (prefs.getInt("accent", 0) + 1) % 4).apply(); recreate() },
            "Export backup" to { document(Intent.ACTION_CREATE_DOCUMENT, 3) },
            "Import backup" to { document(Intent.ACTION_OPEN_DOCUMENT, 4) },
            "Reset app order, dock and folders" to {
                prefs.edit().remove("order").remove("dock").remove("folders").remove("hidden").apply(); render()
            }
        ))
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

    private fun showWidgets() {
        widgetRow.removeAllViews()
        read("widgets").forEach { entry ->
            val (id, w, h) = entry.split(":").map { it.toInt() }
            val info = widgets.getAppWidgetInfo(id) ?: return@forEach
            val view = host.createView(applicationContext, id, info)
            view.updateAppWidgetSize(null, w, h, w, h)
            widgetRow.addView(view, LinearLayout.LayoutParams(dp(w), dp(h)))
        }
    }

    private fun manageWidgets() {
        val list = read("widgets")
        choose("Widgets", list.mapIndexed { n, entry ->
            val id = entry.substringBefore(":").toInt()
            val label = widgets.getAppWidgetInfo(id)?.loadLabel(packageManager) ?: "Unavailable widget"
            "${n + 1}. $label" to { editWidget(n) }
        })
    }

    private fun editWidget(n: Int) {
        val list = read("widgets").toMutableList()
        val (id, w, h) = list[n].split(":").map { it.toInt() }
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
        val numbers = listOf("icon", "dim", "theme", "accent")
        try {
            if (export) {
                val json = JSONObject()
                (texts + numbers + "labels").forEach { key -> prefs.all[key]?.let { json.put(key, it) } }
                contentResolver.openOutputStream(uri, "wt")!!.use { it.write(json.toString().toByteArray()) }
                toast("Backup saved")
            } else {
                val json = JSONObject(contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() })
                require(json.length() > 0 && json.keys().asSequence().all { it in texts || it in numbers || it == "labels" })
                if (json.has("folders")) JSONObject(json.getString("folders"))
                val edit = prefs.edit()
                texts.forEach { if (json.has(it)) edit.putString(it, json.getString(it)) }
                numbers.forEach { if (json.has(it)) edit.putInt(it, json.getInt(it)) }
                if (json.has("labels")) edit.putBoolean("labels", json.getBoolean("labels"))
                edit.apply()
                recreate()
            }
        } catch (e: Exception) { toast("Backup failed: not a valid file or no access") }
    }
}
