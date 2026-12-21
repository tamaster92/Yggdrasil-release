package dev.yggdrasil.app

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.yggdrasil.core.input.Shortcut
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/** The shortcuts: held button combinations that press a keyboard key in the game. Saved as JSON in SharedPreferences. */
@Singleton
class ShortcutStore
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) {
        private val prefs = context.getSharedPreferences("shortcuts", Context.MODE_PRIVATE)
        private val mutable = MutableStateFlow(decode(prefs.getString(KEY, null)))
        val shortcuts: StateFlow<List<Shortcut>> = mutable.asStateFlow()

        /** Adds [shortcut], replacing one that uses the same buttons. False when its buttons are not a usable combination. */
        fun add(shortcut: Shortcut): Boolean {
            if (!shortcut.valid) return false
            save(mutable.value.filterNot { it.buttons == shortcut.buttons } + shortcut)
            return true
        }

        fun changeKey(
            index: Int,
            key: Int,
        ) {
            val current = mutable.value
            if (index in current.indices) save(current.toMutableList().also { it[index] = current[index].copy(key = key) })
        }

        fun remove(index: Int) {
            val current = mutable.value
            if (index in current.indices) save(current.filterIndexed { i, _ -> i != index })
        }

        private fun save(list: List<Shortcut>) {
            prefs.edit().putString(KEY, encode(list)).apply()
            mutable.value = list
        }

        companion object {
            private const val KEY = "list"

            fun encode(list: List<Shortcut>): String {
                val array = JSONArray()
                for (s in list) {
                    array.put(JSONObject().put("buttons", JSONArray(s.buttons.sorted())).put("key", s.key))
                }
                return array.toString()
            }

            /** Reads what [encode] wrote. Anything unreadable gives an empty list, and unusable entries are dropped. */
            @Suppress("TooGenericExceptionCaught", "SwallowedException")
            fun decode(text: String?): List<Shortcut> {
                if (text == null) return emptyList()
                return try {
                    val array = JSONArray(text)
                    (0 until array.length()).map { array.getJSONObject(it) }.map { o ->
                        val buttons = o.getJSONArray("buttons")
                        Shortcut((0 until buttons.length()).map { buttons.getInt(it) }.toSet(), o.getInt("key"))
                    }.filter { it.valid }
                } catch (e: Exception) {
                    emptyList()
                }
            }
        }
    }
