package com.app.tiktokcleaner

import android.content.Context

object License {
    const val CONTACT_URL = ""
    val enforced = false
    fun deviceId(ctx: Context): String = ""
    fun isActive(ctx: Context): Boolean = true
    fun activate(ctx: Context, key: String): Boolean = true
}