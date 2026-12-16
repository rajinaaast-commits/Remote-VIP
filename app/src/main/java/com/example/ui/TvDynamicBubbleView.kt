package com.example.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeMute
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DoubleArrow
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.accessibility.AuraAccessibilityService
import com.example.keyboard.FloatingKeyboardState
import com.example.keyboard.KeyboardMoveDirection
import com.example.ui.theme.AuraAccentBorderGradient
import com.example.ui.theme.AuraCardDark
import com.example.ui.theme.AuraCyanDim
import com.example.ui.theme.AuraCyanGlow
import com.example.ui.theme.AuraCyanNeon
import com.example.ui.theme.AuraDarkBg
import com.example.ui.theme.AuraGlass90
import com.example.ui.theme.AuraGlassTileAccentGradient
import com.example.ui.theme.AuraGlassTileIdleGradient
import com.example.ui.theme.AuraGreen
import com.example.ui.theme.AuraKeyBg
import com.example.ui.theme.AuraKeyHover
import com.example.ui.theme.AuraOrangeGold
import com.example.ui.theme.AuraOrangeHot
import com.example.ui.theme.AuraPrimaryGradient
import com.example.ui.theme.AuraRed
import com.example.ui.theme.AuraTextMuted
import com.example.ui.theme.AuraTextPrimary
import com.example.ui.theme.AuraTextSecondary
import com.example.volume.TvVolumeController
import com.example.volume.VolumeStatus

enum class OverlayDisplayMode {
    MINIMIZED_BUBBLE,
    EXPANDED_PANEL,
    FLOATING_KEYBOARD
}

/**
 * iOS Style Dynamic Bubble & Floating Remote Panel for Android TV.
 * Optimized for Haier 43-inch Android TV with USB Mouse clicks and TV D-pad / OK keys.
 */
@Composable
fun TvDynamicBubbleView(
    mode: OverlayDisplayMode,
    secondsRemaining: Int,
    volumeStatus: VolumeStatus,
    keyboardState: FloatingKeyboardState,
    volumeController: TvVolumeController,
    bubbleOpacity: Float = 0.90f,
    keyboardOpacity: Float = 0.90f,
    isBubbleCollapsed: Boolean = false,
    gestureFeedback: String? = null,
    onToggleBubbleCollapsed: () -> Unit = {},
    onComposeDragDelta: ((Float, Float) -> Unit)? = null,
    onHomeAction: () -> Unit = {},
    onSwipeUp: () -> Unit = {},
    onSwipeDown: () -> Unit = {},
    onSwipeLeft: () -> Unit = {},
    onSwipeRight: () -> Unit = {},
    onMediaNext: () -> Unit = {},
    onMediaPrev: () -> Unit = {},
    onMediaPlayPause: () -> Unit = {},
    onRightSwipe: () -> Unit = {},
    onBoostMemory: () -> Unit = {},
    onMoveKeyboard: (KeyboardMoveDirection) -> Unit = {},
    onSubmitText: (String) -> Unit = {},
    onModeChange: (OverlayDisplayMode) -> Unit,
    onResetPosition: () -> Unit,
    onCloseService: () -> Unit,
    onInteraction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Box(
        modifier = modifier
            .wrapContentSize()
            .animateContentSize()
    ) {
        when (mode) {
            OverlayDisplayMode.MINIMIZED_BUBBLE -> {
                DynamicCapsuleBubble(
                    bubbleOpacity = bubbleOpacity,
                    isCollapsed = isBubbleCollapsed,
                    gestureFeedback = gestureFeedback,
                    onToggleCollapsed = {
                        onInteraction()
                        onToggleBubbleCollapsed()
                    },
                    onComposeDragDelta = onComposeDragDelta,
                    onExpand = {
                        onInteraction()
                        onModeChange(OverlayDisplayMode.EXPANDED_PANEL)
                    },
                    onOpenKeyboard = {
                        onInteraction()
                        onModeChange(OverlayDisplayMode.FLOATING_KEYBOARD)
                    },
                    onHomeAction = {
                        onInteraction()
                        val success = AuraAccessibilityService.performHomeAction(context)
                        Toast.makeText(context, "Closed apps & toggled to TV Home", Toast.LENGTH_SHORT).show()
                        onHomeAction()
                    },
                    onSwipeUp = {
                        onInteraction()
                        onSwipeUp()
                    },
                    onSwipeDown = {
                        onInteraction()
                        onSwipeDown()
                    },
                    onSwipeLeft = {
                        onInteraction()
                        onSwipeLeft()
                    },
                    onSwipeRight = {
                        onInteraction()
                        onSwipeRight()
                    }
                )
            }
            OverlayDisplayMode.EXPANDED_PANEL -> {
                ExpandedRemotePanel(
                    secondsRemaining = secondsRemaining,
                    volumeStatus = volumeStatus,
                    bubbleOpacity = bubbleOpacity,
                    onComposeDragDelta = onComposeDragDelta,
                    onVolumeUp = {
                        onInteraction()
                        volumeController.volumeUp()
                    },
                    onVolumeDown = {
                        onInteraction()
                        volumeController.volumeDown()
                    },
                    onToggleMute = {
                        onInteraction()
                        volumeController.toggleMute()
                    },
                    onOpenKeyboard = {
                        onInteraction()
                        onModeChange(OverlayDisplayMode.FLOATING_KEYBOARD)
                    },
                    onMinimize = {
                        onInteraction()
                        onModeChange(OverlayDisplayMode.MINIMIZED_BUBBLE)
                    },
                    onHomeAction = {
                        onInteraction()
                        val success = AuraAccessibilityService.performHomeAction(context)
                        onModeChange(OverlayDisplayMode.MINIMIZED_BUBBLE)
                        Toast.makeText(context, "Closed apps & toggled to TV Home", Toast.LENGTH_SHORT).show()
                        onHomeAction()
                    },
                    onTvBackAction = {
                        onInteraction()
                        val success = AuraAccessibilityService.performBackAction()
                        if (!success) {
                            Toast.makeText(
                                context,
                                "Enable Aura Remote in TV Settings -> Accessibility to send Back key to background apps.",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            Toast.makeText(context, "Dispatched TV Back action", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onMediaNext = {
                        onInteraction()
                        onMediaNext()
                    },
                    onMediaPrev = {
                        onInteraction()
                        onMediaPrev()
                    },
                    onMediaPlayPause = {
                        onInteraction()
                        onMediaPlayPause()
                    },
                    onRightSwipe = {
                        onInteraction()
                        onRightSwipe()
                    },
                    onBoostMemory = {
                        onInteraction()
                        onBoostMemory()
                    },
                    onResetPosition = {
                        onInteraction()
                        onResetPosition()
                    },
                    onCloseService = {
                        onInteraction()
                        onCloseService()
                    }
                )
            }
            OverlayDisplayMode.FLOATING_KEYBOARD -> {
                FloatingKeyboardView(
                    keyboardState = keyboardState,
                    secondsRemaining = secondsRemaining,
                    keyboardOpacity = keyboardOpacity,
                    onInteraction = onInteraction,
                    onBackToPanel = {
                        onInteraction()
                        onModeChange(OverlayDisplayMode.EXPANDED_PANEL)
                    },
                    onCloseKeyboard = {
                        onInteraction()
                        onModeChange(OverlayDisplayMode.MINIMIZED_BUBBLE)
                    },
                    onHomeAction = {
                        onInteraction()
                        val success = AuraAccessibilityService.performHomeAction(context)
                        onModeChange(OverlayDisplayMode.MINIMIZED_BUBBLE)
                        Toast.makeText(context, "Closed apps & toggled to TV Home", Toast.LENGTH_SHORT).show()
                        onHomeAction()
                    },
                    onMoveKeyboard = onMoveKeyboard,
                    onSubmitText = onSubmitText
                )
            }
        }
    }
}

/**
 * Minimized iOS Dynamic Bubble (Pill / Capsule) with Gesture Support & Direct 1-Click TV Home Button
 */
@Composable
fun DynamicCapsuleBubble(
    bubbleOpacity: Float = 0.90f,
    isCollapsed: Boolean = false,
    gestureFeedback: String? = null,
    onToggleCollapsed: () -> Unit = {},
    onComposeDragDelta: ((Float, Float) -> Unit)? = null,
    onExpand: () -> Unit,
    onOpenKeyboard: () -> Unit = {},
    onHomeAction: () -> Unit = {},
    onSwipeUp: () -> Unit = {},
    onSwipeDown: () -> Unit = {},
    onSwipeLeft: () -> Unit = {},
    onSwipeRight: () -> Unit = {}
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()

    val infiniteTransition = rememberInfiniteTransition(label = "AuraPulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    val dragGestureModifier = if (onComposeDragDelta != null) {
        Modifier.pointerInput(isCollapsed) {
            var totalDragY = 0f
            detectDragGestures(
                onDragStart = { totalDragY = 0f },
                onDrag = { change, dragAmount ->
                    change.consume()
                    totalDragY += dragAmount.y
                    onComposeDragDelta(dragAmount.x, dragAmount.y)
                },
                onDragEnd = {
                    if (totalDragY > 70f) {
                        if (!isCollapsed) {
                            onToggleCollapsed()
                        }
                        onSwipeDown()
                    } else if (totalDragY < -70f) {
                        if (isCollapsed) {
                            onToggleCollapsed()
                        }
                        onSwipeUp()
                    }
                }
            )
        }
    } else {
        Modifier
    }

    if (isCollapsed) {
        // Ultra-compact collapsed bubble orb (52.dp circular touch target)
        Surface(
            onClick = onToggleCollapsed,
            interactionSource = interactionSource,
            shape = CircleShape,
            color = Color(0xFF140B06).copy(alpha = bubbleOpacity.coerceIn(0.25f, 1f)),
            border = BorderStroke(
                width = if (isFocused || isHovered || gestureFeedback != null) 2.5.dp else 1.5.dp,
                brush = AuraPrimaryGradient
            ),
            shadowElevation = if (isFocused || isHovered) 16.dp else 8.dp,
            modifier = Modifier
                .size(52.dp)
                .then(dragGestureModifier)
                .focusable(interactionSource = interactionSource)
                .testTag("collapsed_minimized_bubble")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Icon(
                    imageVector = Icons.Default.Tv,
                    contentDescription = "Restore Aura Floating Bubble",
                    tint = AuraCyanNeon,
                    modifier = Modifier.size(22.dp)
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(AuraOrangeGold.copy(alpha = pulseAlpha))
                )
            }
        }
        return
    }

    val idleBorderBrush = remember {
        Brush.horizontalGradient(listOf(AuraOrangeHot.copy(alpha = 0.75f), AuraOrangeGold.copy(alpha = 0.45f)))
    }
    val activeBorderBrush = remember {
        Brush.horizontalGradient(listOf(AuraOrangeHot, AuraOrangeGold, Color.White, AuraOrangeGold))
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = Color(0xFF140B06).copy(alpha = bubbleOpacity.coerceIn(0.2f, 1f)), // Configurable opacity
        border = BorderStroke(
            width = if (isFocused || isHovered || gestureFeedback != null) 2.5.dp else 1.5.dp,
            brush = if (isFocused || isHovered || gestureFeedback != null) {
                activeBorderBrush
            } else {
                idleBorderBrush
            }
        ),
        shadowElevation = if (isFocused || isHovered || gestureFeedback != null) 16.dp else 8.dp,
        modifier = Modifier
            .then(dragGestureModifier)
            .testTag("dynamic_bubble_capsule")
            .shadow(12.dp, RoundedCornerShape(28.dp))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
        ) {
            // Drag-and-drop grip indicator: visually informs user the bubble can be dragged
            Icon(
                imageVector = Icons.Default.DragIndicator,
                contentDescription = "Drag-and-drop to reposition remote assistant anywhere on TV screen",
                tint = if (gestureFeedback != null) AuraCyanNeon else AuraCyanDim.copy(alpha = 0.6f),
                modifier = Modifier
                    .size(16.dp)
                    .testTag("bubble_drag_grip")
            )

            Spacer(modifier = Modifier.width(2.dp))

            // Main Capsule pill area (click to expand full control panel)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onExpand
                    )
                    .focusable(interactionSource = interactionSource)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                if (gestureFeedback != null) {
                    // Animated Gesture HUD Badge
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(AuraCyanGlow)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(AuraCyanNeon)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = gestureFeedback,
                            color = AuraCyanNeon,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.5.sp
                        )
                    }
                } else {
                    // Default Capsule pill branding
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(AuraCyanNeon.copy(alpha = pulseAlpha))
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Icon(
                        imageVector = Icons.Default.Tv,
                        contentDescription = "Aura TV Remote",
                        tint = AuraCyanNeon,
                        modifier = Modifier.size(20.dp)
                    )

                    Spacer(modifier = Modifier.width(6.dp))

                    Text(
                        text = "AURA",
                        color = AuraTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            // Subtle vertical separator
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(20.dp)
                    .background(AuraCyanDim.copy(alpha = 0.35f))
            )

            Spacer(modifier = Modifier.width(4.dp))

            // Dedicated One-Click Keyboard Button directly on the bubble:
            // Instantly opens the floating keyboard with 0ms lag!
            val kbInteraction = remember { MutableInteractionSource() }
            val isKbFocused by kbInteraction.collectIsFocusedAsState()
            val isKbHovered by kbInteraction.collectIsHoveredAsState()

            Surface(
                onClick = onOpenKeyboard,
                interactionSource = kbInteraction,
                shape = CircleShape,
                color = if (isKbFocused || isKbHovered) AuraCyanNeon else Color(0xFF28170E),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isKbFocused || isKbHovered) Color.White else AuraCyanDim.copy(alpha = 0.55f)
                ),
                modifier = Modifier
                    .size(34.dp)
                    .testTag("btn_bubble_direct_keyboard")
                    .focusable(interactionSource = kbInteraction)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Icon(
                        imageVector = Icons.Default.Keyboard,
                        contentDescription = "Open Floating Keyboard",
                        tint = if (isKbFocused || isKbHovered) AuraDarkBg else AuraCyanNeon,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            // Dedicated One-Click Home Button directly on the bubble:
            // Totally closes background apps & toggles directly to the Android TV Home launcher screen
            val homeInteraction = remember { MutableInteractionSource() }
            val isHomeFocused by homeInteraction.collectIsFocusedAsState()
            val isHomeHovered by homeInteraction.collectIsHoveredAsState()

            Surface(
                onClick = onHomeAction,
                interactionSource = homeInteraction,
                shape = CircleShape,
                color = if (isHomeFocused || isHomeHovered) AuraCyanNeon else Color(0xFF28170E),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isHomeFocused || isHomeHovered) Color.White else AuraCyanDim.copy(alpha = 0.55f)
                ),
                modifier = Modifier
                    .size(34.dp)
                    .testTag("btn_bubble_direct_home")
                    .focusable(interactionSource = homeInteraction)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Icon(
                        imageVector = Icons.Default.Home,
                        contentDescription = "Close all apps and toggle to TV Home",
                        tint = if (isHomeFocused || isHomeHovered) AuraDarkBg else AuraCyanNeon,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            // Collapse Bubble to ultra-compact minimized orb
            val collapseInteraction = remember { MutableInteractionSource() }
            val isCollapseFocused by collapseInteraction.collectIsFocusedAsState()
            val isCollapseHovered by collapseInteraction.collectIsHoveredAsState()

            Surface(
                onClick = onToggleCollapsed,
                interactionSource = collapseInteraction,
                shape = CircleShape,
                color = if (isCollapseFocused || isCollapseHovered) AuraCyanNeon else Color(0xFF28170E),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isCollapseFocused || isCollapseHovered) Color.White else AuraCyanDim.copy(alpha = 0.5f)
                ),
                modifier = Modifier
                    .size(34.dp)
                    .testTag("btn_bubble_collapse")
                    .focusable(interactionSource = collapseInteraction)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Icon(
                        imageVector = Icons.Default.Remove,
                        contentDescription = "Collapse bubble to minimized state",
                        tint = if (isCollapseFocused || isCollapseHovered) AuraDarkBg else AuraTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * Compact Premium Floating Control Dock for Android TV.
 * Uses glowing icon-only logos (no bulky text labels) in a compact 228.dp footprint
 * so it stays out of the way while browsing YouTube or watching videos.
 */
@Composable
fun ExpandedRemotePanel(
    secondsRemaining: Int,
    volumeStatus: VolumeStatus,
    bubbleOpacity: Float = 0.90f,
    onComposeDragDelta: ((Float, Float) -> Unit)? = null,
    onVolumeUp: () -> Unit,
    onVolumeDown: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenKeyboard: () -> Unit,
    onMinimize: () -> Unit,
    onHomeAction: () -> Unit,
    onTvBackAction: () -> Unit,
    onMediaNext: () -> Unit = {},
    onMediaPrev: () -> Unit = {},
    onMediaPlayPause: () -> Unit = {},
    onRightSwipe: () -> Unit = {},
    onBoostMemory: () -> Unit = {},
    onResetPosition: () -> Unit,
    onCloseService: () -> Unit
) {
    val context = LocalContext.current
    val panelDragModifier = if (onComposeDragDelta != null) {
        Modifier.pointerInput(Unit) {
            var dragY = 0f
            detectDragGestures(
                onDragStart = { dragY = 0f },
                onDrag = { change, dragAmount ->
                    change.consume()
                    dragY += dragAmount.y
                    onComposeDragDelta(dragAmount.x, dragAmount.y)
                },
                onDragEnd = {
                    if (dragY > 85f) {
                        onMinimize()
                    }
                }
            )
        }
    } else {
        Modifier
    }

    val panelBorderBrush = remember {
        Brush.linearGradient(
            listOf(AuraOrangeHot.copy(alpha = 0.9f), AuraOrangeGold.copy(alpha = 0.65f), AuraCyanNeon.copy(alpha = 0.85f))
        )
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFF140B06).copy(alpha = bubbleOpacity.coerceIn(0.25f, 1f)),
        border = BorderStroke(
            width = 1.5.dp,
            brush = panelBorderBrush
        ),
        shadowElevation = 18.dp,
        modifier = Modifier
            .width(228.dp)
            .wrapContentHeight()
            .then(panelDragModifier)
            .testTag("expanded_remote_panel")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            // Top Drag Pill
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(34.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(AuraPrimaryGradient)
                        .testTag("expanded_panel_drag_handle")
                )
            }

            // Ultra-compact Status Strip: Pulse + Volume% + Timer + Reset/Close Logos
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(AuraCyanNeon)
                    )
                    Text(
                        text = "${volumeStatus.percentage}%",
                        color = if (volumeStatus.isMuted) AuraRed else AuraCyanNeon,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(AuraCardDark)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "${secondsRemaining}s",
                            color = if (secondsRemaining <= 5) AuraRed else AuraTextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onResetPosition,
                        modifier = Modifier.testTag("btn_reset_pos")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Reset Bubble Position",
                            tint = AuraTextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(
                        onClick = onCloseService,
                        modifier = Modifier.testTag("btn_close_service")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Stop Floating Assistant",
                            tint = AuraRed,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Row 1: Volume Down, Mute, Volume Up, Keyboard (Premium Icon Tiles)
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                AuraPremiumLogoTile(
                    icon = Icons.AutoMirrored.Filled.VolumeDown,
                    contentDescription = "Volume Down",
                    onClick = onVolumeDown,
                    testTag = "btn_vol_down"
                )
                AuraPremiumLogoTile(
                    icon = if (volumeStatus.isMuted) Icons.AutoMirrored.Filled.VolumeMute else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = if (volumeStatus.isMuted) "Unmute" else "Mute",
                    tintOverride = if (volumeStatus.isMuted) AuraRed else null,
                    onClick = onToggleMute,
                    testTag = "btn_mute"
                )
                AuraPremiumLogoTile(
                    icon = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "Volume Up",
                    onClick = onVolumeUp,
                    testTag = "btn_vol_up"
                )
                AuraPremiumLogoTile(
                    icon = Icons.Default.Keyboard,
                    contentDescription = "Floating Keyboard",
                    isAccent = true,
                    onClick = onOpenKeyboard,
                    testTag = "btn_open_keyboard"
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Row 2: YouTube / Media Control Logos (Prev, Play/Pause, Next Video, Right Swipe)
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                AuraPremiumLogoTile(
                    icon = Icons.Default.SkipPrevious,
                    contentDescription = "Previous Video",
                    onClick = onMediaPrev,
                    testTag = "btn_panel_media_prev"
                )
                AuraPremiumLogoTile(
                    icon = Icons.Default.PlayArrow,
                    contentDescription = "Play or Pause Video",
                    onClick = onMediaPlayPause,
                    testTag = "btn_panel_media_play_pause"
                )
                AuraPremiumLogoTile(
                    icon = Icons.Default.SkipNext,
                    contentDescription = "Next Video",
                    isAccent = true,
                    onClick = {
                        onMediaNext()
                        Toast.makeText(context, "Next Video ⏭", Toast.LENGTH_SHORT).show()
                    },
                    testTag = "btn_panel_media_next"
                )
                AuraPremiumLogoTile(
                    icon = Icons.Default.DoubleArrow,
                    contentDescription = "Right Side Video Swipe",
                    isAccent = true,
                    onClick = onRightSwipe,
                    testTag = "btn_panel_right_swipe"
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Row 3: System Navigation Logos (Back, Home, Minimize, Collapse — Pure Icons, No Words)
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                AuraPremiumLogoTile(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    onClick = onTvBackAction,
                    testTag = "btn_tv_app_back"
                )
                AuraPremiumLogoTile(
                    icon = Icons.Default.Home,
                    contentDescription = "Home",
                    isAccent = true,
                    onClick = onHomeAction,
                    testTag = "btn_tv_home"
                )
                AuraPremiumLogoTile(
                    icon = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Minimize",
                    onClick = onMinimize,
                    testTag = "btn_minimize"
                )
                AuraPremiumLogoTile(
                    icon = Icons.Default.Bolt,
                    contentDescription = "Clear Cache and Free Memory",
                    isAccent = true,
                    onClick = onBoostMemory,
                    testTag = "btn_panel_boost_memory"
                )
            }
        }
    }
}

/**
 * Premium 48.dp glowing glass icon tile (no text clutter) with TV D-pad focus & mouse hover rings.
 */
@Composable
fun AuraPremiumLogoTile(
    icon: ImageVector,
    contentDescription: String,
    isAccent: Boolean = false,
    tintOverride: Color? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    testTag: String
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()

    val isHighlighted = isFocused || isHovered
    val bgBrush = remember(isHighlighted, isAccent) {
        when {
            isHighlighted -> AuraPrimaryGradient
            isAccent -> AuraGlassTileAccentGradient
            else -> AuraGlassTileIdleGradient
        }
    }

    val iconTint = when {
        isFocused || isHovered -> AuraDarkBg
        tintOverride != null -> tintOverride
        isAccent -> AuraCyanNeon
        else -> AuraTextPrimary
    }

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
        border = BorderStroke(
            width = if (isFocused || isHovered) 2.dp else 1.dp,
            color = when {
                isFocused || isHovered -> Color.White
                isAccent -> AuraCyanNeon.copy(alpha = 0.65f)
                else -> AuraCyanDim.copy(alpha = 0.35f)
            }
        ),
        shadowElevation = if (isFocused || isHovered) 10.dp else 2.dp,
        modifier = modifier
            .size(48.dp)
            .focusable(interactionSource = interactionSource)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

/**
 * Custom Floating Keyboard with configurable panel opacity and directional position movement
 */
@Composable
fun FloatingKeyboardView(
    keyboardState: FloatingKeyboardState,
    secondsRemaining: Int,
    keyboardOpacity: Float = 0.90f,
    onInteraction: () -> Unit,
    onBackToPanel: () -> Unit,
    onCloseKeyboard: () -> Unit,
    onHomeAction: () -> Unit = {},
    onMoveKeyboard: (KeyboardMoveDirection) -> Unit = {},
    onSubmitText: (String) -> Unit = {}
) {
    FloatingKeyboardScreen(
        keyboardState = keyboardState,
        secondsRemaining = secondsRemaining,
        panelOpacity = keyboardOpacity,
        onInteraction = onInteraction,
        onBackToPanel = onBackToPanel,
        onCloseKeyboard = onCloseKeyboard,
        onHomeAction = onHomeAction,
        onMoveKeyboard = onMoveKeyboard,
        onSubmitText = onSubmitText
    )
}

/**
 * TV Remote Button component with D-pad focus highlight and mouse hover
 */
@Composable
fun TvRemoteButton(
    text: String,
    icon: ImageVector? = null,
    isAccent: Boolean = false,
    isSecondary: Boolean = false,
    isSmall: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    testTag: String
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()

    val isHighlighted = isFocused || isHovered
    val bgBrush = remember(isHighlighted, isAccent, isSecondary) {
        when {
            isHighlighted -> AuraPrimaryGradient
            isAccent -> AuraPrimaryGradient
            isSecondary -> AuraGlassTileIdleGradient
            else -> AuraGlassTileAccentGradient
        }
    }

    val contentColor = when {
        isHighlighted -> AuraDarkBg
        isAccent -> AuraDarkBg
        else -> AuraTextPrimary
    }

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
        border = BorderStroke(
            width = if (isHighlighted) 2.5.dp else 1.dp,
            color = if (isHighlighted) Color.White else if (isAccent) AuraOrangeGold.copy(alpha = 0.7f) else AuraCyanDim.copy(alpha = 0.45f)
        ),
        shadowElevation = if (isHighlighted) 12.dp else 4.dp,
        modifier = modifier
            .testTag(testTag)
            .focusable(interactionSource = interactionSource)
            .height(if (isSmall) 36.dp else 52.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .background(bgBrush)
                .padding(horizontal = 12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = text,
                        tint = contentColor,
                        modifier = Modifier.size(if (isSmall) 16.dp else 22.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = text,
                    color = contentColor,
                    fontSize = if (isSmall) 12.sp else 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    letterSpacing = 0.5.sp
                )
            }
        }
    }
}

/**
 * Individual Keyboard Key for 43" TV screen with D-pad focus and USB mouse support
 */
@Composable
fun TvKey(
    label: String,
    isAccent: Boolean = false,
    isSpecial: Boolean = false,
    isSmall: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    testTag: String
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()

    val normalBg = when {
        isAccent -> AuraCyanNeon
        isSpecial -> Color(0xFF362014)
        else -> AuraKeyBg
    }

    val activeBg = when {
        isAccent -> Color.White
        else -> AuraCyanNeon
    }

    val normalTextColor = when {
        isAccent -> AuraDarkBg
        else -> AuraTextPrimary
    }

    val activeTextColor = AuraDarkBg

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(10.dp),
        color = if (isFocused || isHovered) activeBg else normalBg,
        border = BorderStroke(
            width = if (isFocused || isHovered) 2.5.dp else 1.dp,
            color = if (isFocused || isHovered) AuraOrangeGold else Color(0xFF52301C)
        ),
        shadowElevation = if (isFocused || isHovered) 8.dp else 2.dp,
        modifier = modifier
            .testTag(testTag)
            .focusable(interactionSource = interactionSource)
            .height(if (isSmall) 32.dp else 46.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 4.dp)
        ) {
            Text(
                text = label,
                color = if (isFocused || isHovered) activeTextColor else normalTextColor,
                fontSize = if (isSmall) 11.sp else if (label.length > 2) 12.sp else 16.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }
    }
}
