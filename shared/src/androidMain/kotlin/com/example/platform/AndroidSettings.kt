package com.example.platform

import android.content.Context
import android.content.SharedPreferences

// SharedPreferences under the same file names the app always used.
class AndroidSettings(private val prefs: SharedPreferences) : Settings {
    constructor(context: Context, name: String) : this(context.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE))

    override fun string(key: String): String? = prefs.getString(key, null)
    override fun float(key: String, default: Float): Float = prefs.getFloat(key, default)
    override fun int(key: String, default: Int): Int = prefs.getInt(key, default)
    override fun edit(block: Settings.Editor.() -> Unit) {
        val e = prefs.edit()
        object : Settings.Editor {
            override fun clear() { e.clear() }
            override fun putString(key: String, value: String?) { e.putString(key, value) }
            override fun putFloat(key: String, value: Float) { e.putFloat(key, value) }
            override fun putInt(key: String, value: Int) { e.putInt(key, value) }
            override fun remove(key: String) { e.remove(key) }
        }.block()
        e.apply()
    }
}

fun androidSettingsFactory(context: Context) = SettingsFactory { name -> AndroidSettings(context, name) }
