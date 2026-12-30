package com.aritxonly.bdfun.infra.testing

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MemorySharedPreferencesTest {
    @Test fun storesPrimitivesDefensiveStringSetsRemoveClearAndNotifiesListeners() {
        val prefs = MemorySharedPreferences()
        val changed = mutableListOf<String?>()
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key -> changed += key }
        prefs.registerOnSharedPreferenceChangeListener(listener)

        val inputSet = mutableSetOf("a", "b")
        prefs.edit()
            .putString("s", "hello")
            .putStringSet("set", inputSet)
            .putInt("i", 7)
            .putLong("l", 42L)
            .putFloat("f", 1.5f)
            .putBoolean("b", true)
            .commit()

        inputSet += "mutated"
        assertEquals("hello", prefs.getString("s", null))
        assertEquals(setOf("a", "b"), prefs.getStringSet("set", null))
        assertEquals(7, prefs.getInt("i", 0))
        assertEquals(42L, prefs.getLong("l", 0L))
        assertEquals(1.5f, prefs.getFloat("f", 0f), 0.001f)
        assertTrue(prefs.getBoolean("b", false))
        assertEquals(listOf("s", "set", "i", "l", "f", "b"), changed)

        val readSet = prefs.getStringSet("set", null)!!
        readSet += "mutated-after-read"
        assertEquals(setOf("a", "b"), prefs.getStringSet("set", null))

        prefs.edit().remove("s").apply()
        assertFalse(prefs.contains("s"))
        assertNull(prefs.getString("s", null))

        prefs.edit().clear().apply()
        assertTrue(prefs.all.isEmpty())
    }
}
