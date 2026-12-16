package com.example.ui

import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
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
import com.example.keyboard.AuraTvInputMethodService
import com.example.keyboard.FloatingKeyboardState
import com.example.keyboard.KeyboardMoveDirection
import com.example.ui.theme.AuraAccentBorderGradient
import com.example.ui.theme.AuraCyanNeon
import com.example.ui.theme.AuraDarkBg
import com.example.ui.theme.AuraOrangeGold
import com.example.ui.theme.AuraOrangeHot
import com.example.ui.theme.AuraPrimaryGradient
import com.example.ui.theme.AuraRed
import com.example.ui.theme.AuraTextMuted
import com.example.ui.theme.AuraTextPrimary
import com.example.ui.theme.AuraTextSecondary

private val QwertySuperscriptRow = listOf(
    "Q" to "1",
    "W" to "2",
    "E" to "3",
    "R" to "4",
    "T" to "5",
    "Y" to "6",
    "U" to "7",
    "I" to "8",
    "O" to "9",
    "P" to "0"
)

private val MiddleRowKeys = listOf("A", "S", "D", "F", "G", "H", "J", "K", "L", "@")
private val BottomLetters = listOf("Z", "X", "C", "V", "B", "N", "M")

/**
 * Compact Android TV Floating Keyboard modeled on the centered TV default keyboard layout,
 * styled with the Aura Orange + Amber Gold Premium Gradient theme.
 *
 * Layout:
 * - Slim top utility & live input strip
 * - Quick email-domain pills (@gmail.com, @ymail.com, @hotmail.com)
 * - Row 1: q¹ w² e³ r⁴ t⁵ y⁶ u⁷ i⁸ o⁹ p⁰
 * - Row 2: a s d f g h j k l @
 * - Row 3: ⇧ z x c v b n m . ⌫
 * - Row 4: 123?  ◀  ▶  [   ␣   ]  -  _  [ ➔ ]
 */
@Composable
fun FloatingKeyboardScreen(
    keyboardState: FloatingKeyboardState,
    secondsRemaining: Int = 30,
    panelOpacity: Float = 0.90f,
    onInteraction: () -> Unit = {},
    onBackToPanel: () -> Unit = {},
    onCloseKeyboard: () -> Unit = {},
    onHomeAction: () -> Unit = {},
    onMoveKeyboard: (KeyboardMoveDirection) -> Unit = {},
    onSubmitText: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val performSubmit: () -> Unit = {
        onInteraction()
        keyboardState.submit { submitted ->
            keyboardState.copyToClipboard(context)

            var injected = false
            val imeHandled = if (AuraTvInputMethodService.isImeActive()) {
                val imeOk = if (submitted.isNotEmpty()) {
                    AuraTvInputMethodService.commitTextFromOverlay(submitted)
                } else {
                    true
                }
                AuraTvInputMethodService.sendEnterFromOverlay()
                imeOk
            } else {
                false
            }

            if (imeHandled) {
                injected = true
            } else {
                if (submitted.isNotEmpty()) {
                    injected = AuraAccessibilityService.commitTextToActiveField(submitted, context)
                }
                AuraAccessibilityService.performEnterAction()
            }

            onSubmitText(submitted)

            if (injected) {
                Toast.makeText(context, "✓ Sent \"$submitted\" to TV input field!", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(
                    context,
                    if (submitted.isNotEmpty()) "Copied \"$submitted\" & submitted" else "Enter pressed",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "CursorBlink")
    val cursorAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "cursorAlpha"
    )

    val textInputFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        try {
            textInputFocusRequester.requestFocus()
        } catch (_: Exception) {}
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF140B06).copy(alpha = panelOpacity.coerceIn(0.25f, 1f)),
        border = BorderStroke(1.5.dp, AuraAccentBorderGradient),
        shadowElevation = 24.dp,
        modifier = modifier
            .width(430.dp)
            .wrapContentHeight()
            .testTag("floating_keyboard_screen_container")
            .shadow(16.dp, RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            // ==========================================
            // COMPACT LIVE INPUT + TOP ACTION BAR
            // ==========================================
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = {
                        onInteraction()
                        onBackToPanel()
                    },
                    modifier = Modifier.testTag("kb_btn_back_to_panel")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to Remote Panel",
                        tint = AuraTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                // Live Text Display Box (supports mouse click, physical keyboard, & on-screen keys)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF100804))
                        .border(1.dp, AuraAccentBorderGradient, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("keyboard_text_display_field")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(textInputFocusRequester)
                            .focusable()
                            .onKeyEvent { keyEvent ->
                                if (keyEvent.type == KeyEventType.KeyDown) {
                                    when (keyEvent.key) {
                                        Key.Enter, Key.NumPadEnter -> {
                                            performSubmit()
                                            true
                                        }
                                        Key.Backspace -> {
                                            onInteraction()
                                            keyboardState.deleteBackward()
                                            true
                                        }
                                        Key.Spacebar -> {
                                            onInteraction()
                                            keyboardState.insertSpace()
                                            true
                                        }
                                        Key.DirectionLeft -> {
                                            onInteraction()
                                            keyboardState.moveCursorLeft()
                                            true
                                        }
                                        Key.DirectionRight -> {
                                            onInteraction()
                                            keyboardState.moveCursorRight()
                                            true
                                        }
                                        Key.Escape -> {
                                            onInteraction()
                                            onCloseKeyboard()
                                            true
                                        }
                                        else -> {
                                            val native = keyEvent.nativeKeyEvent
                                            val unicode = native.getUnicodeChar(native.metaState)
                                            if (unicode > 0 && !Character.isISOControl(unicode)) {
                                                onInteraction()
                                                keyboardState.insertText(unicode.toChar().toString())
                                                true
                                            } else {
                                                false
                                            }
                                        }
                                    }
                                } else {
                                    false
                                }
                            }
                            .testTag("basic_text_field_editor")
                    ) {
                        val text = keyboardState.text
                        val cursor = keyboardState.cursorPosition.coerceIn(0, text.length)
                        val beforeCursor = text.substring(0, cursor)
                        val afterCursor = text.substring(cursor)

                        if (text.isEmpty()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .width(2.dp)
                                        .height(16.dp)
                                        .background(AuraCyanNeon.copy(alpha = cursorAlpha))
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Type or click keys (${secondsRemaining}s)",
                                    color = AuraTextMuted,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = beforeCursor,
                                    color = AuraTextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Box(
                                    modifier = Modifier
                                        .width(2.dp)
                                        .height(16.dp)
                                        .background(AuraCyanNeon.copy(alpha = cursorAlpha))
                                )
                                Text(
                                    text = afterCursor,
                                    color = AuraTextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Compact utility actions (Center, Clear, Home, Close)
                KeyboardChipAction(
                    label = "CLR",
                    onClick = {
                        onInteraction()
                        keyboardState.clear()
                    },
                    testTag = "kb_btn_clear"
                )
                IconButton(
                    onClick = {
                        onInteraction()
                        onHomeAction()
                    },
                    modifier = Modifier.testTag("kb_btn_home")
                ) {
                    Icon(
                        imageVector = Icons.Default.Home,
                        contentDescription = "TV Home",
                        tint = AuraOrangeGold,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = {
                        onInteraction()
                        onCloseKeyboard()
                    },
                    modifier = Modifier.testTag("kb_btn_close")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Keyboard",
                        tint = AuraRed,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // ==========================================================
            // TOP QUICK-SUGGESTION PILLS (@gmail.com, @ymail.com, @hotmail.com)
            // ==========================================================
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
            ) {
                KeyboardDomainPill(
                    text = "@gmail.com",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onInteraction()
                        keyboardState.insertText("@gmail.com")
                    },
                    testTag = "kb_pill_gmail"
                )
                KeyboardDomainPill(
                    text = "@ymail.com",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onInteraction()
                        keyboardState.insertText("@ymail.com")
                    },
                    testTag = "kb_pill_ymail"
                )
                KeyboardDomainPill(
                    text = "@hotmail.com",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onInteraction()
                        keyboardState.insertText("@hotmail.com")
                    },
                    testTag = "kb_pill_hotmail"
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // ==========================================================
            // 4-ROW COMPACT TV KEYBOARD GRID (Matches Reference Screenshot)
            // ==========================================================
            if (!keyboardState.isSymbolsMode) {
                // ROW 1: q¹ w² e³ r⁴ t⁵ y⁶ u⁷ i⁸ o⁹ p⁰
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for ((letter, digit) in QwertySuperscriptRow) {
                        val displayChar = if (keyboardState.isShifted) letter.uppercase() else letter.lowercase()
                        KeyboardKeyButton(
                            label = displayChar,
                            superscript = digit,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onInteraction()
                                keyboardState.insertChar(letter[0])
                            },
                            testTag = "key_$letter"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(5.dp))

                // ROW 2: a s d f g h j k l @
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (keyChar in MiddleRowKeys) {
                        val isLetter = keyChar[0].isLetter()
                        val displayChar = if (isLetter) {
                            if (keyboardState.isShifted) keyChar.uppercase() else keyChar.lowercase()
                        } else {
                            keyChar
                        }
                        KeyboardKeyButton(
                            label = displayChar,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onInteraction()
                                if (isLetter) {
                                    keyboardState.insertChar(keyChar[0])
                                } else {
                                    keyboardState.insertText(keyChar)
                                }
                            },
                            testTag = if (isLetter) "key_$keyChar" else "key_at"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(5.dp))

                // ROW 3: ⇧  z x c v b n m  .  ⌫
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    KeyboardKeyButton(
                        label = if (keyboardState.isShifted) "⇪" else "⇧",
                        isSpecial = true,
                        isAccent = keyboardState.isShifted,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onInteraction()
                            keyboardState.toggleShift()
                        },
                        testTag = "key_shift"
                    )

                    for (letter in BottomLetters) {
                        val displayChar = if (keyboardState.isShifted) letter.uppercase() else letter.lowercase()
                        KeyboardKeyButton(
                            label = displayChar,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onInteraction()
                                keyboardState.insertChar(letter[0])
                            },
                            testTag = "key_$letter"
                        )
                    }

                    KeyboardKeyButton(
                        label = ".",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onInteraction()
                            keyboardState.insertText(".")
                        },
                        testTag = "key_dot"
                    )

                    KeyboardKeyButton(
                        label = "⌫",
                        isSpecial = true,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onInteraction()
                            keyboardState.deleteBackward()
                        },
                        testTag = "key_backspace"
                    )
                }
            } else {
                // SYMBOLS & NUMBERS MODE (123?)
                val symNumRow = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (num in symNumRow) {
                        KeyboardKeyButton(
                            label = num,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onInteraction()
                                keyboardState.insertText(num)
                            },
                            testTag = "key_$num"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(5.dp))

                val symRow2 = listOf("!", "@", "#", "$", "%", "^", "&", "*", "(", ")")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (sym in symRow2) {
                        KeyboardKeyButton(
                            label = sym,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onInteraction()
                                keyboardState.insertText(sym)
                            },
                            testTag = "key_sym_$sym"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(5.dp))

                val symRow3 = listOf("+", "=", "[", "]", ":", ";", "\"", "/", "?")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (sym in symRow3) {
                        KeyboardKeyButton(
                            label = sym,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onInteraction()
                                keyboardState.insertText(sym)
                            },
                            testTag = "key_sym_$sym"
                        )
                    }
                    KeyboardKeyButton(
                        label = "⌫",
                        isSpecial = true,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onInteraction()
                            keyboardState.deleteBackward()
                        },
                        testTag = "key_backspace"
                    )
                }
            }

            Spacer(modifier = Modifier.height(5.dp))

            // ROW 4: 123? | ◀ | ▶ | [  ␣  ] | - | _ | [ ➔ ]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                KeyboardKeyButton(
                    label = if (keyboardState.isSymbolsMode) "ABC" else "123?",
                    isSpecial = true,
                    modifier = Modifier.weight(1.25f),
                    onClick = {
                        onInteraction()
                        keyboardState.toggleSymbols()
                    },
                    testTag = "key_symbols_toggle"
                )

                KeyboardKeyButton(
                    label = "◀",
                    isSpecial = true,
                    modifier = Modifier.weight(0.9f),
                    onClick = {
                        onInteraction()
                        keyboardState.moveCursorLeft()
                    },
                    testTag = "kb_cursor_left"
                )

                KeyboardKeyButton(
                    label = "▶",
                    isSpecial = true,
                    modifier = Modifier.weight(0.9f),
                    onClick = {
                        onInteraction()
                        keyboardState.moveCursorRight()
                    },
                    testTag = "kb_cursor_right"
                )

                KeyboardKeyButton(
                    label = "␣",
                    modifier = Modifier.weight(2.8f),
                    onClick = {
                        onInteraction()
                        keyboardState.insertSpace()
                    },
                    testTag = "key_space"
                )

                KeyboardKeyButton(
                    label = "-",
                    isSpecial = true,
                    modifier = Modifier.weight(0.9f),
                    onClick = {
                        onInteraction()
                        keyboardState.insertText("-")
                    },
                    testTag = "key_dash"
                )

                KeyboardKeyButton(
                    label = "_",
                    isSpecial = true,
                    modifier = Modifier.weight(0.9f),
                    onClick = {
                        onInteraction()
                        keyboardState.insertText("_")
                    },
                    testTag = "key_underscore"
                )

                KeyboardKeyButton(
                    label = "➔",
                    isAccent = true,
                    modifier = Modifier.weight(1.85f),
                    onClick = performSubmit,
                    testTag = "key_enter"
                )
            }
        }
    }
}

@Composable
private fun KeyboardDomainPill(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    testTag: String
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isHighlighted = isFocused || isHovered

    val bgBrush = remember(isHighlighted) {
        if (isHighlighted) {
            AuraPrimaryGradient
        } else {
            Brush.verticalGradient(listOf(Color(0xFF2D1B10), Color(0xFF1F120A)))
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(28.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bgBrush)
            .border(
                width = if (isHighlighted) 1.5.dp else 1.dp,
                color = if (isHighlighted) Color.White else Color(0xFF52301C),
                shape = RoundedCornerShape(14.dp)
            )
            .focusable(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .testTag(testTag)
            .padding(horizontal = 8.dp)
    ) {
        Text(
            text = text,
            color = if (isHighlighted) AuraDarkBg else AuraTextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun KeyboardChipAction(
    label: String,
    onClick: () -> Unit,
    testTag: String
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isHighlighted = isFocused || isHovered

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (isHighlighted) AuraCyanNeon else Color(0xFF2C190E))
            .border(
                1.dp,
                if (isHighlighted) Color.White else Color(0xFF52301C),
                RoundedCornerShape(8.dp)
            )
            .focusable(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .testTag(testTag)
            .padding(horizontal = 8.dp)
    ) {
        Text(
            text = label,
            color = if (isHighlighted) AuraDarkBg else AuraOrangeGold,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * Compact TV Keyboard Key modeled on the centered TV default keyboard:
 * - Main key label centered
 * - Optional top-right superscript digit (1..0 on Q..P)
 * - High-contrast ivory/orange pop when focused via TV D-pad or hovered via mouse
 */
@Composable
fun KeyboardKeyButton(
    label: String,
    superscript: String? = null,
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
    val isHighlighted = isFocused || isHovered

    val bgBrush = remember(isHighlighted, isAccent, isSpecial) {
        when {
            isHighlighted && isAccent -> Brush.linearGradient(listOf(Color(0xFFFFF8F3), AuraOrangeGold))
            isHighlighted -> Brush.linearGradient(listOf(Color(0xFFFFF8F3), Color(0xFFFFE4CC)))
            isAccent -> AuraPrimaryGradient
            isSpecial -> Brush.verticalGradient(listOf(Color(0xFF3A2012), Color(0xFF27150C)))
            else -> Brush.verticalGradient(listOf(Color(0xFF2E1C11), Color(0xFF20120A)))
        }
    }

    val mainTextColor = when {
        isHighlighted -> Color(0xFF140B06)
        isAccent -> AuraDarkBg
        else -> AuraTextPrimary
    }

    val supTextColor = when {
        isHighlighted -> Color(0xFFEA580C)
        else -> AuraTextMuted
    }

    val keyHeight = if (isSmall) 32.dp else 38.dp

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(keyHeight)
            .shadow(if (isHighlighted) 8.dp else 1.dp, RoundedCornerShape(8.dp))
            .clip(RoundedCornerShape(8.dp))
            .background(bgBrush)
            .border(
                width = if (isHighlighted) 2.dp else 1.dp,
                color = when {
                    isHighlighted -> AuraOrangeHot
                    isAccent -> AuraOrangeGold
                    else -> Color(0xFF4A2B18)
                },
                shape = RoundedCornerShape(8.dp)
            )
            .focusable(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .testTag(testTag)
            .padding(horizontal = 3.dp, vertical = 2.dp)
    ) {
        if (superscript != null) {
            Text(
                text = superscript,
                color = supTextColor,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 2.dp, top = 1.dp)
            )
        }
        Text(
            text = label,
            color = mainTextColor,
            fontSize = if (isSmall) 11.sp else if (label.length > 2) 11.sp else 15.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.align(Alignment.Center)
        )
    }
}
