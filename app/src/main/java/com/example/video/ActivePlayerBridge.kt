package com.example.video

import java.lang.ref.WeakReference

/**
 * Lightweight bridge allowing the floating overlay bubble/panel media buttons
 * (Play/Pause, Next, Previous) to control the active in-app Media3 ExoPlayer
 * when present, falling back cleanly to system-wide TvMediaController otherwise.
 */
object ActivePlayerBridge {

    interface PlayerControls {
        fun togglePlayPause()
        fun playNext()
        fun playPrevious()
    }

    @Volatile
    private var activeControls: WeakReference<PlayerControls>? = null

    fun register(controls: PlayerControls) {
        activeControls = WeakReference(controls)
    }

    fun unregister(controls: PlayerControls) {
        if (activeControls?.get() === controls) {
            activeControls = null
        }
    }

    fun dispatchPlayPause(): Boolean {
        val target = activeControls?.get() ?: return false
        target.togglePlayPause()
        return true
    }

    fun dispatchNext(): Boolean {
        val target = activeControls?.get() ?: return false
        target.playNext()
        return true
    }

    fun dispatchPrevious(): Boolean {
        val target = activeControls?.get() ?: return false
        target.playPrevious()
        return true
    }
}
