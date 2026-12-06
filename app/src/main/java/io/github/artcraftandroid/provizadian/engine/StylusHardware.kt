package io.github.artcraftandroid.provizadian.engine

import android.content.Context
import android.hardware.input.InputManager
import android.os.Build
import android.view.InputDevice
import android.view.MotionEvent
import kotlin.math.abs

object StylusHardware {

    fun probeStylusCapabilities(context: Context): StylusHardwareInfo {
        val im = context.getSystemService(Context.INPUT_SERVICE) as? InputManager
            ?: return StylusHardwareInfo()

        val ids = runCatching { im.inputDeviceIds }.getOrNull() ?: IntArray(0)
        var foundDevice: InputDevice? = null
        var bestScore = -1

        for (id in ids) {
            val dev = runCatching { im.getInputDevice(id) }.getOrNull() ?: continue
            val sources = dev.sources
            val hasStylus = (sources and InputDevice.SOURCE_STYLUS) == InputDevice.SOURCE_STYLUS
            val pRange = dev.getMotionRange(MotionEvent.AXIS_PRESSURE)
            val tRange = dev.getMotionRange(MotionEvent.AXIS_TILT)
            val score = (if (hasStylus) 10 else 0) + (if (pRange != null) 4 else 0) + (if (tRange != null) 2 else 0)
            if (hasStylus && score > bestScore) {
                bestScore = score
                foundDevice = dev
            }
        }

        val dev = foundDevice ?: return StylusHardwareInfo(
            detectedStylusDevice = false,
            deviceName = if (Build.MANUFACTURER.equals("samsung", ignoreCase = true)) {
                "Touchscreen / Active Pen (Ready)"
            } else {
                "Capacitive Touchscreen"
            },
        )

        val pRange = dev.getMotionRange(MotionEvent.AXIS_PRESSURE)
        val tRange = dev.getMotionRange(MotionEvent.AXIS_TILT)
        val oRange = dev.getMotionRange(MotionEvent.AXIS_ORIENTATION)
        val dRange = dev.getMotionRange(MotionEvent.AXIS_DISTANCE)

        val nameLower = (dev.name ?: "").lowercase()
        val isSamsungSPen = Build.MANUFACTURER.equals("samsung", ignoreCase = true) ||
            nameLower.contains("sec_e-pen") ||
            nameLower.contains("wacom") ||
            nameLower.contains("s-pen")

        val hasButtons = isSamsungSPen || runCatching {
            dev.hasKeys(
                android.view.KeyEvent.KEYCODE_STYLUS_BUTTON_PRIMARY,
                android.view.KeyEvent.KEYCODE_STYLUS_BUTTON_SECONDARY,
            ).any { it }
        }.getOrDefault(false)

        return StylusHardwareInfo(
            detectedStylusDevice = true,
            deviceName = dev.name ?: "Android Stylus Digitizer",
            supportsPressure = pRange != null && (pRange.max - pRange.min) > 0f,
            supportsTilt = tRange != null && abs(tRange.max - tRange.min) > 0f,
            supportsOrientation = oRange != null,
            supportsHoverDistance = dRange != null,
            supportsStylusButtons = hasButtons,
            maxPressureObserved = pRange?.max ?: 1f,
            pressureResolution = pRange?.resolution ?: 0f,
            tiltRangeRad = tRange?.max ?: 0f,
            vendorId = dev.vendorId,
            productId = dev.productId,
            isSamsungSPenLikely = isSamsungSPen,
        )
    }

    fun mapToolType(motionToolType: Int): PointerToolKind = when (motionToolType) {
        MotionEvent.TOOL_TYPE_STYLUS -> PointerToolKind.STYLUS
        MotionEvent.TOOL_TYPE_ERASER -> PointerToolKind.ERASER_TIP
        MotionEvent.TOOL_TYPE_FINGER -> PointerToolKind.FINGER
        MotionEvent.TOOL_TYPE_MOUSE -> PointerToolKind.MOUSE
        else -> PointerToolKind.UNKNOWN
    }

    fun isPalmEvent(event: MotionEvent, pointerIndex: Int, strict: Boolean): Boolean {
        if ((event.flags and MotionEvent.FLAG_CANCELED) != 0) return true
        val major = event.getTouchMajor(pointerIndex)
        val minor = event.getTouchMinor(pointerIndex)
        val threshold = if (strict) 125f else 175f
        return (event.getToolType(pointerIndex) == MotionEvent.TOOL_TYPE_FINGER) &&
            (major > threshold || minor > threshold * 0.85f)
    }
}
