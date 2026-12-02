package com.app.tiktokcleaner

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
<<<<<<< HEAD
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TreeSet
import kotlin.math.abs
import kotlin.random.Random

class CleanerService : AccessibilityService() {

    companion object {
        var instance: CleanerService? = null
        var listener: (() -> Unit)? = null
        var lastStatus = ""
        var isRunning = false
        var paused = false
        var awaiting = false
        var doneCount = 0
        var keptCount = 0
        var skipCount = 0
        var failCount = 0
        var cycleCount = 0
        var cycleSum = 0L
        var startedAt = 0L
        var pausedMs = 0L
        var pauseStart = 0L
        var limitTotal = 0
        var nudgeAt = 0L
        var nudgeProg = 0L
        var holdUntil = 0L

        private val logBuf = ArrayList<String>()
        fun logTail(n: Int = 60): String =
            synchronized(logBuf) { logBuf.takeLast(n).joinToString("\n") }

        fun pausedNow(): Long = pausedMs + (if (paused) SystemClock.uptimeMillis() - pauseStart else 0L)

        // Titik lanjut: ada sesi yang terputus (HP restart / aplikasi dimatikan sistem)?
        fun ckPending(c: Context): Boolean {
            val sp = c.getSharedPreferences("aeryth", Context.MODE_PRIVATE)
            if (!sp.getBoolean("ck_run", false)) return false
            if (System.currentTimeMillis() - sp.getLong("ck_at", 0L) > 24L * 3600L * 1000L) {
                sp.edit().putBoolean("ck_run", false).apply()
                return false
            }
            return true
        }

        fun ckClear(c: Context) {
            c.getSharedPreferences("aeryth", Context.MODE_PRIVATE).edit().putBoolean("ck_run", false).apply()
        }

        // Teks toast: kata pendek (<= 10 huruf) dicocokkan PERSIS, sisanya "mengandung"
        fun toastHit(t: String, kws: List<String>): Boolean =
            t.length <= 40 && kws.any { k -> if (k.length <= 10) t == k else t.contains(k) }

        val TIKTOK_PACKAGES = setOf(
            "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.zhiliaoapp.musically.go"
        )
        val PROFILE_KW = listOf("me", "profile", "profil", "saya", "profil saya")
        // Tombol batal repost. Lite: "Undo repost" / "Urungkan posting ulang";
        // ORI: "Delete repost" / "Hapus postingan ulang"
        val UNDO_KW = listOf("undo repost", "delete repost", "remove repost",
            "urungkan posting ulang", "urungkan posting", "hapus postingan ulang", "hapus postingan",
            "batalkan repost", "batal repost", "urungkan repost", "hapus repost",
            "batalkan posting ulang", "batal posting ulang", "hapus posting ulang", "undo")
        val REPOST_LABELS = listOf("repost", "posting ulang")
        val REPOSTED_KW = listOf("reposted", "direposting", "diposting ulang", "memosting ulang",
            "telah diposting ulang")
        val SHARE_KW = listOf("share", "bagikan")
        val SHEET_KW = listOf("send to", "kirim ke", "kirim kepada", "copy link", "salin tautan",
            "salin link", "share to", "bagikan ke")
        val PLAYER_KW = listOf("add comment", "tambahkan komentar", "tambah komentar", "tulis komentar",
            "find related content", "temukan konten terkait", "cari konten terkait")
        val KEEP_KW = listOf("tetap tonton", "keep watching", "watch anyway", "view anyway",
            "tonton saja", "tetap lihat", "lihat saja")
        val AD_KW = listOf("sponsored", "bersponsor", "disponsori", "promoted", "dipromosikan")
        val AD_EXACT = listOf("ad", "ads", "iklan", "promosi")
        val FEED_KW = listOf("for you", "untuk anda", "untuk kamu")
        val EDIT_KW = listOf("edit profile", "edit profil", "ubah profil")
        val BUSY_KW = listOf("loading", "memuat", "sedang memuat")
        val ERR_KW = listOf("tap to retry", "something went wrong", "terjadi kesalahan", "no internet",
            "tidak ada koneksi", "muat ulang", "ketuk untuk coba lagi", "ketuk untuk mencoba lagi",
            "gagal memuat", "tidak dapat memuat")
        val UNAVAIL_KW = listOf("video unavailable", "video tidak tersedia", "video ini tidak tersedia",
            "this video is private", "video ini privat", "video ini bersifat pribadi",
            "video currently unavailable")
        val LIMIT_KW = listOf("too fast", "terlalu cepat", "try again later", "coba lagi nanti",
            "action blocked", "tindakan diblokir", "temporarily", "sementara waktu")
        val OK_KW = listOf("ok", "got it", "mengerti", "oke")
        // Tombol konfirmasi (kalau muncul dialog setelah Delete repost): hanya dicocokkan PERSIS
        val CONFIRM_SET = setOf("delete", "remove", "hapus", "yes", "ya", "confirm", "konfirmasi")
        val TOAST_FAV = listOf("removed from favourites", "removed from favorites", "dihapus dari favorit",
            "dihapus dari koleksi", "dikeluarkan dari favorit")
        val TOAST_REP = listOf("repost undone", "posting ulang diurungkan", "repost dibatalkan",
            "posting ulang dibatalkan", "posting ulang dihapus", "repost dihapus", "unreposted")
        val TOAST_REP_ORI = listOf("deleted", "dihapus", "terhapus", "berhasil dihapus", "telah dihapus")
        val ACTION_WORDS = setOf("like", "likes", "suka", "comment", "comments", "komentar",
            "favorite", "favorites", "favorit", "save", "simpan", "share", "bagikan", "koleksi")
        val SKIP_TEXT = setOf("see more", "lihat selengkapnya", "selengkapnya", "lebih banyak",
            "see translation", "lihat terjemahan", "lihat lebih banyak", "photo", "foto")
        const val SHARE_X = 0.929f
        const val SHARE_Y = 0.814f
        const val FIRST_VIDEO_OFFSET = 0.22f
        const val STALL_MS = 300_000L
        const val AWAY_MAX_MS = 1_800_000L
        const val BATT_LOW = 8
        const val BATT_OK = 20
    }

    private enum class Phase { NAV, TAB, TABCHK, VIDEO, CLEAN }
    private enum class Page { FEED, PROFILE, OTHER_PROFILE, NAV_OTHER, VIDEO, SHEET, COMMENTS, UNKNOWN }
    private class Scan(
        val texts: List<String>, val loading: Boolean, val hash: Int,
        val nav: Boolean, val cmt: Boolean, val rep: Boolean, val act: Int
    )
    private class Cand(val node: AccessibilityNodeInfo, val r: Rect) {
        val area get() = r.width().toLong() * r.height()
    }

    private val h = Handler(Looper.getMainLooper())
    private var running: Boolean
        get() = isRunning
        set(v) { isRunning = v }

    private var phase = Phase.NAV
    private var mode = 0
    private var speed = 1
    private var isId = true
    private var tabKw: List<String> = emptyList()
    private var launchPkgs: List<String> = emptyList()
    private var tabIndex = 1
    private var limit = 0
    private var keepMode = 0
    private var keepN = 0
    private var decision = 0
    private var argTab: List<String> = emptyList()
    private var argUndo: List<String> = emptyList()
    private var profileKw = PROFILE_KW
    private var undoKw = UNDO_KW
    private var shareKw = SHARE_KW
    private var sheetKw = SHEET_KW
    private var playerKw = PLAYER_KW
    private var adKw = AD_KW
    private var adExact = AD_EXACT
    private var toastFav = TOAST_FAV
    private var toastRep = TOAST_REP
    private var toastAll = TOAST_FAV + TOAST_REP + TOAST_REP_ORI

    private var dMin = 200
    private var dMax = 600
    private var verifyWait = 350L
    private var settleWait = 350L
    private var slow = 0
    private var iconMiss = 0
    private var errCount = 0
    private var waitCount = 0
    private var navTaps = 0
    private var backs = 0
    private var ovBacks = 0
    private var tabTries = 0
    private var vidTries = 0
    private var busyTries = 0
    private var rlCount = 0
    private var repAttempt = 0
    private var itemTries = 0
    private var stuck = 0
    private var homeTries = 0
    private var sameCount = 0
    private var tabBottom = 0
    private var cycleStart = 0L
    private var swipeAt = 0L
    private var emaMs = 700f
    private var lastShot = 0L
    private var lastSig: IntArray? = null
    private var lastProgress = 0L
    private var troubleAt = 0L
    private var cuesReliable = false
    private var curKey = 0
    private var doneKey = 0
    private var startLoose = 0
    private var confirmed = false
    private val recent = java.util.ArrayDeque<Int>()

    private var itemId = 0
    private var undoTapped = false
    private var actAt = 0L
    private var baseDirty = false
    private var sawGap = false
    private var toastEventAt = 0L
    private var useToast = true
    private var toastMiss = 0

    private var unkTries = 0
    private var unkFree = false
    private var curUnknown = false
    private var navUnk = 0
    private var backFrom: Page? = null
    private var backAt = 0L
    private var falseBack = 0
    private var weakCmt = true
    private var sensTries = 0

    private var away = false
    private var awayAt = 0L

    // Baterai kritis
    private var battPaused = false
    private var battSnooze = 0L

    private var overlay: View? = null
    private var overlayLabel: TextView? = null
    private var overlayPause: ImageView? = null
    private var overlayChoice: LinearLayout? = null

    private val reWs = Regex("\\s+")
    private val reComments = Regex(
        "^((komentar|comments?)(\\s\\(?[\\d.,]+\\s?(k|m|rb|jt)?\\)?)?|[\\d.,]+\\s?(k|m|rb|jt)? (comments?|komentar))$")
    private val reViewReplies = Regex("^(lihat|view|tampilkan|show) .*(balasan|repl(y|ies))$")
    private val reRepostHdr = Regex("^\\d+ (reposts?|posting ulang)$")
    private val reCount = Regex("^[\\d.,]+\\s?(k|m|b|rb|jt)?$")
    private val reDate = Regex(
        "^(\\d{4}-\\d{1,2}-\\d{1,2}|\\d{1,2}-\\d{1,2}|\\d+\\s?(detik|menit|jam|hari|mgg|minggu|bulan|thn|tahun|s|m|h|d|w|y)(\\s(lalu|ago))?)$")
    private val reTag = Regex("#[\\p{L}\\p{N}_]+")

    private val lite: Boolean get() = launchPkgs.any { it.endsWith(".go") }

    private val dog = object : Runnable {
        override fun run() {
            if (!running) return
            val now = SystemClock.uptimeMillis()
            batteryCheck(now)
            if (away) {
                if (now - awayAt > AWAY_MAX_MS) {
                    endSession("stall", tr("Jeda otomatis terlalu lama · $doneCount video dibersihkan",
                        "Auto-pause lasted too long · $doneCount videos cleaned"))
                    return
                }
                lastProgress = now
                h.postDelayed(this, 5000)
                return
            }
            if (!paused && now - lastProgress > STALL_MS) {
                endSession("stall", tr("Koneksi lemah lebih dari 5 menit · $doneCount video dibersihkan",
                    "Weak connection for over 5 minutes · $doneCount videos cleaned"))
                return
            }
            if (!paused && !awaiting && now > holdUntil && !weak() &&
                now - lastProgress > 25000 && now - nudgeAt > 25000) {
                nudgeAt = now
                val again = lastProgress == nudgeProg
                nudgeProg = lastProgress
                log("diam ${(now - lastProgress) / 1000} dtk, memulihkan alur (ulang=$again)")
                itemId++; undoTapped = false
                h.removeCallbacksAndMessages(null)
                h.postDelayed(this, 5000)
                if (again && keepMode == 0) { phase = Phase.NAV; navTaps = 0; backs = 0; ovBacks = 0 }
                go(300)
                return
            }
            h.postDelayed(this, 5000)
        }
    }

    override fun onServiceConnected() { instance = this }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        try {
            if (e == null || !isRunning) return
            if (e.eventType == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
                val t = e.text.joinToString(" ").lowercase().trim()
                if (t.isNotBlank() && (e.packageName?.toString() ?: "") in TIKTOK_PACKAGES &&
                    toastHit(t, toastList())) {
                    toastEventAt = SystemClock.uptimeMillis()
                    Log.d("TC", "toast event: $t")
                }
            }
        } catch (_: Exception) {}
    }

    override fun onInterrupt() { Log.d("TC", "onInterrupt diabaikan") }
    override fun onUnbind(intent: Intent?): Boolean {
        stopCleaning(); instance = null
        return super.onUnbind(intent)
    }

    // ---------- Util ----------

    private fun tr(id: String, en: String) = if (isId) id else en
    private fun dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()
    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_LONG).show()
    private fun delay(): Long = ((dMin + Random.nextInt(dMax - dMin + 1)) * (1f + 0.5f * slow)).toLong()
    private fun lagF(): Float = (emaMs / 700f).coerceIn(1f, 4f)
    private fun loadWait(ms: Long): Long = (ms * lagF()).toLong()
    private val settleMs: Long get() = 900L + ((lagF() - 1f) * 300f).toLong()
    private fun observe(ms: Long) { emaMs = 0.7f * emaMs + 0.3f * ms.coerceIn(200L, 15000L).toFloat() }
    private fun progress() { lastProgress = SystemClock.uptimeMillis() }
    private fun trouble() { troubleAt = SystemClock.uptimeMillis() }

    private fun hasNetwork(): Boolean = try {
        val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    } catch (e: Exception) { true }

    private fun validated(): Boolean = try {
        val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        cm.getNetworkCapabilities(cm.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    } catch (e: Exception) { true }

    private fun weak(): Boolean =
        !hasNetwork() || !validated() || lagF() > 3f || SystemClock.uptimeMillis() - troubleAt < 8000

    // Persen baterai dan status sedang diisi daya
    private fun battery(): Pair<Int, Boolean> = try {
        val i = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val lvl = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val st = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val chg = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
        val pct = if (lvl >= 0 && scale > 0) lvl * 100 / scale else 100
        pct to chg
    } catch (e: Exception) { 100 to true }

    private fun batteryCheck(now: Long) {
        val (pct, chg) = battery()
        if (!paused && !chg && pct <= BATT_LOW && now > battSnooze && !awaiting) {
            battPaused = true
            val m = tr("Baterai tinggal $pct%. Sesi dijeda. Colok charger, sesi lanjut sendiri.",
                "Battery at $pct%. Session paused. Plug in a charger and it resumes by itself.")
            autoPause(m)
            alertDone(m, 2)
        } else if (paused && battPaused && (chg || pct >= BATT_OK)) {
            battPaused = false
            autoResume()
        }
    }

    private fun autoPause(msg: String) {
        if (paused) return
        paused = true
        pauseStart = SystemClock.uptimeMillis()
        status(msg)
    }

    private fun autoResume() {
        if (!paused) return
        paused = false
        pausedMs += SystemClock.uptimeMillis() - pauseStart
        progress()
        status(tr("Dilanjutkan", "Resumed"))
    }

    private fun log(m: String) {
        Log.d("TC", m)
        val t = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        synchronized(logBuf) { logBuf.add("$t $m"); if (logBuf.size > 150) logBuf.removeAt(0) }
    }

    private fun dumpTexts(sc: Scan) {
        log("teks[${pageOf(sc)}]: " +
            sc.texts.filter { it.length <= 26 }.distinct().take(28).joinToString("|"))
    }

    private fun safe(f: () -> Unit) {
        try { f() } catch (e: Exception) {
            log("ERR ${e.javaClass.simpleName}: ${e.message}")
            if (++errCount > 40) endSession("err",
                tr("Kesalahan internal berulang. Berhenti.", "Repeated internal error. Stopped."))
            else if (running) go(800)
        }
    }
    private fun later(ms: Long, f: () -> Unit) { h.postDelayed({ if (running) safe(f) }, ms) }
    private fun go(ms: Long) { later(ms) { tick() } }
    private fun swipeSoon() { later(delay()) { swipe() } }

    private fun gapAfterSuccess(): Long =
        if (speed == 0) delay() else (20 + Random.nextInt(if (speed == 1) 160 else 60)).toLong()

    private fun initLag() {
        emaMs = try {
            val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
            val nc = cm.getNetworkCapabilities(cm.activeNetwork)
            val down = nc?.linkDownstreamBandwidthKbps ?: 0
            when { nc == null -> 1800f; down in 1..2000 -> 1800f; down in 2001..6000 -> 1100f; else -> 700f }
        } catch (e: Exception) { 900f }
    }

    @Suppress("DEPRECATION")
    private fun screen(): Pair<Int, Int> {
        val dm = DisplayMetrics()
        (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(dm)
        return dm.widthPixels to dm.heightPixels
    }

    private fun rc(key: String, def: List<String>): List<String> = try {
        val o = JSONObject(getSharedPreferences("aeryth", MODE_PRIVATE).getString("rc", "{}") ?: "{}")
        val a = o.optJSONArray(key)
        if (a == null) def else (def + (0 until a.length()).map { a.getString(it).lowercase() }).distinct()
    } catch (e: Exception) { def }

    // ---------- Kontrol ----------

    fun startCleaning(mode: Int, tab: List<String>, extraUndo: List<String>, tabIdx: Int,
                      speed: Int, indo: Boolean, limit: Int, pkgs: List<String>,
                      keepMode: Int, keepN: Int, baseDone: Int = 0, baseSkip: Int = 0): Boolean {
        isId = indo
        if (mode != 2 && Build.VERSION.SDK_INT < 30) {
            toast(tr("Mode ini butuh Android 11 ke atas", "This mode requires Android 11 or newer"))
            return false
        }
        this.mode = mode; this.speed = speed; this.limit = limit
        this.keepMode = keepMode; this.keepN = keepN
        tabIndex = tabIdx; launchPkgs = pkgs
        argTab = tab; argUndo = extraUndo
        tabKw = rc("tab$mode", tab)
        profileKw = rc("profileKw", PROFILE_KW)
        undoKw = (rc("undoKw", UNDO_KW) + extraUndo).distinct()
        shareKw = rc("shareKw", SHARE_KW)
        sheetKw = rc("sheetKw", SHEET_KW)
        playerKw = rc("playerKw", PLAYER_KW)
        adKw = rc("adKw", AD_KW)
        adExact = rc("adExact", AD_EXACT)
        toastFav = rc("toastFav", TOAST_FAV)
        toastRep = rc("toastRep", TOAST_REP)
        toastAll = (toastFav + toastRep + TOAST_REP_ORI).distinct()
        when (speed) {
            0 -> { dMin = 700; dMax = 1800; verifyWait = 600; settleWait = 700 }
            1 -> { dMin = 200; dMax = 600; verifyWait = 350; settleWait = 350 }
            else -> { dMin = 80; dMax = 220; verifyWait = 330; settleWait = 0 }
        }
        initLag()
        slow = 0; iconMiss = 0; errCount = 0; waitCount = 0; navTaps = 0; backs = 0; ovBacks = 0
        tabTries = 0; vidTries = 0; busyTries = 0; rlCount = 0; repAttempt = 0; itemTries = 0
        stuck = 0; homeTries = 0; sameCount = 0; lastSig = null; decision = 0
        cuesReliable = false; curKey = 0; doneKey = 0; troubleAt = 0L; startLoose = 0; confirmed = false
        recent.clear()
        itemId = 0; undoTapped = false; actAt = 0L; baseDirty = false; sawGap = false
        toastEventAt = 0L; useToast = !(mode == 1 && !lite); toastMiss = 0
        unkTries = 0; unkFree = false; curUnknown = false; navUnk = 0
        backFrom = null; backAt = 0L; falseBack = 0; weakCmt = true; sensTries = 0
        away = false; awayAt = 0L
        battPaused = false; battSnooze = 0L
        nudgeAt = 0L; nudgeProg = 0L; holdUntil = 0L
        doneCount = baseDone.coerceAtLeast(0); keptCount = 0
        skipCount = baseSkip.coerceAtLeast(0); failCount = 0
        cycleCount = 0; cycleSum = 0L; cycleStart = 0L; swipeAt = 0L
        paused = false; awaiting = false; pausedMs = 0L; pauseStart = 0L
        limitTotal = limit
        synchronized(logBuf) { logBuf.clear() }
        startedAt = SystemClock.uptimeMillis()
        lastProgress = startedAt
        phase = Phase.NAV
        running = true
        showOverlay()
        ScreenLock.onStart(this, keepMode)
        saveCheckpoint()
        h.postDelayed(dog, 5000)
        log("START mode=$mode speed=$speed keep=$keepMode limit=$limit lite=$lite base=$baseDone api=${Build.VERSION.SDK_INT}")
        status(tr("Menyiapkan...", "Getting ready..."))
        go(loadWait(1200))
        return true
    }

    fun stopCleaning() = endSession("stop", tr("Dihentikan", "Stopped"))

    fun togglePause() {
        if (!running) return
        if (paused) {
            if (battPaused) { battPaused = false; battSnooze = SystemClock.uptimeMillis() + 600_000L }
            autoResume()
        } else {
            paused = true
            pauseStart = SystemClock.uptimeMillis()
            status(tr("Dijeda", "Paused"))
        }
    }

    fun choose(d: Int) {
        if (!running) return
        if (d == 3) {
            keepMode = 0; decision = 0; awaiting = false
            showChoice(false)
        } else decision = d
    }

    private fun endSession(code: String, msg: String) {
        val was = running
        running = false; paused = false; awaiting = false; away = false; battPaused = false
        h.removeCallbacksAndMessages(null)
        hideOverlay()
        ScreenLock.onEnd()
        lastStatus = msg
        if (was) {
            log("END $code: $msg done=$doneCount skip=$skipCount fail=$failCount")
            saveHistory(code)
            ckClear(this)
            if (code != "stop") { toast(msg); alertDone(msg) }
        }
        listener?.invoke()
    }

    @Suppress("DEPRECATION")
    private fun alertDone(msg: String, nid: Int = 1) {
        try {
            val vib = getSystemService(VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= 26)
                vib.vibrate(VibrationEffect.createOneShot(500, VibrationEffect.DEFAULT_AMPLITUDE))
            else vib.vibrate(500)
        } catch (_: Exception) {}
        try {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= 26)
                nm.createNotificationChannel(
                    NotificationChannel("done", "Tikcleaner", NotificationManager.IMPORTANCE_DEFAULT))
            val pi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val b: Notification.Builder =
                if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, "done")
                else Notification.Builder(this)
            b.setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Tikcleaner").setContentText(msg)
                .setContentIntent(pi).setAutoCancel(true)
            nm.notify(nid, b.build())
        } catch (_: Exception) {}
    }

    private fun saveHistory(code: String) {
        try {
            val sp = getSharedPreferences("aeryth", MODE_PRIVATE)
            val dur = (SystemClock.uptimeMillis() - startedAt - pausedNow()) / 1000
            val line = "${System.currentTimeMillis()};$mode;$doneCount;$skipCount;$dur;$code;$keptCount;$failCount"
            val old = (sp.getString("history", "") ?: "").split("\n").filter { it.isNotBlank() }
            sp.edit().putString("history", (listOf(line) + old).take(50).joinToString("\n")).apply()
        } catch (_: Exception) {}
        addSummary(doneCount)
    }

    // Ringkasan per hari dan per mode (tersimpan terpisah dari riwayat)
    private fun addSummary(n: Int) {
        if (n <= 0) return
        try {
            val sp = getSharedPreferences("aeryth", MODE_PRIVATE)
            val day = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
            val m = mode.coerceIn(0, 2)
            val rows = HashMap<String, IntArray>()
            (sp.getString("sumd", "") ?: "").split("\n").filter { it.isNotBlank() }.forEach { ln ->
                val p = ln.split(":")
                if (p.size == 4) rows[p[0]] = intArrayOf(
                    p[1].toIntOrNull() ?: 0, p[2].toIntOrNull() ?: 0, p[3].toIntOrNull() ?: 0)
            }
            val r = rows.getOrPut(day) { IntArray(3) }
            r[m] += n
            val keep = rows.entries.sortedByDescending { it.key }.take(60)
            val all = (sp.getString("suma", "0;0;0") ?: "0;0;0").split(";")
                .map { it.toIntOrNull() ?: 0 }.toMutableList()
            while (all.size < 3) all.add(0)
            all[m] += n
            sp.edit()
                .putString("sumd", keep.joinToString("\n") { "${it.key}:${it.value[0]}:${it.value[1]}:${it.value[2]}" })
                .putString("suma", all.take(3).joinToString(";"))
                .apply()
        } catch (_: Exception) {}
    }

    // Titik lanjut: disimpan setiap ada kemajuan, dibaca MainActivity kalau sesi terputus
    private fun saveCheckpoint() {
        try {
            getSharedPreferences("aeryth", MODE_PRIVATE).edit()
                .putBoolean("ck_run", true).putLong("ck_at", System.currentTimeMillis())
                .putInt("ck_mode", mode).putInt("ck_speed", speed)
                .putInt("ck_limit", limit).putInt("ck_keepMode", keepMode).putInt("ck_keepN", keepN)
                .putInt("ck_tabIdx", tabIndex)
                .putString("ck_tab", argTab.joinToString("|"))
                .putString("ck_undo", argUndo.joinToString("|"))
                .putString("ck_pkgs", launchPkgs.joinToString("|"))
                .putInt("ck_done", doneCount).putInt("ck_skip", skipCount)
                .apply()
        } catch (_: Exception) {}
    }

    private fun status(msg: String) {
        lastStatus = msg
        log(msg)
        updateOverlay()
        listener?.invoke()
    }

    // Satu-satunya tempat hitungan "dihapus" bertambah (hanya dipanggil dari finishItem)
    private fun onCleaned() {
        doneCount++
        iconMiss = 0; itemTries = 0; errCount = 0; stuck = 0; rlCount = 0; sameCount = 0; sensTries = 0
        if (curUnknown) unkFree = true
        doneKey = curKey
        if (curKey != 0) {
            recent.addLast(curKey)
            while (recent.size > 8) recent.removeFirst()
        }
        if (doneCount % 15 == 0 && slow > 0) slow--
        progress()
        saveCheckpoint()
        status(tr("Dibersihkan: $doneCount video", "Cleaned: $doneCount videos"))
        if (limit in 1..doneCount) {
            endSession("limit", tr("Batas tercapai · $doneCount video dibersihkan",
                "Limit reached · $doneCount videos cleaned"))
            return
        }
        later(gapAfterSuccess()) {
            // Kalau TikTok sudah pindah ke video berikutnya sendiri, jangan menggeser lagi (hindari terlewat)
            val now = videoKey(rootInActiveWindow, false)
            if (startLoose != 0 && now != 0 && now != startLoose) {
                log("video sudah berganti sendiri, tidak menggeser")
                swipeAt = SystemClock.uptimeMillis()
                lastSig = null
                tick()
            } else swipe()
        }
    }

    private fun beginItem() {
        itemId++
        undoTapped = false; baseDirty = false; sawGap = false; actAt = 0L; confirmed = false
        startLoose = videoKey(rootInActiveWindow, false)
    }

    private fun finishItem(id: Int, viaToast: Boolean) {
        if (id != itemId || !running) return
        itemId++
        if (viaToast) toastMiss = 0
        else if (mode != 0 && useToast && !baseDirty && ++toastMiss >= 3) {
            useToast = false
            log("toast tidak pernah terbaca, jalur toast dimatikan")
        }
        val pg = pageOf(scan(rootInActiveWindow))
        if (pg == Page.SHEET || pg == Page.COMMENTS) closeOverlay { onCleaned() } else onCleaned()
    }

    private fun skipItem(msg: String) {
        skipCount++
        status(msg)
        swipeSoon()
    }

    private fun retryOrSkip(msg: String) {
        log("gagal: $msg (percobaan ${itemTries + 1})")
        if (weak() || ++itemTries < 3) {
            status(tr("Mencoba lagi...", "Retrying..."))
            go(loadWait(500))
            return
        }
        itemTries = 0
        failCount++
        skipItem(msg)
    }

    private fun relaunch() {
        for (p in launchPkgs) {
            val i = packageManager.getLaunchIntentForPackage(p) ?: continue
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try { startActivity(i) } catch (_: Exception) {}
            return
        }
    }

    private fun rateLimited() {
        if (++rlCount > 4) {
            endSession("err", tr("TikTok membatasi aksi. Coba lagi nanti · $doneCount video dibersihkan",
                "The app is rate-limiting actions. Try again later · $doneCount videos cleaned"))
            return
        }
        slow = minOf(3, slow + 1)
        status(tr("Dibatasi, jeda ${30 * rlCount} dtk...", "Rate limited, pausing ${30 * rlCount}s..."))
        val root = rootInActiveWindow
        if (root != null) findAll(root, OK_KW).minByOrNull { it.area }?.let { tapRect(it.r) }
        progress()
        holdUntil = SystemClock.uptimeMillis() + 30000L * rlCount + 8000L
        go(30000L * rlCount)
    }

    // ---------- Toast ----------

    private fun toastList(): List<String> = when (mode) {
        1 -> if (lite) toastFav else emptyList()
        2 -> if (lite) toastRep else (TOAST_REP_ORI + toastRep).distinct()
        else -> emptyList()
    }

    private fun toastVisible(sc: Scan): Boolean {
        val l = toastList()
        return l.isNotEmpty() && sc.texts.any { toastHit(it, l) }
    }

    private fun toastNew(sc: Scan): Boolean {
        if (toastEventAt > actAt && actAt > 0L) return true
        val vis = toastVisible(sc)
        if (!baseDirty) return vis
        if (!vis) sawGap = true else if (sawGap) return true
        return false
    }

    // ---------- Pemindai layar & deteksi halaman ----------

    private fun chain(tops: TreeSet<Int>, sh: Int): Int {
        if (tops.isEmpty()) return 0
        var best = 1
        var cur = 1
        var prev = Int.MIN_VALUE
        val lo = (sh * 0.05f).toInt()
        val hi = (sh * 0.09f).toInt()
        for (t in tops) {
            if (prev != Int.MIN_VALUE) {
                val g = t - prev
                cur = if (g in lo..hi) cur + 1 else 1
                if (cur > best) best = cur
            }
            prev = t
        }
        return best
    }

    private fun scan(root: AccessibilityNodeInfo?): Scan {
        val t = ArrayList<String>()
        var hash = 17
        var spin = false
        var nav = false
        var cmt = false
        var rep = false
        var replies = 0
        val tops = TreeSet<Int>()
        if (root == null) return Scan(t, false, 0, false, false, false, 0)
        val (sw, sh) = screen()
        fun walk(n: AccessibilityNodeInfo?) {
            if (n == null) return
            val cn = n.className?.toString() ?: ""
            if (cn.contains("ProgressBar")) {
                if (!cn.contains("Seek")) {
                    val r = Rect(); n.getBoundsInScreen(r)
                    if (r.height() > sh * 0.02 && r.width() > sw * 0.02 && r.height() > r.width() * 0.5) spin = true
                }
            } else if (!cn.contains("SeekBar")) {
                for (cs in arrayOf(n.text, n.contentDescription)) {
                    val s = cs?.toString() ?: continue
                    if (s.isBlank() || s.length > 120) continue
                    val l = reWs.replace(s.lowercase().trim(), " ")
                    t.add(l)
                    if (!toastHit(l, toastAll)) hash = hash * 31 + s.hashCode()
                    if (l == "balas" || l == "reply" || reViewReplies.matches(l)) replies++
                    val isNav = !nav && l in profileKw
                    val isCmt = !cmt && reComments.matches(l)
                    val isRep = !rep && reRepostHdr.matches(l)
                    val isAct = l.length <= 12 && (reCount.matches(l) || l in ACTION_WORDS)
                    if (isNav || isCmt || isRep || isAct) {
                        val r = Rect(); n.getBoundsInScreen(r)
                        val centered = r.centerX() in (sw * 0.2).toInt()..(sw * 0.8).toInt()
                        if (isNav && r.top > sh * 0.8) nav = true
                        if (isCmt && r.top < sh * 0.55 && centered) cmt = true
                        if (isRep && r.top > sh * 0.25 && r.top < sh * 0.7 && centered) rep = true
                        if (isAct && r.centerX() > sw * 0.85 && r.centerY() > sh * 0.45 &&
                            r.centerY() < sh * 0.9 && r.width() < sw * 0.2 && r.height() < sh * 0.03)
                            tops.add(r.top)
                    }
                }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i))
        }
        walk(root)
        if (weakCmt && replies >= 1 && !nav) cmt = true
        return Scan(t, spin, hash, nav, cmt, rep, chain(tops, sh))
    }

    private fun hasAny(sc: Scan, kws: List<String>, maxLen: Int = 200): Boolean =
        sc.texts.any { t -> t.length <= maxLen && kws.any { k -> if (k.length <= 3) t == k else t.contains(k) } }

    private fun pageOf(sc: Scan): Page {
        if (hasAny(sc, sheetKw, 60) || sc.rep) return Page.SHEET
        if (sc.cmt) return Page.COMMENTS
        if (!sc.nav && (sc.act >= 3 || hasAny(sc, playerKw, 60))) return Page.VIDEO
        if (sc.nav) {
            if (hasAny(sc, FEED_KW, 20)) return Page.FEED
            if (hasAny(sc, listOf("followers", "pengikut"), 20))
                return if (hasAny(sc, EDIT_KW, 30) || sc.texts.any { it == "edit" }) Page.PROFILE
                else Page.OTHER_PROFILE
            return Page.NAV_OTHER
        }
        return Page.UNKNOWN
    }

    private fun isOverlay(p: Page) =
        p == Page.SHEET || p == Page.COMMENTS || p == Page.OTHER_PROFILE

    private fun isAd(sc: Scan) = sc.texts.any { t ->
        t.length <= 30 && (t in adExact || adKw.any { t.contains(it) })
    }

    // Identitas video = nama akun + tanggal + caption + hashtag (kiri-bawah layar).
    // strict=false: cukup nama/tanggal (dipakai untuk mendeteksi video yang berganti sendiri).
    private fun videoKey(root: AccessibilityNodeInfo?, strict: Boolean = true): Int {
        if (root == null) return 0
        val (sw, sh) = screen()
        val lines = ArrayList<Pair<Int, String>>()
        fun walk(x: AccessibilityNodeInfo?) {
            if (x == null) return
            for (cs in arrayOf(x.text, x.contentDescription)) {
                val s = cs?.toString() ?: continue
                if (s.length < 2 || s.length > 400) continue
                val l = reWs.replace(s.lowercase().trim(), " ")
                if (reCount.matches(l) || l in ACTION_WORDS || l in profileKw || l in SKIP_TEXT) continue
                if (REPOSTED_KW.any { l == it } || playerKw.any { l.contains(it) } || toastHit(l, toastAll)) continue
                if (l.length <= 30 && KEEP_KW.any { l.contains(it) }) continue
                val r = Rect(); x.getBoundsInScreen(r)
                if (r.centerX() < sw * 0.82 && r.top > sh * 0.6 && r.bottom < sh * 0.95) lines.add(r.top to l)
            }
            for (i in 0 until x.childCount) walk(x.getChild(i))
        }
        walk(root)
        if (lines.isEmpty()) return 0
        var author = ""
        var date = ""
        val rest = StringBuilder()
        val tags = StringBuilder()
        for ((_, l) in lines.sortedBy { it.first }) {
            reTag.findAll(l).forEach { tags.append(it.value) }
            val sep = l.indexOf(" · ")
            if (sep > 0 && reDate.matches(l.substring(sep + 3).trim())) {
                author = l.substring(0, sep)
                date = l.substring(sep + 3).trim()
            } else if (l.length <= 14 && reDate.matches(l)) {
                date = l
            } else if (rest.length < 160) {
                rest.append(l.take(80)).append('|')
            }
        }
        val hasText = rest.isNotEmpty() || tags.isNotEmpty()
        val hasWho = author.isNotEmpty() || date.isNotEmpty()
        if (strict) {
            if (!hasText || !(hasWho || rest.length > 24)) return 0
        } else if (!hasText && !hasWho) return 0
        return "$author#$date#$rest#$tags".hashCode()
    }

    private fun sameVideo(root: AccessibilityNodeInfo?): Boolean {
        curKey = videoKey(root)
        if (curKey != 0 && (curKey == doneKey || recent.contains(curKey))) {
            if (++sameCount >= 5 && !weak()) {
                endSession("done", tr("Selesai · $doneCount video dibersihkan",
                    "Finished · $doneCount videos cleaned"))
                return true
            }
            status(tr("Video yang sama, scroll ulang...", "Same video, scrolling again..."))
            swipeSoon()
            return true
        }
        sameCount = 0
        return false
    }

    private fun gate(sc: Scan): Boolean {
        if (hasAny(sc, KEEP_KW, 30)) {
            if (++sensTries > 3) {
                sensTries = 0
                skipItem(tr("Konten sensitif tidak bisa dibuka, dilewati",
                    "Sensitive content could not be opened, skipped"))
                return false
            }
            val root = rootInActiveWindow
            val c = if (root != null) findAll(root, KEEP_KW).minByOrNull { it.area } else null
            status(tr("Konten sensitif: Tetap tonton...", "Sensitive content: Keep watching..."))
            if (c != null) tapRect(c.r)
            go(loadWait(800))
            return false
        }
        sensTries = 0

        if (hasAny(sc, LIMIT_KW, 80) && hasAny(sc, OK_KW, 10)) { rateLimited(); return false }
        if (hasAny(sc, ERR_KW, 60)) {
            trouble()
            status(tr("Koneksi bermasalah, menunggu...", "Connection problem, waiting..."))
            val root = rootInActiveWindow
            if (root != null) findAll(root, ERR_KW).minByOrNull { it.area }?.let { tapRect(it.r) }
            go(loadWait(1200))
            return false
        }
        val page = pageOf(sc)
        if (page == Page.VIDEO) {
            cuesReliable = true; ovBacks = 0; unkTries = 0
        } else if (page == Page.UNKNOWN) {
            val lim = if (cuesReliable) 8 else 3
            if (!unkFree && unkTries < lim) { unkTries++; go(250); return false }
        } else {
            recover(page); return false
        }
        unkTries = 0

        if (sc.loading || hasAny(sc, BUSY_KW, 30)) {
            busyTries++
            if (busyTries > 4) trouble()
            if (busyTries < 14 || !hasNetwork()) {
                status(tr("Menunggu video dimuat...", "Waiting for video to load..."))
                go(300)
                return false
            }
        }
        busyTries = 0
        if (hasAny(sc, UNAVAIL_KW, 80)) {
            skipItem(tr("Video tidak tersedia, dilewati", "Video unavailable, skipped"))
            return false
        }
        if (isAd(sc)) { skipItem(tr("Iklan terdeteksi, dilewati", "Ad detected, skipped")); return false }
        curUnknown = page == Page.UNKNOWN
        return true
    }

    private fun decideGate(): Boolean {
        if (keepMode == 2) {
            when (decision) {
                1 -> {
                    decision = 0; awaiting = false; showChoice(false)
                    keptCount++
                    progress()
                    status(tr("Disimpan: $keptCount", "Kept: $keptCount"))
                    swipeSoon()
                    return false
                }
                2 -> { decision = 0; awaiting = false; showChoice(false); return true }
                else -> {
                    if (!awaiting) {
                        awaiting = true
                        showChoice(true)
                        status(tr("Pilih: Simpan atau Hapus", "Choose: Keep or Remove"))
                    }
                    progress()
                    go(250)
                    return false
                }
            }
        }
        if (keepMode == 1 && keptCount < keepN) {
            keptCount++
            progress()
            status(tr("Disimpan: $keptCount dari $keepN", "Kept: $keptCount of $keepN"))
            swipeSoon()
            return false
        }
        return true
    }

    private fun recover(page: Page) {
        log("recover dari $page")
        when (page) {
            Page.SHEET, Page.COMMENTS, Page.OTHER_PROFILE -> {
                if (++ovBacks > 4) { ovBacks = 0; phase = Phase.NAV; navTaps = 0; backs = 0; go(200); return }
                backFrom = page
                backAt = SystemClock.uptimeMillis()
                status(tr("Menutup panel...", "Closing panel..."))
                performGlobalAction(GLOBAL_ACTION_BACK)
                go(500)
            }
            Page.PROFILE -> {
                val wrong = (backFrom == Page.SHEET || backFrom == Page.COMMENTS) &&
                    SystemClock.uptimeMillis() - backAt < 3000
                if (wrong && ++falseBack >= 2 && weakCmt) {
                    weakCmt = false
                    log("deteksi panel salah 2x, pengenal lemah dimatikan")
                }
                backFrom = null
                if (++vidTries > 3) { phase = Phase.TAB; vidTries = 0 } else phase = Phase.VIDEO
                go(150)
            }
            else -> { phase = Phase.NAV; navTaps = 0; backs = 0; go(200) }
        }
    }

    private fun closeOverlay(n: Int = 0, cb: () -> Unit) {
        val p = pageOf(scan(rootInActiveWindow))
        if (!isOverlay(p) || n >= 3) { later(120) { cb() }; return }
        performGlobalAction(GLOBAL_ACTION_BACK)
        later(450) { closeOverlay(n + 1, cb) }
    }

    // ---------- Alur utama ----------

    private fun tick() {
        if (!running) return
        if (paused) { go(400); return }
        if (!hasNetwork()) {
            trouble()
            status(tr("Menunggu koneksi internet...", "Waiting for connection..."))
            go(1500); return
        }
        val root = rootInActiveWindow
        val pkg = root?.packageName?.toString()
        if (root == null || pkg == null || pkg !in TIKTOK_PACKAGES) {
            homeTries++
            if (homeTries <= 3) { go(loadWait(400)); return }
            if (SystemClock.uptimeMillis() - startedAt < 20000L) {
                status(tr("Membuka aplikasi...", "Opening the app..."))
                relaunch(); phase = Phase.NAV; navTaps = 0
                go(loadWait(1200)); return
            }
            if (!away) {
                away = true
                awayAt = SystemClock.uptimeMillis()
                itemId++; undoTapped = false
                log("pengguna keluar dari TikTok, jeda otomatis")
                status(tr("Dijeda otomatis. Buka TikTok untuk melanjutkan.",
                    "Auto-paused. Open TikTok to continue."))
            }
            go(1000)
            return
        }
        if (away) {
            away = false
            itemId++; undoTapped = false; unkTries = 0; ovBacks = 0
            progress()
            log("TikTok kembali, melanjutkan")
            status(tr("Dilanjutkan", "Resumed"))
        }
        homeTries = 0
        val sc = scan(root)
        when (phase) {
            Phase.NAV -> stepNav(root, sc)
            Phase.TAB -> stepTab(root)
            Phase.TABCHK -> stepTabChk()
            Phase.VIDEO -> stepVideo(root)
            Phase.CLEAN -> if (mode == 2) cleanRepost(sc) else cleanIcon(sc)
        }
    }

    private fun stepNav(root: AccessibilityNodeInfo, sc: Scan) {
        val (sw, sh) = screen()
        val pg = pageOf(sc)
        when (pg) {
            Page.PROFILE -> {
                navTaps = 0; backs = 0; navUnk = 0; phase = Phase.TAB
                progress()
                status(tr("Profil terdeteksi", "Profile detected"))
                go(60)
            }
            Page.VIDEO, Page.SHEET, Page.COMMENTS, Page.UNKNOWN -> {
                if (pg == Page.UNKNOWN && ++navUnk <= 3) { go(loadWait(300)); return }
                navUnk = 0
                if (++backs > 8) { backs = 0; relaunch() }
                status(tr("Kembali ke beranda...", "Going back..."))
                performGlobalAction(GLOBAL_ACTION_BACK)
                go(loadWait(350))
            }
            else -> {
                navUnk = 0
                if (navTaps >= 2) { navTaps = 0; phase = Phase.TAB; go(loadWait(300)); return }
                val c = findAll(root, profileKw).filter { it.r.top > sh * 0.8 }.minByOrNull { it.area }
                status(tr("Membuka profil...", "Opening profile..."))
                if (c != null) tapRect(c.r) else tapAt(sw * 0.9f, sh * 0.955f)
                navTaps++
                go(loadWait(600))
            }
        }
    }

    private fun stepTab(root: AccessibilityNodeInfo) {
        val (sw, sh) = screen()
        var rect: Rect? = findAll(root, tabKw)
            .filter { it.r.top < sh * 0.7 && it.r.top > sh * 0.15 }
            .maxByOrNull { it.r.top }?.r
        if (rect == null) {
            val row = findTabRow(root, sw, sh)
            if (row != null && tabIndex < row.size) rect = row[tabIndex]
        }
        if (rect == null && waitCount < 4) { waitCount++; go(loadWait(500)); return }
        waitCount = 0
        status(tr("Memilih tab...", "Selecting tab..."))
        if (rect == null) {
            tabBottom = (sh * 0.395f).toInt()
            tapAt(sw * (0.1f + 0.2f * tabIndex), sh * 0.375f)
        } else {
            tabBottom = rect.bottom
            tapRect(rect)
        }
        phase = Phase.TABCHK
        go(loadWait(450))
    }

    private fun stepTabChk() {
        shoot { bmp ->
            if (!running) { bmp?.recycle(); return@shoot }
            val idx = if (bmp != null) tabUnderline(bmp) else -1
            bmp?.recycle()
            if (idx == -1 || idx == tabIndex || tabTries >= 3) {
                tabTries = 0; phase = Phase.VIDEO; progress(); go(loadWait(300))
            } else {
                tabTries++; phase = Phase.TAB; go(120)
            }
        }
    }

    private fun stepVideo(root: AccessibilityNodeInfo) {
        val (sw, _) = screen()
        val cells = ArrayList<Rect>()
        collectCells(root, sw, cells)
        val cell = cells.minWithOrNull(compareBy<Rect>({ it.top }, { it.left }))
        if (cell == null && waitCount < 3) { waitCount++; go(loadWait(500)); return }
        waitCount = 0
        status(tr("Membuka video pertama...", "Opening first video..."))
        if (cell != null) tapAt(cell.centerX().toFloat(), cell.centerY().toFloat())
        else tapAt(sw / 6f, tabBottom + sw * FIRST_VIDEO_OFFSET)
        phase = Phase.CLEAN
        cycleStart = SystemClock.uptimeMillis()
        swipeAt = cycleStart
        unkTries = 0
        progress()
        go(loadWait(1100))
    }

    // ---------- Unlike / Unfavorite ----------

    private fun cleanIcon(sc: Scan) {
        if (!gate(sc)) return
        if (!decideGate()) return
        if (sameVideo(rootInActiveWindow)) return
        beginItem()
        val id = itemId
        status(tr("Memindai video... ($doneCount selesai)", "Scanning video... ($doneCount done)"))
        val t0 = SystemClock.uptimeMillis()
        locateIcon(loadWait(2500)) { pt ->
            if (id != itemId || !running) return@locateIcon
            val sc2 = scan(rootInActiveWindow)
            val pg = pageOf(sc2)
            when {
                hasAny(sc2, KEEP_KW, 30) -> go(100)
                isOverlay(pg) -> recover(pg)
                pt == null -> {
                    if (weak()) {
                        status(tr("Menunggu koneksi/video...", "Waiting for connection/video..."))
                        go(loadWait(800))
                    } else if (++iconMiss >= 8) {
                        endSession("done", tr("Selesai · $doneCount video dibersihkan",
                            "Finished · $doneCount videos cleaned"))
                    } else {
                        dumpTexts(sc2)
                        if (iconMiss == 2) {
                            log("ikon hilang 2x, coba tutup panel (Back)")
                            performGlobalAction(GLOBAL_ACTION_BACK)
                            go(600)
                        } else {
                            skipCount++
                            log("ikon tidak ditemukan ($iconMiss)")
                            swipeSoon()
                        }
                    }
                }
                isAd(sc2) -> skipItem(tr("Iklan terdeteksi, dilewati", "Ad detected, skipped"))
                else -> {
                    iconMiss = 0
                    observe(SystemClock.uptimeMillis() - t0)
                    tapIcon(id, pt, 0)
                }
            }
        }
    }

    private fun tapIcon(id: Int, pt: PointF, attempt: Int) {
        if (id != itemId || !running) return
        val sc0 = scan(rootInActiveWindow)
        baseDirty = toastVisible(sc0)
        sawGap = false
        actAt = SystemClock.uptimeMillis()
        log("tap ikon (${pt.x.toInt()},${pt.y.toInt()}) percobaan ${attempt + 1} toastLama=$baseDirty")
        tapAt(pt.x + Random.nextInt(7) - 3, pt.y + Random.nextInt(7) - 3, 0)
        if (mode == 1 && useToast && !baseDirty) {
            waitToast(id, attempt, actAt + loadWait(1800))
        } else {
            later(verifyWait + ((lagF() - 1f) * 200f).toLong()) { confirm(id, attempt, null, 0) }
        }
    }

    private fun waitToast(id: Int, attempt: Int, deadline: Long) {
        if (id != itemId || !running) return
        val sc = scan(rootInActiveWindow)
        val pg = pageOf(sc)
        if (isOverlay(pg)) {
            log("ketukan membuka halaman lain: $pg")
            closeOverlay { if (id == itemId) retryOrSkip(tr("Ketukan salah sasaran.", "Mis-tap.")) }
            return
        }
        if (toastNew(sc)) { finishItem(id, true); return }
        if (SystemClock.uptimeMillis() >= deadline) { confirm(id, attempt, null, 0); return }
        later(90) { waitToast(id, attempt, deadline) }
    }

    private fun confirm(id: Int, attempt: Int, prev: Boolean?, n: Int) {
        if (id != itemId || !running) return
        readIcon { ok, pt ->
            if (id != itemId || !running) return@readIcon
            val sc = scan(rootInActiveWindow)
            val pg = pageOf(sc)
            if (isOverlay(pg)) {
                log("ketukan membuka halaman lain: $pg")
                closeOverlay { if (id == itemId) retryOrSkip(tr("Ketukan salah sasaran.", "Mis-tap.")) }
                return@readIcon
            }
            if (mode == 1 && useToast && toastNew(sc)) { finishItem(id, true); return@readIcon }
            val active = ok && pt != null
            when {
                !ok -> if (n >= 4) finishItem(id, false) else later(300) { confirm(id, attempt, prev, n + 1) }
                !active && (prev == false || settleWait == 0L) -> finishItem(id, false)
                !active -> later(settleWait + ((lagF() - 1f) * 200f).toLong()) { confirm(id, attempt, false, n + 1) }
                n >= 8 -> retryOrSkip(tr("Ikon tidak berubah.", "Icon did not change."))
                prev == true ->
                    if (attempt < 2) tapIcon(id, pt!!, attempt + 1)
                    else retryOrSkip(tr("Ikon tetap aktif.", "Icon stayed active."))
                else -> later(550L + ((lagF() - 1f) * 250f).toLong()) { confirm(id, attempt, true, n + 1) }
            }
        }
    }

    private fun locateIcon(timeoutMs: Long, cb: (PointF?) -> Unit) {
        val end = SystemClock.uptimeMillis() + timeoutMs
        var prev: PointF? = null
        fun poll() {
            if (!running) return
            readIcon { _, pt ->
                if (!running) return@readIcon
                val now = SystemClock.uptimeMillis()
                if (pt != null) {
                    val p0 = prev
                    val moving = now - swipeAt < settleMs &&
                        (p0 == null || abs(p0.x - pt.x) > 8 || abs(p0.y - pt.y) > 8)
                    if (moving && now < end) { prev = pt; poll() } else cb(pt)
                } else if (now >= end) cb(null)
                else { prev = null; poll() }
            }
        }
        poll()
    }

    private fun readIcon(cb: (Boolean, PointF?) -> Unit) {
        val win = iconWindow()
        shoot { bmp ->
            if (bmp == null) { cb(false, null); return@shoot }
            val pt = findIcon(bmp, win)
            lastSig = sigOf(bmp)
            bmp.recycle()
            cb(true, pt)
        }
    }

    private fun actionRows(root: AccessibilityNodeInfo?): List<Rect> {
        val out = ArrayList<Rect>()
        if (root == null) return out
        val (sw, sh) = screen()
        fun walk(n: AccessibilityNodeInfo?) {
            if (n == null) return
            for (cs in arrayOf(n.text, n.contentDescription)) {
                val l = cs?.toString()?.lowercase()?.trim() ?: continue
                if (l.length > 12 || (!reCount.matches(l) && l !in ACTION_WORDS)) continue
                val r = Rect(); n.getBoundsInScreen(r)
                if (r.centerX() > sw * 0.85 && r.centerY() > sh * 0.45 && r.centerY() < sh * 0.9 &&
                    r.width() < sw * 0.2 && out.none { abs(it.top - r.top) < sh * 0.01 }) out.add(r)
            }
            for (i in 0 until n.childCount) walk(n.getChild(i))
        }
        walk(root)
        return out.sortedBy { it.top }
    }

    private fun iconWindow(): IntArray {
        val (_, sh) = screen()
        val rows = actionRows(rootInActiveWindow)
        if (rows.size >= 4) {
            val r = rows[if (mode == 0) rows.size - 4 else rows.size - 2]
            return intArrayOf((r.top - sh * 0.05f).toInt(), (r.top + sh * 0.006f).toInt())
        }
        val c = (if (mode == 0) 0.611f else 0.747f) * sh
        return intArrayOf((c - sh * 0.04f).toInt(), (c + sh * 0.04f).toInt())
    }

    private fun findIcon(b: Bitmap, win: IntArray): PointF? {
        val w = b.width
        val hgt = b.height
        val s = w / 720f
        val x0 = (w * 0.85f).toInt()
        val x1 = (w * 0.995f).toInt()
        val y0 = win[0].coerceIn(0, hgt - 2)
        val y1 = win[1].coerceIn(y0 + 1, hgt)
        val sw = x1 - x0
        val sh = y1 - y0
        if (sw <= 0 || sh <= 0) return null
        val px = IntArray(sw * sh)
        b.getPixels(px, 0, sw, x0, y0, sw, sh)

        fun match(c: Int): Boolean {
            val r = Color.red(c); val g = Color.green(c); val bl = Color.blue(c)
            return if (mode == 0) r > 200 && g < 110 && bl < 150
                   else r > 215 && g in 140..230 && bl < 100
        }

        val rowCnt = IntArray(sh)
        val rowMin = IntArray(sh) { Int.MAX_VALUE }
        val rowMax = IntArray(sh) { -1 }
        for (y in 0 until sh) for (x in 0 until sw) {
            if (match(px[y * sw + x])) {
                rowCnt[y]++
                if (x < rowMin[y]) rowMin[y] = x
                if (x > rowMax[y]) rowMax[y] = x
            }
        }

        val lo = (16 * s).toInt()
        val hi = (90 * s).toInt()
        val gapMax = (6 * s).toInt().coerceAtLeast(3)
        var best: PointF? = null
        var y = 0
        while (y < sh) {
            if (rowCnt[y] < 2) { y++; continue }
            val top = y
            var bottom = y
            var cnt = 0
            var minX = Int.MAX_VALUE
            var maxX = -1
            var gap = 0
            var yy = y
            while (yy < sh && gap <= gapMax) {
                if (rowCnt[yy] >= 2) {
                    bottom = yy; cnt += rowCnt[yy]; gap = 0
                    minX = minOf(minX, rowMin[yy]); maxX = maxOf(maxX, rowMax[yy])
                } else gap++
                yy++
            }
            y = yy
            val cw = maxX - minX + 1
            val ch = bottom - top + 1
            if (cw in lo..hi && ch in lo..hi && cnt.toFloat() / (cw * ch) >= 0.3f) {
                val cx = (minX + maxX) / 2
                val cy = (top + bottom) / 2
                var ok = 0
                var tot = 0
                for (dy in -2..2) for (dx in -2..2) {
                    val xx = cx + dx
                    val y2 = cy + dy
                    if (xx in 0 until sw && y2 in 0 until sh) {
                        tot++
                        if (match(px[y2 * sw + xx])) ok++
                    }
                }
                if (tot > 0 && ok * 10 >= tot * 6) best = PointF((x0 + cx).toFloat(), (y0 + cy).toFloat())
            }
        }
        return best
    }

    // ---------- Unrepost (lewat menu Share) ----------
    // Tab Repost hanya berisi repost, jadi TIDAK perlu mengenali label "Reposted" di layar.
    // Menu Share = pemeriksaan sekaligus aksi: ada tombol "Delete/Undo repost" -> ketuk.

    private fun cleanRepost(sc: Scan) {
        if (!gate(sc)) return
        if (!decideGate()) return
        if (sameVideo(rootInActiveWindow)) return
        beginItem()
        repAttempt = 0
        openShare(itemId)
    }

    private fun openShare(id: Int) {
        if (id != itemId || !running) return
        val root = rootInActiveWindow
        val sc = scan(root)
        val pg = pageOf(sc)
        val now = SystemClock.uptimeMillis()
        if (pg == Page.SHEET) { pollSheet(id, now + loadWait(5000) + 3600, 0, null, now + 3600); return }
        if (isOverlay(pg)) { recover(pg); return }
        status(tr("Membuka menu bagikan...", "Opening share menu..."))
        val (sw, sh) = screen()
        val r = if (root != null) findShare(root, sw, sh) else null
        if (r != null) tapRect(r)
        else tapAt(sw * SHARE_X + Random.nextInt(9) - 4, sh * SHARE_Y + Random.nextInt(9) - 4)
        later(250) {
            val t = SystemClock.uptimeMillis()
            pollSheet(id, t + loadWait(4500) + 3600, 0, null, t + 3600)
        }
    }

    private fun pollSheet(id: Int, end: Long, stable: Int, last: Rect?, waitUntil: Long) {
        if (id != itemId || !running) return
        val root = rootInActiveWindow
        val sc = scan(root)
        val pg = pageOf(sc)
        val now = SystemClock.uptimeMillis()
        if (sc.loading) trouble()
        if (pg != Page.SHEET) {
            when {
                now < end -> later(150) { pollSheet(id, end, 0, null, waitUntil) }
                isOverlay(pg) -> recover(pg)
                ++repAttempt < 5 -> openShare(id)
                else -> retryOrSkip(tr("Menu bagikan tidak terbuka.", "Share menu did not open."))
            }
            return
        }
        val u = if (root != null) findAll(root, undoKw).minByOrNull { it.area } else null
        val repostBtn = sc.texts.any { it in REPOST_LABELS }
        when {
            u != null && last != null && last == u.r -> {
                if (useToast && toastVisible(sc) && now < waitUntil) {
                    status(tr("Menunggu toast sebelumnya hilang...", "Waiting for previous toast to clear..."))
                    later(100) { pollSheet(id, end, stable, last, waitUntil) }
                    return
                }
                baseDirty = toastVisible(sc)
                sawGap = false
                actAt = now
                undoTapped = true
                status(tr("Membatalkan repost...", "Undoing repost..."))
                tapRect(u.r)
                afterUndo(id, now + loadWait(10000), now, 0)
            }
            u != null -> later(140) { pollSheet(id, end, 0, u.r, waitUntil) }
            repostBtn && undoTapped -> finishItem(id, false)
            repostBtn && stable >= 2 -> closeOverlay {
                skipItem(tr("Bukan repost, dilewati", "Not a repost, skipped"))
            }
            now >= end -> {
                dumpTexts(sc)
                closeOverlay {
                    if (id == itemId) retryOrSkip(tr("Tombol hapus repost tidak muncul.", "Delete repost button did not appear."))
                }
            }
            else -> later(160) { pollSheet(id, end, if (repostBtn) stable + 1 else 0, null, waitUntil) }
        }
    }

    // Tombol konfirmasi di dialog (kalau ada); hanya teks persis dan hanya yang bisa diketuk
    private fun confirmBtn(root: AccessibilityNodeInfo): Rect? {
        var out: Rect? = null
        fun walk(n: AccessibilityNodeInfo?) {
            if (n == null || out != null) return
            for (cs in arrayOf(n.text, n.contentDescription)) {
                val l = cs?.toString()?.lowercase()?.trim() ?: continue
                if (l in CONFIRM_SET) {
                    val r = Rect(); n.getBoundsInScreen(r)
                    if (r.width() > 0 && r.height() > 0 && (n.isClickable || n.parent?.isClickable == true)) {
                        out = r
                        return
                    }
                }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i))
        }
        walk(root)
        return out
    }

    private fun afterUndo(id: Int, end: Long, t0: Long, okReads: Int) {
        if (id != itemId || !running) return
        val root = rootInActiveWindow
        val sc = scan(root)
        val pg = pageOf(sc)
        val now = SystemClock.uptimeMillis()
        if (sc.loading) trouble()
        if (!confirmed && root != null && pg != Page.SHEET && now - actAt < 4000L) {
            val cf = confirmBtn(root)
            if (cf != null) {
                confirmed = true
                log("dialog konfirmasi, menekan")
                tapRect(cf)
                later(400) { afterUndo(id, end, t0, 0) }
                return
            }
        }
        if (useToast && toastNew(sc)) { observe(now - t0); finishItem(id, true); return }
        val sheet = pg == Page.SHEET
        val undoStill = sheet && root != null && findAll(root, undoKw).isNotEmpty()
        val flipped = sheet && !undoStill && sc.texts.any { it in REPOST_LABELS }
        val closed = !sheet && !isOverlay(pg)
        val okNow = (flipped || closed) && !sc.loading
        val reads = if (okNow) okReads + 1 else 0
        val grace = if (useToast) loadWait(1500) else 0L
        when {
            reads >= 2 && now - actAt >= grace -> { observe(now - t0); finishItem(id, false) }
            now >= end -> {
                log("undo belum terkonfirmasi")
                undoTapped = false
                if (++repAttempt < 5) closeOverlay { openShare(id) }
                else retryOrSkip(tr("Undo repost belum berhasil.", "Undo repost did not complete."))
            }
            else -> later(100) { afterUndo(id, end, t0, reads) }
        }
    }

    private fun findShare(root: AccessibilityNodeInfo, sw: Int, sh: Int): Rect? {
        val rows = actionRows(root)
        if (rows.size >= 4) {
            val r = rows.last()
            return Rect(r.left, (r.top - 0.034f * sh).toInt(), r.right, r.top)
        }
        val byLabel = findAll(root, shareKw)
            .filter { it.r.centerX() > sw * 0.8 && it.r.top > sh * 0.45 }
            .minByOrNull { it.area }
        if (byLabel != null) return byLabel.r
        var best: Rect? = null
        fun walk(n: AccessibilityNodeInfo?) {
            if (n == null) return
            if (n.isClickable) {
                val r = Rect(); n.getBoundsInScreen(r)
                if (r.centerX() > sw * 0.85 && r.centerY() > sh * 0.45 && r.centerY() < sh * 0.87 &&
                    r.width() > sw * 0.06 && r.width() < sw * 0.25 && r.height() < sh * 0.12) {
                    val cur = best
                    if (cur == null || r.centerY() > cur.centerY()) best = r
                }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i))
        }
        walk(root)
        return best
    }

    // ---------- Swipe + tunggu benar-benar berpindah ----------

    private fun swipe() {
        if (!running) return
        if (paused) { later(400) { swipe() }; return }
        if (away) { later(1000) { swipe() }; return }
        val now = SystemClock.uptimeMillis()
        if (cycleStart > 0) { cycleSum += now - cycleStart; cycleCount++ }
        cycleStart = now
        listener?.invoke()
        val root0 = rootInActiveWindow
        val hash0 = scan(root0).hash
        val key0 = videoKey(root0)
        val sig0 = lastSig
        lastSig = null
        val (sw, sh) = screen()
        val x = sw / 2f + Random.nextInt(41) - 20
        val p = Path().apply {
            moveTo(x, sh * 0.78f + Random.nextInt(31) - 15)
            lineTo(x, sh * 0.22f)
        }
        gesture(p, (130 + Random.nextInt(100)).toLong(), 0)
        swipeAt = SystemClock.uptimeMillis()
        unkTries = 0
        later(160) {
            waitScrolled(sig0, hash0, key0) { changed ->
                if (!changed) {
                    log("swipe tidak berpindah ($stuck)")
                    if (++stuck >= 3 && !weak()) {
                        endSession("done", tr("Selesai · $doneCount video dibersihkan",
                            "Finished · $doneCount videos cleaned"))
                        return@waitScrolled
                    }
                } else { stuck = 0; itemTries = 0; progress() }
                tick()
            }
        }
    }

    private fun waitScrolled(prevSig: IntArray?, prevHash: Int, prevKey: Int, cb: (Boolean) -> Unit) {
        val t0 = SystemClock.uptimeMillis()
        val end = t0 + loadWait(4500)
        var changed = false
        var lastHash = prevHash
        val idWait = if (speed == 2) 600L else 1200L
        fun poll() {
            if (!running) return
            val root = rootInActiveWindow
            val sc = scan(root)
            val keyNow = videoKey(root)
            shoot { bmp ->
                var pixelChanged = false
                var blank = false
                val noPix = bmp == null
                if (bmp != null) {
                    val sig = sigOf(bmp)
                    if (prevSig != null) pixelChanged = sigDiff(prevSig, sig) > 14f
                    blank = sig.sum() / sig.size < 12
                    bmp.recycle()
                }
                if (!running) return@shoot
                val keyChanged = (prevKey != 0 || keyNow != 0) && prevKey != keyNow
                val hashOnly = prevKey == 0 && keyNow == 0 && sc.hash != prevHash
                if (keyChanged || pixelChanged || hashOnly) changed = true
                val now = SystemClock.uptimeMillis()
                val el = now - t0
                val busy = sc.loading || hasAny(sc, BUSY_KW, 30)
                if (busy && el > loadWait(1200)) trouble()
                val stable = speed == 2 || sc.hash == lastHash || el > loadWait(1200)
                lastHash = sc.hash
                val idOk = keyNow != 0 || prevKey == 0 || el > loadWait(idWait)
                val ready = changed && !busy && stable && idOk && (!blank || el > loadWait(2500))
                val fallback = noPix && !busy && el >= loadWait(1200)
                when {
                    ready || fallback -> cb(true)
                    now >= end -> cb(changed)
                    else -> later(60) { poll() }
                }
            }
        }
        poll()
    }

    private fun sigOf(b: Bitmap): IntArray {
        val w = b.width
        val hh = b.height
        val out = IntArray(160)
        var k = 0
        for (r in 0 until 16) for (c in 0 until 10) {
            val x = (w * (0.06f + 0.70f * (c + 0.5f) / 10)).toInt().coerceIn(0, w - 1)
            val y = (hh * (0.20f + 0.62f * (r + 0.5f) / 16)).toInt().coerceIn(0, hh - 1)
            val p = b.getPixel(x, y)
            out[k++] = (Color.red(p) * 3 + Color.green(p) * 6 + Color.blue(p)) / 10
        }
        return out
    }

    private fun sigDiff(a: IntArray, b: IntArray): Float {
        var s = 0L
        for (i in a.indices) s += abs(a[i] - b[i])
        return s / a.size.toFloat()
    }

    private fun tabUnderline(b: Bitmap): Int {
        val w = b.width
        val hh = b.height
        val y0 = (tabBottom - hh * 0.02f).toInt().coerceAtLeast(0)
        val y1 = (tabBottom + hh * 0.03f).toInt().coerceAtMost(hh - 1)
        if (y1 <= y0) return -1
        val bg = b.getPixel(2, (y0 + y1) / 2)
        val darkBg = Color.red(bg) + Color.green(bg) + Color.blue(bg) < 180
        fun line(c: Int): Boolean {
            val s = Color.red(c) + Color.green(c) + Color.blue(c)
            return if (darkBg) s > 690 else s < 90
        }
        val lo = (w * 0.07f).toInt()
        val hi = (w * 0.17f).toInt()
        val row = IntArray(w)
        var bestCx = -1
        var bestLen = 0
        for (y in y0..y1) {
            b.getPixels(row, 0, w, 0, y, w, 1)
            var x = 0
            while (x < w) {
                if (line(row[x])) {
                    var e = x
                    while (e < w && line(row[e])) e++
                    val len = e - x
                    if (len in lo..hi && len > bestLen) { bestLen = len; bestCx = (x + e) / 2 }
                    x = e
                } else x++
            }
        }
        if (bestCx < 0) return -1
        val idx = Math.round((bestCx.toFloat() / w - 0.1f) / 0.2f)
        return if (idx in 0..4) idx else -1
    }

    // ---------- Helper ----------

    private fun tapRect(r: Rect, retry: Int = 1) =
        tapAt((r.centerX() + Random.nextInt(11) - 5).toFloat(),
              (r.centerY() + Random.nextInt(11) - 5).toFloat(), retry)

    private fun tapAt(x: Float, y: Float, retry: Int = 1) =
        gesture(Path().apply { moveTo(x, y) }, 60, retry)

    // Ketukan/geseran Tikcleaner sendiri tetap lolos walau layar sedang dikunci
    private fun gesture(p: Path, duration: Long, retry: Int = 1) {
        val lead = ScreenLock.openForGesture(duration)
        if (lead > 0L) h.postDelayed({ rawGesture(p, duration, retry) }, lead)
        else rawGesture(p, duration, retry)
    }

    private fun rawGesture(p: Path, duration: Long, retry: Int) {
        val b = GestureDescription.Builder()
        b.addStroke(GestureDescription.StrokeDescription(p, 0, duration))
        val ok = dispatchGesture(b.build(), object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                ScreenLock.gestureDone()
            }
            override fun onCancelled(gestureDescription: GestureDescription?) {
                ScreenLock.gestureDone()
                log("gesture dibatalkan")
                if (retry > 0 && running) h.postDelayed({ gesture(p, duration, retry - 1) }, 120)
            }
        }, h)
        if (!ok) {
            ScreenLock.gestureDone()
            if (retry > 0) h.postDelayed({ gesture(p, duration, retry - 1) }, 150)
        }
    }

    private fun shoot(cb: (Bitmap?) -> Unit) {
        if (Build.VERSION.SDK_INT < 30) { safe { cb(null) }; return }
        val wait = 345 - (SystemClock.uptimeMillis() - lastShot)
        if (wait > 0) { h.postDelayed({ shoot(cb) }, wait); return }
        lastShot = SystemClock.uptimeMillis()
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(res: AccessibilityService.ScreenshotResult) {
                        var bmp: Bitmap? = null
                        try {
                            val hb = res.hardwareBuffer
                            val hw = Bitmap.wrapHardwareBuffer(hb, res.colorSpace)
                            bmp = hw?.copy(Bitmap.Config.ARGB_8888, false)
                            hw?.recycle()
                            hb.close()
                        } catch (e: Exception) { log("screenshot error: $e") }
                        safe { cb(bmp) }
                    }
                    override fun onFailure(errorCode: Int) {
                        log("screenshot gagal kode=$errorCode")
                        safe { cb(null) }
                    }
                })
        } catch (e: Exception) { safe { cb(null) } }
    }

    private fun matchKw(n: AccessibilityNodeInfo, kws: List<String>): Boolean {
        val parts = listOfNotNull(n.contentDescription, n.text)
            .map { reWs.replace(it.toString().lowercase().trim(), " ") }
        return parts.any { p -> p.isNotEmpty() && kws.any { k -> if (k.length <= 3) p == k else p.contains(k) } }
    }

    private fun findAll(root: AccessibilityNodeInfo, kws: List<String>): List<Cand> {
        val out = ArrayList<Cand>()
        fun walk(n: AccessibilityNodeInfo?) {
            if (n == null) return
            if (matchKw(n, kws)) {
                val r = Rect(); n.getBoundsInScreen(r)
                if (r.width() > 0 && r.height() > 0) out.add(Cand(n, r))
            }
            for (i in 0 until n.childCount) walk(n.getChild(i))
        }
        walk(root)
        return out
    }

    private fun findTabRow(root: AccessibilityNodeInfo, sw: Int, sh: Int): List<Rect>? {
        val all = ArrayList<Rect>()
        fun walk(n: AccessibilityNodeInfo?) {
            if (n == null) return
            if (n.isClickable) {
                val r = Rect(); n.getBoundsInScreen(r)
                if (r.width() > sw * 0.13 && r.width() < sw * 0.27 &&
                    r.height() < sh * 0.1 && r.top > sh * 0.15 && r.top < sh * 0.7) all.add(r)
            }
            for (i in 0 until n.childCount) walk(n.getChild(i))
        }
        walk(root)
        var best: List<Rect> = emptyList()
        var cur = ArrayList<Rect>()
        for (r in all.sortedBy { it.top }) {
            if (cur.isNotEmpty() && r.top - cur[0].top > 20) {
                if (cur.size > best.size) best = cur
                cur = ArrayList()
            }
            cur.add(r)
        }
        if (cur.size > best.size) best = cur
        return if (best.size >= 4) best.sortedBy { it.left } else null
    }

    private fun collectCells(n: AccessibilityNodeInfo?, sw: Int, out: MutableList<Rect>) {
        if (n == null) return
        if (n.isClickable) {
            val r = Rect(); n.getBoundsInScreen(r)
            if (r.width() > sw * 0.25 && r.width() < sw * 0.5 &&
                r.height() >= r.width() * 0.9 && r.top >= tabBottom - 5) out.add(r)
        }
        for (i in 0 until n.childCount) collectCells(n.getChild(i), sw, out)
    }

    // ---------- Diagnostik (ketuk teks versi 5x di Pengaturan) ----------

    fun dumpScreen() {
        val root = rootInActiveWindow
        if (root == null) { toast("Screen unreadable"); return }
        val sb = StringBuilder("pkg=${root.packageName} screen=${screen()}\n")
        fun walk(n: AccessibilityNodeInfo?, d: Int) {
            if (n == null) return
            val r = Rect(); n.getBoundsInScreen(r)
            sb.append("  ".repeat(d)).append(n.className)
                .append(" id=").append(n.viewIdResourceName)
                .append(" txt=").append(n.text).append(" desc=").append(n.contentDescription)
                .append(" [${r.left},${r.top},${r.right},${r.bottom}]")
            if (n.isClickable) sb.append(" CLICK")
            if (n.isSelected) sb.append(" SEL")
            sb.append("\n")
            for (i in 0 until n.childCount) walk(n.getChild(i), d + 1)
        }
        walk(root, 0)
        val text = sb.toString().take(200_000)
        try {
            (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager)
                .setPrimaryClip(ClipData.newPlainText("diag", text))
        } catch (_: Exception) {}
        try { File(getExternalFilesDir(null), "diag.txt").writeText(text) } catch (_: Exception) {}
        toast("Copied (${text.length})")
    }

    // ---------- Panel melayang: Jeda / Berhenti / (Simpan, Hapus, Semua) ----------
    // Panel ini disembunyikan otomatis oleh ScreenLock (digantikan garis tipis di tepi kanan),
    // kecuali saat mode "Pilih manual", yang butuh tombol Simpan/Hapus.

    private fun circleBtn(kind: IconDrawable.Kind, bg: Int, onClick: () -> Unit) = ImageView(this).apply {
        setImageDrawable(IconDrawable(kind, Color.WHITE))
        setPadding(dp(9), dp(9), dp(9), dp(9))
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(bg) }
        layoutParams = LinearLayout.LayoutParams(dp(38), dp(38)).apply { rightMargin = dp(8) }
        setOnClickListener { onClick() }
    }

    private fun choiceBtn(label: String, kind: IconDrawable.Kind, bg: Int, onClick: () -> Unit) =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(9), dp(12), dp(9))
            background = GradientDrawable().apply { setColor(bg); cornerRadius = dp(18).toFloat() }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                .apply { rightMargin = dp(6) }
            addView(ImageView(this@CleanerService).apply {
                setImageDrawable(IconDrawable(kind, Color.WHITE))
                layoutParams = LinearLayout.LayoutParams(dp(14), dp(14)).apply { rightMargin = dp(5) }
            })
            addView(TextView(this@CleanerService).apply {
                text = label; setTextColor(Color.WHITE); textSize = 12f
                setTypeface(typeface, Typeface.BOLD)
            })
            setOnClickListener { onClick() }
        }

    private fun showOverlay() {
        if (overlay != null) return
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(14), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F2141418"))
                cornerRadius = dp(26).toFloat()
                setStroke(dp(1), Color.parseColor("#33333C"))
            }
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val pauseBtn = circleBtn(IconDrawable.Kind.PAUSE, Color.parseColor("#2A2A33")) { togglePause() }
        overlayPause = pauseBtn
        top.addView(pauseBtn)
        top.addView(circleBtn(IconDrawable.Kind.STOP, Color.parseColor("#FE2C55")) { stopCleaning() })
        val label = TextView(this).apply {
            setTextColor(Color.WHITE); textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(4), 0, dp(4), 0)
        }
        overlayLabel = label
        top.addView(label)
        panel.addView(top)

        val choice = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
            setPadding(0, dp(8), 0, 0)
        }
        choice.addView(choiceBtn(tr("Simpan", "Keep"), IconDrawable.Kind.LOCK, Color.parseColor("#2A2A33")) { choose(1) })
        choice.addView(choiceBtn(tr("Hapus", "Remove"), IconDrawable.Kind.TRASH, Color.parseColor("#FE2C55")) { choose(2) })
        choice.addView(choiceBtn(tr("Semua", "All"), IconDrawable.Kind.FORWARD, Color.parseColor("#2A2A33")) { choose(3) })
        overlayChoice = choice
        panel.addView(choice)

        val (sw, _) = screen()
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = sw - dp(200)
            y = dp(90)
        }
        var sx = 0; var sy = 0; var tx = 0f; var ty = 0f; var moved = false
        panel.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = lp.x; sy = lp.y; tx = e.rawX; ty = e.rawY; moved = false; true }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - tx).toInt()
                    val dy = (e.rawY - ty).toInt()
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) moved = true
                    if (moved) {
                        lp.x = sx + dx; lp.y = sy + dy
                        try { wm.updateViewLayout(v, lp) } catch (_: Exception) {}
                    }
                    true
                }
                else -> false
            }
        }
        overlay = panel
        wm.addView(panel, lp)
        updateOverlay()
    }

    private fun showChoice(show: Boolean) {
        overlayChoice?.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun updateOverlay() {
        overlayLabel?.text = tr("Hapus", "Removed") + " $doneCount"
        overlayPause?.setImageDrawable(IconDrawable(
            if (paused) IconDrawable.Kind.PLAY else IconDrawable.Kind.PAUSE, Color.WHITE))
    }

    private fun hideOverlay() {
        val o = overlay ?: return
        try { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(o) } catch (_: Exception) {}
        overlay = null
        overlayLabel = null
        overlayPause = null
        overlayChoice = null
=======
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.File
import kotlin.math.abs
import kotlin.random.Random

class CleanerService : AccessibilityService() {

    companion object {
        var instance: CleanerService? = null
        var listener: (() -> Unit)? = null
        var lastStatus = ""
        var isRunning = false
        var doneCount = 0
        var skipCount = 0
        var cycleCount = 0
        var cycleSum = 0L
        var startedAt = 0L

        val TIKTOK_PACKAGES = setOf(
            "com.zhiliaoapp.musically",      // TikTok
            "com.ss.android.ugc.trill",      // TikTok (varian Asia)
            "com.zhiliaoapp.musically.go"    // TikTok Lite
        )
        // Kata pendek (<= 3 huruf) dicocokkan persis, sisanya "mengandung"
        val PROFILE_KW = listOf("me", "profile", "profil", "saya")
        val UNDO_KW = listOf(
            "undo repost", "batalkan repost", "batal repost",
            "urungkan repost", "hapus repost", "undo"
        )
        val SHARE_KW = listOf("share", "bagikan")
        val SHEET_KW = listOf("send to", "kirim ke", "copy link", "salin tautan", "salin link")
        // Penanda iklan
        val AD_KW = listOf(
            "sponsored", "bersponsor", "disponsori", "promoted",
            "learn more", "shop now", "install now", "pelajari lebih", "beli sekarang"
        )
        val AD_EXACT = setOf("ad", "ads", "iklan", "promosi")
        const val MAX_MISS = 4
        const val FIRST_VIDEO_OFFSET = 0.22f

        // Posisi cadangan tombol Share (pecahan layar), dari screenshot 720x1600
        const val SHARE_X = 0.929f
        const val SHARE_Y = 0.814f
    }

    private enum class Phase { HOME, PROFILE, TAB, VIDEO, CLEAN }

    private class Cand(val node: AccessibilityNodeInfo, val r: Rect) {
        val area get() = r.width().toLong() * r.height()
    }

    private val h = Handler(Looper.getMainLooper())
    private var running: Boolean
        get() = isRunning
        set(v) { isRunning = v }

    private var phase = Phase.HOME
    private var mode = 0          // 0=Unlike, 1=Unfavorite, 2=Unrepost
    private var isId = true
    private var tabKw: List<String> = emptyList()
    private var undoKw: List<String> = UNDO_KW
    private var launchPkgs: List<String> = emptyList()
    private var tabIndex = 1      // urutan ikon tab: 1=Favorit, 2=Repost, 3=Suka
    private var limit = 0         // 0 = tanpa batas
    private var dMin = 400
    private var dMax = 1000
    private var verifyWait = 450L
    private var missCount = 0
    private var waitCount = 0
    private var homeTries = 0
    private var tabBottom = 0
    private var cycleStart = 0L
    private var emaMs = 700f      // rata-rata waktu muat yang teramati (ms)

    private var overlay: View? = null
    private var overlayLabel: TextView? = null

    override fun onServiceConnected() { instance = this }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() { stopCleaning() }
    override fun onUnbind(intent: Intent?): Boolean {
        stopCleaning(); instance = null
        return super.onUnbind(intent)
    }

    // ---------- Bahasa & waktu ----------

    private fun tr(id: String, en: String) = if (isId) id else en
    private fun dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()
    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_LONG).show()

    private fun delay(): Long = (dMin + Random.nextInt(dMax - dMin + 1)).toLong()
    private fun lagF(): Float = (emaMs / 700f).coerceIn(1f, 3.5f)
    private fun loadWait(ms: Long): Long = (ms * lagF()).toLong()
    private fun next(extra: Long = 0) { h.postDelayed({ tick() }, delay() + extra) }
    private fun swipeSoon() { h.postDelayed({ swipe() }, delay()) }

    // Belajar dari kecepatan muat yang sebenarnya
    private fun observe(ms: Long) {
        emaMs = 0.7f * emaMs + 0.3f * ms.coerceIn(200L, 15000L).toFloat()
    }

    private fun hasNetwork(): Boolean = try {
        val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        val nc = cm.getNetworkCapabilities(cm.activeNetwork)
        nc != null && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    } catch (e: Exception) { true }

    private fun initLagFromNetwork() {
        emaMs = try {
            val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
            val nc = cm.getNetworkCapabilities(cm.activeNetwork)
            val down = nc?.linkDownstreamBandwidthKbps ?: 0
            when {
                nc == null -> 1800f
                down in 1..2000 -> 1800f
                down in 2001..6000 -> 1100f
                else -> 700f
            }
        } catch (e: Exception) { 900f }
    }

    @Suppress("DEPRECATION")
    private fun screen(): Pair<Int, Int> {
        val dm = DisplayMetrics()
        (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(dm)
        return dm.widthPixels to dm.heightPixels
    }

    // ---------- Kontrol ----------

    fun startCleaning(mode: Int, tab: List<String>, extraUndo: List<String>, tabIdx: Int,
                      speed: Int, indo: Boolean, limit: Int, pkgs: List<String>): Boolean {
        isId = indo
        if (mode != 2 && Build.VERSION.SDK_INT < 30) {
            toast(tr("Mode ini butuh Android 11 ke atas", "This mode requires Android 11 or newer"))
            return false
        }
        this.mode = mode
        tabKw = tab
        undoKw = UNDO_KW + extraUndo
        tabIndex = tabIdx
        this.limit = limit
        launchPkgs = pkgs
        when (speed) {
            0 -> { dMin = 1000; dMax = 3000; verifyWait = 700 }   // Aman
            1 -> { dMin = 400; dMax = 1000; verifyWait = 450 }    // Cepat
            else -> { dMin = 150; dMax = 450; verifyWait = 350 }  // Turbo
        }
        initLagFromNetwork()
        missCount = 0; waitCount = 0; homeTries = 0
        doneCount = 0; skipCount = 0; cycleCount = 0; cycleSum = 0L; cycleStart = 0L
        startedAt = SystemClock.uptimeMillis()
        phase = Phase.HOME
        running = true
        showOverlay()
        status(tr("Menyiapkan...", "Getting ready..."))
        h.postDelayed({ tick() }, loadWait(1500))
        return true
    }

    fun stopCleaning() = endSession("stop", tr("Dihentikan", "Stopped"))

    // code: done / limit / stop / err
    private fun endSession(code: String, msg: String) {
        val was = running
        running = false
        h.removeCallbacksAndMessages(null)
        hideOverlay()
        lastStatus = msg
        if (was) {
            saveHistory(code)
            if (code != "stop") toast(msg)
        }
        listener?.invoke()
    }

    private fun saveHistory(code: String) {
        try {
            val sp = getSharedPreferences("aeryth", MODE_PRIVATE)
            val dur = (SystemClock.uptimeMillis() - startedAt) / 1000
            val line = "${System.currentTimeMillis()};$mode;$doneCount;$skipCount;$dur;$code"
            val old = (sp.getString("history", "") ?: "").split("\n").filter { it.isNotBlank() }
            sp.edit().putString("history", (listOf(line) + old).take(50).joinToString("\n")).apply()
        } catch (_: Exception) {}
    }

    private fun status(msg: String) {
        lastStatus = msg
        Log.d("TC", msg)
        overlayLabel?.text = tr("Berhenti", "Stop") + "  ·  $doneCount"
        listener?.invoke()
    }

    // done=true: berhenti karena memang sudah selesai / daftar habis
    private fun failed(msg: String, done: Boolean = false): Boolean {
        if (++missCount >= MAX_MISS) {
            if (done) endSession("done", tr("Selesai · $doneCount video dibersihkan",
                "Finished · $doneCount videos cleaned"))
            else endSession("err", msg)
            return true
        }
        return false
    }

    private fun onCleaned() {
        doneCount++
        missCount = 0
        status(tr("Dibersihkan: $doneCount video", "Cleaned: $doneCount videos"))
        if (limit in 1..doneCount) {
            endSession("limit", tr("Batas tercapai · $doneCount video dibersihkan",
                "Limit reached · $doneCount videos cleaned"))
            return
        }
        swipeSoon()
    }

    private fun skipAd() {
        skipCount++
        status(tr("Iklan terdeteksi, dilewati", "Ad detected, skipped"))
        swipeSoon()
    }

    private fun relaunch() {
        for (p in launchPkgs) {
            val i = packageManager.getLaunchIntentForPackage(p) ?: continue
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try { startActivity(i) } catch (_: Exception) {}
            return
        }
    }

    // ---------- Alur utama ----------

    private fun tick() {
        if (!running) return
        if (!hasNetwork()) {
            status(tr("Menunggu koneksi internet...", "Waiting for connection..."))
            h.postDelayed({ tick() }, 2000)
            return
        }
        val root = rootInActiveWindow
        val pkg = root?.packageName?.toString()
        if (root == null || pkg == null || pkg !in TIKTOK_PACKAGES) {
            if (phase == Phase.HOME) {
                if (++homeTries > 12) {
                    endSession("err", tr("Aplikasi tidak terbuka. Berhenti.", "The app did not open. Stopped."))
                    return
                }
                status(tr("Membuka aplikasi...", "Opening the app..."))
                relaunch()
                next(loadWait(1500)); return
            }
            if (failed(tr("Aplikasi tidak di layar. Berhenti.", "App is not on screen. Stopped."))) return
            next(loadWait(500)); return
        }
        when (phase) {
            Phase.HOME -> stepHome(root)
            Phase.PROFILE -> stepProfile(root)
            Phase.TAB -> stepTab(root)
            Phase.VIDEO -> stepVideo(root)
            Phase.CLEAN -> if (mode == 2) cleanRepost() else cleanIcon()
        }
    }

    // 0) Dari mana pun: tekan Back sampai menu bawah (Home / Me) terlihat
    private fun stepHome(root: AccessibilityNodeInfo) {
        val (_, sh) = screen()
        val nav = findAll(root, PROFILE_KW).any { it.r.top > sh * 0.8 }
        if (nav) {
            homeTries = 0
            phase = Phase.PROFILE
            next(loadWait(200))
            return
        }
        if (++homeTries > 14) {
            endSession("err", tr("Tidak bisa kembali ke beranda. Berhenti.", "Could not return to the home screen. Stopped."))
            return
        }
        status(tr("Kembali ke beranda...", "Returning to home..."))
        performGlobalAction(GLOBAL_ACTION_BACK)
        next(loadWait(500))
    }

    // 1) Profil ("Me")
    private fun stepProfile(root: AccessibilityNodeInfo) {
        val (sw, sh) = screen()
        val c = findAll(root, PROFILE_KW)
            .filter { it.r.top > sh * 0.8 }
            .minByOrNull { it.area }
        if (c == null && waitCount < 3) {
            waitCount++; next(loadWait(800)); return
        }
        waitCount = 0
        status(tr("Membuka profil...", "Opening profile..."))
        if (c != null) tapRect(c.r) else tapAt(sw * 0.9f, sh * 0.955f)
        missCount = 0; phase = Phase.TAB
        next(loadWait(1200))
    }

    // 2) Tab Favorit / Repost / Suka
    private fun stepTab(root: AccessibilityNodeInfo) {
        val (sw, sh) = screen()
        var rect: Rect? = findAll(root, tabKw)
            .filter { it.r.top < sh * 0.7 && it.r.top > sh * 0.15 }
            .maxByOrNull { it.r.top }?.r
        if (rect == null) {
            val row = findTabRow(root, sw, sh)
            if (row != null && tabIndex < row.size) rect = row[tabIndex]
        }
        if (rect == null && waitCount < 3) {
            waitCount++; next(loadWait(800)); return
        }
        waitCount = 0
        status(tr("Memilih tab...", "Selecting tab..."))
        if (rect == null) {
            tabBottom = (sh * 0.395f).toInt()
            tapAt(sw * (0.1f + 0.2f * tabIndex), sh * 0.375f)
        } else {
            tabBottom = rect.bottom
            tapRect(rect)
        }
        missCount = 0; phase = Phase.VIDEO
        next(loadWait(1200))
    }

    // 3) Buka video paling atas
    private fun stepVideo(root: AccessibilityNodeInfo) {
        val (sw, _) = screen()
        val cells = ArrayList<Rect>()
        collectCells(root, sw, cells)
        val cell = cells.minWithOrNull(compareBy<Rect>({ it.top }, { it.left }))
        status(tr("Membuka video pertama...", "Opening first video..."))
        if (cell != null) tapAt(cell.centerX().toFloat(), cell.centerY().toFloat())
        else tapAt(sw / 6f, tabBottom + sw * FIRST_VIDEO_OFFSET)
        missCount = 0; phase = Phase.CLEAN
        cycleStart = SystemClock.uptimeMillis()
        next(loadWait(1500))
    }

    // ---------- Deteksi iklan ----------

    private fun isAd(root: AccessibilityNodeInfo?): Boolean {
        if (root == null) return false
        var found = false
        fun walk(n: AccessibilityNodeInfo?) {
            if (n == null || found) return
            for (cs in listOf(n.text, n.contentDescription)) {
                val t = cs?.toString()?.lowercase()?.trim() ?: continue
                if (t.length in 2..40 && (t in AD_EXACT || AD_KW.any { t.contains(it) })) {
                    found = true
                    return
                }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i))
        }
        walk(root)
        return found
    }

    // ---------- Unlike / Unfavorite ----------

    private fun cleanIcon() {
        if (isAd(rootInActiveWindow)) { skipAd(); return }
        val t0 = SystemClock.uptimeMillis()
        status(tr("Memindai video... ($doneCount selesai)", "Scanning video... ($doneCount done)"))
        locateIcon(loadWait(4000)) { pt ->
            if (!running) return@locateIcon
            if (pt == null) {
                if (failed("", true)) return@locateIcon
                skipCount++
                swipeSoon()
            } else if (isAd(rootInActiveWindow)) {
                skipAd()
            } else {
                observe(SystemClock.uptimeMillis() - t0)
                missCount = 0
                tapAndVerify(pt, 0)
            }
        }
    }

    // Tap ikon, lalu cek ulang: kalau ikon masih aktif, tap lagi (maks 3x)
    private fun tapAndVerify(pt: PointF, attempt: Int) {
        tapAt(pt.x + Random.nextInt(9) - 4, pt.y + Random.nextInt(9) - 4)
        h.postDelayed({ verify(attempt, 2) }, verifyWait + ((lagF() - 1f) * 250f).toLong())
    }

    private fun verify(attempt: Int, tries: Int) {
        if (!running) return
        shoot { bmp ->
            if (!running) { bmp?.recycle(); return@shoot }
            if (bmp == null) {
                if (tries > 0) h.postDelayed({ verify(attempt, tries - 1) }, 400) else onCleaned()
                return@shoot
            }
            val again = findIcon(bmp)
            bmp.recycle()
            when {
                again == null -> onCleaned()
                attempt < 2 -> tapAndVerify(again, attempt + 1)
                else -> {
                    if (failed(tr("Tap tidak mengubah ikon.", "Tap did not change the icon."))) return@shoot
                    skipCount++
                    swipeSoon()
                }
            }
        }
    }

    private fun locateIcon(timeoutMs: Long, cb: (PointF?) -> Unit) {
        val end = SystemClock.uptimeMillis() + timeoutMs
        fun poll() {
            if (!running) return
            shoot { bmp ->
                val pt = if (bmp != null) findIcon(bmp) else null
                bmp?.recycle()
                when {
                    !running -> {}
                    pt != null -> cb(pt)
                    SystemClock.uptimeMillis() >= end -> cb(null)
                    else -> h.postDelayed({ poll() }, 350)
                }
            }
        }
        poll()
    }

    // Cari ikon AKTIF (hati merah / bookmark kuning) di kolom kanan layar.
    private fun findIcon(b: Bitmap): PointF? {
        val w = b.width
        val hgt = b.height
        val s = w / 720f
        val x0 = (w * 0.85f).toInt()
        val x1 = (w * 0.995f).toInt()
        val y0 = (hgt * 0.38f).toInt()
        val y1 = (hgt * 0.90f).toInt()
        val sw = x1 - x0
        val sh = y1 - y0
        if (sw <= 0 || sh <= 0) return null
        val px = IntArray(sw * sh)
        b.getPixels(px, 0, sw, x0, y0, sw, sh)

        fun match(c: Int): Boolean {
            val r = Color.red(c); val g = Color.green(c); val bl = Color.blue(c)
            return if (mode == 0) r > 200 && g < 110 && bl < 150      // merah
                   else r > 215 && g in 140..230 && bl < 100          // kuning
        }

        val rowCnt = IntArray(sh)
        val rowMin = IntArray(sh) { Int.MAX_VALUE }
        val rowMax = IntArray(sh) { -1 }
        for (y in 0 until sh) {
            for (x in 0 until sw) {
                if (match(px[y * sw + x])) {
                    rowCnt[y]++
                    if (x < rowMin[y]) rowMin[y] = x
                    if (x > rowMax[y]) rowMax[y] = x
                }
            }
        }

        val lo = (16 * s).toInt()
        val hi = (90 * s).toInt()
        val gapMax = (6 * s).toInt().coerceAtLeast(3)
        var best: PointF? = null
        var y = 0
        while (y < sh) {
            if (rowCnt[y] < 2) { y++; continue }
            val top = y
            var bottom = y
            var cnt = 0
            var minX = Int.MAX_VALUE
            var maxX = -1
            var gap = 0
            var yy = y
            while (yy < sh && gap <= gapMax) {
                if (rowCnt[yy] >= 2) {
                    bottom = yy; cnt += rowCnt[yy]; gap = 0
                    minX = minOf(minX, rowMin[yy]); maxX = maxOf(maxX, rowMax[yy])
                } else gap++
                yy++
            }
            y = yy
            val cw = maxX - minX + 1
            val ch = bottom - top + 1
            if (cw in lo..hi && ch in lo..hi && cnt.toFloat() / (cw * ch) >= 0.3f) {
                val cx = (minX + maxX) / 2
                val cy = (top + bottom) / 2
                // Pusat harus terisi warna aktif; tombol "+" (follow) punya tanda plus
                // putih di tengah sehingga otomatis ditolak.
                var ok = 0
                var tot = 0
                for (dy in -2..2) for (dx in -2..2) {
                    val xx = cx + dx
                    val y2 = cy + dy
                    if (xx in 0 until sw && y2 in 0 until sh) {
                        tot++
                        if (match(px[y2 * sw + xx])) ok++
                    }
                }
                if (tot > 0 && ok * 10 >= tot * 6) {
                    best = PointF((x0 + cx).toFloat(), (y0 + cy).toFloat())
                }
            }
        }
        Log.d("TC", "findIcon mode=$mode -> $best (layar ${w}x$hgt)")
        return best
    }

    // ---------- Unrepost (lewat menu Share) ----------

    private fun cleanRepost() {
        if (isAd(rootInActiveWindow)) { skipAd(); return }
        val t0 = SystemClock.uptimeMillis()
        status(tr("Membuka menu bagikan...", "Opening share menu..."))
        val root = rootInActiveWindow
        val (sw, sh) = screen()
        val share = if (root != null) findShare(root, sw, sh) else null
        if (share != null) tapRect(share)
        else tapAt(sw * SHARE_X + Random.nextInt(9) - 4, sh * SHARE_Y + Random.nextInt(9) - 4)

        h.postDelayed({
            pollUndo(SystemClock.uptimeMillis() + loadWait(7000), t0)
        }, 600L + ((lagF() - 1f) * 300f).toLong())
    }

    // Tombol Share = ikon terbawah di kolom kanan (di bawah Favorit)
    private fun findShare(root: AccessibilityNodeInfo, sw: Int, sh: Int): Rect? {
        val byLabel = findAll(root, SHARE_KW)
            .filter { it.r.centerX() > sw * 0.8 && it.r.top > sh * 0.45 }
            .minByOrNull { it.area }
        if (byLabel != null) return byLabel.r
        var best: Rect? = null
        fun walk(n: AccessibilityNodeInfo?) {
            if (n == null) return
            if (n.isClickable) {
                val r = Rect()
                n.getBoundsInScreen(r)
                if (r.centerX() > sw * 0.85 && r.centerY() > sh * 0.45 && r.centerY() < sh * 0.87 &&
                    r.width() > sw * 0.06 && r.width() < sw * 0.25 && r.height() < sh * 0.12) {
                    val cur = best
                    if (cur == null || r.centerY() > cur.centerY()) best = r
                }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i))
        }
        walk(root)
        return best
    }

    // Tunggu tombol "Undo repost" muncul di menu Share, lalu tap
    private fun pollUndo(end: Long, t0: Long) {
        if (!running) return
        val root = rootInActiveWindow
        val u = if (root != null) findAll(root, undoKw).minByOrNull { it.area } else null
        if (u != null) {
            observe(SystemClock.uptimeMillis() - t0)
            h.postDelayed({
                if (!running) return@postDelayed
                val r2 = rootInActiveWindow
                val fresh = if (r2 != null) findAll(r2, undoKw).minByOrNull { it.area } else null
                status(tr("Membatalkan repost...", "Undoing repost..."))
                tapRect((fresh ?: u).r)
                waitProcessed(SystemClock.uptimeMillis())
            }, 300L + Random.nextInt(250))
            return
        }
        if (SystemClock.uptimeMillis() >= end) {
            closeSheetIfOpen()
            if (failed("", true)) return
            skipCount++
            swipeSoon()
            return
        }
        h.postDelayed({ pollUndo(end, t0) }, 400)
    }

    // Setelah Undo di-tap: tunggu TikTok selesai memproses (menu tertutup)
    private fun waitProcessed(t0: Long) {
        val end = t0 + loadWait(8000)
        var gone = 0
        fun poll() {
            if (!running) return
            val root = rootInActiveWindow
            val open = root != null && findAll(root, SHEET_KW + undoKw).isNotEmpty()
            gone = if (open) 0 else gone + 1
            when {
                gone >= 2 -> {
                    observe(SystemClock.uptimeMillis() - t0)
                    waitLabelGone()
                }
                SystemClock.uptimeMillis() >= end -> {
                    closeSheetIfOpen()
                    if (failed(tr("Undo repost belum selesai.", "Undo repost did not complete."))) return
                    skipCount++
                    swipeSoon()
                }
                else -> h.postDelayed({ poll() }, 400)
            }
        }
        poll()
    }

    // Tunggu label "Reposted" hilang (tanda undo benar-benar diproses), baru scroll
    private fun waitLabelGone() {
        status(tr("Menunggu TikTok memproses...", "Waiting for the app to process..."))
        val end = SystemClock.uptimeMillis() + loadWait(3500)
        fun poll() {
            if (!running) return
            val root = rootInActiveWindow
            val still = root != null && findAll(root, listOf("reposted")).isNotEmpty()
            if (!still || SystemClock.uptimeMillis() >= end) {
                h.postDelayed({ if (running) onCleaned() }, loadWait(300))
                return
            }
            h.postDelayed({ poll() }, 400)
        }
        poll()
    }

    // BACK hanya kalau menu Share benar-benar terbuka (agar tidak keluar dari video)
    private fun closeSheetIfOpen() {
        val root = rootInActiveWindow
        if (root != null && findAll(root, SHEET_KW).isNotEmpty()) performGlobalAction(GLOBAL_ACTION_BACK)
    }

    // ---------- Swipe + tunggu benar-benar berpindah ----------

    private fun swipe() {
        if (!running) return
        val now = SystemClock.uptimeMillis()
        if (cycleStart > 0) { cycleSum += now - cycleStart; cycleCount++ }
        cycleStart = now
        listener?.invoke()

        val (hash0, _) = nodeSig(rootInActiveWindow)
        shoot { b0 ->
            val sig0 = if (b0 != null) sigOf(b0) else null
            b0?.recycle()
            if (!running) return@shoot
            val (sw, sh) = screen()
            val x = sw / 2f + Random.nextInt(41) - 20
            val p = Path().apply {
                moveTo(x, sh * 0.75f + Random.nextInt(41) - 20)
                lineTo(x, sh * 0.25f)
            }
            gesture(p, (200 + Random.nextInt(140)).toLong())
            h.postDelayed({ waitScrolled(sig0, hash0) { tick() } }, 300)
        }
    }

    // Tunggu sampai video benar-benar berganti dan tidak sedang loading
    private fun waitScrolled(prevSig: IntArray?, prevHash: Int, cb: () -> Unit) {
        val t0 = SystemClock.uptimeMillis()
        val end = t0 + loadWait(5000)
        var changed = false
        var lastHash = prevHash
        var stable = 0
        fun poll() {
            if (!running) return
            val (hash, loading) = nodeSig(rootInActiveWindow)
            shoot { bmp ->
                var pixelChanged = false
                val noPix = prevSig == null || bmp == null
                if (!noPix && bmp != null && prevSig != null) {
                    pixelChanged = sigDiff(prevSig, sigOf(bmp)) > 28f
                }
                bmp?.recycle()
                if (!running) return@shoot
                if (hash != prevHash || pixelChanged) changed = true
                stable = if (hash == lastHash) stable + 1 else 0
                lastHash = hash
                val now = SystemClock.uptimeMillis()
                val ready = changed && !loading && stable >= 1
                val fallback = noPix && !loading && now - t0 >= loadWait(1500)
                if (ready || fallback || now >= end) {
                    if (ready) observe(now - t0)
                    cb()
                } else {
                    h.postDelayed({ poll() }, 350)
                }
            }
        }
        poll()
    }

    // Tanda tangan isi layar: hash teks elemen + deteksi spinner loading
    private fun nodeSig(root: AccessibilityNodeInfo?): Pair<Int, Boolean> {
        var hash = 17
        var loading = false
        val (sw, sh) = screen()
        fun walk(n: AccessibilityNodeInfo?) {
            if (n == null) return
            val cn = n.className?.toString() ?: ""
            if (cn.contains("ProgressBar")) {
                val r = Rect()
                n.getBoundsInScreen(r)
                // spinner = persegi sedang; garis progres video tipis diabaikan
                if (r.height() > sh * 0.02 && r.width() > sw * 0.02 && r.height() > r.width() * 0.5) {
                    loading = true
                }
            } else if (!cn.contains("SeekBar")) {
                val t = n.text?.toString()
                val d = n.contentDescription?.toString()
                if (!t.isNullOrEmpty() && t.length < 200) hash = hash * 31 + t.hashCode()
                if (!d.isNullOrEmpty() && d.length < 200) hash = hash * 31 + d.hashCode()
            }
            for (i in 0 until n.childCount) walk(n.getChild(i))
        }
        walk(root)
        return hash to loading
    }

    private fun sigOf(b: Bitmap): IntArray {
        val w = b.width
        val hh = b.height
        val cols = 10
        val rows = 16
        val out = IntArray(cols * rows)
        var k = 0
        for (r in 0 until rows) for (c in 0 until cols) {
            val x = (w * (0.06f + 0.70f * (c + 0.5f) / cols)).toInt().coerceIn(0, w - 1)
            val y = (hh * (0.20f + 0.62f * (r + 0.5f) / rows)).toInt().coerceIn(0, hh - 1)
            val p = b.getPixel(x, y)
            out[k++] = (Color.red(p) * 3 + Color.green(p) * 6 + Color.blue(p)) / 10
        }
        return out
    }

    private fun sigDiff(a: IntArray, b: IntArray): Float {
        var s = 0L
        for (i in a.indices) s += abs(a[i] - b[i])
        return s / a.size.toFloat()
    }

    // ---------- Helper ----------

    private fun tapRect(r: Rect) =
        tapAt((r.centerX() + Random.nextInt(11) - 5).toFloat(),
              (r.centerY() + Random.nextInt(11) - 5).toFloat())

    private fun tapAt(x: Float, y: Float) {
        val p = Path().apply { moveTo(x, y) }
        gesture(p, 60)
    }

    private fun gesture(p: Path, duration: Long) {
        val b = GestureDescription.Builder()
        b.addStroke(GestureDescription.StrokeDescription(p, 0, duration))
        dispatchGesture(b.build(), null, null)
    }

    // Screenshot -> Bitmap software (null kalau gagal / Android < 11)
    private fun shoot(cb: (Bitmap?) -> Unit) {
        if (Build.VERSION.SDK_INT < 30) { cb(null); return }
        try {
            takeScreenshot(
                Display.DEFAULT_DISPLAY, mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(res: AccessibilityService.ScreenshotResult) {
                        var bmp: Bitmap? = null
                        try {
                            val hb = res.hardwareBuffer
                            val hw = Bitmap.wrapHardwareBuffer(hb, res.colorSpace)
                            bmp = hw?.copy(Bitmap.Config.ARGB_8888, false)
                            hw?.recycle()
                            hb.close()
                        } catch (e: Exception) {
                            Log.d("TC", "screenshot error: $e")
                        }
                        cb(bmp)
                    }

                    override fun onFailure(errorCode: Int) {
                        Log.d("TC", "screenshot gagal, kode=$errorCode")
                        cb(null)
                    }
                })
        } catch (e: Exception) {
            Log.d("TC", "takeScreenshot error: $e")
            cb(null)
        }
    }

    // Kata <= 3 huruf harus sama persis, sisanya cukup "mengandung"
    private fun matchKw(n: AccessibilityNodeInfo, kws: List<String>): Boolean {
        val parts = listOfNotNull(n.contentDescription, n.text)
            .map { it.toString().lowercase().trim() }
        return parts.any { p ->
            p.isNotEmpty() && kws.any { k -> if (k.length <= 3) p == k else p.contains(k) }
        }
    }

    private fun findAll(root: AccessibilityNodeInfo, kws: List<String>): List<Cand> {
        val out = ArrayList<Cand>()
        fun walk(n: AccessibilityNodeInfo?) {
            if (n == null) return
            if (matchKw(n, kws)) {
                val r = Rect()
                n.getBoundsInScreen(r)
                if (r.width() > 0 && r.height() > 0) out.add(Cand(n, r))
            }
            for (i in 0 until n.childCount) walk(n.getChild(i))
        }
        walk(root)
        return out
    }

    // Baris tab profil: >= 4 node clickable selebar ~1/5 layar di satu baris
    private fun findTabRow(root: AccessibilityNodeInfo, sw: Int, sh: Int): List<Rect>? {
        val all = ArrayList<Rect>()
        fun walk(n: AccessibilityNodeInfo?) {
            if (n == null) return
            if (n.isClickable) {
                val r = Rect()
                n.getBoundsInScreen(r)
                if (r.width() > sw * 0.13 && r.width() < sw * 0.27 &&
                    r.height() < sh * 0.1 && r.top > sh * 0.15 && r.top < sh * 0.7) all.add(r)
            }
            for (i in 0 until n.childCount) walk(n.getChild(i))
        }
        walk(root)
        val sorted = all.sortedBy { it.top }
        var best: List<Rect> = emptyList()
        var cur = ArrayList<Rect>()
        for (r in sorted) {
            if (cur.isNotEmpty() && r.top - cur[0].top > 20) {
                if (cur.size > best.size) best = cur
                cur = ArrayList()
            }
            cur.add(r)
        }
        if (cur.size > best.size) best = cur
        return if (best.size >= 4) best.sortedBy { it.left } else null
    }

    // Kotak video di grid: node clickable berukuran sekitar 1/3 lebar layar
    private fun collectCells(n: AccessibilityNodeInfo?, sw: Int, out: MutableList<Rect>) {
        if (n == null) return
        if (n.isClickable) {
            val r = Rect()
            n.getBoundsInScreen(r)
            if (r.width() > sw * 0.25 && r.width() < sw * 0.5 &&
                r.height() >= r.width() * 0.9 && r.top >= tabBottom - 5) out.add(r)
        }
        for (i in 0 until n.childCount) collectCells(n.getChild(i), sw, out)
    }

    // ---------- Diagnostik (tersembunyi di Pengaturan) ----------

    fun dumpScreen() {
        val root = rootInActiveWindow
        if (root == null) { toast("Screen unreadable"); return }
        val sb = StringBuilder()
        sb.append("pkg=${root.packageName} screen=${screen()}\n")
        fun walk(n: AccessibilityNodeInfo?, d: Int) {
            if (n == null) return
            val r = Rect()
            n.getBoundsInScreen(r)
            sb.append("  ".repeat(d)).append(n.className)
                .append(" id=").append(n.viewIdResourceName)
                .append(" txt=").append(n.text)
                .append(" desc=").append(n.contentDescription)
                .append(" [${r.left},${r.top},${r.right},${r.bottom}]")
            if (n.isClickable) sb.append(" CLICK")
            if (n.isSelected) sb.append(" SEL")
            sb.append("\n")
            for (i in 0 until n.childCount) walk(n.getChild(i), d + 1)
        }
        walk(root, 0)
        val text = sb.toString().take(200_000)
        try {
            (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager)
                .setPrimaryClip(ClipData.newPlainText("diag", text))
        } catch (_: Exception) {}
        try { File(getExternalFilesDir(null), "diag.txt").writeText(text) } catch (_: Exception) {}
        toast("Copied (${text.length})")
    }

    // ---------- Tombol STOP melayang (bisa digeser) ----------

    private fun showOverlay() {
        if (overlay != null) return
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager

        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(6), dp(18), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F2141418"))
                cornerRadius = dp(26).toFloat()
                setStroke(dp(1), Color.parseColor("#33333C"))
            }
        }
        val iconView = ImageView(this).apply {
            setImageDrawable(IconDrawable(IconDrawable.Kind.STOP, Color.WHITE))
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#FE2C55"))
            }
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36))
        }
        val label = TextView(this).apply {
            text = tr("Berhenti", "Stop") + "  ·  $doneCount"
            setTextColor(Color.WHITE)
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(10), 0, 0, 0)
        }
        pill.addView(iconView)
        pill.addView(label)
        overlayLabel = label

        val (sw, _) = screen()
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,   // layar tetap menyala
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = sw - dp(170)
            y = dp(90)
        }

        var sx = 0
        var sy = 0
        var tx = 0f
        var ty = 0f
        var moved = false
        pill.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    sx = lp.x; sy = lp.y; tx = e.rawX; ty = e.rawY; moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - tx).toInt()
                    val dy = (e.rawY - ty).toInt()
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) moved = true
                    if (moved) {
                        lp.x = sx + dx; lp.y = sy + dy
                        try { wm.updateViewLayout(v, lp) } catch (_: Exception) {}
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) stopCleaning()
                    true
                }
                else -> false
            }
        }
        overlay = pill
        wm.addView(pill, lp)
    }

    private fun hideOverlay() {
        val o = overlay ?: return
        try { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(o) }
        catch (_: Exception) {}
        overlay = null
        overlayLabel = null
>>>>>>> branch 'main' of https://github.com/itsreallyryuu/Tiktok-Cleaner.git
    }
}