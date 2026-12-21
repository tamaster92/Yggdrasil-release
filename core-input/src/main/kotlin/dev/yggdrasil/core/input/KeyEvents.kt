package dev.yggdrasil.core.input

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import dev.yggdrasil.core.model.KeyLogEntry

/** Turns raw Android input events into [KeyLogEntry] lines for the key-code probe. */
object KeyEvents {
    fun fromKey(event: KeyEvent, displayId: Int): KeyLogEntry =
        KeyLogEntry(
            timeMillis = event.eventTime,
            displayId = displayId,
            action = if (event.action == KeyEvent.ACTION_DOWN) "DOWN" else "UP",
            keyCode = event.keyCode,
            keyName = KeyEvent.keyCodeToString(event.keyCode).removePrefix("KEYCODE_"),
            scanCode = event.scanCode,
            source = sourceName(event.source),
            deviceName = event.device?.name ?: "device ${event.deviceId}",
        )

    /** Analog axes (triggers, sticks, hat). Reported as a pseudo key so the table shows how each control arrives. */
    fun fromMotion(event: MotionEvent, displayId: Int, axis: Int, value: Float): KeyLogEntry =
        KeyLogEntry(
            timeMillis = event.eventTime,
            displayId = displayId,
            action = "AXIS %.2f".format(value),
            keyCode = -axis,
            keyName = MotionEvent.axisToString(axis).removePrefix("AXIS_"),
            scanCode = -1,
            source = sourceName(event.source),
            deviceName = event.device?.name ?: "device ${event.deviceId}",
        )

    val trackedAxes =
        intArrayOf(
            MotionEvent.AXIS_HAT_X,
            MotionEvent.AXIS_HAT_Y,
            MotionEvent.AXIS_LTRIGGER,
            MotionEvent.AXIS_RTRIGGER,
            MotionEvent.AXIS_BRAKE,
            MotionEvent.AXIS_GAS,
            MotionEvent.AXIS_X,
            MotionEvent.AXIS_Y,
            MotionEvent.AXIS_Z,
            MotionEvent.AXIS_RZ,
        )

    /** Emits an entry only when an axis leaves rest ([active] remembers which already did), to keep the log readable. */
    fun axisEntries(event: MotionEvent, displayId: Int, active: MutableSet<Int>): List<KeyLogEntry> =
        trackedAxes.toList().mapNotNull { axis ->
            val value = event.getAxisValue(axis)
            val moved = kotlin.math.abs(value) > AXIS_DEADZONE
            when {
                moved && active.add(axis) -> fromMotion(event, displayId, axis, value)
                !moved -> {
                    active.remove(axis)
                    null
                }
                else -> null
            }
        }

    private const val AXIS_DEADZONE = 0.5f

    private fun sourceName(source: Int): String =
        buildList {
            if (source and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD) add("gamepad")
            if (source and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK) add("joystick")
            if (source and InputDevice.SOURCE_DPAD == InputDevice.SOURCE_DPAD) add("dpad")
            if (source and InputDevice.SOURCE_KEYBOARD == InputDevice.SOURCE_KEYBOARD) add("keyboard")
            if (source and InputDevice.SOURCE_TOUCHSCREEN == InputDevice.SOURCE_TOUCHSCREEN) add("touch")
            if (isEmpty()) add("0x%x".format(source))
        }.joinToString("+")
}
