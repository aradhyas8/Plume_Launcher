package dev.plume

import android.content.SharedPreferences

/** Only what the tests use: strings, ints and floats, in and out. */
internal class FakePrefs : SharedPreferences {
    val values = HashMap<String, Any>()
    override fun getString(key: String?, defValue: String?) = values[key] as String? ?: defValue
    override fun getInt(key: String?, defValue: Int) = values[key] as Int? ?: defValue
    override fun getFloat(key: String?, defValue: Float) = values[key] as Float? ?: defValue
    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        override fun putString(key: String?, value: String?): SharedPreferences.Editor = also { values[key!!] = value!! }
        override fun putInt(key: String?, value: Int): SharedPreferences.Editor = also { values[key!!] = value }
        override fun apply() {}
        override fun commit() = true
        override fun putStringSet(key: String?, values: MutableSet<String>?) = throw UnsupportedOperationException()
        override fun putLong(key: String?, value: Long) = also { values[key!!] = value }
        override fun putFloat(key: String?, value: Float) = throw UnsupportedOperationException()
        override fun putBoolean(key: String?, value: Boolean) = also { values[key!!] = value }
        override fun remove(key: String?): SharedPreferences.Editor = also { values.remove(key) }
        override fun clear() = throw UnsupportedOperationException()
    }
    override fun getAll() = HashMap(values)
    override fun getStringSet(key: String?, defValues: MutableSet<String>?) = throw UnsupportedOperationException()
    override fun getLong(key: String?, defValue: Long) = values[key] as Long? ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean) = values[key] as Boolean? ?: defValue
    override fun contains(key: String?) = key in values
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
}
