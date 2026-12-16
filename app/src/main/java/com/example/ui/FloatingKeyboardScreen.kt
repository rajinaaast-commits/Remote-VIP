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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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

private val GboardNumberRow = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
private val GboardQwertyRow = listOf("Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P")
private val GboardAsdfRow = listOf("A", "S", "D", "F", "G", "H", "J", "K", "L", "@")
private val GboardZxcvRow = listOf("Z", "X", "C", "V", "B", "N", "M")

/**
 * Gboard-Style Centered Floating Keyboard for Android TV & Mouse,
 * styled with the Aura Orange + Amber Gold Premium Gradient aesthetic.
 *
 * All keys (1-0, full A-Z, Shift, Backspace, ?123 symbols, comma, period, cursor arrows,
 * Spacebar, and Enter) are proportionally weighted inside a 450dp centered card so
 * zero keys ever clip off-screen.
 */
@Composable
fun FloatingKeyboardScreen(
    keyboardState: FloatingKeyboardState,
    secondsRemaining: Int = 30,
    panelOpacity: Float = 0.92f,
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
            .widthIn(max = 456.dp)
            .fillMaxWidth(0.95f)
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
                horizontalArrangement = Arrangement.spacedBy(4.dp),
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

                KeyboardChipAction(
                    label = "PASTE",
                    onClick = {
                        onInteraction()
                        keyboardState.pasteFromClipboard(context)
                    },
                    testTag = "kb_btn_paste"
                )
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

            Spacer(modifier = Modifier.height(5.dp))

            // ==========================================================
            // GBOARD QUICK SUGGESTION PILLS (@gmail.com, @ymail.com, @hotmail.com)
            // ==========================================================
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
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

            Spacer(modifier = Modifier.height(6.dp))

            // ==========================================================
            // GBOARD ROW 1: FULL NUMBERS ROW (1 2 3 4 5 6 7 8 9 0)
            // ==========================================================
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (num in GboardNumberRow) {
                    KeyboardKeyButton(
                        label = num,
                        isSmall = true,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onInteraction()
                            keyboardState.insertText(num)
                        },
                        testTag = "key_$num"
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            if (!keyboardState.isSymbolsMode) {
                // GBOARD ROW 2: Q W E R T Y U I O P
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (letter in GboardQwertyRow) {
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
                }

                Spacer(modifier = Modifier.height(4.dp))

                // GBOARD ROW 3: A S D F G H J K L @
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (keyChar in GboardAsdfRow) {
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

                Spacer(modifier = Modifier.height(4.dp))

                // GBOARD ROW 4: ⇧ Z X C V B N M ⌫
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    KeyboardKeyButton(
                        label = if (keyboardState.isShifted) "⇪" else "⇧",
                        isSpecial = true,
                        isAccent = keyboardState.isShifted,
                        modifier = Modifier.weight(1.45f),
                        onClick = {
                            onInteraction()
                            keyboardState.toggleShift()
                        },
                        testTag = "key_shift"
                    )

                    for (letter in GboardZxcvRow) {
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
                        label = "⌫",
                        isSpecial = true,
                        modifier = Modifier.weight(1.55f),
                        onClick = {
                            onInteraction()
                            keyboardState.deleteBackward()
                        },
                        testTag = "key_backspace"
                    )
                }
            } else {
                // GBOARD SYMBOLS PAGE (?123)
                val symRow1 = listOf("!", "@", "#", "$", "%", "^", "&", "*", "(", ")")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (sym in symRow1) {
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

                Spacer(modifier = Modifier.height(4.dp))

                val symRow2 = listOf("-", "_", "+", "=", "[", "]", "{", "}", ":", ";")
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

                Spacer(modifier = Modifier.height(4.dp))

                val symRow3 = listOf("~", "<", ">", "\"", "'", "/", "\\", "?")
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
                        modifier = Modifier.weight(2f),
                        onClick = {
                            onInteraction()
                            keyboardState.deleteBackward()
                        },
                        testTag = "key_backspace"
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // ==========================================================
            // GBOARD ROW 5: ?123 | , | ◀ | [  English / Space  ] | ▶ | . | ➔
            // ==========================================================
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                KeyboardKeyButton(
                    label = if (keyboardState.isSymbolsMode) "ABC" else "?123",
                    isSpecial = true,
                    modifier = Modifier.weight(1.35f),
                    onClick = {
                        onInteraction()
                        keyboardState.toggleSymbols()
                    },
                    testTag = "key_symbols_toggle"
                )

                KeyboardKeyButton(
                    label = ",",
                    isSpecial = true,
                    modifier = Modifier.weight(0.85f),
                    onClick = {
                        onInteraction()
                        keyboardState.insertText(",")
                    },
                    testTag = "key_comma"
                )

                KeyboardKeyButton(
                    label = "◀",
                    isSpecial = true,
                    modifier = Modifier.weight(0.85f),
                    onClick = {
                        onInteraction()
                        keyboardState.moveCursorLeft()
                    },
                    testTag = "kb_cursor_left"
                )

                KeyboardKeyButton(
                    label = "English • ␣",
                    modifier = Modifier.weight(3.15f),
                    onClick = {
                        onInteraction()
                        keyboardState.insertSpace()
                    },
                    testTag = "key_space"
                )

                KeyboardKeyButton(
                    label = "▶",
                    isSpecial = true,
                    modifier = Modifier.weight(0.85f),
                    onClick = {
                        onInteraction()
                        keyboardState.moveCursorRight()
                    },
                    testTag = "kb_cursor_right"
                )

                KeyboardKeyButton(
                    label = ".",
                    isSpecial = true,
                    modifier = Modifier.weight(0.85f),
                    onClick = {
                        onInteraction()
                        keyboardState.insertText(".")
                    },
                    testTag = "key_dot"
                )

                KeyboardKeyButton(
                    label = "➔",
                    isAccent = true,
                    modifier = Modifier.weight(1.7f),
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
            .height(26.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(bgBrush)
            .border(
                width = if (isHighlighted) 1.5.dp else 1.dp,
                color = if (isHighlighted) Color.White else Color(0xFF52301C),
                shape = RoundedCornerShape(13.dp)
            )
            .focusable(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .testTag(testTag)
            .padding(horizontal = 6.dp)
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
            .padding(horizontal = 7.dp)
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
 * Gboard-style TV Keyboard Key with crisp rounded shape and high-contrast D-pad/mouse highlight.
 */
@Composable
fun KeyboardKeyButton(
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

    val keyHeight = if (isSmall) 30.dp else 36.dp

    Box(
        contentAlignment = Alignment.Center,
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
            .padding(horizontal = 2.dp)
    ) {
        Text(
            text = label,
            color = mainTextColor,
            fontSize = if (isSmall) 12.sp else if (label.length > 2) 11.sp else 15.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}
