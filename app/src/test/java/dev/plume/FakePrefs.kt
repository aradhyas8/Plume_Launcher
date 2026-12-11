package dev.plume

import android.content.SharedPreferences

/** Only what the tests use: strings and ints, in and out. */
internal class FakePrefs : SharedPreferences {
    val values = HashMap<String, Any>()
    override fun getString(key: String?, defValue: String?) = values[key] as String? ?: defValue
    override fun getInt(key: String?, defValue: Int) = values[key] as Int? ?: defValue
    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        override fun putString(key: String?, value: String?): SharedPreferences.Editor = also { values[key!!] = value!! }
        override fun putInt(key: String?, value: Int): SharedPreferences.Editor = also { values[key!!] = value }
        override fun apply() {}
        override fun commit() = true
        override fun putStringSet(key: String?, values: MutableSet<String>?) = throw UnsupportedOperationException()
        override fun putLong(key: String?, value: Long) = throw UnsupportedOperationException()
        override fun putFloat(key: String?, value: Float) = throw UnsupportedOperationException()
        override fun putBoolean(key: String?, value: Boolean) = throw UnsupportedOperationException()
        override fun remove(key: String?) = throw UnsupportedOperationException()
        override fun clear() = throw UnsupportedOperationException()
    }
    override fun getAll() = throw UnsupportedOperationException()
    override fun getStringSet(key: String?, defValues: MutableSet<String>?) = throw UnsupportedOperationException()
    override fun getLong(key: String?, defValue: Long) = throw UnsupportedOperationException()
    override fun getFloat(key: String?, defValue: Float) = throw UnsupportedOperationException()
    override fun getBoolean(key: String?, defValue: Boolean) = throw UnsupportedOperationException()
    override fun contains(key: String?) = throw UnsupportedOperationException()
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
}
