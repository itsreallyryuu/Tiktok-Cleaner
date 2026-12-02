package com.app.tiktokcleaner

import android.app.Activity
import android.app.Dialog
<<<<<<< HEAD
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    companion object {
        const val APP_NAME = "Tikcleaner"
        const val VERSION = "1.6.0"
        const val VERSION_CODE = 7
        const val COPYRIGHT = "© 2026 Aeryth Systems × Adanndev. All rights reserved."
    }

    private lateinit var prefs: SharedPreferences
    private lateinit var body: LinearLayout
    private lateinit var bottom: LinearLayout

    private var dark = true
    private var isId = true
    private var cBg = 0
    private var cSurface = 0
    private var cSurface2 = 0
    private var cStroke = 0
    private var cText = 0
    private var cSub = 0
    private var cAccent = 0
    private var cAccent2 = 0
    private var cCyan = 0

    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    private var appSel = 0
    private var modeSel = 0
    private var speedSel = 1
    private var limitMode = 0
    private var keepSel = 0
    private var scopeSel = 0
    private var limitInput: EditText? = null
    private var keepInput: EditText? = null
    private var extraTab: EditText? = null
    private var extraUndo: EditText? = null
    private var ckAsked = false

    private var rRunning: Boolean? = null
    private var rActive: Boolean? = null
    private var rPaused: Boolean? = null
    private var ring: RingView? = null
    private var tvChip: TextView? = null
    private var tvStatus: TextView? = null
    private var tvElapsed: TextView? = null
    private var tvAvg: TextView? = null
    private var tvKept: TextView? = null
    private var tvSkip: TextView? = null

    private val ui = Handler(Looper.getMainLooper())
    private val clock = object : Runnable {
        override fun run() {
            if (CleanerService.isRunning) {
                updateLive()
                ui.postDelayed(this, 1000)
            }
        }
    }

    // ---------- Util ----------

    private fun s(id: String, en: String) = if (isId) id else en
    private fun dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()
    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_LONG).show()
    private fun save(key: String, v: Int) = prefs.edit().putInt(key, v).apply()
    private fun pal() = intArrayOf(cSurface, cText, cSub, cAccent, cSurface2)

    private fun copy(text: String) {
        (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager)
            .setPrimaryClip(ClipData.newPlainText("t", text))
    }

    private fun shape(color: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

    private fun grad(radius: Int, c1: Int = cAccent, c2: Int = cAccent2) = GradientDrawable(
        GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(c1, c2)
    ).apply { cornerRadius = dp(radius).toFloat() }

    private fun ripple(d: Drawable, radius: Int): Drawable = RippleDrawable(
        ColorStateList.valueOf(if (dark) 0x22FFFFFF else 0x22000000), d, shape(Color.WHITE, radius))

    private fun tv(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = t
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun icon(kind: IconDrawable.Kind, color: Int, sizeDp: Int) = ImageView(this).apply {
        setImageDrawable(IconDrawable(kind, color))
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
    }

    private fun setupPalette() {
        isId = when (prefs.getInt("lang", -1)) {
            0 -> true
            1 -> false
            else -> Locale.getDefault().language.let { it == "in" || it == "id" }
        }
        dark = when (prefs.getInt("theme", 0)) {
            1 -> false
            2 -> true
            else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        }
        cAccent = Color.parseColor("#FE2C55")
        cAccent2 = Color.parseColor("#FF5C7C")
        if (dark) {
            cBg = Color.parseColor("#08080B"); cSurface = Color.parseColor("#121217")
            cSurface2 = Color.parseColor("#1A1A21"); cStroke = Color.parseColor("#24242D")
            cText = Color.parseColor("#F5F5F7"); cSub = Color.parseColor("#8C8C98")
            cCyan = Color.parseColor("#25F4EE")
        } else {
            cBg = Color.parseColor("#F5F5F8"); cSurface = Color.parseColor("#FFFFFF")
            cSurface2 = Color.parseColor("#F0F0F4"); cStroke = Color.parseColor("#E2E2E9")
            cText = Color.parseColor("#121214"); cSub = Color.parseColor("#6B6B77")
            cCyan = Color.parseColor("#0FB5AE")
        }
    }

    // ---------- Komponen UI ----------

    private fun card(title: String?, vararg content: View) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(16))
        background = shape(cSurface, 18, cStroke)
        layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(12) }
        if (title != null) addView(tv(title.uppercase(), 11f, cSub, true).apply {
            letterSpacing = 0.12f
            setPadding(0, 0, 0, dp(10))
        })
        content.forEach { addView(it) }
    }

    private fun segmented(
        labels: List<String>, icons: List<IconDrawable.Kind?>, initial: Int, onSelect: (Int) -> Unit
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = shape(cSurface2, 13)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        val segs = ArrayList<LinearLayout>()
        val texts = ArrayList<TextView>()
        val icos = ArrayList<IconDrawable?>()
        fun paint(sel: Int) {
            segs.forEachIndexed { i, seg ->
                val on = i == sel
                seg.background = if (on) grad(10) else null
                texts[i].setTextColor(if (on) Color.WHITE else cSub)
                texts[i].setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
                icos[i]?.setColor(if (on) Color.WHITE else cSub)
            }
        }
        labels.forEachIndexed { i, label ->
            val seg = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(11), dp(4), dp(11))
                layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
            }
            val kind = icons.getOrNull(i)
            var d: IconDrawable? = null
            if (kind != null) {
                d = IconDrawable(kind, cSub)
                seg.addView(ImageView(this).apply {
                    setImageDrawable(d)
                    layoutParams = LinearLayout.LayoutParams(dp(15), dp(15)).apply { rightMargin = dp(5) }
                })
            }
            val t = tv(label, 12f, cSub)
            seg.addView(t)
            seg.setOnClickListener { paint(i); onSelect(i) }
            segs.add(seg); texts.add(t); icos.add(d)
            row.addView(seg)
        }
        paint(initial)
        return row
    }

    private fun gradButton(label: String, kind: IconDrawable.Kind, h: Int = 54, onClick: () -> Unit) =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            isClickable = true
            background = ripple(grad(15), 15)
            layoutParams = LinearLayout.LayoutParams(MATCH, dp(h)).apply { topMargin = dp(6) }
            addView(icon(kind, Color.WHITE, 20).apply {
                (layoutParams as LinearLayout.LayoutParams).rightMargin = dp(10)
            })
            addView(tv(label, 16f, Color.WHITE, true))
            setOnClickListener { onClick() }
        }

    private fun halfButton(
        label: String, kind: IconDrawable.Kind, filled: Boolean, last: Boolean, onClick: () -> Unit
    ) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        isClickable = true
        background = ripple(if (filled) grad(15) else shape(cSurface2, 15, cStroke), 15)
        layoutParams = LinearLayout.LayoutParams(0, dp(54), 1f).apply { if (!last) rightMargin = dp(10) }
        val fg = if (filled) Color.WHITE else cText
        addView(icon(kind, if (filled) Color.WHITE else cAccent, 20).apply {
            (layoutParams as LinearLayout.LayoutParams).rightMargin = dp(8)
        })
        addView(tv(label, 15f, fg, true))
        setOnClickListener { onClick() }
    }

    private fun softButton(label: String, kind: IconDrawable.Kind, onClick: () -> Unit) =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            isClickable = true
            background = ripple(shape(cSurface2, 13, cStroke), 13)
            layoutParams = LinearLayout.LayoutParams(MATCH, dp(46)).apply { topMargin = dp(10) }
            addView(icon(kind, cText, 18).apply {
                (layoutParams as LinearLayout.LayoutParams).rightMargin = dp(8)
            })
            addView(tv(label, 14f, cText, true))
            setOnClickListener { onClick() }
        }

    private fun field(hintText: String) = EditText(this).apply {
        hint = hintText
        textSize = 13f
        setTextColor(cText)
        setHintTextColor(cSub)
        background = shape(cSurface2, 11, cStroke)
        setPadding(dp(12), dp(11), dp(12), dp(11))
        setSingleLine()
        layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) }
    }

    private fun numField(hintText: String, value: Int, visible: Boolean) = field(hintText).apply {
        inputType = InputType.TYPE_CLASS_NUMBER
        setText(value.toString())
        visibility = if (visible) View.VISIBLE else View.GONE
    }

    // ---------- Lifecycle ----------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("aeryth", MODE_PRIVATE)
        appSel = prefs.getInt("app", 0)
        modeSel = prefs.getInt("mode", 0)
        speedSel = prefs.getInt("speed", 1)
        limitMode = prefs.getInt("limitMode", 0)
        keepSel = prefs.getInt("keepSel", 0)
        scopeSel = prefs.getInt("scope", 0)
        setupPalette()

        window.statusBarColor = cBg
        window.navigationBarColor = cBg
        @Suppress("DEPRECATION")
        run {
            var flags = window.decorView.systemUiVisibility
            flags = if (!dark)
                flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            else
                flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv() and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
            window.decorView.systemUiVisibility = flags
        }

        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(MATCH, 0, 1f)
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(22), dp(18), dp(16))
        }
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(buildHeader())
        content.addView(body)
        scroll.addView(content)

        bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(18), dp(10), dp(18), dp(14))
            setBackgroundColor(cBg)
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(cBg)
            addView(scroll)
            addView(this@MainActivity.bottom, LinearLayout.LayoutParams(MATCH, WRAP))
        }
        setContentView(root)

        renderBody()
        if (!prefs.getBoolean("consent", false)) showConsent() else afterConsent()
    }

    private fun afterConsent() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 7)
        Updater.check(this, isId, pal(), false)
        if (!prefs.getBoolean("tutDone", false)) {
            prefs.edit().putBoolean("tutDone", true).apply()
            Tutorial.show(this, 0)
        }
    }

    override fun onResume() {
        super.onResume()
        CleanerService.listener = { refresh() }
        refresh()
        ui.removeCallbacks(clock)
        ui.post(clock)
        if (!ckAsked && prefs.getBoolean("consent", false) &&
            !CleanerService.isRunning && CleanerService.ckPending(this)) {
            ckAsked = true
            showCheckpoint()
        }
    }

    override fun onPause() {
        super.onPause()
        CleanerService.listener = null
        ui.removeCallbacks(clock)
    }

    private fun refresh() {
        val running = CleanerService.isRunning
        val active = CleanerService.instance != null
        val paused = CleanerService.paused
        if (rRunning != running || rActive != active || rPaused != paused) {
            renderBody()
            ui.removeCallbacks(clock)
            ui.post(clock)
        } else if (running) updateLive()
    }

    // ---------- Header ----------

    private fun headerButton(kind: IconDrawable.Kind, onClick: () -> Unit) = ImageView(this).apply {
        setImageDrawable(IconDrawable(kind, cText))
        setPadding(dp(10), dp(10), dp(10), dp(10))
        background = ripple(shape(cSurface, 13, cStroke), 13)
        layoutParams = LinearLayout.LayoutParams(dp(42), dp(42)).apply { leftMargin = dp(8) }
        setOnClickListener { onClick() }
    }

    private fun helpButton() = ImageView(this).apply {
        setImageDrawable(HelpDrawable(cText))
        setPadding(dp(10), dp(10), dp(10), dp(10))
        background = ripple(shape(cSurface, 13, cStroke), 13)
        layoutParams = LinearLayout.LayoutParams(dp(42), dp(42)).apply { leftMargin = dp(8) }
        setOnClickListener { Tutorial.show(this@MainActivity, 0) }
    }

    private fun premiumPill() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(8), dp(3), dp(10), dp(3))
        background = grad(10, cCyan, cAccent)
        addView(icon(IconDrawable.Kind.CROWN, Color.WHITE, 12))
        addView(tv("PREMIUM", 10.5f, Color.WHITE, true).apply {
            letterSpacing = 0.1f
            setPadding(dp(4), 0, 0, 0)
        })
    }

    private fun buildHeader() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, 0, 0, dp(18))
        addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
            addView(tv(APP_NAME, 28f, cText, true))
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(4), 0, 0)
                addView(premiumPill())
                addView(tv("v$VERSION", 11.5f, cSub).apply { setPadding(dp(8), 0, 0, 0) })
            })
        })
        addView(helpButton())
        addView(headerButton(IconDrawable.Kind.CLOCK) { showHistory() })
        addView(headerButton(IconDrawable.Kind.SLIDERS) { showSettings() })
    }

    // ---------- Body ----------

    private fun renderBody() {
        body.removeAllViews()
        bottom.removeAllViews()
        ring = null; tvChip = null; tvStatus = null; tvElapsed = null
        tvAvg = null; tvKept = null; tvSkip = null
        rRunning = CleanerService.isRunning
        rActive = CleanerService.instance != null
        rPaused = CleanerService.paused
        if (rRunning == true) buildRunning() else buildIdle()
    }

    private fun modeHint(i: Int) = listOf(
        s("Membatalkan like pada video di tab Suka.", "Removes your like from videos in the Liked tab."),
        s("Menghapus video dari tab Favorit.", "Removes videos from the Favorites tab."),
        s("Membatalkan repost pada video di tab Repost.", "Undoes reposts on videos in the Reposts tab.")
    )[i]

    private fun scopeHint(i: Int) = listOf(
        s("Hanya mode yang dipilih di atas.", "Only the mode chosen above."),
        s("Unlike, lalu Unfavorite, lalu Unrepost, berurutan otomatis sampai tiga-tiganya bersih. " +
            "Batas sesi berlaku per mode. Pilihan mode di atas diabaikan.",
          "Unlike, then Unfavorite, then Unrepost, automatically in order until all three are clean. " +
            "The session limit applies per mode. The mode chosen above is ignored.")
    )[i]

    private fun keepHint(i: Int) = listOf(
        s("Semua video di tab akan diproses.", "Every video in the tab will be processed."),
        s("Sejumlah video terbaru dilewati (dibiarkan), sisanya diproses.",
          "The newest videos are skipped (left untouched); the rest are processed."),
        s("Berhenti di tiap video. Pilih Simpan atau Hapus lewat tombol melayang.",
          "Stops on every video. Choose Keep or Remove with the floating buttons.")
    )[i]

    private fun serviceCard(active: Boolean): View {
        if (active) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(icon(IconDrawable.Kind.CHECK, Color.BLACK, 32).apply {
                    setPadding(dp(7), dp(7), dp(7), dp(7))
                    background = shape(cCyan, 20)
                    (layoutParams as LinearLayout.LayoutParams).rightMargin = dp(12)
                })
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(tv(s("Layanan aktif", "Service active"), 14f, cText, true))
                    addView(tv(s("Siap digunakan", "Ready to use"), 12f, cSub))
                })
            }
            return card(null, row)
        }
        val head = tv(s("Aktifkan layanan aksesibilitas", "Enable accessibility service"), 15f, cText, true)
        val desc = tv(
            s("Buka Pengaturan Aksesibilitas, pilih $APP_NAME, lalu aktifkan. " +
                "Di Android 13+, jika tombol abu-abu: Info Aplikasi, menu titik tiga, Izinkan setelan terbatas.",
              "Open Accessibility settings, choose $APP_NAME and turn it on. " +
                "On Android 13+, if the switch is greyed out: App info, three-dot menu, Allow restricted settings."),
            12.5f, cSub).apply { setPadding(0, dp(8), 0, 0) }
        return card(null, head, desc,
            softButton(s("Buka Pengaturan Aksesibilitas", "Open Accessibility Settings"), IconDrawable.Kind.ACCESS) {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            })
    }

    private fun buildIdle() {
        body.addView(serviceCard(rActive == true))

        body.addView(card(s("Aplikasi", "App"),
            segmented(listOf("TikTok", "TikTok Lite"),
                listOf<IconDrawable.Kind?>(null, null), appSel) { appSel = it; save("app", it) }))

        val modeHintView = tv(modeHint(modeSel), 12.5f, cSub).apply { setPadding(0, dp(10), 0, 0) }
        body.addView(card(s("Mode", "Mode"),
            segmented(listOf("Unlike", "Unfavorite", "Unrepost"),
                listOf(IconDrawable.Kind.HEART, IconDrawable.Kind.BOOKMARK, IconDrawable.Kind.REPOST),
                modeSel) { modeSel = it; save("mode", it); modeHintView.text = modeHint(it) },
            modeHintView))

        val scopeHintView = tv(scopeHint(scopeSel), 12.5f, cSub).apply { setPadding(0, dp(10), 0, 0) }
        body.addView(card(s("Cakupan", "Scope"),
            segmented(listOf(s("Satu mode", "One mode"), s("Semua mode", "All modes")),
                listOf<IconDrawable.Kind?>(null, IconDrawable.Kind.BOLT), scopeSel) {
                scopeSel = it; save("scope", it); scopeHintView.text = scopeHint(it)
            }, scopeHintView))

        val ki = numField(s("Jumlah video terbaru yang disimpan", "Number of newest videos to keep"),
            prefs.getInt("keepN", 10), keepSel == 1)
        keepInput = ki
        val kh = tv(keepHint(keepSel), 12.5f, cSub).apply { setPadding(0, dp(10), 0, 0) }
        body.addView(card(s("Simpan video", "Keep videos"),
            segmented(listOf(s("Hapus semua", "Remove all"), s("Simpan terbaru", "Keep newest"),
                s("Pilih manual", "Choose")),
                listOf(IconDrawable.Kind.TRASH, IconDrawable.Kind.LOCK, IconDrawable.Kind.CHECK), keepSel) {
                keepSel = it; save("keepSel", it)
                kh.text = keepHint(it)
                ki.visibility = if (it == 1) View.VISIBLE else View.GONE
            }, ki, kh))

        val li = numField(s("Jumlah video (mis. 75)", "Number of videos (e.g. 75)"),
            prefs.getInt("limitCustom", 100), limitMode == 1)
        limitInput = li
        body.addView(card(s("Batas sesi", "Session limit"),
            segmented(listOf(s("Semua", "All"), s("Atur sendiri", "Custom")),
                listOf<IconDrawable.Kind?>(null, null), limitMode) {
                limitMode = it; save("limitMode", it)
                li.visibility = if (it == 1) View.VISIBLE else View.GONE
            }, li))

        body.addView(card(s("Kecepatan", "Speed"),
            segmented(listOf(s("Aman", "Safe"), s("Cepat", "Fast"), "Turbo"),
                listOf<IconDrawable.Kind?>(null, null, IconDrawable.Kind.BOLT),
                speedSel) { speedSel = it; save("speed", it) },
            tv(s("Waktu tunggu menyesuaikan jaringan secara otomatis. " +
                    "Kecepatan lebih tinggi meningkatkan risiko pembatasan dari platform.",
                 "Wait times adapt to your network automatically. " +
                    "Higher speed increases the risk of platform restrictions."),
                12f, cSub).apply { setPadding(0, dp(10), 0, 0) }))

        val et = field(s("Kata kunci tab tambahan (pisah koma)", "Extra tab keywords (comma separated)"))
        val eu = field(s("Label 'Undo repost' tambahan (pisah koma)", "Extra 'Undo repost' labels (comma separated)"))
        extraTab = et; extraUndo = eu
        val advBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            addView(et); addView(eu)
        }
        val advHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(tv(s("Lanjutan", "Advanced"), 14f, cText, true).apply {
                layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
            })
            addView(icon(IconDrawable.Kind.CHEVRON_DOWN, cSub, 20))
            setOnClickListener {
                advBody.visibility = if (advBody.visibility == View.GONE) View.VISIBLE else View.GONE
            }
        }
        body.addView(card(null, advHeader, advBody))

        body.addView(tv(COPYRIGHT, 11f, cSub).apply {
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(10), dp(8), dp(4))
        })

        bottom.addView(gradButton(s("Mulai", "Start"), IconDrawable.Kind.PLAY) { startSession() }.apply {
            layoutParams = LinearLayout.LayoutParams(MATCH, dp(54))
        })
    }

    private fun statTile(kind: IconDrawable.Kind, label: String, last: Boolean): Pair<View, TextView> {
        val value = tv("-", 17f, cText, true)
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = shape(cSurface, 15, cStroke)
            layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f).apply { if (!last) rightMargin = dp(10) }
            addView(icon(kind, cAccent, 18))
            addView(value.apply { setPadding(0, dp(8), 0, 0) })
            addView(tv(label, 11.5f, cSub))
        }
        return tile to value
    }

    private fun row(a: View, b: View) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(10) }
        addView(a); addView(b)
    }

    private fun buildRunning() {
        val chip = tv("", 12.5f, cCyan, true)
        tvChip = chip
        val rv = RingView(this, cSurface2, cAccent, cText, cSub).apply {
            layoutParams = LinearLayout.LayoutParams(dp(230), dp(230)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(8); bottomMargin = dp(8)
            }
        }
        ring = rv
        val state = tv("", 13f, cSub).apply { gravity = Gravity.CENTER; setPadding(dp(8), dp(4), dp(8), 0) }
        tvStatus = state

        body.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = shape(cSurface, 22, cStroke)
            setPadding(dp(16), dp(16), dp(16), dp(18))
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(12) }
            addView(chip)
            if (Chain.active) addView(tv("${Chain.label()}  (${Chain.position()})", 12f, cSub)
                .apply { gravity = Gravity.CENTER; setPadding(0, dp(4), 0, 0) })
            addView(rv)
            addView(state)
        })

        val t1 = statTile(IconDrawable.Kind.CLOCK, s("Waktu berjalan", "Elapsed"), false)
        val t2 = statTile(IconDrawable.Kind.BOLT, s("Rata-rata / video", "Avg / video"), true)
        val t3 = statTile(IconDrawable.Kind.LOCK, s("Disimpan", "Kept"), false)
        val t4 = statTile(IconDrawable.Kind.FORWARD, s("Dilewati", "Skipped"), true)
        tvElapsed = t1.second; tvAvg = t2.second; tvKept = t3.second; tvSkip = t4.second
        body.addView(row(t1.first, t2.first))
        body.addView(row(t3.first, t4.first))

        body.addView(tv(
            s("Di TikTok, ketuk garis tipis di tepi kanan layar untuk Jeda, Stop, atau Kunci.",
              "In TikTok, tap the thin line on the right edge of the screen for Pause, Stop, or Lock."),
            12f, cSub).apply { gravity = Gravity.CENTER; setPadding(dp(8), dp(6), dp(8), 0) })

        val paused = CleanerService.paused
        bottom.addView(halfButton(
            if (paused) s("Lanjut", "Resume") else s("Jeda", "Pause"),
            if (paused) IconDrawable.Kind.PLAY else IconDrawable.Kind.PAUSE, false, false) {
            CleanerService.instance?.togglePause()
            refresh()
        })
        bottom.addView(halfButton(s("Berhenti", "Stop"), IconDrawable.Kind.STOP, true, true) {
            Chain.cancel()
            CleanerService.instance?.stopCleaning()
            refresh()
        })
        updateLive()
    }

    private fun updateLive() {
        val c = CleanerService
        ring?.apply {
            count = c.doneCount
            label = s("dihapus", "removed")
            paused = c.paused
            progress = if (c.limitTotal > 0) c.doneCount.toFloat() / c.limitTotal else -1f
            invalidate()
        }
        tvStatus?.text = c.lastStatus
        tvChip?.text = when {
            c.paused -> s("DIJEDA", "PAUSED")
            c.awaiting -> s("MENUNGGU PILIHANMU", "WAITING FOR YOUR CHOICE")
            else -> s("SEDANG BERJALAN", "RUNNING")
        }
        val el = (SystemClock.uptimeMillis() - c.startedAt - c.pausedNow()) / 1000
        tvElapsed?.text = String.format(Locale.US, "%02d:%02d", el / 60, el % 60)
        tvAvg?.text = if (c.cycleCount > 0)
            String.format(Locale.US, "%.1f s", c.cycleSum / c.cycleCount / 1000.0) else "-"
        tvKept?.text = c.keptCount.toString()
        tvSkip?.text = c.skipCount.toString()
    }

    // ---------- Aksi ----------

    private fun limitValue(): Int {
        if (limitMode == 0) return 0
        val n = (limitInput?.text?.toString() ?: "").toIntOrNull() ?: 0
        if (n <= 0) { toast(s("Masukkan jumlah video untuk batas sesi", "Enter the number of videos for the limit")); return -1 }
        save("limitCustom", n)
        return n
    }

    private fun keepValue(): Int {
        if (keepSel != 1) return 0
        val n = (keepInput?.text?.toString() ?: "").toIntOrNull() ?: 0
        if (n <= 0) { toast(s("Masukkan jumlah video yang disimpan", "Enter how many videos to keep")); return -1 }
        save("keepN", n)
        return n
    }

    private fun appPkgs(): List<String> = if (appSel == 0)
        listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill")
    else listOf("com.zhiliaoapp.musically.go")

    private fun parse(t: String?) = (t ?: "").split(",")
        .map { it.trim().lowercase() }.filter { it.isNotEmpty() }

    private fun startSession() {
        if (CleanerService.instance == null) {
            toast(s("Aktifkan layanan aksesibilitas dulu", "Enable the accessibility service first"))
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            return
        }
        if (appPkgs().firstNotNullOfOrNull { packageManager.getLaunchIntentForPackage(it) } == null) {
            toast(s("Aplikasi yang dipilih tidak terpasang", "The selected app is not installed"))
            return
        }
        val lim = limitValue()
        if (lim < 0) return
        val keepN = keepValue()
        if (keepN < 0) return
        val modes = if (scopeSel == 1) listOf(0, 1, 2) else listOf(modeSel)
        if (prefs.getBoolean("confirm", true)) confirmStart(lim, keepN, modes) { launchSession(lim, keepN, modes) }
        else launchSession(lim, keepN, modes)
    }

    private fun confirmStart(lim: Int, keepN: Int, modes: List<Int>, go: () -> Unit) {
        val keepTxt = when (keepSel) {
            1 -> s("Simpan $keepN video terbaru", "Keep the $keepN newest videos")
            2 -> s("Pilih manual tiap video", "Choose on every video")
            else -> s("Hapus semua", "Remove all")
        }
        val limTxt = if (lim == 0) s("Semua video", "All videos") else s("$lim video", "$lim videos")
        val spd = listOf(s("Aman", "Safe"), s("Cepat", "Fast"), "Turbo")[speedSel]
        val modeTxt = modes.joinToString(" → ") { Chain.NAMES[it] }
        val c = dialogBox()
        c.addView(tv(s("Mulai membersihkan?", "Start cleaning?"), 19f, cText, true))
        c.addView(tv(if (modes.size > 1) scopeHint(1).substringBefore(". Batas") + "."
            else modeHint(modes[0]), 13f, cSub).apply { setPadding(0, dp(8), 0, dp(10)) })
        fun line(k: String, v: String) = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(6) }
            addView(tv(k, 13f, cSub).apply { layoutParams = LinearLayout.LayoutParams(dp(104), WRAP) })
            addView(tv(v, 13f, cText, true).apply { layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f) })
        }
        c.addView(line(s("Mode", "Mode"), modeTxt))
        c.addView(line(s("Aplikasi", "App"), if (appSel == 0) "TikTok" else "TikTok Lite"))
        c.addView(line(s("Simpan", "Keep"), keepTxt))
        c.addView(line(s("Batas", "Limit"), limTxt + if (modes.size > 1) s(" per mode", " per mode") else ""))
        c.addView(line(s("Kecepatan", "Speed"), spd))
        c.addView(tv(s("Tindakan ini membatalkan like/favorit/repost di akunmu dan tidak bisa dikembalikan otomatis.",
            "This removes likes/favorites/reposts from your account and cannot be undone automatically."),
            12f, cAccent).apply { setPadding(0, dp(12), 0, dp(6)) })
        val d = makeDialog(c)
        c.addView(gradButton(s("Mulai", "Start"), IconDrawable.Kind.PLAY, 50) { d.dismiss(); go() })
        c.addView(softButton(s("Batal", "Cancel"), IconDrawable.Kind.STOP) { d.dismiss() })
        d.show()
    }

    private fun launchSession(lim: Int, keepN: Int, modes: List<Int>) {
        val svc = CleanerService.instance
        if (svc == null) {
            toast(s("Aktifkan layanan aksesibilitas dulu", "Enable the accessibility service first"))
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            return
        }
        val pkgs = appPkgs()
        val launch = pkgs.firstNotNullOfOrNull { packageManager.getLaunchIntentForPackage(it) }
        if (launch == null) {
            toast(s("Aplikasi yang dipilih tidak terpasang", "The selected app is not installed"))
            return
        }
        val first = modes.first()
        val xt = parse(extraTab?.text?.toString())
        val xu = parse(extraUndo?.text?.toString())
        Chain.cancel()
        val ok = svc.startCleaning(first, Chain.TABS[first] + xt, xu, Chain.IDX[first],
            speedSel, isId, lim, pkgs, keepSel, keepN)
        if (ok) {
            if (modes.size > 1) Chain.begin(modes, xt, xu, speedSel, isId, lim, pkgs, keepSel, keepN)
            startActivity(launch)
        }
    }

    // ---------- Titik lanjut ----------

    private fun showCheckpoint() {
        val mode = prefs.getInt("ck_mode", 0).coerceIn(0, 2)
        val done = prefs.getInt("ck_done", 0)
        val lim = prefs.getInt("ck_limit", 0)
        if (lim in 1..done) { CleanerService.ckClear(this); return }
        val c = dialogBox()
        c.addView(tv(s("Sesi sebelumnya terputus", "Previous session was interrupted"), 18f, cText, true))
        c.addView(tv(s("${Chain.NAMES[mode]} · $done video sudah dibersihkan. HP mungkin restart atau aplikasi ditutup sistem. " +
            "Lanjutkan membersihkan sisanya?",
            "${Chain.NAMES[mode]} · $done videos already cleaned. The phone may have restarted or the system closed the app. " +
                "Continue cleaning the rest?"),
            13f, cSub).apply { setPadding(0, dp(10), 0, dp(8)) })
        val d = makeDialog(c)
        d.setCancelable(false)
        c.addView(gradButton(s("Lanjutkan", "Resume"), IconDrawable.Kind.PLAY, 50) { d.dismiss(); resumeCheckpoint() })
        c.addView(softButton(s("Abaikan", "Dismiss"), IconDrawable.Kind.TRASH) {
            CleanerService.ckClear(this); d.dismiss()
        })
        d.show()
    }

    private fun resumeCheckpoint() {
        val svc = CleanerService.instance
        if (svc == null) {
            toast(s("Aktifkan layanan aksesibilitas dulu", "Enable the accessibility service first"))
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            ckAsked = false
            return
        }
        fun lst(k: String) = (prefs.getString(k, "") ?: "").split("|").filter { it.isNotBlank() }
        val pkgs = lst("ck_pkgs")
        val launch = pkgs.firstNotNullOfOrNull { packageManager.getLaunchIntentForPackage(it) }
        if (launch == null) {
            toast(s("Aplikasi yang dipilih tidak terpasang", "The selected app is not installed"))
            return
        }
        Chain.cancel()
        val ok = svc.startCleaning(
            prefs.getInt("ck_mode", 0), lst("ck_tab"), lst("ck_undo"), prefs.getInt("ck_tabIdx", 1),
            prefs.getInt("ck_speed", 1), isId, prefs.getInt("ck_limit", 0), pkgs,
            prefs.getInt("ck_keepMode", 0), prefs.getInt("ck_keepN", 0),
            prefs.getInt("ck_done", 0), prefs.getInt("ck_skip", 0)
        )
        if (ok) startActivity(launch)
    }

    // ---------- Dialog ----------

    private fun makeDialog(content: View): Dialog {
        val d = Dialog(this)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        d.setContentView(content)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.setLayout((resources.displayMetrics.widthPixels * 0.9f).toInt(), WRAP)
        return d
    }

    private fun dialogBox() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(20), dp(20), dp(18))
        background = shape(cSurface, 22)
    }

    private fun termsText() = s(
        "SYARAT PENGGUNAAN\n" +
            "1. $APP_NAME adalah alat bantu pribadi untuk membersihkan aktivitas akunmu sendiri.\n" +
            "2. Aplikasi ini tidak berafiliasi dengan, didukung, atau disponsori oleh TikTok atau ByteDance.\n" +
            "3. Otomatisasi dapat melanggar ketentuan layanan platform dan berisiko menyebabkan pembatasan atau penangguhan akun. Kamu menggunakannya sepenuhnya atas risiko sendiri.\n" +
            "4. Aplikasi diberikan apa adanya tanpa jaminan. Pengembang tidak bertanggung jawab atas kehilangan data, pembatasan akun, atau kerugian lain.\n" +
            "5. Dilarang digunakan pada akun milik orang lain tanpa izin.\n\n" +
            "KEBIJAKAN PRIVASI\n" +
            "1. Aplikasi tidak mengumpulkan, menyimpan di server, atau mengirim data pribadi apa pun.\n" +
            "2. Layanan Aksesibilitas hanya dipakai saat sesi berjalan, untuk membaca elemen layar aplikasi target dan menyimulasikan ketukan serta geseran.\n" +
            "3. Tangkapan layar diproses di perangkat secara sementara untuk mendeteksi status ikon dan langsung dibuang.\n" +
            "4. Aplikasi tidak meminta atau menyimpan kata sandi TikTok-mu. Kata sandi kunci layar hanya disimpan sebagai hash di perangkat.\n" +
            "5. Aplikasi memeriksa pembaruan dan konfigurasi ke GitHub (hanya mengunduh, tanpa mengirim data pribadi).\n" +
            "6. Pengaturan, riwayat, dan ringkasan sesi hanya tersimpan lokal di perangkatmu dan terhapus saat aplikasi di-uninstall.\n\n" +
            COPYRIGHT,
        "TERMS OF USE\n" +
            "1. $APP_NAME is a personal tool for cleaning up the activity of your own account.\n" +
            "2. This app is not affiliated with, endorsed by, or sponsored by TikTok or ByteDance.\n" +
            "3. Automation may violate the platform's terms of service and may lead to account restrictions or suspension. You use it entirely at your own risk.\n" +
            "4. The app is provided as is, without warranty. The developers are not liable for data loss, account restrictions, or any other damages.\n" +
            "5. Do not use it on accounts you do not own without permission.\n\n" +
            "PRIVACY POLICY\n" +
            "1. The app does not collect, store on servers, or transmit any personal data.\n" +
            "2. The Accessibility service is only used while a session is running, to read on-screen elements of the target app and to simulate taps and swipes.\n" +
            "3. Screenshots are processed temporarily on the device to detect icon states and are discarded immediately.\n" +
            "4. The app never asks for or stores your TikTok password. The screen-lock password is stored only as a hash on the device.\n" +
            "5. The app checks for updates and configuration on GitHub (download only, no personal data is sent).\n" +
            "6. Settings, history, and summaries are stored locally on your device only and are removed when the app is uninstalled.\n\n" +
            COPYRIGHT)

    private fun showTerms() {
        val c = dialogBox()
        c.addView(tv(s("Syarat & Privasi", "Terms & Privacy"), 18f, cText, true))
        c.addView(ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(MATCH, dp(340)).apply { topMargin = dp(12) }
            addView(tv(termsText(), 12.5f, cSub))
        })
        val d = makeDialog(c)
        c.addView(softButton(s("Tutup", "Close"), IconDrawable.Kind.CHECK) { d.dismiss() })
        d.show()
    }

    private fun showBattery() {
        val c = dialogBox()
        c.addView(tv(s("Agar tetap stabil", "Keep it stable"), 18f, cText, true))
        c.addView(tv(
            s("1. Matikan penghematan baterai untuk $APP_NAME dan TikTok.\n" +
                "2. Di Xiaomi, Oppo, Vivo, atau Samsung: izinkan Autostart dan pilih 'Tanpa pembatasan' untuk kedua aplikasi.\n" +
                "3. Kunci aplikasi di daftar aplikasi terbaru agar tidak ditutup sistem.\n" +
                "4. Layar dijaga tetap menyala saat sesi berjalan. Sambungkan pengisi daya untuk sesi panjang.\n" +
                "5. Kalau baterai tinggal 8% dan tidak dicolok, sesi dijeda otomatis dan lanjut sendiri saat dicolok.\n" +
                "6. Pakai jaringan yang stabil. Kalau koneksi putus, sesi menunggu otomatis.",
              "1. Turn off battery saving for $APP_NAME and TikTok.\n" +
                "2. On Xiaomi, Oppo, Vivo, or Samsung: allow Autostart and choose 'No restrictions' for both apps.\n" +
                "3. Lock the app in the recent apps list so the system does not close it.\n" +
                "4. The screen stays on while a session runs. Plug in a charger for long sessions.\n" +
                "5. If the battery drops to 8% and is not charging, the session pauses and resumes by itself once plugged in.\n" +
                "6. Use a stable network. If the connection drops, the session waits automatically."),
            13f, cSub).apply { setPadding(0, dp(12), 0, dp(4)) })
        val d = makeDialog(c)
        c.addView(softButton(s("Buka pengaturan baterai", "Open battery settings"), IconDrawable.Kind.BATTERY) {
            try { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        })
        c.addView(softButton(s("Tutup", "Close"), IconDrawable.Kind.CHECK) { d.dismiss() })
        d.show()
    }

    private fun report(): String = buildString {
        append("$APP_NAME v$VERSION ($VERSION_CODE)\n")
        append("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}\n")
        append("Service: ${if (CleanerService.instance != null) "active" else "inactive"}\n")
        append("Last status: ${CleanerService.lastStatus}\n")
        append("Done=${CleanerService.doneCount} Kept=${CleanerService.keptCount} Skipped=${CleanerService.skipCount}\n")
        append("Settings: app=$appSel mode=$modeSel scope=$scopeSel speed=$speedSel keep=$keepSel limit=$limitMode\n")
        append("Failed=${CleanerService.failCount}\nLog:\n").append(CleanerService.logTail()).append("\n")
        append("History:\n")
        (prefs.getString("history", "") ?: "").split("\n").filter { it.isNotBlank() }.take(5)
            .forEach { append(it).append("\n") }
    }

    private fun showConsent() {
        val c = dialogBox()
        c.addView(tv(s("Izin Aksesibilitas", "Accessibility permission"), 18f, cText, true))
        c.addView(tv(
            s("$APP_NAME memakai layanan Aksesibilitas Android untuk membaca elemen layar aplikasi target, " +
                "mensimulasikan ketukan dan geseran atas perintahmu, serta mengambil tangkapan layar sementara " +
                "untuk mendeteksi status ikon. Tidak ada data pribadi yang dikumpulkan atau dikirim ke mana pun. " +
                "Layanan hanya bekerja saat kamu menekan Mulai.",
              "$APP_NAME uses the Android Accessibility service to read the target app's screen elements, " +
                "simulate taps and swipes on your command, and take temporary screenshots to detect icon states. " +
                "No personal data is collected or sent anywhere. The service only works while you press Start."),
            13.5f, cSub).apply { setPadding(0, dp(12), 0, dp(14)) })
        val d = makeDialog(c)
        d.setCancelable(false)
        c.addView(gradButton(s("Setuju", "Agree"), IconDrawable.Kind.CHECK) {
            prefs.edit().putBoolean("consent", true).apply()
            d.dismiss()
            afterConsent()
        })
        c.addView(softButton(s("Baca Syarat & Privasi", "Read Terms & Privacy"), IconDrawable.Kind.SHIELD) { showTerms() })
        c.addView(softButton(s("Tolak", "Decline"), IconDrawable.Kind.STOP) { d.dismiss(); finish() })
        d.show()
    }

    // ---------- Riwayat & ringkasan ----------

    private fun buildHistoryList(): View {
        val lines = (prefs.getString("history", "") ?: "").split("\n").filter { it.isNotBlank() }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (lines.isEmpty()) {
            list.addView(tv(s("Belum ada riwayat.", "No history yet."), 13f, cSub)
                .apply { setPadding(0, dp(14), 0, dp(6)) })
        }
        val fmt = SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault())
        lines.forEach { ln ->
            val p = ln.split(";")
            if (p.size >= 6) {
                val ts = p[0].toLongOrNull() ?: 0L
                val dur = p[4].toLongOrNull() ?: 0L
                val kept = p.getOrNull(6) ?: "0"
                val reason = when (p[5]) {
                    "done" -> s("Selesai", "Finished")
                    "limit" -> s("Batas tercapai", "Limit reached")
                    "stop" -> s("Dihentikan", "Stopped")
                    "stall" -> s("Koneksi lemah", "Weak connection")
                    else -> s("Terhenti", "Interrupted")
                }
                list.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    background = shape(cSurface2, 13)
                    layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) }
                    addView(tv("${Chain.NAMES.getOrElse(p[1].toIntOrNull() ?: 0) { "-" }}  ·  ${p[2]} video",
                        14f, cText, true))
                    addView(tv("${fmt.format(Date(ts))}  ·  " +
                        String.format(Locale.US, "%02d:%02d", dur / 60, dur % 60) +
                        "  ·  ${s("disimpan", "kept")} $kept  ·  ${s("lewati", "skipped")} ${p[3]}  ·  $reason",
                        11.5f, cSub))
                })
            }
        }
        return ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(MATCH, dp(340))
            addView(list)
        }
    }

    private fun sumRows(): Map<String, IntArray> {
        val m = HashMap<String, IntArray>()
        (prefs.getString("sumd", "") ?: "").split("\n").filter { it.isNotBlank() }.forEach { ln ->
            val p = ln.split(":")
            if (p.size == 4) m[p[0]] = intArrayOf(
                p[1].toIntOrNull() ?: 0, p[2].toIntOrNull() ?: 0, p[3].toIntOrNull() ?: 0)
        }
        return m
    }

    private fun miniTile(kind: IconDrawable.Kind, label: String, value: Int, last: Boolean) =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = shape(cSurface2, 12)
            layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f).apply { if (!last) rightMargin = dp(8) }
            addView(icon(kind, cAccent, 16))
            addView(tv(value.toString(), 17f, cText, true).apply { setPadding(0, dp(6), 0, 0) })
            addView(tv(label, 11f, cSub))
        }

    private fun tileRow(v: IntArray) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8); bottomMargin = dp(4) }
        addView(miniTile(IconDrawable.Kind.HEART, "Unlike", v[0], false))
        addView(miniTile(IconDrawable.Kind.BOOKMARK, "Unfavorite", v[1], false))
        addView(miniTile(IconDrawable.Kind.REPOST, "Unrepost", v[2], true))
    }

    private fun shareSummary(today: IntArray, tot: IntArray) {
        val t = buildString {
            append("$APP_NAME\n")
            append(s("Hari ini", "Today")).append(": ${today.sum()} (Unlike ${today[0]}, Unfavorite ${today[1]}, Unrepost ${today[2]})\n")
            append(s("Total", "Total")).append(": ${tot.sum()} (Unlike ${tot[0]}, Unfavorite ${tot[1]}, Unrepost ${tot[2]})")
        }
        try {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, t)
            }, s("Bagikan ringkasan", "Share summary")))
        } catch (_: Exception) { copy(t); toast(s("Ringkasan disalin.", "Summary copied.")) }
    }

    private fun buildSummary(): View {
        val rows = sumRows()
        val all = (prefs.getString("suma", "0;0;0") ?: "0;0;0").split(";").map { it.toIntOrNull() ?: 0 }
        val tot = IntArray(3) { all.getOrElse(it) { 0 } }
        val keyFmt = SimpleDateFormat("yyyyMMdd", Locale.US)
        val lblFmt = SimpleDateFormat("dd MMM", Locale.getDefault())
        val today = rows[keyFmt.format(Date())] ?: IntArray(3)

        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(tv(s("HARI INI", "TODAY"), 11f, cSub, true))
        col.addView(tv(today.sum().toString(), 34f, cText, true))
        col.addView(tileRow(today))
        col.addView(tv(s("TOTAL SEMUA", "ALL TIME"), 11f, cSub, true).apply { setPadding(0, dp(12), 0, 0) })
        col.addView(tileRow(tot))
        col.addView(tv(s("7 HARI TERAKHIR", "LAST 7 DAYS"), 11f, cSub, true).apply { setPadding(0, dp(12), 0, dp(2)) })

        val cal = java.util.Calendar.getInstance()
        val days = ArrayList<Pair<String, Int>>()
        for (i in 0 until 7) {
            val r = rows[keyFmt.format(cal.time)]
            days.add((if (i == 0) s("Hari ini", "Today") else lblFmt.format(cal.time)) to (r?.sum() ?: 0))
            cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
        }
        val mx = days.maxOf { it.second }.coerceAtLeast(1)
        days.forEach { (lbl, n) ->
            val frac = n.toFloat() / mx
            col.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(6) }
                addView(tv(lbl, 12f, cSub).apply { layoutParams = LinearLayout.LayoutParams(dp(64), WRAP) })
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(0, dp(8), 1f)
                    background = shape(cSurface2, 4)
                    addView(View(this@MainActivity).apply {
                        background = grad(4)
                        layoutParams = LinearLayout.LayoutParams(0, MATCH, frac)
                    })
                    addView(View(this@MainActivity).apply {
                        layoutParams = LinearLayout.LayoutParams(0, MATCH, 1f - frac)
                    })
                })
                addView(tv(n.toString(), 12f, cText, true).apply {
                    gravity = Gravity.END
                    layoutParams = LinearLayout.LayoutParams(dp(52), WRAP)
                })
            })
        }
        col.addView(softButton(s("Bagikan ringkasan", "Share summary"), IconDrawable.Kind.FORWARD) {
            shareSummary(today, tot)
        })
        return ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(MATCH, dp(340))
            addView(col)
        }
    }

    private fun showHistory() {
        val c = dialogBox()
        c.addView(tv(s("Riwayat & ringkasan", "History & summary"), 18f, cText, true))
        val holder = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun fill(tab: Int) {
            holder.removeAllViews()
            holder.addView(if (tab == 0) buildHistoryList() else buildSummary())
        }
        c.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12), 0, dp(6))
            addView(segmented(listOf(s("Riwayat", "History"), s("Ringkasan", "Summary")),
                listOf<IconDrawable.Kind?>(IconDrawable.Kind.CLOCK, IconDrawable.Kind.BOLT), 0) { fill(it) })
        })
        c.addView(holder)
        fill(0)
        val d = makeDialog(c)
        c.addView(softButton(s("Tutup", "Close"), IconDrawable.Kind.CHECK) { d.dismiss() })
        d.show()
    }

    // ---------- Pengaturan ----------

    private fun showSettings() {
        val c = dialogBox()
        c.addView(tv(s("Pengaturan", "Settings"), 18f, cText, true))
        val d = makeDialog(c)

        c.addView(tv(s("Tema", "Theme"), 12f, cSub, true).apply { setPadding(0, dp(16), 0, dp(8)) })
        c.addView(segmented(
            listOf(s("Sistem", "System"), s("Terang", "Light"), s("Gelap", "Dark")),
            listOf<IconDrawable.Kind?>(null, IconDrawable.Kind.SUN, IconDrawable.Kind.MOON),
            prefs.getInt("theme", 0)) { save("theme", it); d.dismiss(); recreate() })

        c.addView(tv(s("Bahasa", "Language"), 12f, cSub, true).apply { setPadding(0, dp(16), 0, dp(8)) })
        c.addView(segmented(
            listOf("Indonesia", "English"),
            listOf<IconDrawable.Kind?>(IconDrawable.Kind.GLOBE, IconDrawable.Kind.GLOBE),
            if (isId) 0 else 1) { save("lang", it); d.dismiss(); recreate() })

        c.addView(tv(s("Konfirmasi sebelum mulai", "Confirm before start"), 12f, cSub, true)
            .apply { setPadding(0, dp(16), 0, dp(8)) })
        c.addView(segmented(
            listOf(s("Hidup", "On"), s("Mati", "Off")),
            listOf<IconDrawable.Kind?>(IconDrawable.Kind.CHECK, null),
            if (prefs.getBoolean("confirm", true)) 0 else 1) {
            prefs.edit().putBoolean("confirm", it == 0).apply()
        })

        c.addView(softButton(s("Kunci layar", "Screen lock"), IconDrawable.Kind.LOCK) {
            d.dismiss()
            startActivity(Intent(this, LockActivity::class.java).putExtra("mode", "setup"))
        })
        c.addView(softButton(s("Panduan", "Guide"), IconDrawable.Kind.CHECK) {
            d.dismiss(); Tutorial.show(this, 0)
        })
        c.addView(softButton(s("Periksa pembaruan", "Check for updates"), IconDrawable.Kind.REFRESH) {
            d.dismiss(); Updater.check(this, isId, pal(), true)
        })
        c.addView(softButton(s("Bantuan stabilitas & baterai", "Stability & battery help"), IconDrawable.Kind.BATTERY) {
            d.dismiss(); showBattery()
        })
        c.addView(softButton(s("Salin laporan masalah", "Copy problem report"), IconDrawable.Kind.COPY) {
            copy(report()); toast(s("Laporan disalin. Tempel ke chat dukungan.", "Report copied. Paste it into the support chat."))
        })
        if (License.CONTACT_URL.isNotEmpty()) c.addView(softButton(s("Hubungi dukungan", "Contact support"), IconDrawable.Kind.GLOBE) {
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(License.CONTACT_URL))) } catch (_: Exception) {}
        })
        c.addView(softButton(s("Syarat & Privasi", "Terms & Privacy"), IconDrawable.Kind.SHIELD) { showTerms() })

        var taps = 0
        c.addView(tv("$APP_NAME v$VERSION\n$COPYRIGHT", 11.5f, cSub).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, dp(4))
            setOnClickListener {
                taps++
                if (taps >= 5) {
                    taps = 0
                    toast("Diagnostics in 5 s. Switch to the target screen.")
                    Handler(Looper.getMainLooper()).postDelayed({
                        CleanerService.instance?.dumpScreen()
                    }, 5000)
                }
            }
        })
        c.addView(softButton(s("Tutup", "Close"), IconDrawable.Kind.CHECK) { d.dismiss() })
        d.show()
    }
}

/** Cincin progres: terisi sesuai batas sesi, atau berputar kalau tanpa batas. */
private class RingView(
    ctx: Context, val track: Int, val fg: Int, val textColor: Int, val subColor: Int
) : View(ctx) {
    var progress = -1f
    var paused = false
    var count = 0
    var label = ""
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var angle = 0f

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val stroke = w * 0.065f
        val r = RectF(stroke, stroke, w - stroke, h - stroke)
        p.style = Paint.Style.STROKE
        p.strokeWidth = stroke
        p.strokeCap = Paint.Cap.ROUND
        p.color = track
        c.drawArc(r, 0f, 360f, false, p)
        p.color = fg
        if (progress >= 0f) {
            c.drawArc(r, -90f, 360f * progress.coerceIn(0f, 1f), false, p)
        } else {
            c.drawArc(r, angle, 90f, false, p)
            if (!paused) {
                angle = (angle + 3f) % 360f
                postInvalidateOnAnimation()
            }
        }
        p.style = Paint.Style.FILL
        p.textAlign = Paint.Align.CENTER
        p.color = textColor
        p.textSize = w * 0.26f
        p.typeface = Typeface.DEFAULT_BOLD
        c.drawText(count.toString(), w / 2, h / 2 + p.textSize * 0.18f, p)
        p.color = subColor
        p.textSize = w * 0.075f
        p.typeface = Typeface.DEFAULT
        c.drawText(label, w / 2, h / 2 + p.textSize * 3.2f, p)
=======
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    companion object {
        const val APP_NAME = "Tikcleaner"
        const val VERSION = "1.0.0"
        const val COPYRIGHT = "© 2026 Aeryth Systems × Adanndev. All rights reserved."
        val LIMITS = listOf(0, 50, 100, 250, 500)
    }

    private lateinit var prefs: SharedPreferences
    private lateinit var body: LinearLayout

    private var dark = true
    private var isId = true
    private var cBg = 0
    private var cSurface = 0
    private var cSurface2 = 0
    private var cStroke = 0
    private var cText = 0
    private var cSub = 0
    private var cAccent = 0
    private var cOk = 0

    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    private var appSel = 0
    private var modeSel = 0
    private var speedSel = 1
    private var limitSel = 0
    private var extraTab: EditText? = null
    private var extraUndo: EditText? = null

    private var renderedRunning: Boolean? = null
    private var renderedActive: Boolean? = null
    private var tvCount: TextView? = null
    private var tvStatus: TextView? = null
    private var tvElapsed: TextView? = null
    private var tvAvg: TextView? = null
    private var tvSkip: TextView? = null
    private val ui = Handler(Looper.getMainLooper())
    private val clock = object : Runnable {
        override fun run() {
            if (CleanerService.isRunning) {
                updateLive()
                ui.postDelayed(this, 1000)
            }
        }
    }

    // ---------- Util ----------

    private fun s(id: String, en: String) = if (isId) id else en
    private fun dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()

    private fun shape(color: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

    private fun ripple(d: Drawable, radius: Int): Drawable = RippleDrawable(
        ColorStateList.valueOf(if (dark) 0x22FFFFFF else 0x22000000), d, shape(Color.WHITE, radius))

    private fun tv(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = t
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun save(key: String, v: Int) = prefs.edit().putInt(key, v).apply()

    private fun setupPalette() {
        isId = when (prefs.getInt("lang", -1)) {
            0 -> true
            1 -> false
            else -> Locale.getDefault().language.let { it == "in" || it == "id" }
        }
        dark = when (prefs.getInt("theme", 0)) {
            1 -> false
            2 -> true
            else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        }
        cAccent = Color.parseColor("#FE2C55")   // merah TikTok
        if (dark) {
            cBg = Color.parseColor("#0B0B0E"); cSurface = Color.parseColor("#141418")
            cSurface2 = Color.parseColor("#1C1C22"); cStroke = Color.parseColor("#26262E")
            cText = Color.parseColor("#F4F4F6"); cSub = Color.parseColor("#8E8E99")
            cOk = Color.parseColor("#25F4EE")   // cyan TikTok
        } else {
            cBg = Color.parseColor("#F5F5F7"); cSurface = Color.parseColor("#FFFFFF")
            cSurface2 = Color.parseColor("#F0F0F3"); cStroke = Color.parseColor("#E3E3E8")
            cText = Color.parseColor("#121214"); cSub = Color.parseColor("#6B6B76")
            cOk = Color.parseColor("#0FB5AE")
        }
    }

    private fun card(title: String?, vararg content: View) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(16))
        background = shape(cSurface, 16, cStroke)
        layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(12) }
        if (title != null) addView(tv(title, 12f, cSub, true).apply { setPadding(0, 0, 0, dp(10)) })
        content.forEach { addView(it) }
    }

    private fun segmented(
        labels: List<String>, icons: List<IconDrawable.Kind?>, initial: Int, onSelect: (Int) -> Unit
    ): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = shape(cSurface2, 12)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        val segs = ArrayList<LinearLayout>()
        val texts = ArrayList<TextView>()
        val icos = ArrayList<IconDrawable?>()
        fun paint(sel: Int) {
            segs.forEachIndexed { i, seg ->
                val on = i == sel
                seg.background = if (on) shape(cAccent, 9) else null
                texts[i].setTextColor(if (on) Color.WHITE else cSub)
                texts[i].setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
                icos[i]?.setColor(if (on) Color.WHITE else cSub)
            }
        }
        labels.forEachIndexed { i, label ->
            val seg = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(11), dp(4), dp(11))
                layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
            }
            val kind = icons.getOrNull(i)
            var d: IconDrawable? = null
            if (kind != null) {
                d = IconDrawable(kind, cSub)
                seg.addView(ImageView(this).apply {
                    setImageDrawable(d)
                    layoutParams = LinearLayout.LayoutParams(dp(16), dp(16)).apply { rightMargin = dp(6) }
                })
            }
            val t = tv(label, 12.5f, cSub)
            seg.addView(t)
            seg.setOnClickListener { paint(i); onSelect(i) }
            segs.add(seg); texts.add(t); icos.add(d)
            row.addView(seg)
        }
        paint(initial)
        return row
    }

    private fun bigButton(
        label: String, kind: IconDrawable.Kind, bg: Int, fg: Int, onClick: () -> Unit
    ) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        isClickable = true
        background = ripple(shape(bg, 14), 14)
        layoutParams = LinearLayout.LayoutParams(MATCH, dp(54)).apply { topMargin = dp(6) }
        addView(ImageView(this@MainActivity).apply {
            setImageDrawable(IconDrawable(kind, fg))
            layoutParams = LinearLayout.LayoutParams(dp(20), dp(20)).apply { rightMargin = dp(10) }
        })
        addView(tv(label, 16f, fg, true))
        setOnClickListener { onClick() }
    }

    private fun softButton(label: String, kind: IconDrawable.Kind, onClick: () -> Unit) =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            isClickable = true
            background = ripple(shape(cSurface2, 12, cStroke), 12)
            layoutParams = LinearLayout.LayoutParams(MATCH, dp(46)).apply { topMargin = dp(12) }
            addView(ImageView(this@MainActivity).apply {
                setImageDrawable(IconDrawable(kind, cText))
                layoutParams = LinearLayout.LayoutParams(dp(18), dp(18)).apply { rightMargin = dp(8) }
            })
            addView(tv(label, 14f, cText, true))
            setOnClickListener { onClick() }
        }

    private fun field(hintText: String) = EditText(this).apply {
        hint = hintText
        textSize = 13f
        setTextColor(cText)
        setHintTextColor(cSub)
        background = shape(cSurface2, 10, cStroke)
        setPadding(dp(12), dp(11), dp(12), dp(11))
        setSingleLine()
        layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) }
    }

    // ---------- Lifecycle ----------

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("aeryth", MODE_PRIVATE)
        appSel = prefs.getInt("app", 0)
        modeSel = prefs.getInt("mode", 0)
        speedSel = prefs.getInt("speed", 1)
        limitSel = prefs.getInt("limit", 0)
        setupPalette()

        window.statusBarColor = cBg
        window.navigationBarColor = cBg
        @Suppress("DEPRECATION")
        run {
            var flags = window.decorView.systemUiVisibility
            flags = if (!dark)
                flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            else
                flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv() and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
            window.decorView.systemUiVisibility = flags
        }

        val scroll = ScrollView(this).apply {
            setBackgroundColor(cBg)
            isVerticalScrollBarEnabled = false
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(22), dp(18), dp(28))
        }
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(buildHeader())
        root.addView(body)
        scroll.addView(root)
        setContentView(scroll)

        renderBody()
        if (!prefs.getBoolean("consent", false)) showConsent()
    }

    override fun onResume() {
        super.onResume()
        CleanerService.listener = { refresh() }
        refresh()
        ui.removeCallbacks(clock)
        ui.post(clock)
    }

    override fun onPause() {
        super.onPause()
        CleanerService.listener = null
        ui.removeCallbacks(clock)
    }

    private fun refresh() {
        val running = CleanerService.isRunning
        val active = CleanerService.instance != null
        if (renderedRunning != running || renderedActive != active) {
            renderBody()
            ui.removeCallbacks(clock)
            ui.post(clock)
        } else if (running) updateLive()
    }

    // ---------- Header ----------

    private fun headerButton(kind: IconDrawable.Kind, onClick: () -> Unit) = ImageView(this).apply {
        setImageDrawable(IconDrawable(kind, cText))
        setPadding(dp(10), dp(10), dp(10), dp(10))
        background = ripple(shape(cSurface, 12, cStroke), 12)
        layoutParams = LinearLayout.LayoutParams(dp(42), dp(42)).apply { leftMargin = dp(8) }
        setOnClickListener { onClick() }
    }

    private fun buildHeader() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, 0, 0, dp(18))
        addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
            addView(tv(APP_NAME, 26f, cText, true))
            addView(tv(s("Pembersih aktivitas TikTok", "TikTok activity cleaner"), 12.5f, cSub))
        })
        addView(headerButton(IconDrawable.Kind.CLOCK) { showHistory() })
        addView(headerButton(IconDrawable.Kind.SLIDERS) { showSettings() })
    }

    // ---------- Body ----------

    private fun renderBody() {
        body.removeAllViews()
        tvCount = null; tvStatus = null; tvElapsed = null; tvAvg = null; tvSkip = null
        renderedRunning = CleanerService.isRunning
        renderedActive = CleanerService.instance != null
        if (renderedRunning == true) buildRunning() else buildIdle()
    }

    private fun modeHint(i: Int) = listOf(
        s("Membatalkan like pada video di tab Suka.", "Removes your like from videos in the Liked tab."),
        s("Menghapus video dari tab Favorit.", "Removes videos from the Favorites tab."),
        s("Membatalkan repost pada video di tab Repost.", "Undoes reposts on videos in the Reposts tab.")
    )[i]

    private fun serviceCard(active: Boolean): View {
        if (active) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(ImageView(this@MainActivity).apply {
                    setImageDrawable(IconDrawable(IconDrawable.Kind.CHECK, Color.BLACK))
                    setPadding(dp(7), dp(7), dp(7), dp(7))
                    background = shape(cOk, 20)
                    layoutParams = LinearLayout.LayoutParams(dp(32), dp(32)).apply { rightMargin = dp(12) }
                })
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(tv(s("Layanan aktif", "Service active"), 14f, cText, true))
                    addView(tv(s("Siap digunakan", "Ready to use"), 12f, cSub))
                })
            }
            return card(null, row)
        }
        val head = tv(s("Aktifkan layanan aksesibilitas", "Enable accessibility service"), 15f, cText, true)
        val desc = tv(
            s("Buka Pengaturan Aksesibilitas, pilih $APP_NAME, lalu aktifkan. " +
                "Di Android 13+, jika tombol abu-abu: Info Aplikasi, menu titik tiga, Izinkan setelan terbatas.",
              "Open Accessibility settings, choose $APP_NAME and turn it on. " +
                "On Android 13+, if the switch is greyed out: App info, three-dot menu, Allow restricted settings."),
            12.5f, cSub).apply { setPadding(0, dp(8), 0, 0) }
        val btn = softButton(s("Buka Pengaturan Aksesibilitas", "Open Accessibility Settings"),
            IconDrawable.Kind.ACCESS) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        return card(null, head, desc, btn)
    }

    private fun buildIdle() {
        // Ringkasan sesi terakhir
        if (CleanerService.doneCount > 0 && CleanerService.lastStatus.isNotEmpty()) {
            body.addView(card(s("Sesi terakhir", "Last session"),
                tv(CleanerService.lastStatus, 14f, cText, true),
                tv(s("Dilewati: ", "Skipped: ") + CleanerService.skipCount, 12f, cSub)
                    .apply { setPadding(0, dp(4), 0, 0) }))
        }

        body.addView(serviceCard(renderedActive == true))

        body.addView(card(s("Aplikasi", "App"),
            segmented(listOf("TikTok", "TikTok Lite"),
                listOf<IconDrawable.Kind?>(null, null), appSel) { appSel = it; save("app", it) }))

        val hint = tv(modeHint(modeSel), 12.5f, cSub).apply { setPadding(0, dp(10), 0, 0) }
        body.addView(card(s("Mode", "Mode"),
            segmented(listOf("Unlike", "Unfavorite", "Unrepost"),
                listOf(IconDrawable.Kind.HEART, IconDrawable.Kind.BOOKMARK, IconDrawable.Kind.REPOST),
                modeSel) { modeSel = it; save("mode", it); hint.text = modeHint(it) },
            hint))

        body.addView(card(s("Kecepatan", "Speed"),
            segmented(listOf(s("Aman", "Safe"), s("Cepat", "Fast"), "Turbo"),
                listOf<IconDrawable.Kind?>(null, null, IconDrawable.Kind.BOLT),
                speedSel) { speedSel = it; save("speed", it) },
            tv(s("Waktu tunggu menyesuaikan kondisi jaringan secara otomatis. " +
                    "Kecepatan lebih tinggi meningkatkan risiko pembatasan dari platform.",
                 "Wait times adapt to your network automatically. " +
                    "Higher speed increases the risk of platform restrictions."),
                12f, cSub).apply { setPadding(0, dp(10), 0, 0) }))

        body.addView(card(s("Batas sesi (video)", "Session limit (videos)"),
            segmented(listOf(s("Semua", "All"), "50", "100", "250", "500"),
                listOf<IconDrawable.Kind?>(null, null, null, null, null),
                limitSel) { limitSel = it; save("limit", it) }))

        val et = field(s("Kata kunci tab tambahan (pisah koma)", "Extra tab keywords (comma separated)"))
        val eu = field(s("Label 'Undo repost' tambahan (pisah koma)", "Extra 'Undo repost' labels (comma separated)"))
        extraTab = et; extraUndo = eu
        val advBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            addView(et); addView(eu)
        }
        val advHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(tv(s("Lanjutan", "Advanced"), 14f, cText, true).apply {
                layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
            })
            addView(ImageView(this@MainActivity).apply {
                setImageDrawable(IconDrawable(IconDrawable.Kind.CHEVRON_DOWN, cSub))
                layoutParams = LinearLayout.LayoutParams(dp(20), dp(20))
            })
            setOnClickListener {
                advBody.visibility = if (advBody.visibility == View.GONE) View.VISIBLE else View.GONE
            }
        }
        body.addView(card(null, advHeader, advBody))

        body.addView(bigButton(s("Mulai", "Start"), IconDrawable.Kind.PLAY, cAccent, Color.WHITE) { startSession() })

        body.addView(tv(COPYRIGHT, 11f, cSub).apply {
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(22), dp(8), 0)
        })
    }

    private fun statTile(kind: IconDrawable.Kind, label: String): Pair<View, TextView> {
        val value = tv("-", 16f, cText, true)
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = shape(cSurface2, 12)
            layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f).apply { rightMargin = dp(8) }
            addView(ImageView(this@MainActivity).apply {
                setImageDrawable(IconDrawable(kind, cAccent))
                layoutParams = LinearLayout.LayoutParams(dp(18), dp(18))
            })
            addView(value.apply { setPadding(0, dp(8), 0, 0) })
            addView(tv(label, 11.5f, cSub))
        }
        return tile to value
    }
    private fun buildRunning() {
        val count = tv("0", 48f, cText, true)
        val state = tv("", 13f, cSub).apply { setPadding(0, dp(6), 0, 0) }
        tvCount = count; tvStatus = state

        val (t1, v1) = statTile(IconDrawable.Kind.CLOCK, s("Waktu berjalan", "Elapsed"))
        val (t2, v2) = statTile(IconDrawable.Kind.BOLT, s("Rata-rata / video", "Avg / video"))
        val (t3, v3) = statTile(IconDrawable.Kind.FORWARD, s("Dilewati", "Skipped"))
        tvElapsed = v1; tvAvg = v2; tvSkip = v3
        (t3.layoutParams as LinearLayout.LayoutParams).rightMargin = 0

        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(View(this@MainActivity).apply {
                background = shape(cOk, 5)
                layoutParams = LinearLayout.LayoutParams(dp(10), dp(10)).apply { rightMargin = dp(8) }
            })
            addView(tv(s("Sedang berjalan", "Running"), 13f, cOk, true))
        }
        body.addView(card(null, head, count,
            tv(s("video dibersihkan", "videos cleaned"), 13f, cSub), state))

        body.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(12) }
            addView(t1); addView(t2); addView(t3)
        })

        body.addView(bigButton(s("Berhenti", "Stop"), IconDrawable.Kind.STOP, cSurface2, cAccent) {
            CleanerService.instance?.stopCleaning()
            refresh()
        })
        body.addView(tv(
            s("Tombol berhenti melayang juga tersedia di layar dan bisa digeser.",
              "A floating stop button is also on screen and can be dragged."),
            12f, cSub).apply {
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(16), dp(8), 0)
        })
        updateLive()
    }

    private fun updateLive() {
        val c = CleanerService
        tvCount?.text = c.doneCount.toString()
        tvStatus?.text = c.lastStatus
        val el = (SystemClock.uptimeMillis() - c.startedAt) / 1000
        tvElapsed?.text = String.format(Locale.US, "%02d:%02d", el / 60, el % 60)
        tvAvg?.text = if (c.cycleCount > 0)
            String.format(Locale.US, "%.1f s", c.cycleSum / c.cycleCount / 1000.0) else "-"
        tvSkip?.text = c.skipCount.toString()
    }

    // ---------- Aksi ----------

    private fun startSession() {
        val svc = CleanerService.instance
        if (svc == null) {
            Toast.makeText(this,
                s("Aktifkan layanan aksesibilitas dulu", "Enable the accessibility service first"),
                Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            return
        }
        val pkgs = if (appSel == 0)
            listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill")
        else
            listOf("com.zhiliaoapp.musically.go")
        val launch = pkgs.firstNotNullOfOrNull { packageManager.getLaunchIntentForPackage(it) }
        if (launch == null) {
            Toast.makeText(this,
                s("Aplikasi yang dipilih tidak terpasang", "The selected app is not installed"),
                Toast.LENGTH_LONG).show()
            return
        }

        val tabBase = listOf(
            listOf("liked", "disukai"),
            listOf("favorites", "favorite", "favorit", "bookmark", "saved", "disimpan"),
            listOf("reposts", "repost", "posting ulang")
        )[modeSel]
        val tabIdx = listOf(3, 1, 2)[modeSel]

        fun parse(t: String?) = (t ?: "").split(",")
            .map { it.trim().lowercase() }.filter { it.isNotEmpty() }

        val ok = svc.startCleaning(
            modeSel,
            tabBase + parse(extraTab?.text?.toString()),
            parse(extraUndo?.text?.toString()),
            tabIdx,
            speedSel,
            isId,
            LIMITS[limitSel],
            pkgs
        )
        if (ok) startActivity(launch)
    }

    // ---------- Dialog ----------

    private fun makeDialog(content: View): Dialog {
        val d = Dialog(this)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        d.setContentView(content)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.setLayout((resources.displayMetrics.widthPixels * 0.9f).toInt(), WRAP)
        return d
    }

    private fun dialogBox() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(20), dp(20), dp(18))
        background = shape(cSurface, 20)
    }

    private fun termsText() = s(
        "SYARAT PENGGUNAAN\n" +
            "1. $APP_NAME adalah alat bantu pribadi untuk membersihkan aktivitas akunmu sendiri.\n" +
            "2. Aplikasi ini tidak berafiliasi dengan, didukung, atau disponsori oleh TikTok atau ByteDance.\n" +
            "3. Otomatisasi dapat melanggar ketentuan layanan platform dan berisiko menyebabkan pembatasan atau penangguhan akun. Kamu menggunakannya sepenuhnya atas risiko sendiri.\n" +
            "4. Aplikasi diberikan apa adanya tanpa jaminan. Pengembang tidak bertanggung jawab atas kehilangan data, pembatasan akun, atau kerugian lain.\n" +
            "5. Dilarang digunakan pada akun milik orang lain tanpa izin.\n\n" +
            "KEBIJAKAN PRIVASI\n" +
            "1. Aplikasi tidak mengumpulkan, menyimpan di server, atau mengirim data pribadi apa pun.\n" +
            "2. Layanan Aksesibilitas hanya dipakai saat sesi berjalan, untuk membaca elemen layar aplikasi target dan menyimulasikan ketukan serta geseran.\n" +
            "3. Tangkapan layar diproses di perangkat secara sementara untuk mendeteksi status ikon dan langsung dibuang.\n" +
            "4. Pengaturan dan riwayat sesi hanya tersimpan lokal di perangkatmu dan terhapus saat aplikasi di-uninstall.\n\n" +
            COPYRIGHT,
        "TERMS OF USE\n" +
            "1. $APP_NAME is a personal tool for cleaning up the activity of your own account.\n" +
            "2. This app is not affiliated with, endorsed by, or sponsored by TikTok or ByteDance.\n" +
            "3. Automation may violate the platform's terms of service and may lead to account restrictions or suspension. You use it entirely at your own risk.\n" +
            "4. The app is provided as is, without warranty. The developers are not liable for data loss, account restrictions, or any other damages.\n" +
            "5. Do not use it on accounts you do not own without permission.\n\n" +
            "PRIVACY POLICY\n" +
            "1. The app does not collect, store on servers, or transmit any personal data.\n" +
            "2. The Accessibility service is only used while a session is running, to read on-screen elements of the target app and to simulate taps and swipes.\n" +
            "3. Screenshots are processed temporarily on the device to detect icon states and are discarded immediately.\n" +
            "4. Settings and session history are stored locally on your device only and are removed when the app is uninstalled.\n\n" +
            COPYRIGHT)

    private fun showTerms() {
        val c = dialogBox()
        c.addView(tv(s("Syarat & Privasi", "Terms & Privacy"), 18f, cText, true))
        val sv = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(MATCH, dp(360)).apply { topMargin = dp(12) }
            addView(tv(termsText(), 12.5f, cSub))
        }
        c.addView(sv)
        val d = makeDialog(c)
        c.addView(softButton(s("Tutup", "Close"), IconDrawable.Kind.CHECK) { d.dismiss() })
        d.show()
    }

    private fun showConsent() {
        val c = dialogBox()
        c.addView(tv(s("Izin Aksesibilitas", "Accessibility permission"), 18f, cText, true))
        c.addView(tv(
            s("$APP_NAME memakai layanan Aksesibilitas Android untuk membaca elemen layar aplikasi target, " +
                "mensimulasikan ketukan dan geseran atas perintahmu, serta mengambil tangkapan layar sementara " +
                "untuk mendeteksi status ikon. Tidak ada data yang dikumpulkan atau dikirim ke mana pun. " +
                "Layanan hanya bekerja saat kamu menekan Mulai.",
              "$APP_NAME uses the Android Accessibility service to read the target app's screen elements, " +
                "simulate taps and swipes on your command, and take temporary screenshots to detect icon states. " +
                "No data is collected or sent anywhere. The service only works while you press Start."),
            13.5f, cSub).apply { setPadding(0, dp(12), 0, dp(14)) })
        val d = makeDialog(c)
        d.setCancelable(false)
        c.addView(bigButton(s("Setuju", "Agree"), IconDrawable.Kind.CHECK, cAccent, Color.WHITE) {
            prefs.edit().putBoolean("consent", true).apply()
            d.dismiss()
        })
        c.addView(softButton(s("Baca Syarat & Privasi", "Read Terms & Privacy"), IconDrawable.Kind.SHIELD) { showTerms() })
        c.addView(softButton(s("Tolak", "Decline"), IconDrawable.Kind.STOP) { d.dismiss(); finish() })
        d.show()
    }

    private fun showHistory() {
        val c = dialogBox()
        c.addView(tv(s("Riwayat sesi", "Session history"), 18f, cText, true))
        val lines = (prefs.getString("history", "") ?: "").split("\n").filter { it.isNotBlank() }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (lines.isEmpty()) {
            list.addView(tv(s("Belum ada riwayat.", "No history yet."), 13f, cSub)
                .apply { setPadding(0, dp(14), 0, dp(6)) })
        }
        val fmt = SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault())
        val names = listOf("Unlike", "Unfavorite", "Unrepost")
        lines.forEach { ln ->
            val p = ln.split(";")
            if (p.size >= 6) {
                val ts = p[0].toLongOrNull() ?: 0L
                val dur = p[4].toLongOrNull() ?: 0L
                val reason = when (p[5]) {
                    "done" -> s("Selesai", "Finished")
                    "limit" -> s("Batas tercapai", "Limit reached")
                    "stop" -> s("Dihentikan", "Stopped")
                    else -> s("Terhenti", "Interrupted")
                }
                list.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(12), dp(10), dp(12), dp(10))
                    background = shape(cSurface2, 12)
                    layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) }
                    addView(tv("${names.getOrElse(p[1].toIntOrNull() ?: 0) { "-" }}  ·  ${p[2]} video",
                        14f, cText, true))
                    addView(tv("${fmt.format(Date(ts))}  ·  " +
                        String.format(Locale.US, "%02d:%02d", dur / 60, dur % 60) +
                        "  ·  ${s("lewati", "skipped")} ${p[3]}  ·  $reason", 11.5f, cSub))
                })
            }
        }
        val sv = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(MATCH, if (lines.size > 4) dp(320) else WRAP)
            addView(list)
        }
        c.addView(sv)
        val d = makeDialog(c)
        c.addView(softButton(s("Tutup", "Close"), IconDrawable.Kind.CHECK) { d.dismiss() })
        d.show()
    }

    private fun showSettings() {
        val c = dialogBox()
        c.addView(tv(s("Pengaturan", "Settings"), 18f, cText, true))
        val d = makeDialog(c)

        c.addView(tv(s("Tema", "Theme"), 12f, cSub, true).apply { setPadding(0, dp(16), 0, dp(8)) })
        c.addView(segmented(
            listOf(s("Sistem", "System"), s("Terang", "Light"), s("Gelap", "Dark")),
            listOf<IconDrawable.Kind?>(null, IconDrawable.Kind.SUN, IconDrawable.Kind.MOON),
            prefs.getInt("theme", 0)) {
            save("theme", it); d.dismiss(); recreate()
        })

        c.addView(tv(s("Bahasa", "Language"), 12f, cSub, true).apply { setPadding(0, dp(16), 0, dp(8)) })
        c.addView(segmented(
            listOf("Indonesia", "English"),
            listOf<IconDrawable.Kind?>(IconDrawable.Kind.GLOBE, IconDrawable.Kind.GLOBE),
            if (isId) 0 else 1) {
            save("lang", it); d.dismiss(); recreate()
        })

        c.addView(softButton(s("Syarat & Privasi", "Terms & Privacy"), IconDrawable.Kind.SHIELD) { showTerms() })

        var taps = 0
        c.addView(tv("$APP_NAME v$VERSION\n$COPYRIGHT", 11.5f, cSub).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(20), 0, dp(6))
            setOnClickListener {
                taps++
                if (taps >= 5) {
                    taps = 0
                    Toast.makeText(this@MainActivity,
                        "Diagnostics in 5 s. Switch to the target screen.", Toast.LENGTH_LONG).show()
                    Handler(Looper.getMainLooper()).postDelayed({
                        CleanerService.instance?.dumpScreen()
                    }, 5000)
                }
            }
        })
        c.addView(softButton(s("Tutup", "Close"), IconDrawable.Kind.CHECK) { d.dismiss() })
        d.show()
>>>>>>> branch 'main' of https://github.com/itsreallyryuu/Tiktok-Cleaner.git
    }
}