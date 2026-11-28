package com.gbox.desk

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject

private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
private const val DESKTOP_W = 1280 // ширина "монитора" в CSS-пикселях, можно менять
private const val ACCENT = 0xFF3D8BFF.toInt()
private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

class MainActivity : Activity() {

    private lateinit var iconGrid: GridLayout
    private lateinit var winLayer: FrameLayout
    private lateinit var taskItems: LinearLayout
    private lateinit var prefs: android.content.SharedPreferences
    private val wins = mutableListOf<Win>()
    private val sites = mutableListOf<Pair<String, String>>()

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun round(fill: Int, r: Int, strokeW: Int = 0, strokeC: Int = 0) = GradientDrawable().apply {
        setColor(fill); cornerRadius = dp(r).toFloat()
        if (strokeW > 0) setStroke(dp(strokeW), strokeC)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = 0xFF070D1C.toInt()
        prefs = getSharedPreferences("gbox", 0)
        loadSites()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF000000.toInt(), 0xFF040B1E.toInt(), 0xFF0B2B6B.toInt())
            )
        }
        val stage = FrameLayout(this)
        root.addView(stage, LinearLayout.LayoutParams(MATCH, 0, 1f))

        val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER }
        iconGrid = GridLayout(this).apply { columnCount = 4; setPadding(dp(6), dp(20), dp(6), dp(16)) }
        scroll.addView(iconGrid)
        stage.addView(scroll, MATCH, MATCH)

        winLayer = FrameLayout(this)
        stage.addView(winLayer, MATCH, MATCH)

        root.addView(buildTaskbar(), LinearLayout.LayoutParams(MATCH, WRAP))
        setContentView(root)
        renderIcons()
    }

    // ---------- данные ----------
    private fun loadSites() {
        sites.clear()
        val s = prefs.getString("sites", null)
        if (s == null) {
            sites += listOf(
                "Gemini" to "https://gemini.google.com",
                "ChatGPT" to "https://chatgpt.com",
                "Claude" to "https://claude.ai",
                "Google" to "https://www.google.com",
                "YouTube" to "https://www.youtube.com",
                "Wikipedia" to "https://ru.wikipedia.org",
                "GitHub" to "https://github.com",
                "Telegram" to "https://web.telegram.org"
            )
        } else {
            val a = JSONArray(s)
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i); sites += o.getString("n") to o.getString("u")
            }
        }
    }

    private fun saveSites() {
        val a = JSONArray()
        sites.forEach { a.put(JSONObject().put("n", it.first).put("u", it.second)) }
        prefs.edit().putString("sites", a.toString()).apply()
    }

    // ---------- рабочий стол ----------
    private val palette = listOf(
        0xFF3D8BFF to 0xFF1740A8, 0xFF2AA5FF to 0xFF0B4F9C, 0xFF5B6CFF to 0xFF241C8F,
        0xFF22C3E6 to 0xFF0A5E86, 0xFF1E6BFF to 0xFF0A2A7A
    )

    private fun renderIcons() {
        iconGrid.removeAllViews()
        val cellW = resources.displayMetrics.widthPixels / 4 - dp(3)
        sites.forEach { iconGrid.addView(makeIcon(it.first, it.second, cellW, false)) }
        iconGrid.addView(makeIcon("Добавить", "", cellW, true))
    }

    private fun makeIcon(name: String, url: String, cellW: Int, add: Boolean): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(8), 0, dp(8))
        }
        val (c1, c2) = palette[Math.abs(name.hashCode()) % palette.size]
        val tile = TextView(this).apply {
            text = if (add) "+" else name.take(1).uppercase()
            textSize = 24f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            background = if (add) round(0x22FFFFFF, 16, 1, 0x553D8BFF) else GradientDrawable(
                GradientDrawable.Orientation.TL_BR, intArrayOf(c1.toInt(), c2.toInt())
            ).apply { cornerRadius = dp(16).toFloat(); setStroke(dp(1), 0x33FFFFFF) }
            elevation = dp(4).toFloat()
        }
        col.addView(tile, LinearLayout.LayoutParams(dp(58), dp(58)))
        col.addView(TextView(this).apply {
            text = name; textSize = 11f; setTextColor(0xFFCBD8F0.toInt()); maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END; gravity = Gravity.CENTER; setPadding(dp(2), dp(6), dp(2), 0)
        }, LinearLayout.LayoutParams(cellW, WRAP))
        col.layoutParams = GridLayout.LayoutParams().apply { width = cellW }
        col.setOnClickListener {
            tile.animate().scaleX(0.88f).scaleY(0.88f).setDuration(70).withEndAction {
                tile.animate().scaleX(1f).scaleY(1f).setDuration(90).start()
            }.start()
            if (add) askSite(true) else openSite(name, url)
        }
        if (!add) col.setOnLongClickListener {
            AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(name).setMessage("Удалить с рабочего стола?")
                .setPositiveButton("Удалить") { _, _ ->
                    sites.removeAll { it.first == name && it.second == url }; saveSites(); renderIcons()
                }.setNegativeButton("Отмена", null).show()
            true
        }
        return col
    }

    private fun normalize(u: String): String {
        val t = u.trim()
        return if (t.startsWith("http://") || t.startsWith("https://")) t else "https://$t"
    }

    private fun askSite(save: Boolean) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        val nameEt = EditText(this).apply { hint = "Название"; setSingleLine() }
        val urlEt = EditText(this).apply {
            hint = "Адрес, например example.com"; setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        }
        if (save) box.addView(nameEt)
        box.addView(urlEt)
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(if (save) "Добавить сайт" else "Открыть адрес").setView(box)
            .setPositiveButton(if (save) "Добавить" else "Открыть") { _, _ ->
                if (urlEt.text.isBlank()) return@setPositiveButton
                val url = normalize(urlEt.text.toString())
                val host = android.net.Uri.parse(url).host?.removePrefix("www.") ?: url
                val name = nameEt.text.toString().ifBlank { host }
                if (save) { sites += name to url; saveSites(); renderIcons() }
                openSite(name, url)
            }.setNegativeButton("Отмена", null).show()
    }

    // ---------- панель задач ----------
    private fun buildTaskbar(): View {
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        wrap.addView(View(this).apply { setBackgroundColor(0x553D8BFF) }, LinearLayout.LayoutParams(MATCH, dp(1)))
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(6), dp(14), dp(6)); setBackgroundColor(0xFF070D1C.toInt())
        }
        val start = TextView(this).apply {
            text = "G"; textSize = 18f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(ACCENT, 0xFF1740A8.toInt()))
                .apply { cornerRadius = dp(12).toFloat() }
            setOnClickListener { showMenu() }
        }
        bar.addView(start, LinearLayout.LayoutParams(dp(42), dp(42)))
        val hs = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        taskItems = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        hs.addView(taskItems)
        bar.addView(hs, LinearLayout.LayoutParams(0, WRAP, 1f).apply { leftMargin = dp(10) })
        bar.addView(TextClock(this).apply {
            format24Hour = "HH:mm"; format12Hour = "HH:mm"; textSize = 14f; setTextColor(0xFFCBD8F0.toInt())
        })
        wrap.addView(bar, LinearLayout.LayoutParams(MATCH, WRAP))
        return wrap
    }

    private fun showMenu() {
        val items = arrayOf("Открыть адрес", "Добавить сайт на рабочий стол", "Свернуть все", "Закрыть все")
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setItems(items) { _, i ->
                when (i) {
                    0 -> askSite(false)
                    1 -> askSite(true)
                    2 -> wins.filter { !it.minimized }.forEach { it.minimize() }
                    3 -> wins.toList().forEach { it.close() }
                }
            }.show()
    }

    private fun refreshTasks() {
        taskItems.removeAllViews()
        val top = wins.lastOrNull { !it.minimized }
        wins.forEach { w ->
            val active = w === top
            val chip = TextView(this).apply {
                text = w.name.take(1).uppercase(); textSize = 15f; typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE); gravity = Gravity.CENTER; alpha = if (w.minimized) 0.5f else 1f
                background = round(if (active) 0xFF16305F.toInt() else 0xFF0E1A33.toInt(), 10, 1,
                    if (active) ACCENT else 0x22FFFFFF)
                setOnClickListener { toggle(w) }
            }
            taskItems.addView(chip, LinearLayout.LayoutParams(dp(42), dp(42)).apply { rightMargin = dp(6) })
        }
    }

    private fun toggle(w: Win) {
        if (w.minimized) w.show()
        else if (wins.lastOrNull { !it.minimized } === w) w.minimize()
        else focus(w)
    }

    private fun focus(w: Win) {
        wins.remove(w); wins.add(w); w.root.bringToFront(); refreshTasks()
    }

    private fun openSite(name: String, url: String) {
        val ex = wins.find { it.url == url }
        if (ex != null) { if (ex.minimized) ex.show() else focus(ex); return }
        Win(name, url)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val t = wins.lastOrNull { !it.minimized }
        if (t != null) { if (t.web.canGoBack()) t.web.goBack() else t.minimize() }
        else @Suppress("DEPRECATION") super.onBackPressed()
    }

    override fun onPause() { super.onPause(); CookieManager.getInstance().flush() }

    // ---------- окно ----------
    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    inner class Win(val name: String, val url: String) {
        val ctx: Activity = this@MainActivity
        val root = FrameLayout(ctx)
        val web = WebView(ctx)
        private val titleView = TextView(ctx)
        private val progress = ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal)
        var minimized = false
        var maxed = false
        private var sx = 0f; private var sy = 0f; private var sw = 0; private var sh = 0

        init {
            root.background = round(0xFF050A16.toInt(), 14, 1, 0x663D8BFF)
            root.clipToOutline = true
            root.elevation = dp(14).toFloat()

            val content = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            val bar = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setBackgroundColor(0xFF0C1730.toInt())
            }
            fun btn(t: String, onClick: () -> Unit) = TextView(ctx).apply {
                text = t; textSize = 17f; setTextColor(0xFFDCE8FF.toInt()); gravity = Gravity.CENTER
                setOnClickListener { onClick() }
            }.also { bar.addView(it, LinearLayout.LayoutParams(dp(40), dp(40))) }

            btn("‹") { if (web.canGoBack()) web.goBack() }
            btn("⟳") { web.reload() }
            titleView.apply { text = name; textSize = 13f; setTextColor(0xFFCBD8F0.toInt()); maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(dp(6), 0, dp(6), 0) }
            bar.addView(titleView, LinearLayout.LayoutParams(0, WRAP, 1f))
            btn("–") { minimize() }
            btn("▢") { toggleMax() }
            btn("✕") { close() }

            var dx = 0f; var dy = 0f
            bar.setOnTouchListener { _, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { focus(this); dx = root.x - e.rawX; dy = root.y - e.rawY }
                    MotionEvent.ACTION_MOVE -> if (!maxed) {
                        root.x = (e.rawX + dx).coerceIn(-(root.width - dp(80)).toFloat(), (winLayer.width - dp(80)).toFloat())
                        root.y = (e.rawY + dy).coerceIn(0f, (winLayer.height - dp(40)).toFloat())
                    }
                }
                true
            }
            content.addView(bar, LinearLayout.LayoutParams(MATCH, dp(40)))

            progress.apply {
                max = 100; isIndeterminate = false
                progressTintList = ColorStateList.valueOf(ACCENT)
                progressBackgroundTintList = ColorStateList.valueOf(0xFF0C1730.toInt())
            }
            content.addView(progress, LinearLayout.LayoutParams(MATCH, dp(3)))

            setupWeb()
            content.addView(web, LinearLayout.LayoutParams(MATCH, 0, 1f))
            root.addView(content, MATCH, MATCH)

            val handle = TextView(ctx).apply {
                text = "◢"; textSize = 14f; setTextColor(ACCENT); gravity = Gravity.CENTER
            }
            var w0 = 0; var h0 = 0; var px = 0f; var py = 0f
            handle.setOnTouchListener { _, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { w0 = root.width; h0 = root.height; px = e.rawX; py = e.rawY; focus(this) }
                    MotionEvent.ACTION_MOVE -> if (!maxed) {
                        val lp = root.layoutParams
                        lp.width = (w0 + e.rawX - px).toInt().coerceAtLeast(dp(240))
                        lp.height = (h0 + e.rawY - py).toInt().coerceAtLeast(dp(220))
                        root.layoutParams = lp
                    }
                    MotionEvent.ACTION_UP -> injectViewport()
                }
                true
            }
            root.addView(handle, FrameLayout.LayoutParams(dp(36), dp(36), Gravity.BOTTOM or Gravity.END))

            val off = (wins.size % 5) * dp(18)
            val w = (winLayer.width * 0.94f).toInt()
            val h = (winLayer.height * 0.74f).toInt()
            winLayer.addView(root, FrameLayout.LayoutParams(w, h))
            root.x = (winLayer.width - w) / 2f + off
            root.y = dp(10).toFloat() + off
            root.alpha = 0f; root.scaleX = 0.9f; root.scaleY = 0.9f
            root.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180).start()
            wins.add(this); focus(this)
            web.loadUrl(url)
        }

        private fun setupWeb() {
            web.settings.apply {
                javaScriptEnabled = true; domStorageEnabled = true; databaseEnabled = true
                userAgentString = UA
                useWideViewPort = true; loadWithOverviewMode = true
                builtInZoomControls = true; displayZoomControls = false; setSupportZoom(true)
                mediaPlaybackRequiresUserGesture = false
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                cacheMode = WebSettings.LOAD_DEFAULT
            }
            web.setBackgroundColor(0xFF050A16.toInt())
            web.overScrollMode = View.OVER_SCROLL_NEVER
            CookieManager.getInstance().apply { setAcceptCookie(true); setAcceptThirdPartyCookies(web, true) }
            web.setOnTouchListener { _, e ->
                if (e.actionMasked == MotionEvent.ACTION_DOWN && wins.lastOrNull() !== this) focus(this)
                false
            }
            web.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                    val s = r.url.scheme
                    return !(s == "http" || s == "https")
                }
                override fun onPageStarted(v: WebView, u: String?, f: android.graphics.Bitmap?) { injectViewport() }
                override fun onPageFinished(v: WebView, u: String?) { injectViewport() }
            }
            web.webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(v: WebView, p: Int) {
                    progress.progress = p
                    progress.visibility = if (p >= 100) View.GONE else View.VISIBLE
                }
                override fun onReceivedTitle(v: WebView, t: String?) { if (!t.isNullOrBlank()) titleView.text = t }
            }
        }

        fun injectViewport() {
            web.evaluateJavascript(
                "(function(){var m=document.querySelector('meta[name=viewport]');" +
                "if(!m){m=document.createElement('meta');m.name='viewport';(document.head||document.documentElement).appendChild(m);}" +
                "m.setAttribute('content','width=$DESKTOP_W');})()", null
            )
        }

        fun toggleMax() {
            val lp = root.layoutParams
            if (!maxed) {
                sx = root.x; sy = root.y; sw = root.width; sh = root.height
                lp.width = MATCH; lp.height = MATCH; root.x = 0f; root.y = 0f; maxed = true
                root.background = round(0xFF050A16.toInt(), 0)
            } else {
                lp.width = sw; lp.height = sh; root.x = sx; root.y = sy; maxed = false
                root.background = round(0xFF050A16.toInt(), 14, 1, 0x663D8BFF)
            }
            root.layoutParams = lp
            root.postDelayed({ injectViewport() }, 120)
        }

        fun minimize() {
            minimized = true
            root.animate().alpha(0f).scaleX(0.85f).scaleY(0.85f).setDuration(140).withEndAction {
                if (minimized) root.visibility = View.GONE
            }.start()
            refreshTasks()
        }

        fun show() {
            minimized = false; root.visibility = View.VISIBLE
            root.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(160).start()
            focus(this)
        }

        fun close() {
            wins.remove(this); refreshTasks()
            root.animate().alpha(0f).scaleX(0.9f).scaleY(0.9f).setDuration(140).withEndAction {
                winLayer.removeView(root); web.destroy()
            }.start()
        }
    }
}
