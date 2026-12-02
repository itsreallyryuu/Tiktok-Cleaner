package com.app.tiktokcleaner

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.Window
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Ikon tanda tanya (bantuan) tanpa emoji. */
class HelpDrawable(private val color: Int) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        val s = minOf(b.width(), b.height()).toFloat()
        val cx = b.exactCenterX()
        val cy = b.exactCenterY()
        paint.color = color
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = s * 0.08f
        canvas.drawCircle(cx, cy, s * 0.42f, paint)
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = s * 0.56f
        canvas.drawText("?", cx, cy + s * 0.2f, paint)
    }
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

object Tutorial {

    private class Step(
        val title: String, val body: String,
        val actLabel: String? = null, val act: (() -> Unit)? = null,
        val check: (() -> Boolean)? = null, val okText: String = "", val noText: String = ""
    )

    @Suppress("UNUSED_PARAMETER")
    fun show(a: Activity, startTrack: Int) {
        val p = Ui.pal(a)
        fun s(id: String, en: String) = if (p.id) id else en
        fun dp(v: Int) = Ui.dp(a, v)
        val ui = Handler(Looper.getMainLooper())

        val steps = listOf(
            Step(s("Aktifkan layanan aksesibilitas", "Turn on the accessibility service"),
                s("1. Ketuk tombol di bawah.\n2. Cari 'Tikcleaner' di daftar, lalu ketuk.\n3. Nyalakan sakelarnya dan setujui.\n\nLayanan ini yang menekan dan menggeser layar TikTok untukmu.",
                  "1. Tap the button below.\n2. Find 'Tikcleaner' in the list and tap it.\n3. Turn the switch on and accept.\n\nThis service taps and swipes TikTok for you."),
                s("Buka Pengaturan Aksesibilitas", "Open Accessibility Settings"),
                { a.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                { CleanerService.instance != null }, s("Sudah aktif", "Active"), s("Belum aktif", "Not active yet")),
            Step(s("Kalau sakelar abu-abu", "If the switch is greyed out"),
                s("Di Android 13 ke atas, aplikasi dari luar Play Store diblokir dulu.\n\n1. Ketuk tombol di bawah (Info Aplikasi).\n2. Ketuk titik tiga di pojok kanan atas.\n3. Pilih 'Izinkan setelan terbatas'.\n4. Kembali ke langkah 1 dan nyalakan sakelarnya.",
                  "On Android 13+, apps installed outside the Play Store are restricted first.\n\n1. Tap the button below (App info).\n2. Tap the three dots at the top right.\n3. Choose 'Allow restricted settings'.\n4. Go back to step 1 and turn the switch on."),
                s("Buka Info Aplikasi", "Open App Info"),
                { a.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.packageName}"))) }),
            Step(s("Agar tidak dimatikan sistem", "So the system does not stop it"),
                s("Ketuk tombol, lalu pilih 'Tikcleaner' dan 'Tanpa pembatasan' (atau 'Izinkan'). Lakukan juga untuk TikTok. Di Xiaomi/Oppo/Vivo, izinkan juga Autostart.",
                  "Tap the button, then choose 'Tikcleaner' and 'No restrictions' (or 'Allow'). Do the same for TikTok. On Xiaomi/Oppo/Vivo, also allow Autostart."),
                s("Buka Pengaturan Baterai", "Open Battery Settings"),
                {
                    try { a.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                    catch (e: Exception) { a.startActivity(Intent(Settings.ACTION_SETTINGS)) }
                },
                { try { (a.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(a.packageName) } catch (e: Exception) { false } },
                s("Tidak dibatasi", "Unrestricted"), s("Masih dibatasi", "Still restricted")),
            Step(s("Pilih aplikasi, mode, kecepatan", "Choose app, mode, speed"),
                s("Di layar utama:\n• Aplikasi: TikTok atau TikTok Lite.\n• Mode: Unlike (batal suka), Unfavorite (hapus favorit), atau Unrepost (batal repost).\n• Simpan video: hapus semua, simpan yang terbaru, atau pilih manual.\n• Batas sesi: semua, atau isi angka sendiri.\n• Kecepatan: mulai dari 'Aman'. Turbo lebih berisiko dibatasi TikTok.",
                  "On the main screen:\n• App: TikTok or TikTok Lite.\n• Mode: Unlike, Unfavorite, or Unrepost.\n• Keep videos: remove all, keep the newest, or choose manually.\n• Session limit: all, or enter a number.\n• Speed: start with 'Safe'. Turbo is more likely to be limited by TikTok.")),
            Step(s("Tekan Mulai", "Press Start"),
                s("Tikcleaner membuka TikTok, masuk ke profil, memilih tab yang sesuai, membuka video pertama, lalu menghapus satu per satu sambil menggulir.\n\nPanel kecil melayang di layar: tombol jeda, tombol berhenti, dan jumlah yang sudah dihapus. Panelnya bisa digeser.\n\nSaat berjalan, TikTok harus tampil di layar. Kalau kamu pindah ke aplikasi lain, prosesnya berhenti sementara dan lanjut sendiri saat TikTok dibuka lagi. Untuk berjalan di latar belakang, pakai HP lama atau emulator.",
                  "Tikcleaner opens TikTok, goes to your profile, picks the matching tab, opens the first video, then removes items one by one while scrolling.\n\nA small panel floats on screen: pause, stop, and the removed count. You can drag it.\n\nTikTok must stay on screen while it runs. If you switch to another app it pauses and resumes when TikTok comes back. To run in the background, use a spare phone or an emulator.")),
            Step(s("Kalau ada masalah", "If something goes wrong"),
                s("• Koneksi lemah: aplikasi menunggu sendiri (maksimal 5 menit tanpa kemajuan).\n• TikTok menampilkan peringatan 'terlalu cepat': aplikasi jeda sendiri.\n• Ada yang aneh: Pengaturan lalu 'Salin laporan masalah', kirim ke dukungan.",
                  "• Weak connection: it waits by itself (max 5 minutes with no progress).\n• TikTok shows a 'too fast' warning: it pauses by itself.\n• Something odd: Settings, then 'Copy problem report', send to support.")))

        var step = 0
        var checkFn: (() -> Boolean)? = null
        var okText = ""
        var noText = ""
        var statusView: TextView? = null
        var statusIcon: ImageView? = null

        val box = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(16))
            background = Ui.shape(a, p.surface, 22)
        }
        val body = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        d.setContentView(box)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.setLayout((a.resources.displayMetrics.widthPixels * 0.94f).toInt(), Ui.WRAP)

        lateinit var render: () -> Unit
        render = {
            val st = steps[step]
            body.removeAllViews()
            checkFn = st.check
            okText = st.okText; noText = st.noText

            val dots = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            dots.addView(Ui.tv(a, s("LANGKAH ${step + 1} DARI ${steps.size}", "STEP ${step + 1} OF ${steps.size}"),
                11f, p.sub, true).apply { layoutParams = LinearLayout.LayoutParams(0, Ui.WRAP, 1f) })
            for (i in steps.indices) dots.addView(View(a).apply {
                background = Ui.shape(a, if (i == step) p.accent else p.surface2, 5)
                layoutParams = LinearLayout.LayoutParams(dp(if (i == step) 16 else 8), dp(8)).apply { leftMargin = dp(4) }
            })
            body.addView(dots)
            body.addView(Ui.tv(a, st.title, 18f, p.text, true).apply { setPadding(0, dp(12), 0, dp(8)) })
            body.addView(ScrollView(a).apply {
                layoutParams = LinearLayout.LayoutParams(Ui.MATCH, dp(250))
                addView(Ui.tv(a, st.body, 13.5f, p.sub).apply { setLineSpacing(0f, 1.15f) })
            })
            if (st.act != null && st.actLabel != null)
                body.addView(Ui.button(a, p, st.actLabel, IconDrawable.Kind.GLOBE, true, 46) { st.act.invoke() })
            statusView = null; statusIcon = null
            if (st.check != null) {
                val row = LinearLayout(a).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(10), 0, 0)
                }
                val ic = Ui.icon(a, IconDrawable.Kind.CLOCK, p.sub, 18).apply {
                    (layoutParams as LinearLayout.LayoutParams).rightMargin = dp(8)
                }
                val tx = Ui.tv(a, "", 13f, p.sub, true)
                row.addView(ic); row.addView(tx)
                body.addView(row)
                statusView = tx; statusIcon = ic
            }
            val nav = LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP).apply { topMargin = dp(12) }
            }
            if (step > 0) nav.addView(Ui.button(a, p, s("Kembali", "Back"), IconDrawable.Kind.CHEVRON_UP, false, 46, 1f) {
                step--; render()
            })
            val last = step == steps.size - 1
            nav.addView(Ui.button(a, p, if (last) s("Selesai", "Done") else s("Lanjut", "Next"),
                IconDrawable.Kind.CHECK, true, 46, 1f) {
                if (last) d.dismiss() else { step++; render() }
            })
            body.addView(nav)
        }

        box.addView(Ui.tv(a, s("Panduan", "Guide"), 20f, p.text, true).apply { setPadding(0, 0, 0, dp(10)) })
        box.addView(body)
        render()

        val poll = object : Runnable {
            override fun run() {
                val f = checkFn
                if (f != null) {
                    val ok = try { f() } catch (e: Exception) { false }
                    statusView?.text = if (ok) okText else noText
                    statusView?.setTextColor(if (ok) p.cyan else p.sub)
                    statusIcon?.setImageDrawable(IconDrawable(if (ok) IconDrawable.Kind.CHECK else IconDrawable.Kind.CLOCK,
                        if (ok) p.cyan else p.sub))
                }
                ui.postDelayed(this, 800)
            }
        }
        d.setOnShowListener { ui.post(poll) }
        d.setOnDismissListener { ui.removeCallbacks(poll) }
        d.show()
    }
}