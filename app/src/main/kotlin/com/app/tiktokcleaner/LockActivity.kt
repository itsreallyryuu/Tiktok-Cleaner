package com.app.tiktokcleaner

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class LockActivity : Activity() {

    private lateinit var p: Pal
    private var setup = false
    private var thenLock = false
    private var fp = true
    private var auto = false
    private var ret = 60
    private var holdCred = false
    private var bioAsked = false
    private var etOld: EditText? = null
    private var etNew: EditText? = null
    private var etNew2: EditText? = null
    private var errView: TextView? = null
    private var btnOpen: View? = null
    private var cancelBio: CancellationSignal? = null
    private val ui = Handler(Looper.getMainLooper())
    private val retValues = listOf(0, 30, 60, 180)
    private val ticker = object : Runnable {
        override fun run() { updateLockout(); ui.postDelayed(this, 1000) }
    }

    private fun s(id: String, en: String) = if (p.id) id else en
    private fun dp(v: Int) = Ui.dp(this, v)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        p = Ui.pal(this)
        setup = intent.getStringExtra("mode") == "setup"
        thenLock = intent.getBooleanExtra("thenLock", false)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        window.statusBarColor = p.bg
        window.navigationBarColor = p.bg
        fp = LockStore.useFp(this)
        auto = LockStore.auto(this)
        ret = LockStore.autoReturn(this)
        if (!setup && !LockStore.hasPin(this)) { ScreenLock.unlock(); finish(); return }
        build()
        ui.postDelayed({ if (!isFinishing) finish() }, 90_000L)   // jangan menggantung selamanya
    }

    override fun onStart() {
        super.onStart()
        if (!setup) ScreenLock.setUnlocking(true)
    }

    override fun onResume() {
        super.onResume()
        if (!setup) {
            ui.removeCallbacks(ticker)
            ui.post(ticker)
            if (!bioAsked && fp && LockStore.bioAvailable(this) && LockStore.remainingMs(this) == 0L) {
                bioAsked = true
                ui.postDelayed({ startBio() }, 350)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        ui.removeCallbacks(ticker)
        if (!setup && !holdCred) ScreenLock.setUnlocking(false)
    }

    override fun onDestroy() {
        cancelBio?.cancel()
        if (!setup && !holdCred) ScreenLock.setUnlocking(false)
        super.onDestroy()
    }

    // ---------- Tampilan ----------

    private fun pw(hintText: String) = EditText(this).apply {
        hint = hintText
        textSize = 15f
        setTextColor(p.text)
        setHintTextColor(p.sub)
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        background = Ui.shape(this@LockActivity, p.surface2, 12, p.stroke)
        setPadding(dp(14), dp(13), dp(14), dp(13))
        setSingleLine()
        layoutParams = LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP).apply { topMargin = dp(10) }
    }

    private fun section(col: LinearLayout, title: String, note: String) {
        col.addView(Ui.tv(this, title, 11f, p.sub, true).apply { setPadding(0, dp(18), 0, dp(6)) })
        if (note.isNotEmpty()) col.addView(Ui.tv(this, note, 12f, p.sub).apply { setPadding(0, dp(8), 0, 0) })
    }

    private fun build() {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(48), dp(24), dp(32))
        }
        col.addView(Ui.icon(this, IconDrawable.Kind.LOCK, android.graphics.Color.WHITE, 40).apply {
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = Ui.grad(this@LockActivity, p, 40)
            layoutParams = LinearLayout.LayoutParams(dp(72), dp(72))
        })
        col.addView(Ui.tv(this, if (setup) s("Kunci layar", "Screen lock")
        else s("Layar terkunci", "Screen locked"), 22f, p.text, true).apply { setPadding(0, dp(18), 0, dp(4)) })
        col.addView(Ui.tv(this, if (setup) s("Atur kata sandi, sidik jari, dan perilaku kunci saat sesi berjalan.",
            "Set the password, fingerprint, and lock behavior while a session runs.")
        else s("Masukkan kata sandi atau pakai sidik jari.", "Enter your password or use your fingerprint."),
            13f, p.sub).apply { gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(8)) })

        if (setup) buildSetup(col) else buildUnlock(col)

        setContentView(ScrollView(this).apply {
            setBackgroundColor(p.bg)
            isVerticalScrollBarEnabled = false
            addView(col)
        })
    }

    private fun addErr(col: LinearLayout) {
        errView = Ui.tv(this, "", 12.5f, p.accent, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
        }
        col.addView(errView)
    }

    private fun buildUnlock(col: LinearLayout) {
        etOld = pw(s("Kata sandi", "Password"))
        col.addView(etOld)
        addErr(col)
        btnOpen = Ui.button(this, p, s("Buka kunci", "Unlock"), IconDrawable.Kind.LOCK, true, 52) { doUnlock() }
        col.addView(btnOpen)
        if (fp && LockStore.bioAvailable(this))
            col.addView(Ui.button(this, p, s("Pakai sidik jari", "Use fingerprint"), IconDrawable.Kind.SHIELD, false, 48) { startBio() })
        col.addView(Ui.button(this, p, s("Lupa kata sandi?", "Forgot password?"), IconDrawable.Kind.REFRESH, false, 44) { forgot() })
        col.addView(Ui.button(this, p, s("Tutup", "Close"), IconDrawable.Kind.CHEVRON_DOWN, false, 44) { finish() })
        updateLockout()
    }

    private fun buildSetup(col: LinearLayout) {
        val hasOld = LockStore.hasPin(this)
        section(col, s("KATA SANDI", "PASSWORD"), "")
        if (hasOld) {
            etOld = pw(s("Kata sandi lama (wajib untuk mengubah apa pun)", "Current password (required to change anything)"))
            col.addView(etOld)
        }
        etNew = pw(if (hasOld) s("Kata sandi baru (kosongkan kalau tidak diganti)", "New password (leave empty to keep)")
        else s("Kata sandi (minimal 4 karakter)", "Password (at least 4 characters)"))
        etNew2 = pw(s("Ulangi kata sandi", "Repeat password"))
        col.addView(etNew); col.addView(etNew2)

        if (LockStore.bioAvailable(this)) {
            section(col, s("SIDIK JARI", "FINGERPRINT"), "")
            col.addView(Ui.segmented(this, p, listOf(s("Mati", "Off"), s("Hidup", "On")),
                listOf<IconDrawable.Kind?>(null, IconDrawable.Kind.SHIELD), if (fp) 1 else 0) { fp = it == 1 })
        }

        section(col, s("KUNCI FOKUS OTOMATIS SAAT MULAI", "AUTO FOCUS LOCK ON START"),
            "")
        col.addView(Ui.segmented(this, p, listOf(s("Mati", "Off"), s("Hidup", "On")),
            listOf<IconDrawable.Kind?>(null, IconDrawable.Kind.LOCK), if (auto) 1 else 0) { auto = it == 1 })
        col.addView(Ui.tv(this, s("Hidup: layar tidak bisa disentuh dan tidak bisa keluar dari TikTok sampai kamu membuka kunci dengan kata sandi atau sidik jari. " +
            "Mati: kamu bebas keluar, dan kunci tetap bisa dinyalakan manual dari garis tipis di tepi kanan layar TikTok.",
            "On: the screen cannot be touched and TikTok cannot be left until you unlock with your password or fingerprint. " +
                "Off: you can leave freely, and the lock can still be turned on manually from the thin line on the right edge of TikTok."),
            12f, p.sub).apply { setPadding(0, dp(8), 0, 0) })

        section(col, s("KEMBALI OTOMATIS KE TIKTOK", "AUTO RETURN TO TIKTOK"), "")
        col.addView(Ui.segmented(this, p,
            listOf(s("Mati", "Off"), s("30 dtk", "30 s"), s("1 mnt", "1 min"), s("3 mnt", "3 min")),
            listOf<IconDrawable.Kind?>(null, null, null, null),
            retValues.indexOf(ret).coerceAtLeast(0)) { ret = retValues[it] })
        col.addView(Ui.tv(this, s("Dipakai saat kunci mati: kalau kamu meninggalkan TikTok selama sesi berjalan, TikTok dibawa kembali setelah waktu ini. " +
            "Tidak berlaku saat sesi dijeda atau layar mati.",
            "Used when the lock is off: if you leave TikTok while a session runs, TikTok is brought back after this time. " +
                "Does not apply while the session is paused or the screen is off."),
            12f, p.sub).apply { setPadding(0, dp(8), 0, 0) })

        addErr(col)
        col.addView(Ui.button(this, p, s("Simpan", "Save"), IconDrawable.Kind.CHECK, true, 52) { save() })
        if (hasOld) col.addView(Ui.button(this, p, s("Hapus kata sandi", "Remove password"), IconDrawable.Kind.TRASH, false, 44) { remove() })
        col.addView(Ui.button(this, p, s("Batal", "Cancel"), IconDrawable.Kind.CHEVRON_DOWN, false, 44) { finish() })
    }

    private fun err(m: String) { errView?.text = m }

    // ---------- Aksi ----------

    private fun succeed() {
        cancelBio?.cancel()
        ScreenLock.unlock()
        Toast.makeText(this, s("Kunci dibuka", "Unlocked"), Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun doUnlock() {
        if (LockStore.remainingMs(this) > 0) { updateLockout(); return }
        val t = etOld?.text?.toString() ?: ""
        if (LockStore.check(this, t)) succeed()
        else {
            etOld?.setText("")
            val left = LockStore.triesLeft(this)
            err(if (left > 0) s("Kata sandi salah. Sisa percobaan: $left", "Wrong password. Tries left: $left")
            else s("Terlalu banyak percobaan.", "Too many attempts."))
            updateLockout()
        }
    }

    private fun updateLockout() {
        val ms = LockStore.remainingMs(this)
        val b = btnOpen ?: return
        if (ms > 0) {
            b.isEnabled = false; b.alpha = 0.4f
            err(s("Terlalu banyak percobaan. Coba lagi dalam ${(ms + 999) / 1000} detik.",
                "Too many attempts. Try again in ${(ms + 999) / 1000} s."))
        } else if (!b.isEnabled) {
            b.isEnabled = true; b.alpha = 1f; err("")
        }
    }

    private fun save() {
        val hasOld = LockStore.hasPin(this)
        if (hasOld && !LockStore.check(this, etOld?.text?.toString() ?: "")) {
            err(s("Kata sandi lama salah.", "Current password is wrong.")); return
        }
        val a = etNew?.text?.toString() ?: ""
        val b = etNew2?.text?.toString() ?: ""
        if (a.isNotEmpty() || b.isNotEmpty()) {
            if (a.length < 4) { err(s("Minimal 4 karakter.", "At least 4 characters.")); return }
            if (a != b) { err(s("Pengulangan tidak sama.", "The two entries do not match.")); return }
            LockStore.set(this, a)
        } else if (!hasOld && (auto || thenLock)) {
            err(s("Isi kata sandi dulu untuk memakai Kunci Fokus.", "Enter a password first to use Focus Lock.")); return
        }
        LockStore.setUseFp(this, fp)
        LockStore.setAuto(this, auto && LockStore.hasPin(this))
        LockStore.setAutoReturn(this, ret)
        Toast.makeText(this, s("Pengaturan disimpan", "Settings saved"), Toast.LENGTH_SHORT).show()
        if (thenLock) ScreenLock.lock()
        finish()
    }

    private fun remove() {
        if (!LockStore.check(this, etOld?.text?.toString() ?: "")) {
            err(s("Isi kata sandi lama dengan benar dulu.", "Enter the current password correctly first.")); return
        }
        LockStore.clear(this)
        LockStore.setAuto(this, false)
        Toast.makeText(this, s("Kata sandi dihapus", "Password removed"), Toast.LENGTH_SHORT).show()
        finish()
    }

    // Sidik jari (framework BiometricPrompt, Android 9+)
    private fun startBio() {
        if (Build.VERSION.SDK_INT < 28 || !LockStore.bioAvailable(this)) return
        if (LockStore.remainingMs(this) > 0) return
        cancelBio?.cancel()
        val cancel = CancellationSignal()
        cancelBio = cancel
        try {
            val b = BiometricPrompt.Builder(this)
                .setTitle(s("Buka kunci Tikcleaner", "Unlock Tikcleaner"))
                .setSubtitle(s("Tempelkan jarimu", "Touch the sensor"))
                .setNegativeButton(s("Batal", "Cancel"), mainExecutor) { _, _ -> }
            if (Build.VERSION.SDK_INT >= 30)
                b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            b.build().authenticate(cancel, mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                    runOnUiThread { succeed() }
                }
            })
        } catch (_: Exception) {}
    }

    // Lupa kata sandi: verifikasi dengan kunci layar bawaan HP, lalu kata sandi aplikasi dihapus
    private fun forgot() {
        val kg = getSystemService(KeyguardManager::class.java)
        val i = kg?.createConfirmDeviceCredentialIntent(
            s("Verifikasi kunci layar HP", "Verify your phone lock"),
            s("Untuk menghapus kata sandi Tikcleaner", "To remove the Tikcleaner password"))
        if (i == null) {
            Toast.makeText(this, s("HP ini tidak punya kunci layar bawaan, jadi tidak bisa direset dari sini.",
                "This phone has no screen lock, so it cannot be reset from here."), Toast.LENGTH_LONG).show()
            return
        }
        holdCred = true
        ScreenLock.setUnlocking(true)
        @Suppress("DEPRECATION")
        startActivityForResult(i, 77)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        holdCred = false
        if (requestCode == 77 && resultCode == RESULT_OK) {
            LockStore.clear(this)
            LockStore.setAuto(this, false)
            succeed()
        }
    }
}