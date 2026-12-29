package com.sole.cinevault.glasses.halo

import android.view.InputDevice
import android.view.MotionEvent

internal fun haloTouch(down: Long, time: Long, action: Int, point: HaloTargetPixelPoint): MotionEvent =
    MotionEvent.obtain(down, time, action, 1,
        arrayOf(MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_FINGER }),
        arrayOf(MotionEvent.PointerCoords().apply {
            x = point.xPx
            y = point.yPx
            pressure = if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) 0f else 1f
            size = 1f
        }), 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0)
