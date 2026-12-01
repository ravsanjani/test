package com.rsudkwaingga.timestampcamera

import android.content.Context

/** Penyimpanan lokal nama lengkap (SharedPreferences). */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("timestamp_prefs", Context.MODE_PRIVATE)
    var fullName: String
        get() = sp.getString("full_name", "") ?: ""
        set(value) { sp.edit().putString("full_name", value.trim()).apply() }
}
