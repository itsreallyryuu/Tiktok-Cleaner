package com.app.tiktokcleaner

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.biometrics.BiometricManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Penyimpanan kata sandi kunci layar (hanya hash PBKDF2 + salt, tidak pernah teks asli). */
object LockStore {
    private fun sp(c: Context) = c.getSharedPreferences("aeryth", Context.MODE_PRIVATE)

    private fun hash(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 12000, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded
    }

    fun hasPin(c: Context) = sp(c).contains("lk_h")

    fun set(c: Context, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        sp(c).edit()
            .putString("lk_s", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("lk_h", Base64.encodeToString(hash(pin, salt), Base64.NO_WRAP))
            .putInt("lk_f", 0).putLong("lk_u", 0L).apply()
    }

    fun clear(c: Context) {
        sp(c).edit().remove("lk_s").remove("lk_h").putInt("lk_f", 0).putLong("lk_u", 0L).apply()
    }

    fun remainingMs(c: Context): Long =
        (sp(c).getLong("lk_u", 0L) - System.currentTimeMillis()).coerceAtLeast(0L)

    fun triesLeft(c: Context): Int = (5 - sp(c).getInt("lk_f", 0)).coerceAtLeast(0)

    fun check(c: Context, pin: String): Boolean {
        if (remainingMs(c) > 0) return false
        val s = sp(c)
        val salt = Base64.decode(s.getString("lk_s", "") ?: "", Base64.NO_WRAP)
        val want = Base64.decode(s.getString("lk_h", "") ?: "", Base64.NO_WRAP)
        val ok = want.isNotEmpty() && MessageDigest.isEqual(hash(pin, salt), want)
        val e = s.edit()
        if (ok) e.putInt("lk_f", 0).putLong("lk_u", 0L)
        else {
            val f = s.getInt("lk_f", 0) + 1
            e.putInt("lk_f", f)
            if (f >= 5) e.putLong("lk_u", System.currentTimeMillis() + minOf(600_000L, 30_000L shl minOf(f - 5, 5)))
        }
        e.apply()
        return ok
    }

    fun useFp(c: Context) = sp(c).getBoolean("lk_fp", true)
    fun setUseFp(c: Context, v: Boolean) { sp(c).edit().putBoolean("lk_fp", v).apply() }
    fun auto(c: Context) = sp(c).getBoolean("lk_auto", false)
    fun setAuto(c: Context, v: Boolean) { sp(c).edit().putBoolean("lk_auto", v).apply() }

    /** Detik sebelum TikTok dibawa kembali (saat kunci mati dan pengguna keluar). 0 = mati. */
    fun autoReturn(c: Context) = sp(c).getInt("lk_ret", 60)
    fun setAutoReturn(c: Context, v: Int) { sp(c).edit().putInt("lk_ret", v).apply() }

    fun bioAvailable(c: Context): Boolean {
        if (Build.VERSION.SDK_INT < 28) return false
        return try {
            when {
                Build.VERSION.SDK_INT >= 30 -> {
                    val bm = c.getSystemService(BiometricManager::class.java)
                    bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
                        BiometricManager.BIOMETRIC_SUCCESS
                }
                Build.VERSION.SDK_INT >= 29 -> {
                    val bm = c.getSystemService(BiometricManager::class.java)
                    @Suppress("DEPRECATION")
                    bm.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
                }
                else -> c.packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
            }
        } catch (e: Exception) { false }
    }
}

/**
 * Kunci Fokus (seperti mode game): layar tidak bisa disentuh dan TikTok tidak bisa ditinggalkan
 * sampai pengguna membuka kunci dengan kata sandi / sidik jari.
 * Ketukan Tikcleaner sendiri dijamin lolos: penghalang dibuka lebih awal sebelum tiap ketukan,
 * jedanya makin panjang kalau HP menahan, metode diganti, dan kunci dimatikan sendiri kalau tetap gagal.
 * Kalau kunci mati: pengguna bebas keluar, dan TikTok dibawa kembali setelah waktu yang dipilih.
 */
object ScreenLock {
    var locked = false
    var tamper = 0

    private val lh = Handler(Looper.getMainLooper())
    private var svc: AccessibilityService? = null

    // penghalang sentuhan
    private var blocker: View? = null
    private var blockerLp: WindowManager.LayoutParams? = null
    private var touchable = true
    private var method = 0                 // 0 = ubah flag jendela, 1 = lepas/pasang jendela
    private var passCount = 0
    private var unlocking = false
    private var unlockUntil = 0L
    private var forceOpen = false          // telepon masuk
    private var leadMs = 170L
    private var lastOpenAt = 0L
    private var gestureEnd = 0L
    private var swallowAt = 0L
    private var swallowStreak = 0
    private var broken = false
    private var lastHint = 0L
    private var lastTouch = 0L
    private var lockedAt = 0L
    private var lastBack = 0L
    private var awaySince = 0L
    private var loopN = 0
    private var lastTikTok = "com.zhiliaoapp.musically"
    private var sessionOn = false
    private var keep2 = false
    private var indo = true
    private val tiktok = listOf(
        "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.zhiliaoapp.musically.go")

    // panel tersembunyi di tepi kanan
    private var dock: LinearLayout? = null
    private var tray: LinearLayout? = null
    private var bar: View? = null
    private var tvInfo: TextView? = null
    private var btnPause: ImageView? = null
    private var btnLock: ImageView? = null
    private var expanded = false
    private var collapseAt = 0L

    private fun s(id: String, en: String) = if (indo) id else en
    private fun dp(v: Int): Int = ((svc?.resources?.displayMetrics?.density ?: 3f) * v + 0.5f).toInt()
    private fun wm() = svc!!.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private fun toast(m: String) { svc?.let { Toast.makeText(it, m, Toast.LENGTH_LONG).show() } }

    // ---------- Siklus sesi (dipanggil dari CleanerService) ----------

    fun onStart(sv: AccessibilityService, keepMode: Int) {
        svc = sv
        sessionOn = true
        tamper = 0; locked = false; broken = false
        method = 0; passCount = 0; unlocking = false; forceOpen = false
        leadMs = 170L; swallowStreak = 0; awaySince = 0L; expanded = false
        keep2 = keepMode == 2
        indo = Ui.pal(sv).id
        removeBlocker()
        removeDock()
        lh.removeCallbacks(loopR)
        if (!keep2) {                          // mode "Pilih manual" memakai panel lama (Simpan/Hapus)
            hideOldPanel(sv)
            showDock()
        }
        lh.post(loopR)
        if (!keep2 && LockStore.auto(sv) && LockStore.hasPin(sv)) lock()
    }

    fun onEnd() {
        val n = tamper
        sessionOn = false
        locked = false; unlocking = false; forceOpen = false; passCount = 0; expanded = false
        lh.removeCallbacks(loopR)
        removeBlocker()
        removeDock()
        if (n > 0) toast(s("Selama terkunci ada $n percobaan menyentuh layar / keluar dari TikTok.",
            "While locked there were $n attempts to touch the screen / leave TikTok."))
        tamper = 0
    }

    // Menyembunyikan panel melayang lama (terang-terangan) milik CleanerService
    private fun hideOldPanel(sv: AccessibilityService) {
        try {
            val m = sv.javaClass.getDeclaredMethod("hideOverlay")
            m.isAccessible = true
            m.invoke(sv)
        } catch (_: Throwable) {}
    }

    // ---------- Kunci / buka ----------

    fun lock(): Boolean {
        val sv = svc ?: return false
        if (!sessionOn) return false
        if (locked) return true
        if (keep2) {
            toast(s("Kunci tidak bisa dipakai bersama 'Pilih manual'.", "Lock cannot be used together with 'Choose'."))
            return false
        }
        if (broken) {
            toast(s("Kunci Fokus nonaktif untuk sesi ini (HP menahan ketukan otomatis).",
                "Focus Lock is off for this session (the phone held back automatic taps)."))
            return false
        }
        if (!LockStore.hasPin(sv)) { openActivity("setup", true); return false }
        locked = true
        tamper = 0; passCount = 0; forceOpen = false; unlocking = false; swallowStreak = 0
        lockedAt = SystemClock.uptimeMillis()
        addBlocker()
        applyTouch()
        bringDockFront()
        refreshDock()
        return true
    }

    fun unlock() {
        unlocking = false
        if (!locked) return
        val n = tamper
        locked = false
        removeBlocker()
        refreshDock()
        if (n > 0) toast(s("Selama terkunci ada $n percobaan menyentuh layar / keluar dari TikTok.",
            "While locked there were $n attempts to touch the screen / leave TikTok."))
        tamper = 0
    }

    /** Dipanggil LockActivity: selama layar buka-kunci tampil, penghalang dilepas dan penjaga diam. */
    fun setUnlocking(on: Boolean, ms: Long = 120_000L) {
        unlocking = on
        unlockUntil = if (on) SystemClock.uptimeMillis() + ms else 0L
        applyTouch()
    }

    private fun openActivity(mode: String, thenLock: Boolean = false) {
        val sv = svc ?: return
        try {
            sv.startActivity(Intent(sv, LockActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                .putExtra("mode", mode).putExtra("thenLock", thenLock))
        } catch (_: Exception) {}
    }

    private fun askUnlock() {
        setUnlocking(true)
        openActivity("unlock")
    }

    // ---------- Penghalang sentuhan ----------

    private fun wantBlock(): Boolean = locked && !broken && !unlocking && !forceOpen && passCount == 0

    private fun applyTouch() {
        if (!locked || broken) return
        val block = wantBlock()
        if (method == 0) {
            if (blocker == null) addBlocker()
            setTouchable(block)
        } else {
            if (block) {
                if (blocker == null) { addBlocker(); bringDockFront() }
            } else removeBlocker()
        }
    }

    private fun addBlocker() {
        val sv = svc ?: return
        if (blocker != null) return
        val v = View(sv)
        v.setOnTouchListener { _, e ->
            if (e.actionMasked == MotionEvent.ACTION_DOWN) onBlockedTouch()
            true
        }
        val lp = WindowManager.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT)
        touchable = true
        try { wm().addView(v, lp); blocker = v; blockerLp = lp } catch (_: Exception) {}
    }

    private fun removeBlocker() {
        val v = blocker ?: return
        try { wm().removeView(v) } catch (_: Exception) {}
        blocker = null; blockerLp = null
    }

    private fun setTouchable(t: Boolean) {
        val v = blocker ?: return
        val lp = blockerLp ?: return
        if (t == touchable) return
        touchable = t
        lp.flags = if (t) lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        else lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        try { wm().updateViewLayout(v, lp) } catch (_: Exception) {}
    }

    private fun onBlockedTouch() {
        val now = SystemClock.uptimeMillis()
        if (now < gestureEnd) { swallowAt = now; return }       // ketukan Tikcleaner sendiri yang tertahan
        if (now - lastTouch > 1500L) { lastTouch = now; tamper++ }
        if (now - lastHint > 12000L) {
            lastHint = now
            toast(s("Layar terkunci. Ketuk garis di tepi kanan, lalu gembok, untuk membuka.",
                "Screen locked. Tap the line on the right edge, then the lock, to unlock."))
        }
    }

    // ---------- Jalur ketukan Tikcleaner (dipanggil dari CleanerService.gesture) ----------

    /** Membuka penghalang. Mengembalikan jeda (ms) sebelum gesture boleh dikirim. */
    fun openForGesture(ms: Long): Long {
        if (!locked || broken) return 0L
        val now = SystemClock.uptimeMillis()
        passCount++
        lastOpenAt = now
        gestureEnd = maxOf(gestureEnd, now + leadMs + ms + 500L)
        applyTouch()
        return leadMs
    }

    /** Dipanggil setelah gesture selesai / dibatalkan / gagal dikirim. */
    fun gestureDone() {
        if (passCount > 0) passCount--
        if (!locked || broken) return
        if (lastOpenAt > 0L && swallowAt >= lastOpenAt) {
            swallowAt = 0L
            swallowStreak++
            leadMs = minOf(700L, leadMs * 3 / 2 + 40L)
            Log.d("TC", "kunci: ketukan otomatis tertahan ($swallowStreak), jeda=$leadMs metode=$method")
            if (swallowStreak == 2 && method == 0) { method = 1; removeBlocker() }
            if (swallowStreak >= 5) { failSafe(); return }
        } else swallowStreak = 0
        lh.postDelayed({ applyTouch() }, 120L)
    }

    private fun failSafe() {
        broken = true
        val was = locked
        locked = false
        removeBlocker()
        refreshDock()
        if (was) toast(s("Kunci Fokus dimatikan: HP ini menahan ketukan otomatis, jadi pembersihan tetap jalan.",
            "Focus Lock turned off: this phone holds back automatic taps, so cleaning keeps running."))
    }

    // ---------- Penjaga ----------

    private val loopR = object : Runnable {
        override fun run() {
            if (!sessionOn) return
            loopN++
            val now = SystemClock.uptimeMillis()
            if (expanded && now > collapseAt) { expanded = false; tray?.visibility = View.GONE }
            if (unlocking && now > unlockUntil) { unlocking = false; applyTouch() }
            if (passCount > 0 && now > gestureEnd + 3000L) { passCount = 0; applyTouch() }
            refreshDock()
            val sv = svc
            if (sv != null && (locked || loopN % 3 == 0)) {
                try { guardCheck(sv, now) } catch (_: Throwable) {}
            }
            lh.postDelayed(this, 500L)
        }
    }

    private fun isCall(p: String) = p.contains("incallui") || p.contains("dialer") ||
        p == "com.android.phone" || p == "com.android.server.telecom" || p.contains("emergency")

    private fun guardCheck(sv: AccessibilityService, now: Long) {
        val pm = sv.getSystemService(Context.POWER_SERVICE) as PowerManager
        val km = sv.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (!pm.isInteractive || km.isKeyguardLocked) { awaySince = 0L; return }
        val pkg = sv.rootInActiveWindow?.packageName?.toString() ?: return

        val call = isCall(pkg)
        if (call != forceOpen) { forceOpen = call; applyTouch() }
        if (call) { awaySince = 0L; return }
        if (pkg in tiktok) { lastTikTok = pkg; awaySince = 0L; return }

        if (locked) {
            // Terkunci: tidak boleh ke mana pun, termasuk layar Tikcleaner sendiri (kecuali sedang membuka kunci)
            if (unlocking && pkg == sv.packageName) return
            if (unlocking && now < unlockUntil) return
            if (now - lockedAt < 2500L) return
            if (now - lastBack < 800L) return
            lastBack = now
            tamper++
            if (pkg == "com.android.systemui" && Build.VERSION.SDK_INT >= 31)
                sv.performGlobalAction(AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
            returnToTikTok(sv)
            refreshDock()
            return
        }

        // Kunci mati: pengguna bebas keluar; setelah waktu yang dipilih, TikTok dibawa kembali
        if (pkg == sv.packageName) { awaySince = 0L; return }
        val sec = LockStore.autoReturn(sv)
        if (sec <= 0 || !CleanerService.isRunning || CleanerService.paused || CleanerService.awaiting) {
            awaySince = 0L
            return
        }
        if (awaySince == 0L) awaySince = now
        else if (now - awaySince >= sec * 1000L) {
            returnToTikTok(sv)
            awaySince = now
        }
    }

    private fun returnToTikTok(sv: AccessibilityService) {
        val i = sv.packageManager.getLaunchIntentForPackage(lastTikTok)
            ?: tiktok.firstNotNullOfOrNull { sv.packageManager.getLaunchIntentForPackage(it) } ?: return
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { sv.startActivity(i) } catch (_: Exception) {}
    }

    // ---------- Panel tersembunyi di tepi kanan ----------

    private fun circle(kind: IconDrawable.Kind, bg: String, onClick: () -> Unit): ImageView {
        val sv = svc!!
        return ImageView(sv).apply {
            setImageDrawable(IconDrawable(kind, Color.WHITE))
            setPadding(dp(9), dp(9), dp(9), dp(9))
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor(bg)) }
            layoutParams = LinearLayout.LayoutParams(dp(38), dp(38)).apply { rightMargin = dp(6) }
            setOnClickListener {
                collapseAt = SystemClock.uptimeMillis() + 5000L
                onClick()
            }
        }
    }

    private fun showDock() {
        val sv = svc ?: return
        removeDock()
        val root = LinearLayout(sv).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val tr = LinearLayout(sv).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(6), dp(4), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F2141418"))
                cornerRadius = dp(22).toFloat()
            }
            visibility = if (expanded) View.VISIBLE else View.GONE
        }
        val bp = circle(IconDrawable.Kind.PAUSE, "#2A2A33") {
            if (locked) askUnlock() else CleanerService.instance?.togglePause()
        }
        val bs = circle(IconDrawable.Kind.STOP, "#FE2C55") {
            if (locked) askUnlock() else CleanerService.instance?.stopCleaning()
        }
        val bl = circle(IconDrawable.Kind.LOCK, "#2A2A33") {
            if (locked) askUnlock() else lock()
        }
        val info = TextView(sv).apply {
            setTextColor(Color.WHITE)
            textSize = 12.5f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(2), 0, dp(8), 0)
        }
        tr.addView(bp); tr.addView(bs); tr.addView(bl); tr.addView(info)

        val r = dp(8).toFloat()
        val b = View(sv).apply {
            layoutParams = LinearLayout.LayoutParams(dp(14), dp(64))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#55FFFFFF"))
                cornerRadii = floatArrayOf(r, r, 0f, 0f, 0f, 0f, r, r)
            }
            setOnClickListener {
                expanded = !expanded
                collapseAt = SystemClock.uptimeMillis() + 5000L
                tr.visibility = if (expanded) View.VISIBLE else View.GONE
                refreshDock()
            }
        }
        root.addView(tr); root.addView(b)

        val lp = WindowManager.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 0
            y = (sv.resources.displayMetrics.heightPixels * 0.28f).toInt()
        }
        try {
            wm().addView(root, lp)
            dock = root; tray = tr; bar = b; tvInfo = info; btnPause = bp; btnLock = bl
            refreshDock()
        } catch (_: Exception) {}
    }

    private fun removeDock() {
        val d = dock ?: return
        try { wm().removeView(d) } catch (_: Exception) {}
        dock = null; tray = null; bar = null; tvInfo = null; btnPause = null; btnLock = null
    }

    // Panel harus selalu di atas penghalang (supaya tetap bisa disentuh saat terkunci)
    private fun bringDockFront() {
        if (dock != null && !keep2) showDock()
    }

    private fun refreshDock() {
        val sv = svc ?: return
        if (dock == null) return
        tvInfo?.text = s("Hapus", "Removed") + " ${CleanerService.doneCount}" + when {
            broken -> "  ·  " + s("Kunci nonaktif", "Lock off")
            locked -> "  ·  " + s("Terkunci", "Locked") + (if (tamper > 0) " $tamper" else "")
            else -> ""
        }
        btnPause?.setImageDrawable(IconDrawable(
            if (CleanerService.paused) IconDrawable.Kind.PLAY else IconDrawable.Kind.PAUSE, Color.WHITE))
        btnLock?.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor(if (locked) "#FE2C55" else "#2A2A33"))
        }
        val r = 8f * sv.resources.displayMetrics.density
        bar?.background = GradientDrawable().apply {
            setColor(Color.parseColor(if (locked) "#99FE2C55" else "#55FFFFFF"))
            cornerRadii = floatArrayOf(r, r, 0f, 0f, 0f, 0f, r, r)
        }
    }
}