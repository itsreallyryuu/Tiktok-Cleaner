package com.app.tiktokcleaner

import android.app.Activity
import android.app.Dialog
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Window
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.io.File
import java.lang.ref.WeakReference
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

object Updater {
    private const val REPO = "itsreallyryuu/Tiktok-Cleaner"
    private const val ACTION = "com.app.tiktokcleaner.INSTALL_RESULT"

    private class Info(
        val code: Long, val name: String, val url: String,
        val sha: String, val force: Boolean, val notes: String
    )

    private val ui = Handler(Looper.getMainLooper())
    private var receiver: BroadcastReceiver? = null
    private var appCtx: Context? = null
    private var actRef: WeakReference<Activity>? = null
    private var busy = false
    private var pending: Info? = null

    private fun toast(c: Context, m: String) = Toast.makeText(c, m, Toast.LENGTH_LONG).show()

    private fun curCode(c: Context): Long {
        val installed = try {
            val pi = c.packageManager.getPackageInfo(c.packageName, 0)
            if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong()
        } catch (e: Exception) { 0L }
        return maxOf(installed, MainActivity.VERSION_CODE.toLong())
    }

    // ---------- Cek pembaruan ----------

    @Suppress("UNUSED_PARAMETER")
    fun check(a: Activity, indo: Boolean, pal: IntArray, manual: Boolean) {
        if (busy) return
        val sp = a.getSharedPreferences("aeryth", Context.MODE_PRIVATE)
        if (!manual && System.currentTimeMillis() - sp.getLong("up_last", 0L) < 6L * 3600_000L) return
        busy = true
        actRef = WeakReference(a)
        appCtx = a.applicationContext
        if (manual) toast(a, if (indo) "Memeriksa pembaruan..." else "Checking for updates...")
        val ctx = a.applicationContext
        Thread {
            val info = fetch(ctx, indo)
            ui.post {
                busy = false
                val act = actRef?.get()
                if (act == null || act.isFinishing || act.isDestroyed) return@post
                if (info == null || info.code <= 0L) {
                    if (manual) toast(act, if (indo) "Tidak bisa memeriksa pembaruan. Periksa koneksi internet."
                    else "Could not check for updates. Check your connection.")
                    return@post
                }
                sp.edit().putLong("up_last", System.currentTimeMillis()).apply()
                if (info.code > curCode(act)) showUpdate(act, indo, info)
                else if (manual) toast(act, if (indo) "Sudah versi terbaru (v${MainActivity.VERSION})"
                else "You are on the latest version (v${MainActivity.VERSION})")
            }
        }.start()
    }

    private fun fetch(c: Context, indo: Boolean): Info? {
        for (b in listOf("main", "master")) {
            try {
                val u = URL("https://raw.githubusercontent.com/$REPO/$b/version.json?t=${System.currentTimeMillis()}")
                val conn = u.openConnection() as HttpURLConnection
                conn.connectTimeout = 10000
                conn.readTimeout = 15000
                conn.setRequestProperty("Cache-Control", "no-cache")
                if (conn.responseCode != 200) { conn.disconnect(); continue }
                val txt = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val j = JSONObject(txt)
                if (j.has("config")) {
                    c.getSharedPreferences("aeryth", Context.MODE_PRIVATE).edit()
                        .putString("rc", j.getJSONObject("config").toString()).apply()
                }
                val notes = j.optString(if (indo) "notes_id" else "notes_en", j.optString("notes_id", ""))
                return Info(j.optLong("versionCode", 0L), j.optString("versionName", ""),
                    j.optString("apkUrl", ""), j.optString("sha256", "").trim().lowercase(),
                    j.optBoolean("force", false), notes)
            } catch (_: Exception) {}
        }
        return null
    }

    // ---------- Dialog ----------

    private fun mk(a: Activity, p: Pal): Pair<Dialog, LinearLayout> {
        val box = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(a, 20), Ui.dp(a, 20), Ui.dp(a, 20), Ui.dp(a, 16))
            background = Ui.shape(a, p.surface, 22)
        }
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        d.setContentView(box)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.setLayout((a.resources.displayMetrics.widthPixels * 0.92f).toInt(),
            LinearLayout.LayoutParams.WRAP_CONTENT)
        return d to box
    }

    private fun showUpdate(a: Activity, indo: Boolean, info: Info) {
        val p = Ui.pal(a)
        val (d, box) = mk(a, p)
        d.setCancelable(!info.force)
        box.addView(Ui.tv(a, if (indo) "Pembaruan tersedia" else "Update available", 19f, p.text, true))
        box.addView(Ui.tv(a, "v${info.name} (${info.code})  ·  " +
            (if (indo) "kamu memakai v" else "you have v") + MainActivity.VERSION, 12.5f, p.accent, true)
            .apply { setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 8)) })
        if (info.notes.isNotBlank()) box.addView(ScrollView(a).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.MATCH, Ui.dp(a, 150))
            addView(Ui.tv(a, info.notes, 13f, p.sub))
        })
        if (info.force) box.addView(Ui.tv(a, if (indo) "Pembaruan ini wajib dipasang untuk melanjutkan."
        else "This update is required to continue.", 12f, p.accent).apply { setPadding(0, Ui.dp(a, 8), 0, 0) })
        box.addView(Ui.button(a, p, if (indo) "Perbarui sekarang" else "Update now",
            IconDrawable.Kind.DOWNLOAD, true, 50) { d.dismiss(); startUpdate(a, indo, info) })
        if (!info.force) box.addView(Ui.button(a, p, if (indo) "Nanti" else "Later",
            IconDrawable.Kind.CHEVRON_DOWN, false, 44) { d.dismiss() })
        d.show()
    }

    private fun startUpdate(a: Activity, indo: Boolean, info: Info) {
        if (info.url.isBlank()) {
            toast(a, if (indo) "Link unduhan (apkUrl) belum diisi di version.json" else "apkUrl is empty in version.json")
            return
        }
        if (Build.VERSION.SDK_INT >= 26 && !a.packageManager.canRequestPackageInstalls()) {
            pending = info
            val p = Ui.pal(a)
            val (d, box) = mk(a, p)
            box.addView(Ui.tv(a, if (indo) "Izin pemasangan" else "Install permission", 19f, p.text, true))
            box.addView(Ui.tv(a, if (indo) "Android perlu izin 'Instal aplikasi tidak dikenal' untuk Tikcleaner agar bisa memasang pembaruan. " +
                "Ketuk Buka pengaturan, aktifkan izinnya, lalu kembali ke sini. Unduhan akan lanjut sendiri."
            else "Android needs the 'Install unknown apps' permission for Tikcleaner to install updates. " +
                "Tap Open settings, turn it on, then come back. The download continues by itself.",
                13f, p.sub).apply { setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 6)) })
            box.addView(Ui.button(a, p, if (indo) "Buka pengaturan" else "Open settings", IconDrawable.Kind.SHIELD, true, 50) {
                d.dismiss()
                try {
                    a.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${a.packageName}")))
                } catch (_: Exception) { a.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
            })
            box.addView(Ui.button(a, p, if (indo) "Batal" else "Cancel", IconDrawable.Kind.CHEVRON_DOWN, false, 44) {
                pending = null; d.dismiss()
            })
            d.show()
            return
        }
        download(a, indo, info)
    }

    /** Dipanggil MainActivity.onResume: lanjutkan unduhan setelah izin diberikan. */
    fun resumePending(a: Activity, indo: Boolean) {
        val i = pending ?: return
        if (Build.VERSION.SDK_INT >= 26 && !a.packageManager.canRequestPackageInstalls()) return
        pending = null
        actRef = WeakReference(a)
        download(a, indo, i)
    }

    private fun showFail(a: Activity, indo: Boolean, info: Info, msg: String) {
        val p = Ui.pal(a)
        val (d, box) = mk(a, p)
        box.addView(Ui.tv(a, if (indo) "Pembaruan gagal" else "Update failed", 19f, p.text, true))
        box.addView(Ui.tv(a, msg, 13f, p.sub).apply { setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 6)) })
        if (info.url.isNotBlank()) box.addView(Ui.button(a, p, if (indo) "Unduh lewat browser" else "Download via browser",
            IconDrawable.Kind.GLOBE, true, 48) {
            d.dismiss()
            try { a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.url))) } catch (_: Exception) {}
        })
        box.addView(Ui.button(a, p, if (indo) "Tutup" else "Close", IconDrawable.Kind.CHECK, false, 44) { d.dismiss() })
        d.show()
    }

    // ---------- Unduh ----------

    private fun download(a: Activity, indo: Boolean, info: Info) {
        val p = Ui.pal(a)
        val (d, box) = mk(a, p)
        d.setCancelable(false)
        val cancel = AtomicBoolean(false)
        box.addView(Ui.tv(a, if (indo) "Mengunduh pembaruan..." else "Downloading update...", 18f, p.text, true))
        val bar = ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            isIndeterminate = true
            progressTintList = ColorStateList.valueOf(p.accent)
            indeterminateTintList = ColorStateList.valueOf(p.accent)
            layoutParams = LinearLayout.LayoutParams(Ui.MATCH, Ui.dp(a, 8)).apply {
                topMargin = Ui.dp(a, 14); bottomMargin = Ui.dp(a, 8)
            }
        }
        val tvp: TextView = Ui.tv(a, "", 12.5f, p.sub)
        box.addView(bar); box.addView(tvp)
        box.addView(Ui.button(a, p, if (indo) "Batal" else "Cancel", IconDrawable.Kind.STOP, false, 44) {
            cancel.set(true); d.dismiss()
        })
        d.show()

        val ctx = a.applicationContext
        Thread {
            val f = File(ctx.cacheDir, "update.apk")
            try {
                var u = URL(info.url)
                var hops = 0
                var conn: HttpURLConnection
                while (true) {
                    conn = u.openConnection() as HttpURLConnection
                    conn.instanceFollowRedirects = false
                    conn.connectTimeout = 15000
                    conn.readTimeout = 30000
                    conn.setRequestProperty("User-Agent", "Tikcleaner-Updater")
                    val code = conn.responseCode
                    if (code in 301..308 && hops < 6) {
                        val loc = conn.getHeaderField("Location") ?: break
                        u = URL(u, loc)
                        conn.disconnect()
                        hops++
                        continue
                    }
                    break
                }
                if (conn.responseCode != 200) throw Exception("HTTP ${conn.responseCode}")
                val total = conn.contentLengthLong
                val md = MessageDigest.getInstance("SHA-256")
                conn.inputStream.use { inp ->
                    f.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var read = 0L
                        var lastPct = -1
                        var n = inp.read(buf)
                        while (n != -1) {
                            if (cancel.get()) throw InterruptedException()
                            out.write(buf, 0, n)
                            md.update(buf, 0, n)
                            read += n
                            if (total > 0) {
                                val pct = (read * 100 / total).toInt()
                                if (pct != lastPct) {
                                    lastPct = pct
                                    ui.post { bar.isIndeterminate = false; bar.progress = pct; tvp.text = "$pct%" }
                                }
                            } else {
                                val mb = read / 1048576
                                ui.post { tvp.text = "$mb MB" }
                            }
                            n = inp.read(buf)
                        }
                    }
                }
                conn.disconnect()
                val got = md.digest().joinToString("") { "%02x".format(it) }
                val isZip = f.length() > 100_000L && f.inputStream().use { it.read() == 'P'.code && it.read() == 'K'.code }
                ui.post {
                    d.dismiss()
                    when {
                        !isZip -> { f.delete(); showFail(a, indo, info, if (indo)
                            "File yang diunduh bukan APK. Periksa apkUrl di version.json (harus link langsung ke file APK)."
                        else "The downloaded file is not an APK. Check apkUrl in version.json (it must be a direct link to the APK).") }
                        info.sha.isNotEmpty() && got != info.sha -> { f.delete(); showFail(a, indo, info, if (indo)
                            "File unduhan tidak cocok dengan sha256 di version.json (rusak atau salah file)."
                        else "The downloaded file does not match the sha256 in version.json (corrupted or wrong file).") }
                        else -> install(a, indo, f, info)
                    }
                }
            } catch (e: InterruptedException) {
                f.delete()
            } catch (e: Exception) {
                f.delete()
                ui.post {
                    d.dismiss()
                    showFail(a, indo, info, (if (indo) "Gagal mengunduh: " else "Download failed: ") + (e.message ?: ""))
                }
            }
        }.start()
    }

    // ---------- Pasang ----------

    private fun unregister() {
        val r = receiver ?: return
        try { appCtx?.unregisterReceiver(r) } catch (_: Exception) {}
        receiver = null
    }

    private fun register(a: Activity, indo: Boolean, info: Info) {
        unregister()
        val ctx = a.applicationContext
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)
                val msg = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: ""
                val act = actRef?.get()
                when (st) {
                    PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                        @Suppress("DEPRECATION")
                        val conf = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                        if (conf != null) {
                            conf.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            try { c.startActivity(conf) } catch (_: Exception) {}
                        }
                    }
                    PackageInstaller.STATUS_SUCCESS -> {
                        toast(c, if (indo) "Pembaruan terpasang" else "Update installed")
                        unregister()
                    }
                    PackageInstaller.STATUS_FAILURE_ABORTED -> {
                        toast(c, if (indo) "Pemasangan dibatalkan" else "Installation cancelled")
                        unregister()
                    }
                    else -> {
                        unregister()
                        val human = when {
                            msg.contains("INCOMPATIBLE", true) || msg.contains("signature", true) ->
                                if (indo) "Tanda tangan (keystore) APK baru berbeda dengan aplikasi yang terpasang, jadi Android menolak update. " +
                                    "Rilis berikutnya harus dibuat dengan keystore yang sama. Untuk sekarang, uninstall aplikasi lalu pasang APK baru."
                                else "The new APK is signed with a different key than the installed app, so Android rejected the update. " +
                                    "Build the next releases with the same keystore. For now, uninstall the app and install the new APK."
                            msg.contains("DOWNGRADE", true) ->
                                if (indo) "Versi di APK lebih rendah atau sama dengan yang terpasang. Naikkan versionCode di module.toml."
                                else "The APK version is lower than or equal to the installed one. Raise versionCode in module.toml."
                            msg.contains("STORAGE", true) ->
                                if (indo) "Ruang penyimpanan tidak cukup." else "Not enough storage space."
                            else -> (if (indo) "Pemasangan gagal" else "Installation failed") + " ($st) $msg"
                        }
                        if (act != null && !act.isFinishing && !act.isDestroyed) showFail(act, indo, info, human)
                        else toast(c, human)
                    }
                }
            }
        }
        receiver = r
        val f = IntentFilter(ACTION)
        if (Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(r, f, 4)   // 4 = RECEIVER_NOT_EXPORTED
        else ctx.registerReceiver(r, f)
    }

    private fun install(a: Activity, indo: Boolean, f: File, info: Info) {
        try {
            register(a, indo, info)
            val pi = a.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            params.setAppPackageName(a.packageName)
            if (Build.VERSION.SDK_INT >= 31) {
                params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            val id = pi.createSession(params)
            val s = pi.openSession(id)
            try {
                f.inputStream().use { inp ->
                    s.openWrite("tikcleaner.apk", 0, f.length()).use { out ->
                        inp.copyTo(out)
                        s.fsync(out)
                    }
                }
                val intent = Intent(ACTION).setPackage(a.packageName)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                val pend = PendingIntent.getBroadcast(a, id, intent, flags)
                toast(a, if (indo) "Menyiapkan pemasangan..." else "Preparing installation...")
                s.commit(pend.intentSender)
            } catch (e: Exception) {
                try { s.abandon() } catch (_: Exception) {}
                throw e
            } finally {
                try { s.close() } catch (_: Exception) {}
            }
        } catch (e: Exception) {
            unregister()
            showFail(a, indo, info, (if (indo) "Gagal memasang: " else "Install failed: ") + (e.message ?: ""))
        }
    }
}