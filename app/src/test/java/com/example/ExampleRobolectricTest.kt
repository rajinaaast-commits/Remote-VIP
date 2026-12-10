package com.example

import android.content.Context
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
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
}
