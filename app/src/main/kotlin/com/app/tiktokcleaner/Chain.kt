package com.app.tiktokcleaner

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast

/** Bersihkan semua mode: Unlike, lalu Unfavorite, lalu Unrepost, berurutan otomatis. */
object Chain {
    val NAMES = listOf("Unlike", "Unfavorite", "Unrepost")
    val TABS = listOf(
        listOf("liked", "disukai"),
        listOf("favorites", "favorite", "favorit", "bookmark", "saved", "disimpan"),
        listOf("reposts", "repost", "posting ulang")
    )
    val IDX = listOf(3, 1, 2)

    var active = false
    private val h = Handler(Looper.getMainLooper())
    private var all: List<Int> = emptyList()
    private val rest = ArrayList<Int>()
    private var done = 0
    private var seen = false
    private var wasLocked = false
    private var extraTab: List<String> = emptyList()
    private var extraUndo: List<String> = emptyList()
    private var speed = 1
    private var indo = true
    private var limit = 0
    private var pkgs: List<String> = emptyList()
    private var keepMode = 0
    private var keepN = 0

    /** modes = urutan lengkap; mode pertama sudah dimulai oleh pemanggil. */
    fun begin(modes: List<Int>, extraTab: List<String>, extraUndo: List<String>, speed: Int,
              indo: Boolean, limit: Int, pkgs: List<String>, keepMode: Int, keepN: Int) {
        cancel()
        if (modes.size < 2) return
        all = modes
        rest.clear(); rest.addAll(modes.drop(1))
        done = 0
        this.extraTab = extraTab; this.extraUndo = extraUndo; this.speed = speed
        this.indo = indo; this.limit = limit; this.pkgs = pkgs
        this.keepMode = keepMode; this.keepN = keepN
        seen = false; wasLocked = false
        active = true
        h.postDelayed(poll, 1000)
    }

    fun cancel() {
        active = false
        rest.clear()
        h.removeCallbacks(poll)
    }

    fun label(): String = all.joinToString(" → ") { NAMES[it.coerceIn(0, 2)] }

    fun position(): String = "${(done + 1).coerceAtMost(all.size)}/${all.size}"

    private fun lastCode(c: Context): String {
        val line = (c.getSharedPreferences("aeryth", Context.MODE_PRIVATE)
            .getString("history", "") ?: "").split("\n").firstOrNull { it.isNotBlank() } ?: return ""
        val p = line.split(";")
        return if (p.size >= 6) p[5] else ""
    }

    private val poll = object : Runnable {
        override fun run() {
            if (!active) return
            val svc = CleanerService.instance
            if (CleanerService.isRunning) {
                seen = true
                wasLocked = ScreenLock.locked
            } else if (seen) {
                seen = false
                val code = if (svc != null) lastCode(svc) else ""
                if (svc != null && rest.isNotEmpty() && (code == "done" || code == "limit")) {
                    val m = rest.removeAt(0)
                    done++
                    Toast.makeText(svc, if (indo) "Lanjut ke ${NAMES[m]}..." else "Continuing with ${NAMES[m]}...",
                        Toast.LENGTH_LONG).show()
                    h.postDelayed({ startNext(m) }, 1500)
                } else {
                    cancel()
                    return
                }
            }
            h.postDelayed(this, 1000)
        }
    }

    private fun startNext(m: Int) {
        if (!active) return
        val svc = CleanerService.instance
        if (svc == null) { cancel(); return }
        if (CleanerService.isRunning) return
        val ok = svc.startCleaning(m, TABS[m] + extraTab, extraUndo, IDX[m], speed, indo, limit,
            pkgs, keepMode, keepN)
        if (!ok) { cancel(); return }
        if (wasLocked) ScreenLock.lock()
    }
}