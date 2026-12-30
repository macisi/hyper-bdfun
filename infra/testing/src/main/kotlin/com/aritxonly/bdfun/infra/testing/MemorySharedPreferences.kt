package com.aritxonly.bdfun.infra.testing

import android.content.SharedPreferences

/** 纯 JVM 内存版 SharedPreferences 夹具，供 infra/feature/app 单测复用而无需启动 Robolectric。 */
class MemorySharedPreferences : SharedPreferences {
    private val data = linkedMapOf<String, Any?>()
    private val listeners = linkedSetOf<SharedPreferences.OnSharedPreferenceChangeListener>()

    @Synchronized
    override fun getAll(): MutableMap<String, *> = data.mapValues { (_, value) ->
        if (value is Set<*>) value.toSet() else value
    }.toMutableMap()

    @Synchronized
    override fun getString(key: String?, defValue: String?): String? =
        data[key] as? String ?: defValue

    @Synchronized
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? {
        @Suppress("UNCHECKED_CAST")
        val stored = data[key] as? Set<String> ?: return defValues
        return stored.toMutableSet()
    }

    @Synchronized
    override fun getInt(key: String?, defValue: Int): Int = data[key] as? Int ?: defValue

    @Synchronized
    override fun getLong(key: String?, defValue: Long): Long = data[key] as? Long ?: defValue

    @Synchronized
    override fun getFloat(key: String?, defValue: Float): Float = data[key] as? Float ?: defValue

    @Synchronized
    override fun getBoolean(key: String?, defValue: Boolean): Boolean =
        data[key] as? Boolean ?: defValue

    @Synchronized
    override fun contains(key: String?): Boolean = data.containsKey(key)

    @Synchronized
    override fun registerOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?,
    ) {
        if (listener != null) listeners += listener
    }

    @Synchronized
    override fun unregisterOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?,
    ) {
        if (listener != null) listeners -= listener
    }

    override fun edit(): SharedPreferences.Editor = MemoryEditor()

    private fun applyChanges(clearAll: Boolean, pending: Map<String, Any?>) {
        val (changedKeys, snapshotListeners) = synchronized(this) {
            val changed = mutableListOf<String?>()
            if (clearAll) {
                data.clear()
                changed += null
            }
            pending.forEach { (key, value) ->
                if (value == null) {
                    if (data.remove(key) != null) changed += key
                } else {
                    val stored = if (value is Set<*>) value.toSet() else value
                    data[key] = stored
                    changed += key
                }
            }
            changed to listeners.toList()
        }
        snapshotListeners.forEach { listener ->
            changedKeys.forEach { key -> listener.onSharedPreferenceChanged(this, key) }
        }
    }

    private inner class MemoryEditor : SharedPreferences.Editor {
        private val pending = linkedMapOf<String, Any?>()
        private var clearAll = false

        override fun putString(key: String?, value: String?) = apply {
            if (key != null) pending[key] = value
        }

        override fun putStringSet(key: String?, values: MutableSet<String>?) = apply {
            if (key != null) pending[key] = values?.toSet()
        }

        override fun putInt(key: String?, value: Int) = apply {
            if (key != null) pending[key] = value
        }

        override fun putLong(key: String?, value: Long) = apply {
            if (key != null) pending[key] = value
        }

        override fun putFloat(key: String?, value: Float) = apply {
            if (key != null) pending[key] = value
        }

        override fun putBoolean(key: String?, value: Boolean) = apply {
            if (key != null) pending[key] = value
        }

        override fun remove(key: String?) = apply {
            if (key != null) pending[key] = null
        }

        override fun clear() = apply { clearAll = true }

        override fun commit(): Boolean {
            apply()
            return true
        }

        override fun apply() {
            applyChanges(clearAll, pending)
        }
    }
}
