package dev.yggdrasil.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.yggdrasil.featureoptions.ChoiceFlowScreen

/**
 * Picks the emulator used for every game of one system. Emulators that are not installed are listed too, marked as such, so the
 * owner can choose ahead of installing. The choice is kept by [dev.yggdrasil.app.EmulatorLauncher].
 */
@Composable
internal fun EmulatorChoiceFlow(c: HostContext, systemId: String, back: () -> Unit, modifier: Modifier) {
    val launcher = c.store.launcher
    val systemName = c.library.systems.firstOrNull { it.id == systemId }?.name ?: systemId
    val labelled =
        remember(
            systemId,
        ) { launcher.profilesFor(systemId).associateBy { it.name + if (launcher.isInstalled(it)) "" else " (not installed)" } }
    val current = labelled.entries.firstOrNull { it.value.id == launcher.profileFor(systemId)?.id }?.key
    var picked by remember(systemId) { mutableStateOf(current) }
    ChoiceFlowScreen(
        "Emulator for $systemName",
        "Used for every $systemName game",
        labelled.keys.toList(),
        setOfNotNull(picked),
        false,
        { picked = it },
        {
            labelled[picked]?.let {
                launcher.choose(systemId, it.id)
                c.store.toast("$systemName: ${it.name}")
            }
            back()
        },
        modifier,
    )
}
