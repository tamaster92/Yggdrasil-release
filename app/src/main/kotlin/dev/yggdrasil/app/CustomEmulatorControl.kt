package dev.yggdrasil.app

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.yggdrasil.core.data.emulator.CustomEmulator
import dev.yggdrasil.core.data.emulator.CustomEmulators
import dev.yggdrasil.core.data.emulator.EmulatorProfile
import dev.yggdrasil.core.model.CoreInfo
import dev.yggdrasil.core.model.EmulatorDraft
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** The emulators the owner added (kept in a file in the app's own storage), and the Add emulator form while it is open. */
@Singleton
class CustomEmulatorControl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val bundled: List<EmulatorProfile>,
    ) {
        private val file = File(context.filesDir, "custom_emulators.json")
        private val saved = MutableStateFlow(read())
        private val profilesMutable = MutableStateFlow(build(saved.value))
        private val draftMutable = MutableStateFlow(EmulatorDraft())
        private val names = context.getSharedPreferences("emulator_names", Context.MODE_PRIVATE)

        /** The launch profiles of the owner's emulators, ready to sit next to the bundled ones. */
        val profiles: StateFlow<List<EmulatorProfile>> = profilesMutable.asStateFlow()

        /** The form being filled in. */
        val draft: StateFlow<EmulatorDraft> = draftMutable.asStateFlow()

        /** The built-in core list for the core picker. */
        val cores: List<CoreInfo> by lazy {
            runCatching { context.assets.open("cores.json").bufferedReader().use { it.readText() } }
                .map { CustomEmulators.parseCores(it) }.getOrDefault(emptyList())
        }

        /** [profile] under the name the owner gave it, if they renamed it. */
        fun named(profile: EmulatorProfile): EmulatorProfile =
            names.getString(profile.id, null)?.let { profile.copy(name = it) } ?: profile

        /** Gives an emulator a name of the owner's choosing; a blank name goes back to the original. */
        fun rename(id: String, name: String) {
            names.edit().apply { if (name.isBlank()) remove(id) else putString(id, name.trim()) }.apply()
        }

        /** Starts a fresh form. */
        fun startDraft() {
            draftMutable.value = EmulatorDraft()
        }

        fun edit(change: (EmulatorDraft) -> EmulatorDraft) {
            draftMutable.value = change(draftMutable.value)
        }

        /** Saves the form as a new emulator. Returns what is missing, or null once it is saved. */
        fun save(): String? {
            val d = draftMutable.value
            d.missing()?.let { return it }
            update(saved.value + CustomEmulators.from(d, CustomEmulators.nextId(saved.value)))
            draftMutable.value = EmulatorDraft()
            return null
        }

        fun remove(id: String) {
            names.edit().remove(id).apply()
            update(saved.value.filterNot { it.id == id })
        }

        private fun update(list: List<CustomEmulator>) {
            saved.value = list
            runCatching { file.writeText(CustomEmulators.encode(list)) }
            profilesMutable.value = build(list)
        }

        private fun read(): List<CustomEmulator> = runCatching { CustomEmulators.decode(file.readText()) }.getOrDefault(emptyList())

        private fun build(list: List<CustomEmulator>) = list.mapNotNull { CustomEmulators.toProfile(it, bundled) }
    }
