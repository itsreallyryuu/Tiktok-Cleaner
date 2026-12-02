package com.app.tiktokcleaner

import android.app.Activity
import android.app.Dialog
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

object Updater {
    private const val RAW = "https://raw.githubusercontent.com/itsreallyryuu/Tiktok-Cleaner/"
    private val BRANCHES = listOf("main", "master")
    private val ui = Handler(Looper.getMainLooper())
    private var busy = false

    private class Info(
        val code: Int, val name: String, val apk: String,
        val notes: String, val force: Boolean, val sha: String
    )

    private fun http(u: String): String? = try {
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 6000; c.readTimeout = 8000
        if (c.responseCode == 200) c.inputStream.bufferedReader().use { it.readText() } else null
    } catch (e: Exception) { null }

    // Ambil version.json; simpan juga "config" (kata kunci jarak jauh) untuk service
    private fun fetch(ctx: Context, indo: Boolean): Info? {
        for (b in BRANCHES) {
            val txt = http("$RAW$b/version.json?t=${System.currentTimeMillis()}") ?: continue
            try {
                val o = JSONObject(txt)
                ctx.getSharedPreferences("aeryth", Context.MODE_PRIVATE).edit()
                    .putString("rc", (o.optJSONObject("config") ?: JSONObject()).toString()).apply()
                return Info(
                    o.optInt("versionCode", 0), o.optString("versionName", ""),
                    o.optString("apkUrl", ""),
                    o.optString(if (indo) "notes_id" else "notes_en", o.optString("notes", "")),
                    o.optBoolean("force", false), o.optString("sha256", "")
                )
            } catch (e: Exception) { }
        }
        return null
    }

    /** pal = [surface, text, sub, accent, surface2] */
    fun check(a: Activity, indo: Boolean, pal: IntArray, manual: Boolean) {
        if (busy) return
        busy = true
        Thread {
            val info = fetch(a, indo)
            ui.post {
                busy = false
                if (a.isFinishing) return@post
                when {
                    info == null -> if (manual) toast(a,
                        if (indo) "Tidak bisa memeriksa pembaruan" else "Could not check for updates")
                    info.code > MainActivity.VERSION_CODE && info.apk.isNotEmpty() ->
                        showDialog(a, info, indo, pal)
                    else -> if (manual) toast(a,
                        if (indo) "Sudah versi terbaru" else "You're up to date")
                }
            }
        }.start()
    }

    private fun toast(c: Context, m: String) = Toast.makeText(c, m, Toast.LENGTH_LONG).show()

    private fun showDialog(a: Activity, i: Info, indo: Boolean, p: IntArray) {
        fun dp(v: Int) = (v * a.resources.displayMetrics.density + 0.5f).toInt()
        fun tv(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(a).apply {
            text = t; textSize = size; setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }
        fun btn(t: String, bg: Int, fg: Int, top: Int) = TextView(a).apply {
            text = t; textSize = 15f; setTextColor(fg); gravity = Gravity.CENTER
            setTypeface(typeface, Typeface.BOLD)
            background = GradientDrawable().apply { setColor(bg); cornerRadius = dp(12).toFloat() }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48))
                .apply { topMargin = dp(top) }
        }

        val box = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(18))
            background = GradientDrawable().apply { setColor(p[0]); cornerRadius = dp(20).toFloat() }
        }
        box.addView(tv(if (indo) "Pembaruan tersedia" else "Update available", 18f, p[1], true))
        box.addView(tv("v${i.name}", 13f, p[3], true).apply { setPadding(0, dp(2), 0, dp(10)) })
        if (i.notes.isNotBlank()) box.addView(tv(i.notes, 13f, p[2]))
        val bar = ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; visibility = android.view.View.GONE
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(8))
                .apply { topMargin = dp(14) }
        }
        box.addView(bar)
        val bUpdate = btn(if (indo) "Perbarui sekarang" else "Update now", p[3], Color.WHITE, 16)
        val bLater = btn(if (indo) "Nanti" else "Later", p[4], p[1], 8)
        box.addView(bUpdate)
        if (!i.force) box.addView(bLater)

        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        d.setContentView(box)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.setLayout((a.resources.displayMetrics.widthPixels * 0.9f).toInt(),
            ViewGroup.LayoutParams.WRAP_CONTENT)
        d.setCancelable(!i.force)
        bLater.setOnClickListener { d.dismiss() }

        bUpdate.setOnClickListener {
            if (Build.VERSION.SDK_INT >= 26 && !a.packageManager.canRequestPackageInstalls()) {
                toast(a, if (indo) "Izinkan 'Pasang aplikasi tidak dikenal' lalu coba lagi"
                    else "Allow 'Install unknown apps' then try again")
                a.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${a.packageName}")))
                return@setOnClickListener
            }
            bUpdate.isEnabled = false
            bUpdate.text = if (indo) "Mengunduh..." else "Downloading..."
            bar.visibility = android.view.View.VISIBLE
            download(a, i, bar) { f ->
                if (f == null) {
                    toast(a, if (indo) "Unduhan gagal atau file rusak" else "Download failed or file corrupted")
                    bUpdate.isEnabled = true
                    bUpdate.text = if (indo) "Coba lagi" else "Retry"
                } else {
                    bUpdate.text = if (indo) "Memasang..." else "Installing..."
                    install(a, f)
                }
            }
        }
        d.show()
    }

    private fun download(a: Activity, i: Info, bar: ProgressBar, done: (File?) -> Unit) {
        Thread {
            var out: File? = null
            try {
                val c = URL(i.apk).openConnection() as HttpURLConnection
                c.connectTimeout = 10000; c.readTimeout = 15000
                val total = c.contentLengthLong
                val f = File(a.cacheDir, "update.apk")
                c.inputStream.use { ins ->
                    f.outputStream().use { os ->
                        val buf = ByteArray(32768)
                        var read = 0L
                        var n: Int
                        while (ins.read(buf).also { n = it } > 0) {
                            os.write(buf, 0, n); read += n
                            if (total > 0) { val pr = (read * 100 / total).toInt(); ui.post { bar.progress = pr } }
                        }
                    }
                }
                out = if (i.sha.isEmpty()) f else {
                    val md = MessageDigest.getInstance("SHA-256")
                    f.inputStream().use { s ->
                        val b = ByteArray(32768); var n: Int
                        while (s.read(b).also { n = it } > 0) md.update(b, 0, n)
                    }
                    val hex = md.digest().joinToString("") { "%02x".format(it) }
                    if (hex.equals(i.sha, true)) f else null
                }
            } catch (e: Exception) { out = null }
            ui.post { done(out) }
        }.start()
    }

    // Pasang lewat PackageInstaller (tanpa FileProvider / dependency)
    private fun install(a: Activity, f: File) {
        val ctx = a.applicationContext
        try {
            val pi = ctx.packageManager.packageInstaller
            val id = pi.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
            val act = ctx.packageName + ".INSTALL_RESULT"
            val rcv = object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) {
                    when (i.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)) {
                        PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                            @Suppress("DEPRECATION")
                            val conf = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                            if (conf != null) {
                                conf.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                c.startActivity(conf)
                            }
                        }
                        PackageInstaller.STATUS_SUCCESS -> {}
                        else -> toast(c, i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Install failed")
                    }
                }
            }
            val filt = IntentFilter(act)
            if (Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(rcv, filt, Context.RECEIVER_NOT_EXPORTED)
            else ctx.registerReceiver(rcv, filt)
            pi.openSession(id).use { s ->
                f.inputStream().use { ins ->
                    s.openWrite("apk", 0, f.length()).use { os -> ins.copyTo(os); s.fsync(os) }
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                val pend = PendingIntent.getBroadcast(ctx, id, Intent(act).setPackage(ctx.packageName), flags)
                s.commit(pend.intentSender)
            }
        } catch (e: Exception) {
            toast(ctx, "Install error: ${e.message}")
        }
    }
}