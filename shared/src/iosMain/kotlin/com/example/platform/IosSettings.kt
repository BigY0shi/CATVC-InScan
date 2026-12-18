package com.example.platform

import platform.Foundation.NSUserDefaults

// NSUserDefaults, one suite per name ("shop_connection", "label_settings"), so clear() only ever
// clears its own keys. The app's data container is protected by iOS data protection.
class IosSettings(name: String) : Settings {
    private val defaults = NSUserDefaults(suiteName = "com.countryatv.inscan.$name")

    override fun string(key: String): String? = defaults.stringForKey(key)
    override fun float(key: String, default: Float): Float =
        if (defaults.objectForKey(key) == null) default else defaults.floatForKey(key)
    override fun int(key: String, default: Int): Int =
        if (defaults.objectForKey(key) == null) default else defaults.integerForKey(key).toInt()

    override fun edit(block: Settings.Editor.() -> Unit) {
        object : Settings.Editor {
            override fun clear() {
                defaults.dictionaryRepresentation().keys.forEach { k -> (k as? String)?.let { defaults.removeObjectForKey(it) } }
            }
            override fun putString(key: String, value: String?) {
                if (value == null) defaults.removeObjectForKey(key) else defaults.setObject(value, forKey = key)
            }
            override fun putFloat(key: String, value: Float) = defaults.setFloat(value, forKey = key)
            override fun putInt(key: String, value: Int) = defaults.setInteger(value.toLong(), forKey = key)
            override fun remove(key: String) = defaults.removeObjectForKey(key)
        }.block()
    }
}

val iosSettingsFactory = SettingsFactory { name -> IosSettings(name) }
