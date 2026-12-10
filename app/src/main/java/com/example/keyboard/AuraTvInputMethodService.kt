package com.example.keyboard

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.lang.ref.WeakReference

/**
 * Compact Bubble Keyboard for Android TV.
 *
 * When set as the default keyboard on Android TV, instead of covering half the TV
 * screen with a massive full-width pad or entering fullscreen extract mode, this
 * displays an ultra-compact, sleek floating bubble bar (pill layout) with essential
 * quick actions (Enter/Go, Del, Space, Clear) and an optional collapsible 2-row mini keyboard.
 *
 * Uses [onComputeInsets] touchable regions so transparent areas around the bubble
 * remain 100% click-through to the TV app underneath.
 */
class AuraTvInputMethodService : InputMethodService() {

    private var isShift = false
    private var isMiniKeysVisible = false
    private var bubbleCardView: LinearLayout? = null
    private var miniKeysContainer: LinearLayout? = null
    private var toggleKeysBtn: Button? = null
    private var shiftBtn: Button? = null
    private val miniLetterButtons = mutableListOf<Pair<String, Button>>()

    companion object {
        private const val TAG = "AuraTvInputMethod"
        private var currentInstance: WeakReference<AuraTvInputMethodService>? = null

        fun isImeActive(): Boolean {
            return currentInstance?.get() != null
        }

        fun commitTextFromOverlay(text: String): Boolean {
            val ime = currentInstance?.get() ?: return false
            val ic = ime.currentInputConnection ?: return false
            val ok = ic.commitText(text, 1)
            Log.d(TAG, "commitTextFromOverlay: $ok for text: \"$text\"")
            return ok
        }

        fun sendEnterFromOverlay(): Boolean {
            val ime = currentInstance?.get() ?: return false
            val ic = ime.currentInputConnection
            if (ic != null) {
                try {
                    val info = ime.currentInputEditorInfo
                    val imeAction = if (info != null) {
                        info.imeOptions and EditorInfo.IME_MASK_ACTION
                    } else {
                        EditorInfo.IME_ACTION_NONE
                    }

                    val actionHandled = when (imeAction) {
                        EditorInfo.IME_ACTION_SEARCH,
                        EditorInfo.IME_ACTION_GO,
                        EditorInfo.IME_ACTION_DONE,
                        EditorInfo.IME_ACTION_SEND,
                        EditorInfo.IME_ACTION_NEXT -> ic.performEditorAction(imeAction)
                        else -> false
                    }

                    if (!actionHandled) {
                        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
                    }
                    return true
                } catch (e: Exception) {
                    Log.e(TAG, "Error performing editor action on IME InputConnection", e)
                }
            }
            try {
                ime.sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
            } catch (_: Exception) {}
            return true
        }
    }

    override fun onCreate() {
        super.onCreate()
        currentInstance = WeakReference(this)
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        currentInstance = WeakReference(this)
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        currentInstance = WeakReference(this)
    }

    override fun onDestroy() {
        super.onDestroy()
        bubbleCardView = null
        miniKeysContainer = null
        toggleKeysBtn = null
        shiftBtn = null
        miniLetterButtons.clear()
        if (currentInstance?.get() == this) {
            currentInstance = null
        }
    }

    /**
     * Never expand to Android TV's fullscreen ExtractEditText mode when set as default keyboard;
     * keep the sleek floating bubble compact and unobtrusive.
     */
    override fun onEvaluateFullscreenMode(): Boolean = false

    /**
     * Confine touchable IME insets strictly to [bubbleCardView] so taps outside the
     * floating bubble pass cleanly through to the underlying TV application.
     */
    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        val card = bubbleCardView ?: return
        if (card.width > 0 && card.height > 0) {
            val loc = IntArray(2)
            card.getLocationInWindow(loc)
            outInsets.visibleTopInsets = loc[1]
            outInsets.contentTopInsets = loc[1]
            outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION
            outInsets.touchableRegion.set(
                loc[0],
                loc[1],
                loc[0] + card.width,
                loc[1] + card.height
            )
        }
    }

    /**
     * Handles physical hardware keyboard typing on the TV (USB or Bluetooth keyboard)
     * when Aura is set as the default keyboard.
     */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (event == null) return super.onKeyDown(keyCode, event)

        when (keyCode) {
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                sendEnterFromOverlay()
                requestHideSelf(0)
                return true
            }
            KeyEvent.KEYCODE_DEL -> {
                currentInputConnection?.deleteSurroundingText(1, 0)
                return true
            }
            KeyEvent.KEYCODE_SPACE -> {
                currentInputConnection?.commitText(" ", 1)
                return true
            }
        }

        val unicodeChar = event.getUnicodeChar(event.metaState)
        if (unicodeChar > 0 && !Character.isISOControl(unicodeChar)) {
            currentInputConnection?.commitText(unicodeChar.toChar().toString(), 1)
            return true
        }

        return super.onKeyDown(keyCode, event)
    }

    override fun onCreateInputView(): View {
        miniLetterButtons.clear()

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(0, 0, 0, 16)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val bubbleCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E60D172A"))
                cornerRadius = 24f
                setStroke(2, Color.parseColor("#00E5FF"))
            }
            setPadding(16, 10, 16, 12)
            elevation = 16f

            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
            )
        }
        bubbleCardView = bubbleCard

        // ========================================================
        // ROW 1: COMPACT BUBBLE BAR (Default View - ~48dp tall)
        // ========================================================
        val bubbleBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        // Capsule Badge: Cyan dot + "AURA BUBBLE"
        val badge = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(10, 6, 12, 6)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#142238"))
                cornerRadius = 16f
                setStroke(1, Color.parseColor("#00E5FF"))
            }
            val dot = View(this@AuraTvInputMethodService).apply {
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#00E5FF"))
                    shape = GradientDrawable.OVAL
                }
                layoutParams = LinearLayout.LayoutParams(10, 10).apply {
                    setMargins(0, 0, 8, 0)
                }
            }
            addView(dot)
            val lbl = TextView(this@AuraTvInputMethodService).apply {
                text = "AURA BUBBLE"
                setTextColor(Color.parseColor("#00E5FF"))
                textSize = 12f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                letterSpacing = 0.05f
            }
            addView(lbl)
        }
        bubbleBar.addView(badge)

        // ⌫ DEL Key
        bubbleBar.addView(createMiniKey("⌫ DEL", widthDp = 64) {
            currentInputConnection?.deleteSurroundingText(1, 0)
        })

        // ␣ SPACE Key
        bubbleBar.addView(createMiniKey("SPACE ␣", widthDp = 84) {
            currentInputConnection?.commitText(" ", 1)
        })

        // ✕ CLEAR Key
        bubbleBar.addView(createMiniKey("✕ CLR", widthDp = 60) {
            val ic = currentInputConnection
            if (ic != null) {
                val selectedAll = ic.performContextMenuAction(android.R.id.selectAll)
                if (selectedAll) {
                    ic.commitText("", 1)
                } else {
                    ic.deleteSurroundingText(1000, 1000)
                }
            }
        })

        // ⏎ GO / ENTER (Primary Cyan Button)
        bubbleBar.addView(createMiniKey("⏎ GO", isPrimary = true, widthDp = 76) {
            sendEnterFromOverlay()
            requestHideSelf(0)
        })

        // 🗚 KEYS Toggle (reveals/hides compact mini keyboard)
        toggleKeysBtn = createMiniKey("🗚 KEYS", isAccent = true, widthDp = 72) {
            toggleMiniKeys()
        }
        bubbleBar.addView(toggleKeysBtn)

        // ✕ HIDE Key
        bubbleBar.addView(createMiniKey("✕ HIDE", widthDp = 64) {
            requestHideSelf(0)
        })

        bubbleCard.addView(bubbleBar)

        // ========================================================
        // ROW 2 & 3: COMPACT MINI ALPHANUMERIC KEYS (Collapsible)
        // ========================================================
        miniKeysContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (isMiniKeysVisible) View.VISIBLE else View.GONE
            setPadding(0, 8, 0, 0)
        }

        // Mini Row 1: Numbers & top row
        val miniRow1 = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P")
        val miniLayout1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        for (k in miniRow1) {
            val initialLabel = if (k[0].isLetter() && !isShift) k.lowercase() else k
            val btn = createMiniKey(initialLabel, widthDp = 30, heightDp = 32, textSizeSp = 11f) {
                val c = if (isShift) k.uppercase() else k.lowercase()
                currentInputConnection?.commitText(c, 1)
            }
            if (k[0].isLetter()) {
                miniLetterButtons.add(k to btn)
            }
            miniLayout1.addView(btn)
        }
        miniKeysContainer?.addView(miniLayout1)

        // Mini Row 2: Shift + Letters & common symbols
        val miniRow2 = listOf("A", "S", "D", "F", "G", "H", "J", "K", "L", "Z", "X", "C", "V", "B", "N", "M", ".", "@", "/")
        val miniLayout2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, 4, 0, 0)
        }
        shiftBtn = createMiniKey("⇧", isAccent = isShift, widthDp = 34, heightDp = 32, textSizeSp = 12f) {
            toggleShiftState()
        }
        miniLayout2.addView(shiftBtn)

        for (k in miniRow2) {
            val initialLabel = if (k[0].isLetter() && !isShift) k.lowercase() else k
            val btn = createMiniKey(initialLabel, widthDp = 30, heightDp = 32, textSizeSp = 11f) {
                val c = if (isShift) k.uppercase() else k.lowercase()
                currentInputConnection?.commitText(c, 1)
            }
            if (k[0].isLetter()) {
                miniLetterButtons.add(k to btn)
            }
            miniLayout2.addView(btn)
        }
        miniKeysContainer?.addView(miniLayout2)

        bubbleCard.addView(miniKeysContainer)

        root.addView(bubbleCard)
        return root
    }

    private fun toggleMiniKeys() {
        isMiniKeysVisible = !isMiniKeysVisible
        miniKeysContainer?.visibility = if (isMiniKeysVisible) View.VISIBLE else View.GONE
        toggleKeysBtn?.text = if (isMiniKeysVisible) "▲ LESS" else "🗚 KEYS"
    }

    private fun toggleShiftState() {
        isShift = !isShift
        shiftBtn?.text = if (isShift) "⇪" else "⇧"
        for ((raw, btn) in miniLetterButtons) {
            btn.text = if (isShift) raw.uppercase() else raw.lowercase()
        }
    }

    private fun createMiniKey(
        label: String,
        isPrimary: Boolean = false,
        isAccent: Boolean = false,
        widthDp: Int = 56,
        heightDp: Int = 38,
        textSizeSp: Float = 12f,
        onClick: () -> Unit
    ): Button {
        val density = resources.displayMetrics.density
        val wPx = (widthDp * density).toInt()
        val hPx = (heightDp * density).toInt()

        return Button(this).apply {
            text = label
            textSize = textSizeSp
            isFocusable = true
            isFocusableInTouchMode = true
            isClickable = true
            isAllCaps = false
            typeface = android.graphics.Typeface.DEFAULT_BOLD

            val normalBgColor = when {
                isPrimary -> Color.parseColor("#00E5FF")
                isAccent -> Color.parseColor("#1B2A4A")
                else -> Color.parseColor("#16233B")
            }
            val textColor = when {
                isPrimary -> Color.parseColor("#0A0F1D")
                isAccent -> Color.parseColor("#00E5FF")
                else -> Color.parseColor("#F1F5F9")
            }
            setTextColor(textColor)

            val normalBg = GradientDrawable().apply {
                setColor(normalBgColor)
                cornerRadius = 14f
                setStroke(1, Color.parseColor(if (isPrimary) "#00E5FF" else "#2C3E5B"))
            }
            val focusedBg = GradientDrawable().apply {
                setColor(Color.parseColor(if (isPrimary) "#33EBFF" else "#00B4D8"))
                cornerRadius = 14f
                setStroke(3, Color.parseColor("#00E5FF"))
            }

            background = normalBg
            setOnFocusChangeListener { _, hasFocus ->
                background = if (hasFocus) focusedBg else normalBg
                if (hasFocus && !isPrimary) {
                    setTextColor(Color.parseColor("#0A0F1D"))
                } else if (!hasFocus && !isPrimary) {
                    setTextColor(textColor)
                }
            }

            setOnClickListener {
                onClick()
            }

            layoutParams = LinearLayout.LayoutParams(wPx, hPx).apply {
                setMargins(3, 2, 3, 2)
            }
        }
    }
}
