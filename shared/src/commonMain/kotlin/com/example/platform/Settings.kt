package com.example.platform

// Small private key-value storage (SharedPreferences on Android, NSUserDefaults on iOS). On
// Android the names and keys are the ones the app always used, so a phone keeps its connection,
// sign-in and label size across the update. A null value removes the key.
interface Settings {
    fun string(key: String): String?
    fun float(key: String, default: Float): Float
    fun int(key: String, default: Int): Int
    fun edit(block: Editor.() -> Unit)

    interface Editor {
        fun clear()
        fun putString(key: String, value: String?)
        fun putFloat(key: String, value: Float)
        fun putInt(key: String, value: Int)
        fun remove(key: String)
    }
}

fun interface SettingsFactory {
    fun open(name: String): Settings
}

// In memory only, for tests and previews.
class MemorySettings : Settings {
    private val values = mutableMapOf<String, Any>()
    override fun string(key: String) = values[key] as? String
    override fun float(key: String, default: Float) = values[key] as? Float ?: default
    override fun int(key: String, default: Int) = values[key] as? Int ?: default
    override fun edit(block: Settings.Editor.() -> Unit) {
        val e = object : Settings.Editor {
            override fun clear() = values.clear()
            override fun putString(key: String, value: String?) { if (value == null) values.remove(key) else values[key] = value }
            override fun putFloat(key: String, value: Float) { values[key] = value }
            override fun putInt(key: String, value: Int) { values[key] = value }
            override fun remove(key: String) { values.remove(key) }
        }
        e.block()
    }
}
