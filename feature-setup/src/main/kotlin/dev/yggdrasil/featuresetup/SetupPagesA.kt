package dev.yggdrasil.featuresetup

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.design.drawYggTree
import dev.yggdrasil.core.model.InstallStage
import dev.yggdrasil.core.model.SetupPermission
import dev.yggdrasil.core.model.SetupSettingRow
import dev.yggdrasil.core.model.ShizukuStage

private const val WELCOME_TEXT =
    "Welcome to Yggdrasil. This setup process will guide you through setting up the app and all relevant options. " +
        "Please enjoy and provide any feedback you can!"
private const val GROW_MS = 2200
private const val TEXT_FROM = 0.6f
private const val TEXT_SPAN = 0.25f

/** Page 1: the tree draws itself the first time, then the wordmark and welcome text fade in. */
@Composable
internal fun WelcomePage(played: Boolean, onPlayed: () -> Unit) {
    val progress = remember { Animatable(if (played) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!played) {
            progress.animateTo(1f, tween(GROW_MS, easing = LinearEasing))
            onPlayed()
        }
    }
    val p = progress.value
    val rest = ((p - TEXT_FROM) / TEXT_SPAN).coerceIn(0f, 1f)
    val accent = YggTheme.colors.accent
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Canvas(Modifier.fillMaxWidth().height(150.dp)) { drawYggTree(p, accent, true) }
        Text(
            "YGGDRASIL",
            style = YggTheme.type.display.copy(fontSize = 36.sp, letterSpacing = 7.sp, textAlign = TextAlign.Center),
            color = accent,
            modifier = Modifier.alpha(rest),
        )
        Text(
            WELCOME_TEXT,
            style = YggTheme.type.body,
            color = YggTheme.colors.textMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp, start = 28.dp, end = 28.dp).alpha(rest),
        )
    }
}

/** Page 2: four permissions the app needs, then four it can do without. Next waits for the first four. */
@Composable
internal fun PermissionsPage(permissions: List<SetupPermission>, onPermission: (String) -> Unit, first: FocusRequester) {
    val needed = permissions.filter { it.required }
    val optional = permissions.filterNot { it.required }
    ScrollArea(Modifier.fillMaxSize(), PaddingValues(horizontal = 6.dp, vertical = 4.dp)) {
        GroupLabel("Needed", trailing = "${needed.count { it.granted }} of ${needed.size} allowed")
        needed.forEachIndexed { i, p -> PermissionRow(p, if (i == 0) Modifier.focusRequester(first) else Modifier, onPermission) }
        GroupLabel("Optional", Modifier.padding(top = 10.dp))
        optional.forEach { PermissionRow(it, Modifier, onPermission) }
    }
}

@Composable
private fun PermissionRow(p: SetupPermission, modifier: Modifier, onPermission: (String) -> Unit) {
    SetupRow(
        p.title,
        modifier,
        detail = p.detail,
        trailing = if (p.granted) "Allowed" else "Allow",
        trailingColor = if (p.granted) YggTheme.colors.accent else YggTheme.colors.textMuted,
        onClick = { if (!p.granted) onPermission(p.id) },
    )
}

/** Page 3: Shizuku, optional. Install it, start it, allow Yggdrasil. Next always works. */
@Composable
internal fun ShizukuPage(state: SetupState, actions: SetupActions, first: FocusRequester) {
    val stage = state.shizuku
    val job = state.shizukuInstall
    val busy = job != null && job.stage != InstallStage.Done && job.stage != InstallStage.Failed
    ScrollArea(Modifier.fillMaxSize(), PaddingValues(horizontal = 6.dp, vertical = 4.dp)) {
        Note(
            "Optional. Shizuku lets Yggdrasil quit a running game, take overlay screenshots and read frame rate. " +
                "You can set it up later in Settings.",
            Modifier.padding(bottom = 6.dp),
        )
        SetupRow(
            "1  Install Shizuku",
            Modifier.focusRequester(first),
            detail =
                when {
                    stage != ShizukuStage.Missing -> "Shizuku is on this device"
                    job != null && job.stage != InstallStage.Done -> job.detail
                    else -> "Yggdrasil downloads it from its official releases and installs it"
                },
            trailing =
                when {
                    stage != ShizukuStage.Missing -> "Installed"
                    busy -> "Working"
                    state.canInstall -> "Install"
                    else -> "Allow installs"
                },
            trailingColor = if (stage != ShizukuStage.Missing) YggTheme.colors.accent else YggTheme.colors.textMuted,
            onClick = {
                if (stage == ShizukuStage.Missing && !busy) {
                    if (state.canInstall) actions.onInstallShizuku() else actions.onPermission("install")
                }
            },
        )
        SetupRow(
            "2  Start Shizuku",
            detail = "Open it and start it with wireless debugging. It must be started again after every restart",
            trailing =
                if (stage == ShizukuStage.Stopped) {
                    "Open"
                } else if (stage == ShizukuStage.Missing) {
                    "Not yet"
                } else {
                    "Running"
                },
            trailingColor = if (stage >= ShizukuStage.NeedsPermission) YggTheme.colors.accent else YggTheme.colors.textMuted,
            onClick = { if (stage == ShizukuStage.Stopped) actions.onOpenShizuku() },
        )
        SetupRow(
            "3  Allow Yggdrasil",
            detail = "Shizuku asks once whether Yggdrasil may use it",
            trailing =
                if (stage == ShizukuStage.Ready) {
                    "Allowed"
                } else if (stage == ShizukuStage.NeedsPermission) {
                    "Allow"
                } else {
                    "Not yet"
                },
            trailingColor = if (stage == ShizukuStage.Ready) YggTheme.colors.accent else YggTheme.colors.textMuted,
            onClick = { if (stage == ShizukuStage.NeedsPermission) actions.onAllowShizuku() },
        )
    }
}

/** Page 4: the launcher settings worth choosing on day one, with a small preview of the theme beside them. */
@Composable
internal fun LauncherPage(settings: List<SetupSettingRow>, onSetting: (String) -> Unit, first: FocusRequester) {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ScrollArea(Modifier.weight(1f), PaddingValues(horizontal = 6.dp, vertical = 2.dp)) {
            var lastGroup = ""
            settings.forEachIndexed { i, row ->
                if (row.group != lastGroup) {
                    GroupLabel(row.group, Modifier.padding(top = if (i == 0) 0.dp else 8.dp))
                    lastGroup = row.group
                }
                val mod = if (i == 0) Modifier.focusRequester(first) else Modifier
                if (row.toggle) {
                    SwitchRow(row.title, row.detail, row.on, mod) { onSetting(row.id) }
                } else {
                    SetupRow(
                        row.title,
                        mod,
                        detail = row.detail,
                        trailing = row.value,
                        trailingColor = YggTheme.colors.accent,
                        onClick = { onSetting(row.id) },
                    )
                }
            }
        }
        ThemePreview(Modifier.width(190.dp))
    }
}

/** A small home screen drawn in the live theme, with its colours, so changing Theme shows its effect at once. */
@Composable
private fun ThemePreview(modifier: Modifier) {
    val c = YggTheme.colors
    Column(modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("PREVIEW", style = YggTheme.type.label, color = c.textMuted)
        Box(Modifier.fillMaxWidth().height(120.dp).background(c.ground, RoundedCornerShape(12.dp)).padding(10.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.width(70.dp).height(8.dp).background(c.accent, RoundedCornerShape(4.dp)))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(3) { Box(Modifier.size(width = 38.dp, height = 38.dp).background(c.surface, RoundedCornerShape(8.dp))) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(width = 38.dp, height = 38.dp).background(c.surface, RoundedCornerShape(8.dp)))
                    Box(Modifier.size(width = 38.dp, height = 38.dp).background(c.accent, RoundedCornerShape(8.dp)))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(c.accent, c.surface, c.ground, c.text).forEach {
                Box(Modifier.size(28.dp).background(it, RoundedCornerShape(6.dp)))
            }
        }
    }
}
