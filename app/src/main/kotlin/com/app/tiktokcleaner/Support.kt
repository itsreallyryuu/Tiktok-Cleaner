package com.app.tiktokcleaner

import android.app.Activity
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.Window
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Lapor bug / saran / tanya lewat grup Telegram, dengan template yang terisi otomatis. */
object Support {
    // Ganti dengan username publik (mis. https://t.me/aeryth_support) kalau sudah dibuat
    const val TG_URL = "https://t.me/+6ZPvTPfNYPBmMTM1"
    private val TAGS = listOf("BUG", "SARAN", "TANYA")

    fun openGroup(a: Activity) {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(TG_URL))
        try { a.startActivity(Intent(i).setPackage("org.telegram.messenger")); return } catch (_: Exception) {}
        try { a.startActivity(i) } catch (_: Exception) {
            Toast.makeText(a, "Telegram tidak ditemukan di HP ini", Toast.LENGTH_LONG).show()
        }
    }

    private fun maskLog(raw: String, mask: Boolean): String {
        val lines = raw.split("\n").filter { it.isNotBlank() }
        return (if (mask) lines.filter { !it.contains("teks[") } else lines).joinToString("\n")
    }

    fun build(c: Context, type: Int, desc: String, withLog: Boolean, mask: Boolean): String {
        val sp = c.getSharedPreferences("aeryth", Context.MODE_PRIVATE)
        val names = listOf("Unlike", "Unfavorite", "Unrepost")
        val speeds = listOf("Aman", "Cepat", "Turbo")
        val date = SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.getDefault()).format(Date())
        val text = desc.trim().ifEmpty { "(tulis di sini)" }
        val sb = StringBuilder()
        sb.append("#${TAGS[type]} #Tikcleaner\n")
        sb.append("Versi: ${MainActivity.VERSION} (${MainActivity.VERSION_CODE})\n")
        sb.append("HP / Android: ${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n")
        sb.append("Tanggal & jam: $date\n")
        when (type) {
            0 -> {
                val app = if (sp.getInt("app", 0) == 0) "TikTok" else "TikTok Lite"
                val scope = if (sp.getInt("scope", 0) == 1) "Semua mode" else "Satu mode"
                sb.append("Mode: ${names[sp.getInt("mode", 0).coerceIn(0, 2)]} | Aplikasi: $app | " +
                    "Kecepatan: ${speeds[sp.getInt("speed", 1).coerceIn(0, 2)]} | Cakupan: $scope\n")
                sb.append("Layanan: ${if (CleanerService.instance != null) "aktif" else "tidak aktif"}\n")
                sb.append("Status terakhir: ${CleanerService.lastStatus.ifBlank { "-" }}\n")
                sb.append("Hasil: dihapus ${CleanerService.doneCount}, dilewati ${CleanerService.skipCount}, gagal ${CleanerService.failCount}\n")
                sb.append("Masalah: $text\n")
                sb.append("Langkah: (tulis di sini)\n")
                sb.append("Seharusnya: (tulis di sini)\n")
            }
            1 -> {
                sb.append("Saran: $text\n")
                sb.append("Manfaatnya: (tulis di sini)\n")
            }
            else -> sb.append("Pertanyaan: $text\n")
        }
        var out = sb.toString()
        if (type == 0 && withLog) {
            val log = maskLog(CleanerService.logTail(40), mask)
            val room = 3900 - out.length - 8
            if (log.isNotBlank() && room > 200) out += "Log:\n" + (if (log.length > room) log.takeLast(room) else log)
        }
        return out
    }

    private fun copy(a: Context, t: String) {
        (a.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
            .setPrimaryClip(ClipData.newPlainText("laporan", t))
    }

    fun show(a: Activity) {
        val p = Ui.pal(a)
        val indo = p.id
        fun s(id: String, en: String) = if (indo) id else en
        fun dp(v: Int) = Ui.dp(a, v)

        var type = 0
        var withLog = true
        var mask = true
        var preview: TextView? = null
        var desc: EditText? = null
        var logRow: LinearLayout? = null
        val topics = listOf("Tikcleaner · Bug", "Tikcleaner · Saran", "Tanya Jawab Umum")

        val col = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(16))
            background = Ui.shape(a, p.surface, 22)
        }
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        d.setContentView(ScrollView(a).apply { addView(col) })
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.setLayout((a.resources.displayMetrics.widthPixels * 0.94f).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT)
        d.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        fun refresh() { preview?.text = build(a, type, desc?.text?.toString() ?: "", withLog, mask) }

        col.addView(Ui.tv(a, s("Lapor bug / saran", "Report bug / idea"), 19f, p.text, true))
        
        // FIX: Mengganti nama variabel dari 'hint' menjadi 'hintInfo'
        val hintInfo = Ui.tv(a, "", 12f, p.sub).apply { setPadding(0, dp(6), 0, dp(10)) }
        fun setHint() {
            hintInfo.text = s("Setelah Telegram terbuka, tempel di topik \"${topics[type]}\".",
                "Once Telegram opens, paste it in the topic \"${topics[type]}\".")
        }
        setHint()
        col.addView(hintInfo)

        col.addView(Ui.segmented(a, p, listOf("Bug", s("Saran", "Idea"), s("Tanya", "Ask")),
            listOf<IconDrawable.Kind?>(IconDrawable.Kind.STOP, IconDrawable.Kind.BOLT, IconDrawable.Kind.GLOBE), 0) {
            type = it
            logRow?.visibility = if (it == 0) android.view.View.VISIBLE else android.view.View.GONE
            desc?.hint = when (it) {
                0 -> s("Ceritakan masalahnya...", "Describe the problem...")
                1 -> s("Tulis saran / idemu...", "Write your idea...")
                else -> s("Tulis pertanyaanmu...", "Write your question...")
            }
            setHint(); refresh()
        })

        val et = EditText(a).apply {
            hint = s("Ceritakan masalahnya...", "Describe the problem...")
            textSize = 14f
            setTextColor(p.text)
            setHintTextColor(p.sub)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minLines = 3
            maxLines = 6
            gravity = Gravity.TOP or Gravity.START
            background = Ui.shape(a, p.surface2, 12, p.stroke)
            setPadding(dp(12), dp(11), dp(12), dp(11))
            layoutParams = LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP).apply { topMargin = dp(12) }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, af: Int) {}
                override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) { refresh() }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        desc = et
        col.addView(et)

        val lr = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        lr.addView(Ui.tv(a, s("SERTAKAN LOG", "INCLUDE LOG"), 11f, p.sub, true).apply { setPadding(0, dp(12), 0, dp(6)) })
        lr.addView(Ui.segmented(a, p, listOf(s("Ya", "Yes"), s("Tidak", "No")),
            listOf<IconDrawable.Kind?>(null, null), 0) { withLog = it == 0; refresh() })
        lr.addView(Ui.tv(a, s("SAMARKAN TEKS LAYAR (nama akun, caption)", "MASK ON-SCREEN TEXT (usernames, captions)"),
            11f, p.sub, true).apply { setPadding(0, dp(12), 0, dp(6)) })
        lr.addView(Ui.segmented(a, p, listOf(s("Ya", "Yes"), s("Tidak", "No")),
            listOf<IconDrawable.Kind?>(null, null), 0) { mask = it == 0; refresh() })
        logRow = lr
        col.addView(lr)

        col.addView(Ui.tv(a, s("PRATINJAU (ini yang akan disalin)", "PREVIEW (this will be copied)"), 11f, p.sub, true)
            .apply { setPadding(0, dp(14), 0, dp(6)) })
        val pv = Ui.tv(a, "", 10.5f, p.sub).apply { typeface = Typeface.MONOSPACE }
        preview = pv
        col.addView(ScrollView(a).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.MATCH, dp(170))
            background = Ui.shape(a, p.surface2, 12)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            addView(pv)
        })
        refresh()

        col.addView(Ui.button(a, p, s("Salin & buka Telegram", "Copy & open Telegram"), IconDrawable.Kind.GLOBE, true, 52) {
            copy(a, build(a, type, et.text.toString(), withLog, mask))
            Toast.makeText(a, s("Laporan disalin. Tempel di topik ${topics[type]}.",
                "Report copied. Paste it in the topic ${topics[type]}."), Toast.LENGTH_LONG).show()
            d.dismiss()
            openGroup(a)
        })
        col.addView(Ui.button(a, p, s("Hanya salin", "Copy only"), IconDrawable.Kind.COPY, false, 46) {
            copy(a, build(a, type, et.text.toString(), withLog, mask))
            Toast.makeText(a, s("Laporan disalin", "Report copied"), Toast.LENGTH_SHORT).show()
        })
        col.addView(Ui.button(a, p, s("Buka grup saja", "Open group only"), IconDrawable.Kind.FORWARD, false, 46) {
            d.dismiss(); openGroup(a)
        })
        col.addView(Ui.button(a, p, s("Tutup", "Close"), IconDrawable.Kind.CHEVRON_DOWN, false, 44) { d.dismiss() })
        d.show()
    }
}