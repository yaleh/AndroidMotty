package com.example.androidmotty.config

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SharedPreferencesServiceConfigStoreTest {
    @Test
    fun `load base url returns null when nothing has been saved`() {
        val store = SharedPreferencesServiceConfigStore(FakeSharedPreferences())

        assertNull(store.loadBaseUrl())
    }

    @Test
    fun `save base url persists normalized value`() {
        val store = SharedPreferencesServiceConfigStore(FakeSharedPreferences())

        store.saveBaseUrl(" http://localhost/ ")

        assertEquals("http://localhost", store.loadBaseUrl())
    }

    @Test
    fun `save base url promotes normalized value to history front`() {
        val store = SharedPreferencesServiceConfigStore(FakeSharedPreferences())

        store.saveBaseUrl(" http://first.local/ ")
        store.saveBaseUrl("http://second.local")

        assertEquals(
            listOf("http://second.local", "http://first.local"),
            store.loadBaseUrlHistory()
        )
    }

    @Test
    fun `save base url deduplicates history by normalized value`() {
        val store = SharedPreferencesServiceConfigStore(FakeSharedPreferences())

        store.saveBaseUrl("http://first.local")
        store.saveBaseUrl(" http://first.local/ ")

        assertEquals(listOf("http://first.local"), store.loadBaseUrlHistory())
    }

    @Test
    fun `history is capped to most recent entries`() {
        val store = SharedPreferencesServiceConfigStore(FakeSharedPreferences())

        (1..10).forEach { index ->
            store.saveBaseUrl("http://host$index.local")
        }

        assertEquals(
            listOf(
                "http://host10.local",
                "http://host9.local",
                "http://host8.local",
                "http://host7.local",
                "http://host6.local",
                "http://host5.local",
                "http://host4.local",
                "http://host3.local"
            ),
            store.loadBaseUrlHistory()
        )
    }

    @Test
    fun `legacy active base url appears as history when history key is absent`() {
        val preferences = FakeSharedPreferences()
        preferences.edit().putString("base_url", "http://legacy.local").apply()
        val store = SharedPreferencesServiceConfigStore(preferences)

        assertEquals(listOf("http://legacy.local"), store.loadBaseUrlHistory())
    }

    private class FakeSharedPreferences : SharedPreferences {
        private val values = mutableMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = values

        override fun getString(key: String?, defValue: String?): String? {
            return values[key] as? String ?: defValue
        }

        override fun edit(): SharedPreferences.Editor = Editor(values)

        override fun contains(key: String?): Boolean = values.containsKey(key)

        override fun getBoolean(key: String?, defValue: Boolean): Boolean = values[key] as? Boolean ?: defValue

        override fun getFloat(key: String?, defValue: Float): Float = values[key] as? Float ?: defValue

        override fun getInt(key: String?, defValue: Int): Int = values[key] as? Int ?: defValue

        override fun getLong(key: String?, defValue: Long): Long = values[key] as? Long ?: defValue

        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? {
            @Suppress("UNCHECKED_CAST")
            return values[key] as? MutableSet<String> ?: defValues
        }

        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    }

    private class Editor(
        private val values: MutableMap<String, Any?>
    ) : SharedPreferences.Editor {
        override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
            if (key != null) values[key] = value
        }

        override fun apply() = Unit

        override fun commit(): Boolean = true

        override fun clear(): SharedPreferences.Editor = apply { values.clear() }

        override fun remove(key: String?): SharedPreferences.Editor = apply {
            if (key != null) values.remove(key)
        }

        override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = apply {
            if (key != null) this.values[key] = values
        }

        override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply {
            if (key != null) values[key] = value
        }

        override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply {
            if (key != null) values[key] = value
        }

        override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply {
            if (key != null) values[key] = value
        }

        override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply {
            if (key != null) values[key] = value
        }
    }
}
