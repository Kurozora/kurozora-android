package app.kurozora.core.settings

import android.content.Context
import android.content.SharedPreferences

/**
 * Simple key-value persistence abstraction supporting Android [SharedPreferences] in production
 * and [InMemoryKeyValueStore] in JVM unit tests.
 */
interface KeyValueStore {
    fun getStringOrNull(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
    fun keys(): Set<String>
    fun clear()
}

class SharedPreferencesKeyValueStore(
    context: Context,
    name: String = DEFAULT_PREFS_NAME,
) : KeyValueStore {
    companion object {
        const val DEFAULT_PREFS_NAME = "kurozora_prefs"
    }

    private val prefs: SharedPreferences = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    override fun getStringOrNull(key: String): String? = prefs.getString(key, null)

    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }

    override fun keys(): Set<String> = prefs.all.keys

    override fun clear() {
        prefs.edit().clear().apply()
    }
}

class InMemoryKeyValueStore : KeyValueStore {
    private val map = linkedMapOf<String, String>()

    override fun getStringOrNull(key: String): String? = map[key]
    override fun putString(key: String, value: String) {
        map[key] = value
    }

    override fun remove(key: String) {
        map.remove(key)
    }

    override fun keys(): Set<String> = map.keys.toSet()
    override fun clear() = map.clear()
}
