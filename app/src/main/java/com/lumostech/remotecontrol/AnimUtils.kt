package com.lumostech.remotecontrol

import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator

object AnimUtils {
    /** Reverse from the current position on a second tap, even during the opening animation. */
    fun toggleControls(handle: View, horizontal: Boolean, vararg controls: View) {
        val opening = !handle.isSelected
        handle.isSelected = opening
        val rtl = horizontal && handle.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val distance = (if (horizontal) 68f else 72f) * handle.resources.displayMetrics.density
        val translation = when {
            !opening -> 0f
            rtl -> distance
            else -> -distance
        }
        val motion = if (opening) OvershootInterpolator(.9f) else DecelerateInterpolator()
        for (view in listOf(handle, *controls)) {
            val animator = view.animate()
            animator.cancel()
            animator.setDuration(if (opening) 340 else 240).setInterpolator(motion)
            if (horizontal) animator.translationX(translation) else animator.translationY(translation)
            if (view === handle) animator.rotation(if (opening) 180f else 0f)
            animator.start()
        }
    }
}
