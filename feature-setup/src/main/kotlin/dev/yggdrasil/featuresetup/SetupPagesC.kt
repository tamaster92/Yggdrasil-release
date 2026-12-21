package dev.yggdrasil.featuresetup

import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.yggdrasil.core.design.YggButton
import dev.yggdrasil.core.design.YggProgress
import dev.yggdrasil.core.design.YggTextField
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.model.SetupAccount
import dev.yggdrasil.core.model.ShizukuStage
import kotlinx.coroutines.delay

private const val ACCT_PREFIX = "acct:"
private const val REFOCUS_MS = 120L
private const val MASK_MAX = 12

/** Page 7: the five services that find art and details. All optional; A opens a service's form. */
@Composable
internal fun AccountsPage(
    accounts: List<SetupAccount>,
    actions: SetupActions,
    first: FocusRequester,
    popup: String?,
    setPopup: (String?) -> Unit,
) {
    val open = accounts.firstOrNull { popup == ACCT_PREFIX + it.id }
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    var lastOpened by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(popup) {
        val id = lastOpened
        if (popup == null && id != null) {
            delay(REFOCUS_MS)
            runCatching { requesters[id]?.requestFocus() }
        }
    }
    Box(Modifier.fillMaxSize()) {
        ScrollArea(Modifier.fillMaxSize().blockedWhen(popup != null), PaddingValues(horizontal = 6.dp)) {
            Note(
                "Optional. Yggdrasil finds art and details for your games with these services. " +
                    "You can skip all of this and add keys later in Settings.",
                Modifier.padding(bottom = 10.dp),
            )
            accounts.forEachIndexed { i, a ->
                val requester = if (i == 0) first else requesters.getOrPut(a.id) { FocusRequester() }
                if (i == 0) requesters[a.id] = first
                SetupRow(
                    a.title + if (a.recommended) "   recommended" else "",
                    Modifier.focusRequester(requester),
                    detail = a.detail,
                    trailing =
                        when {
                            a.ready && a.tested -> "Tested"
                            a.ready -> "Set up"
                            else -> "Not set up"
                        },
                    trailingColor = if (a.ready) YggTheme.colors.accent else YggTheme.colors.textMuted,
                    onClick = {
                        lastOpened = a.id
                        setPopup(ACCT_PREFIX + a.id)
                    },
                )
            }
        }
        if (open != null) AccountForm(open, actions) { setPopup(null) }
    }
}

@Composable
private fun AccountForm(account: SetupAccount, actions: SetupActions, onClose: () -> Unit) {
    val values = remember(account.id) { mutableStateMapOf<String, String>() }
    var editing by remember(account.id) { mutableStateOf<String?>(null) }
    var result by remember(account.id) { mutableStateOf<String?>(null) }
    val firstField = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(REFOCUS_MS)
        runCatching { firstField.requestFocus() }
    }
    OverlayPanel {
        Text(account.title.uppercase(), style = YggTheme.type.title, color = YggTheme.colors.accent)
        Note(account.hint)
        ScrollArea(Modifier.weight(1f, fill = false), stick = LocalStick.current) {
            account.fields.forEachIndexed { i, f ->
                val typed = values[f.id].orEmpty()
                if (editing == f.id) {
                    Column(Modifier.padding(vertical = 6.dp)) {
                        Text(f.label, style = YggTheme.type.label, color = YggTheme.colors.textMuted)
                        Box(
                            Modifier.fillMaxWidth().background(
                                YggTheme.colors.surfaceHigh,
                                RoundedCornerShape(10.dp),
                            ).padding(horizontal = 12.dp),
                        ) {
                            YggTextField(
                                typed,
                                { values[f.id] = it },
                                f.label,
                                secret = f.secret,
                                imeAction = EditorInfo.IME_ACTION_DONE,
                                onDone = { editing = null },
                            )
                        }
                    }
                } else {
                    SetupRow(
                        f.label,
                        if (i == 0) Modifier.focusRequester(firstField) else Modifier,
                        detail =
                            when {
                                typed.isEmpty() && account.ready -> "Saved. Type to replace it"
                                typed.isEmpty() -> "Empty"
                                f.secret -> "\u2022".repeat(minOf(typed.length, MASK_MAX))
                                else -> typed
                            },
                        trailing = "Edit",
                        onClick = { editing = f.id },
                    )
                }
            }
        }
        result?.let { Text(it, style = YggTheme.type.label, color = YggTheme.colors.accent) }
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        ) {
            YggButton(
                "Test",
                {
                    actions.onSaveAccount(account.id, values.toMap())
                    result = "Testing\u2026"
                    actions.onTestAccount(
                        account.id,
                    ) { ok -> result = if (ok) "\u2713 Connected. This works." else "That did not work. Check the keys." }
                },
                primary = false,
            )
            YggButton(
                "Save",
                {
                    actions.onSaveAccount(account.id, values.toMap())
                    onClose()
                },
            )
        }
    }
}

/** Page 8: what was set up, what to do on the way out, and Open Yggdrasil. */
@Composable
internal fun FinalizePage(state: SetupState, actions: SetupActions, first: FocusRequester) {
    val included = state.folders.rows.filter { it.included }
    val scanAvailable = included.isNotEmpty()
    val fetchAvailable = state.accounts.any { it.ready }
    var scan by remember { mutableStateOf(scanAvailable) }
    var fetch by remember { mutableStateOf(fetchAvailable) }
    var started by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        if (started) {
            WorkView(state, Modifier.weight(1f))
        } else {
            ScrollArea(Modifier.weight(1f), PaddingValues(horizontal = 6.dp)) {
                GroupLabel("Your setup")
                Summary(state, included.sumOf { it.games }, included.size)
                GroupLabel("When you continue", Modifier.padding(top = 6.dp))
                SwitchRow(
                    "Scan my game folders",
                    if (scanAvailable) "Adds your games to the library" else "No game folders chosen",
                    scan,
                    enabled = scanAvailable,
                ) { scan = !scan }
                SwitchRow(
                    "Fetch art and details",
                    if (fetchAvailable) "Covers, videos and descriptions, in the background" else "No account set up",
                    fetch,
                    enabled = fetchAvailable,
                ) { fetch = !fetch }
            }
        }
        Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
            YggButton(
                "Open Yggdrasil",
                {
                    val doScan = scan && scanAvailable
                    val doFetch = fetch && fetchAvailable
                    if (!started && (doScan || doFetch)) {
                        started = true
                        actions.onStartWork(doScan, doFetch)
                    } else {
                        actions.onFinish()
                    }
                },
                Modifier.focusRequester(first),
            )
        }
    }
}

@Composable
private fun Summary(state: SetupState, games: Int, folders: Int) {
    val needed = state.permissions.filter { it.required }
    val optional = state.permissions.filterNot { it.required }
    val ready = state.accounts.count { it.ready }
    SummaryRow(
        true,
        "Permissions",
        "${needed.count { it.granted }} of ${needed.size} needed allowed \u00b7 ${optional.count { it.granted }} optional",
        "Ready",
    )
    SummaryRow(
        state.shizuku == ShizukuStage.Ready,
        "Shizuku",
        if (state.shizuku == ShizukuStage.Ready) "Running and allowed" else "Not set up. You can do it later in Settings",
        if (state.shizuku == ShizukuStage.Ready) "Ready" else "Skipped",
    )
    SummaryRow(
        state.platforms.any { it.ticked.isNotEmpty() },
        "Emulators",
        "${state.platforms.size} platforms \u00b7 ${state.platforms.sumOf { it.ticked.size }} emulators chosen",
        "Ready",
    )
    SummaryRow(
        folders > 0,
        "Game folders",
        if (folders > 0) "$folders folders \u00b7 $games games \u00b7 ${state.folders.platforms.size} platforms" else "None chosen yet",
        if (folders > 0) "Ready" else "Skipped",
    )
    SummaryRow(ready > 0, "Accounts", "$ready of ${state.accounts.size} services set up", if (ready > 0) "Ready" else "Skipped")
}

@Composable
private fun SummaryRow(ok: Boolean, title: String, detail: String, value: String) {
    val c = YggTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(
            vertical = 3.dp,
        ).background(c.surfaceRaised, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(20.dp).background(if (ok) c.accent else c.track, CircleShape), contentAlignment = Alignment.Center) {
            Text(if (ok) "\u2713" else "\u2013", style = YggTheme.type.label, color = if (ok) c.surface else c.textMuted)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = YggTheme.type.heading.copy(fontSize = 15.sp), color = c.text)
            Text(detail, style = YggTheme.type.label, color = c.textMuted)
        }
        Text(value, style = YggTheme.type.label, color = if (ok) c.accent else c.textMuted)
    }
}

/** The two jobs the last page started, with their progress. Open Yggdrasil stays available; the work carries on in the background. */
@Composable
private fun WorkView(state: SetupState, modifier: Modifier) {
    val w = state.work
    Column(modifier.padding(horizontal = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Note("Almost there. You can open Yggdrasil now, this carries on in the background.")
        if (w.scanned || w.scanning) {
            WorkCard(
                "Scanning game folders",
                if (w.scanned) "Done" else "Working",
                if (w.scanned) 1f else 0f,
                if (w.scanned) "${state.gameCount} games added in ${state.systemCount} platforms" else "Reading your folders\u2026",
            )
        }
        if (w.fetching || w.fetchTotal > 0) {
            val fraction = if (w.fetchTotal == 0) 0f else w.fetchDone.toFloat() / w.fetchTotal
            WorkCard(
                "Fetching art and details",
                "${w.fetchDone} of ${w.fetchTotal}",
                fraction,
                "Progress also shows in Settings \u203a Library.",
            )
        }
    }
}

@Composable
private fun WorkCard(title: String, status: String, fraction: Float, line: String) {
    val c = YggTheme.colors
    Column(
        Modifier.fillMaxWidth().background(c.surfaceRaised, RoundedCornerShape(12.dp)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = YggTheme.type.heading.copy(fontSize = 15.sp), color = c.text)
            Text(status, style = YggTheme.type.label, color = c.accent)
        }
        YggProgress(fraction)
        Text(line, style = YggTheme.type.label, color = c.textMuted)
    }
}
