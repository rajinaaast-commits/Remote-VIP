package com.example

import android.content.Context
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.findViewTreeViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.findViewTreeSavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import androidx.test.core.app.ApplicationProvider
import com.example.media.TvMediaController
import com.example.overlay.DraggableOverlayContainer
import com.example.overlay.OverlayDragBoundsHelper
import com.example.volume.TvVolumeController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Aura Remote", appName)
  }

  @Test
  fun `volumeController initializes and returns status`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val controller = TvVolumeController(context)
    val status = controller.getStatus()
    assertNotNull(status)
    assertNotNull(status.lastActionMessage)
  }

  @Test
  fun `floating keyboard state performs text editing and submission`() {
    val state = com.example.keyboard.FloatingKeyboardState()
    assertEquals("", state.text)
    assertEquals(0, state.cursorPosition)

    state.insertText("Hello")
    assertEquals("Hello", state.text)
    assertEquals(5, state.cursorPosition)

    state.insertSpace()
    state.insertText("TV")
    assertEquals("Hello TV", state.text)
    assertEquals(8, state.cursorPosition)

    state.deleteBackward()
    assertEquals("Hello T", state.text)
    assertEquals(7, state.cursorPosition)

    var submittedText = ""
    state.submit { submittedText = it }
    assertEquals("Hello T", submittedText)

    state.clear()
    assertEquals("", state.text)
    assertEquals(0, state.cursorPosition)
  }

  @Test
  fun `overlay drag bounds helper clamps and snaps to nearest edge`() {
    val clamped = OverlayDragBoundsHelper.clampPosition(
      x = -50,
      y = 2000,
      viewWidth = 200,
      viewHeight = 80,
      screenWidth = 1920,
      screenHeight = 1080
    )
    assertEquals(0, clamped.first)
    assertEquals(1000, clamped.second)

    val snapLeft = OverlayDragBoundsHelper.snapToNearestEdge(
      x = 300,
      y = 400,
      viewWidth = 200,
      viewHeight = 80,
      screenWidth = 1920,
      screenHeight = 1080
    )
    assertEquals(24, snapLeft.first)

    val snapRightByFling = OverlayDragBoundsHelper.snapToNearestEdge(
      x = 300,
      y = 400,
      viewWidth = 200,
      viewHeight = 80,
      screenWidth = 1920,
      screenHeight = 1080,
      velocityX = 1400f
    )
    assertEquals(1920 - 200 - 24, snapRightByFling.first)

    assertTrue(OverlayDragBoundsHelper.shouldCollapseOnFling(dx = 10f, dy = 120f, velocityX = 50f, velocityY = 1200f))
    assertFalse(OverlayDragBoundsHelper.shouldCollapseOnFling(dx = 180f, dy = 10f, velocityX = 1400f, velocityY = 100f))
  }

  @Test
  fun `draggable overlay container intercepts drag past slop and triggers callbacks`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val container = DraggableOverlayContainer(context)

    var dragStarted = false
    var lastDx = 0
    var lastDy = 0
    var dragEnded = false
    var backHandled = false

    container.onDragStart = { dragStarted = true }
    container.onDragMove = { dx, dy ->
      lastDx = dx
      lastDy = dy
    }
    container.onDragEnd = { _, _, _ -> dragEnded = true }
    container.onBackKeyPressed = {
      backHandled = true
      true
    }

    val downTime = SystemClock.uptimeMillis()
    val downEvent = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, 100f, 100f, 0)
    assertFalse(container.onInterceptTouchEvent(downEvent))
    downEvent.recycle()

    // Small jitter within touch slop should NOT intercept click
    val jitterEvent = MotionEvent.obtain(downTime, downTime + 10, MotionEvent.ACTION_MOVE, 102f, 102f, 0)
    assertFalse(container.onInterceptTouchEvent(jitterEvent))
    jitterEvent.recycle()
    assertFalse(dragStarted)

    // Significant move beyond touch slop should intercept and begin drag
    val moveInterceptEvent = MotionEvent.obtain(downTime, downTime + 30, MotionEvent.ACTION_MOVE, 220f, 260f, 0)
    assertTrue(container.onInterceptTouchEvent(moveInterceptEvent))
    assertTrue(dragStarted)
    moveInterceptEvent.recycle()

    val moveTouchEvent = MotionEvent.obtain(downTime, downTime + 50, MotionEvent.ACTION_MOVE, 260f, 300f, 0)
    assertTrue(container.onTouchEvent(moveTouchEvent))
    assertEquals(160, lastDx)
    assertEquals(200, lastDy)
    moveTouchEvent.recycle()

    val upEvent = MotionEvent.obtain(downTime, downTime + 80, MotionEvent.ACTION_UP, 260f, 300f, 0)
    assertTrue(container.onTouchEvent(upEvent))
    assertTrue(dragEnded)
    upEvent.recycle()

    val backUp = KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)
    assertTrue(container.dispatchKeyEvent(backUp))
    assertTrue(backHandled)
  }

  @Test
  fun `mediaController dispatches playPause cleanly`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val mediaController = TvMediaController(context)
    val result = mediaController.playPause()
    assertEquals("PLAY/PAUSE", result.actionName)
  }

  @Test
  fun `overlayLifecycleOwner transitions cleanly and attaches ViewTree owners to root container`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val owner = com.example.overlay.OverlayLifecycleOwner()
    assertEquals(androidx.lifecycle.Lifecycle.State.CREATED, owner.lifecycle.currentState)

    owner.start()
    assertEquals(androidx.lifecycle.Lifecycle.State.RESUMED, owner.lifecycle.currentState)

    val container = DraggableOverlayContainer(context)
    container.setViewTreeLifecycleOwner(owner)
    container.setViewTreeViewModelStoreOwner(owner)
    container.setViewTreeSavedStateRegistryOwner(owner)

    assertEquals(owner, container.findViewTreeLifecycleOwner())
    assertEquals(owner, container.findViewTreeViewModelStoreOwner())
    assertEquals(owner, container.findViewTreeSavedStateRegistryOwner())

    owner.destroy()
    assertEquals(androidx.lifecycle.Lifecycle.State.DESTROYED, owner.lifecycle.currentState)
    // Calling destroy again must be idempotent and never crash
    owner.destroy()
  }

  @Test
  fun `videoDurationDetector accurately detects videos longer than 4 minutes`() {
    val fourMinExactMs = 4L * 60L * 1000L // 240,000 ms
    val overFourMinMs = fourMinExactMs + 1L // 240,001 ms

    assertFalse(com.example.video.VideoDurationDetector.isLongVideo(-1L))
    assertFalse(com.example.video.VideoDurationDetector.isLongVideo(120_000L))
    assertFalse(com.example.video.VideoDurationDetector.isLongVideo(fourMinExactMs))
    assertTrue(com.example.video.VideoDurationDetector.isLongVideo(overFourMinMs))

    assertEquals(
      com.example.video.VideoDurationCategory.PROBING,
      com.example.video.VideoDurationDetector.classifyDuration(-1L)
    )
    assertEquals(
      com.example.video.VideoDurationCategory.SHORT_OR_STANDARD,
      com.example.video.VideoDurationDetector.classifyDuration(fourMinExactMs)
    )
    assertEquals(
      com.example.video.VideoDurationCategory.LONG_OVER_4_MIN,
      com.example.video.VideoDurationDetector.classifyDuration(overFourMinMs)
    )

    assertEquals("--:--", com.example.video.VideoDurationDetector.formatDuration(-1L))
    assertEquals("00:59", com.example.video.VideoDurationDetector.formatDuration(59_000L))
    assertEquals("04:01", com.example.video.VideoDurationDetector.formatDuration(241_000L))
    assertEquals("1:01:01", com.example.video.VideoDurationDetector.formatDuration(3_661_000L))

    assertTrue(com.example.video.VideoDurationDetector.isVideoFile("movie.mkv", null))
    assertTrue(com.example.video.VideoDurationDetector.isVideoFile("stream.m3u8", null))
    assertTrue(com.example.video.VideoDurationDetector.isVideoFile("unknown", "video/mp4"))
    assertFalse(com.example.video.VideoDurationDetector.isVideoFile("readme.txt", "text/plain"))
  }

  @Test
  fun `videoDurationDetector filters and counts long videos`() {
    val items = listOf(
      com.example.video.VideoItem(
        id = "1",
        title = "Short Clip",
        uri = android.net.Uri.parse("content://videos/1"),
        durationMs = 95_000L
      ),
      com.example.video.VideoItem(
        id = "2",
        title = "Documentary 12m",
        uri = android.net.Uri.parse("content://videos/2"),
        durationMs = 720_000L
      ),
      com.example.video.VideoItem(
        id = "3",
        title = "Exact 4m",
        uri = android.net.Uri.parse("content://videos/3"),
        durationMs = 240_000L
      ),
      com.example.video.VideoItem(
        id = "4",
        title = "Movie 45m",
        uri = android.net.Uri.parse("content://videos/4"),
        durationMs = 2_700_000L
      )
    )

    assertEquals(2, com.example.video.VideoDurationDetector.countLongVideos(items))
    assertEquals(4, com.example.video.VideoDurationDetector.filterVideos(items, onlyLongVideos = false).size)
    val longOnly = com.example.video.VideoDurationDetector.filterVideos(items, onlyLongVideos = true)
    assertEquals(2, longOnly.size)
    assertEquals(listOf("2", "4"), longOnly.map { it.id })
  }

  @Test
  fun `videoPlaybackPositionStore saves restores and resets near end`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = com.example.video.VideoPlaybackPositionStore(context)
    val id = "content://test/long_video_99"
    store.clearPosition(id)

    store.savePosition(id, positionMs = 150_000L, durationMs = 600_000L)
    assertEquals(150_000L, store.getPosition(id))

    // Near end (< 10s left) should clear resume position back to 0
    store.savePosition(id, positionMs = 595_000L, durationMs = 600_000L)
    assertEquals(0L, store.getPosition(id))
  }

  @Test
  fun `activePlayerBridge routes media events to registered player`() {
    var toggled = 0
    var nextCount = 0
    var prevCount = 0
    val controls = object : com.example.video.ActivePlayerBridge.PlayerControls {
      override fun togglePlayPause() { toggled++ }
      override fun playNext() { nextCount++ }
      override fun playPrevious() { prevCount++ }
    }

    com.example.video.ActivePlayerBridge.register(controls)
    assertTrue(com.example.video.ActivePlayerBridge.dispatchPlayPause())
    assertTrue(com.example.video.ActivePlayerBridge.dispatchNext())
    assertTrue(com.example.video.ActivePlayerBridge.dispatchPrevious())
    assertEquals(1, toggled)
    assertEquals(1, nextCount)
    assertEquals(1, prevCount)

    com.example.video.ActivePlayerBridge.unregister(controls)
    assertFalse(com.example.video.ActivePlayerBridge.dispatchPlayPause())
  }

  @Test
  fun `computeHorizontalSwipeCoordinates computes right-side video swipe path`() {
    val (start, end) = com.example.accessibility.AuraAccessibilityService.computeHorizontalSwipeCoordinates(
      screenWidth = 1920,
      screenHeight = 1080,
      swipeToRightVideo = true
    )
    assertTrue(start.first > end.first)
    assertEquals(1920f * 0.78f, start.first, 1f)
    assertEquals(1920f * 0.22f, end.first, 1f)
    assertEquals(540f, start.second, 1f)
    assertEquals(540f, end.second, 1f)
  }

  @get:org.junit.Rule
  val composeTestRule = androidx.compose.ui.test.junit4.createComposeRule()

  @Test
  fun `expandedRemotePanel is compact icon-only with next and right swipe logos`() {
    var nextClicked = 0
    var rightSwipeClicked = 0
    var homeClicked = 0
    var backClicked = 0
    var minimizeClicked = 0
    var boostClicked = 0

    composeTestRule.setContent {
      com.example.ui.theme.AuraRemoteTheme {
        com.example.ui.ExpandedRemotePanel(
          secondsRemaining = 30,
          volumeStatus = com.example.volume.VolumeStatus(5, 15, 33, false, false, "Ready"),
          onVolumeUp = {},
          onVolumeDown = {},
          onToggleMute = {},
          onOpenKeyboard = {},
          onMinimize = { minimizeClicked++ },
          onHomeAction = { homeClicked++ },
          onTvBackAction = { backClicked++ },
          onMediaNext = { nextClicked++ },
          onRightSwipe = { rightSwipeClicked++ },
          onBoostMemory = { boostClicked++ },
          onResetPosition = {},
          onCloseService = {}
        )
      }
    }

    composeTestRule.waitForIdle()

    // Ensure verbose text labels are NOT rendered on the compact overlay panel
    composeTestRule.onNode(androidx.compose.ui.test.hasText("MINIMIZE", ignoreCase = true)).assertDoesNotExist()
    composeTestRule.onNode(androidx.compose.ui.test.hasText("TV BACK", ignoreCase = true)).assertDoesNotExist()
    composeTestRule.onNode(androidx.compose.ui.test.hasText("HOME", ignoreCase = true)).assertDoesNotExist()

    // Verify all icon-only premium logos exist and respond to clicks
    composeTestRule.onNode(androidx.compose.ui.test.hasTestTag("btn_panel_media_next")).performClick()
    composeTestRule.onNode(androidx.compose.ui.test.hasTestTag("btn_panel_right_swipe")).performClick()
    composeTestRule.onNode(androidx.compose.ui.test.hasTestTag("btn_tv_home")).performClick()
    composeTestRule.onNode(androidx.compose.ui.test.hasTestTag("btn_tv_app_back")).performClick()
    composeTestRule.onNode(androidx.compose.ui.test.hasTestTag("btn_minimize")).performClick()
    composeTestRule.onNode(androidx.compose.ui.test.hasTestTag("btn_panel_boost_memory")).performClick()

    composeTestRule.waitForIdle()
    assertEquals(1, nextClicked)
    assertEquals(1, rightSwipeClicked)
    assertEquals(1, homeClicked)
    assertEquals(1, backClicked)
    assertEquals(1, minimizeClicked)
    assertEquals(1, boostClicked)
  }

  @Test
  fun `tvMemoryCacheOptimizer measures and clears app cache cleanly`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val tempSubdir = java.io.File(context.cacheDir, "test_cache_dir").apply { mkdirs() }
    val tempFile = java.io.File(tempSubdir, "video_thumb.tmp")
    tempFile.writeBytes(ByteArray(4096) { 1 })

    assertEquals("0 KB", com.example.optimization.TvMemoryCacheOptimizer.formatBytes(0L))
    assertEquals("4.0 KB", com.example.optimization.TvMemoryCacheOptimizer.formatBytes(4096L))

    val beforeBytes = com.example.optimization.TvMemoryCacheOptimizer.measureTotalAppCacheBytes(context)
    assertTrue(beforeBytes >= 4096L)

    val report = com.example.optimization.TvMemoryCacheOptimizer.optimizeTvPerformance(context)
    assertTrue(report.cacheClearedBytes >= 4096L)
    assertFalse(tempFile.exists())
    assertEquals(0L, com.example.optimization.TvMemoryCacheOptimizer.measureTotalAppCacheBytes(context))
    assertTrue(report.toSummaryText().contains("Cleared"))
  }

  @Test
  fun `floatingKeyboardScreen renders full Gboard layout with numbers domain pills and inserts text`() {
    val kbState = com.example.keyboard.FloatingKeyboardState()
    var submitted = ""

    composeTestRule.setContent {
      com.example.ui.theme.AuraRemoteTheme {
        com.example.ui.FloatingKeyboardScreen(
          keyboardState = kbState,
          onSubmitText = { submitted = it }
        )
      }
    }

    composeTestRule.waitForIdle()

    // Verify full Gboard layout: domain pills, number row, QWERTY + symbols + punctuation
    composeTestRule.onNode(hasTestTag("kb_pill_gmail")).assertExists()
    composeTestRule.onNode(hasTestTag("kb_pill_ymail")).assertExists()
    composeTestRule.onNode(hasTestTag("kb_pill_hotmail")).assertExists()
    for (num in listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")) {
      composeTestRule.onNode(hasTestTag("key_$num")).assertExists()
    }
    composeTestRule.onNode(hasTestTag("key_Q")).assertExists()
    composeTestRule.onNode(hasTestTag("key_P")).assertExists()
    composeTestRule.onNode(hasTestTag("key_A")).assertExists()
    composeTestRule.onNode(hasTestTag("key_at")).assertExists()
    composeTestRule.onNode(hasTestTag("key_shift")).assertExists()
    composeTestRule.onNode(hasTestTag("key_backspace")).assertExists()
    composeTestRule.onNode(hasTestTag("key_symbols_toggle")).assertExists()
    composeTestRule.onNode(hasTestTag("key_comma")).assertExists()
    composeTestRule.onNode(hasTestTag("key_dot")).assertExists()
    composeTestRule.onNode(hasTestTag("kb_cursor_left")).assertExists()
    composeTestRule.onNode(hasTestTag("kb_cursor_right")).assertExists()
    composeTestRule.onNode(hasTestTag("key_space")).assertExists()

    // Toggle symbols page to confirm '-' and '_' exist
    composeTestRule.onNode(hasTestTag("key_symbols_toggle")).performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNode(hasTestTag("key_sym_-")).assertExists()
    composeTestRule.onNode(hasTestTag("key_sym__")).assertExists()

    // Switch back to ABC and type text + domain pill + submit
    composeTestRule.onNode(hasTestTag("key_symbols_toggle")).performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNode(hasTestTag("key_H")).performClick()
    composeTestRule.onNode(hasTestTag("key_I")).performClick()
    composeTestRule.onNode(hasTestTag("kb_pill_gmail")).performClick()
    composeTestRule.onNode(hasTestTag("key_enter")).performClick()

    composeTestRule.waitForIdle()
    assertEquals("hi@gmail.com", kbState.text)
    assertEquals("hi@gmail.com", submitted)
  }

  @Test
  fun `browserUrlHelper normalizes domains searches and detects direct streams`() {
    assertEquals(
      com.example.ui.BrowserUrlHelper.DEFAULT_HOME_URL,
      com.example.ui.BrowserUrlHelper.normalizeBrowserInput("   ")
    )
    assertEquals(
      "https://youtube.com",
      com.example.ui.BrowserUrlHelper.normalizeBrowserInput("youtube.com")
    )
    assertEquals(
      "https://vimeo.com/12345",
      com.example.ui.BrowserUrlHelper.normalizeBrowserInput("https://vimeo.com/12345")
    )
    assertEquals(
      "https://www.google.com/search?q=android%20tv%204k%20demo",
      com.example.ui.BrowserUrlHelper.normalizeBrowserInput("android tv 4k demo")
    )

    assertTrue(com.example.ui.BrowserUrlHelper.isDirectVideoStreamUrl("https://cdn.site.com/movie.mp4?token=1"))
    assertTrue(com.example.ui.BrowserUrlHelper.isDirectVideoStreamUrl("https://cdn.site.com/live/master.m3u8"))
    assertTrue(com.example.ui.BrowserUrlHelper.isDirectVideoStreamUrl("https://cdn.site.com/dash/manifest.mpd"))
    assertFalse(com.example.ui.BrowserUrlHelper.isDirectVideoStreamUrl("https://www.youtube.com/watch?v=abc123"))
  }

  @Test
  fun `videoPlayerTab defaults to in-built browser video player with mode toggle`() {
    composeTestRule.setContent {
      com.example.ui.theme.AuraRemoteTheme {
        com.example.ui.VideoPlayerTab()
      }
    }

    composeTestRule.waitForIdle()

    composeTestRule.onNode(hasTestTag("btn_mode_inbuilt_browser")).assertExists()
    composeTestRule.onNode(hasTestTag("btn_mode_exoplayer")).assertExists()
    composeTestRule.onNode(hasTestTag("browser_video_player_root")).assertExists()
    composeTestRule.onNode(hasTestTag("input_browser_url")).assertExists()
    composeTestRule.onNode(hasTestTag("btn_browser_go")).assertExists()
    composeTestRule.onNode(hasTestTag("btn_bookmark_youtube")).assertExists()
  }

  @Test
  fun `tvDashboardScreen renders header and card overlay toggle buttons`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val controller = TvVolumeController(context)

    composeTestRule.setContent {
      com.example.ui.theme.AuraRemoteTheme {
        com.example.ui.TvDashboardScreen(volumeController = controller)
      }
    }

    composeTestRule.waitForIdle()

    composeTestRule.onNode(hasTestTag("btn_toggle_service_header")).assertExists()
    composeTestRule.onNode(hasTestTag("btn_header_boost_memory")).assertExists()
    composeTestRule.onNode(hasTestTag("btn_launch_overlay_card")).assertExists()
    composeTestRule.onNode(hasTestTag("btn_sim_bubble")).assertExists()
    composeTestRule.onNode(hasTestTag("btn_sim_panel")).assertExists()
    composeTestRule.onNode(hasTestTag("btn_sim_kb")).assertExists()
  }
}
