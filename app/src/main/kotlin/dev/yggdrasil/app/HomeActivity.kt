package dev.yggdrasil.app

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import dev.yggdrasil.app.probe.ControlsProbe
import dev.yggdrasil.app.probe.HardwareReport
import dev.yggdrasil.app.probe.OverlayProbe
import dev.yggdrasil.app.ui.BootGate
import dev.yggdrasil.app.ui.BottomHost
import dev.yggdrasil.app.ui.ProbeActions
import dev.yggdrasil.app.ui.SingleScreenHost
import dev.yggdrasil.app.ui.TopHost
import dev.yggdrasil.core.display.DisplayMonitor
import dev.yggdrasil.core.display.LaunchResult
import dev.yggdrasil.core.display.ShowcaseLauncher
import dev.yggdrasil.core.model.DisplayPlan
import dev.yggdrasil.core.model.DisplayPlanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/** Control surface. Runs on the default display; opens [ShowcaseActivity] on the other display when one exists. */
@Suppress("TooManyFunctions")
@AndroidEntryPoint
class HomeActivity : ProbeActivity() {
    @Inject lateinit var monitor: DisplayMonitor

    private var lastAttemptedDisplay: Int? = null

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    /** Asks once, a few seconds after start, to show the "updates available" notification. A refusal is final. */
    private fun askForNotificationsOnce() {
        val prefs = getSharedPreferences("update_notified", Context.MODE_PRIVATE)
        if (prefs.getBoolean("asked", false) || UpdateNotifier.allowed(this)) return
        lifecycleScope.launch {
            delay(NOTIFY_ASK_DELAY_MS)
            prefs.edit().putBoolean("asked", true).apply()
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        jumpFor(intent)
        if (moveHomeIfNeeded(DisplayPlanner.plan(monitor.snapshot()))) return
        boot.begin(shell.bootAnimationEnabled(), SystemClock.elapsedRealtime())
        askForNotificationsOnce()
        if (shell.bootAnimationEnabled()) sounds.play(dev.yggdrasil.core.design.UiSound.Startup)
        val actions =
            ProbeActions(
                onCount = shared::increment,
                onLaunchShowcase = { launchShowcase(force = true) },
                onCopyReport = ::copyReport,
                onOverlayProbe = {
                    shared.probe(OverlayProbe.run(this, monitor))
                    saveReport(HardwareReport.build(shared.state.value))
                },
                onControlsProbe = {
                    shared.probe(ControlsProbe.run(this))
                    saveReport(HardwareReport.build(shared.state.value))
                },
                onOverlayPermission = {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                },
                onWriteSettingsPermission = {
                    startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
                },
            )
        setContent {
            AppTheme {
                val ui by shared.state.collectAsStateWithLifecycle()
                val host = rememberHostContext(actions)
                LaunchedEffect(ui.plan.homeId) { moveHomeIfNeeded(ui.plan) }
                LaunchedEffect(ui.plan.showcaseId, ui.showcaseAttachedTo) { launchShowcase(force = false) }
                LaunchedEffect(host.shell.swapped) { giveControlsToShowcase() }
                BootGate(boot, top = ui.plan.isSingleScreen || host.shell.swapped) {
                    when {
                        ui.plan.isSingleScreen -> SingleScreenHost(host)
                        host.shell.swapped -> TopHost(host)
                        else -> BottomHost(host)
                    }
                }
            }
        }
    }

    /**
     * Launchers start Home on the default display, which on the Thor is the top screen. Re-launch it on the
     * planned display and close this copy. Returns true when this instance is being replaced.
     */
    private fun moveHomeIfNeeded(plan: DisplayPlan): Boolean {
        val wrongDisplay = !plan.isSingleScreen && plan.homeId != displayIdOrZero
        if (wrongDisplay) {
            val result = ShowcaseLauncher.launch(this, HomeActivity::class.java, plan.homeId)
            if (result is LaunchResult.Started) {
                endHomeLoopIfAny(plan)
                finish()
            } else {
                shared.launchStatus("moving Home to display ${plan.homeId} FAILED: $result")
            }
        }
        return wrongDisplay && isFinishing
    }

    /** After a screen swap the bottom-screen UI runs in the showcase window, so the controller has to move there. */
    private fun giveControlsToShowcase() {
        val target = shared.state.value.plan.showcaseId
        if (shell.state.value.swapped && target != null) bringToFront(ShowcaseActivity::class.java, target)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) giveControlsToShowcase()
    }

    /** A new Home intent (the Home key, a launcher tap) reaches us here when this window is already open. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        jumpFor(intent)
        dropStockHomeOnce()
        // A single-top Home gets no onResume when it is already in front, so the showcase has to be re-checked here.
        // Without it, a Home copy Android starts on the top screen after a game quits closes itself, Android starts
        // another, and the loop never ends because nothing ever takes the top screen back.
        lastAttemptedDisplay = null
        launchShowcase(force = false)
    }

    /**
     * `adb shell am start ... --es route <route>` jumps straight to a screen, for testing. The Home key sends the
     * HOME category (SECONDARY_HOME on the bottom screen) and no route, and means the Home screen, wherever the bottom
     * screen was before.
     */
    private fun jumpFor(intent: Intent) {
        val route =
            intent.getStringExtra("route")?.takeIf { DevMenu.allowsJump(it) }?.let { dev.yggdrasil.core.model.Route(it) }
                ?: dev.yggdrasil.core.model.Route.Home.takeIf { intent.categories.orEmpty().any { it in HOME_CATEGORIES } }
        route?.let { shell.dispatch(dev.yggdrasil.core.model.ShellEvent.Reset(it)) }
    }

    /** Bringing Home back to the front (launcher tap, Home key) re-opens the showcase if it was closed in the meantime. */
    override fun onResume() {
        super.onResume()
        lastAttemptedDisplay = null
        launchShowcase(force = false)
        dropStockHomeOnce()
    }

    /** After Home comes up, at most every half minute: take the stock launcher's home task out from under it (see [StockHome]). */
    private fun dropStockHomeOnce() {
        val now = SystemClock.elapsedRealtime()
        val last = lastStockHomeCheck.get()
        if (now - last < STOCK_HOME_EVERY_MS || !lastStockHomeCheck.compareAndSet(last, now)) return
        val home = ComponentName(this, HomeActivity::class.java).flattenToString()
        lifecycleScope.launch(Dispatchers.IO) {
            delay(STOCK_HOME_DELAY_MS)
            shell.device.dropStockHome(packageName, home)
        }
    }

    /** Starts the showcase when a second display exists and nothing is attached to it. One automatic try per display id. */
    private fun launchShowcase(force: Boolean) {
        val target = shared.state.value.plan.showcaseId
        val attached = shared.state.value.showcaseAttachedTo
        if (target == null) {
            shared.launchStatus("single display, nothing to launch")
            lastAttemptedDisplay = null
        } else if (attached == target) {
            lastAttemptedDisplay = null
        } else if (force || lastAttemptedDisplay != target) {
            lastAttemptedDisplay = target
            val result = ShowcaseLauncher.launch(this, ShowcaseActivity::class.java, target, reuseTask = true)
            shared.launchStatus(
                when (result) {
                    is LaunchResult.Started -> "startActivity on display ${result.displayId} accepted"
                    is LaunchResult.Failed -> "display ${result.displayId} FAILED: ${result.reason}"
                },
            )
        }
    }

    private fun copyReport() {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val report = HardwareReport.build(shared.state.value)
        clipboard.setPrimaryClip(ClipData.newPlainText("Thor probe report", report))
        saveReport(report)
    }

    /** Also saved to the app's external files dir so it can be read with `adb pull` when it can't be pasted. */
    private fun saveReport(report: String) {
        getExternalFilesDir(null)?.let { File(it, "thor-report.txt").writeText(report) }
    }
}

/** Android keeps starting Home up here when nothing holds this screen: put the showcase on it to end that. */
private fun HomeActivity.endHomeLoopIfAny(plan: DisplayPlan) {
    val showcase = plan.showcaseId ?: return
    if (handoffGuard.record(SystemClock.elapsedRealtime())) {
        ShowcaseLauncher.launch(this, ShowcaseActivity::class.java, showcase, reuseTask = true)
    }
}

private const val NOTIFY_ASK_DELAY_MS = 8_000L
private const val STOCK_HOME_DELAY_MS = 4_000L

private const val STOCK_HOME_EVERY_MS = 30_000L

/** When this process last looked for a stock home task (elapsed realtime; 0 = never, which is always long enough ago). */
private val lastStockHomeCheck = java.util.concurrent.atomic.AtomicLong(-STOCK_HOME_EVERY_MS)

/** Shared by every Home copy in this process, since each loop turn is a new copy. */
private val handoffGuard = HandoffLoopGuard()

/** The categories Android puts on a Home key press: HOME on the main screen, SECONDARY_HOME on the second one. */
private val HOME_CATEGORIES = setOf(Intent.CATEGORY_HOME, "android.intent.category.SECONDARY_HOME")
