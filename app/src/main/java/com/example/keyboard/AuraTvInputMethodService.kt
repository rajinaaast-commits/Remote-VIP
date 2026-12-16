package com.example.keyboard

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.lang.ref.WeakReference

/**
 * Compact Centered TV Default Keyboard (IME) matching Android TV's clean floating card
 * proportions and layout, styled with the Aura Orange + Amber Gold Premium Gradient theme.
 *
 * Placed in the middle of the TV screen via [Gravity.CENTER] and confined touchable insets
 * so background apps stay full-screen and clickable around the keyboard.
 */
class AuraTvInputMethodService : InputMethodService() {

    private var isShift = false
    private var isSymbolsMode = false
    private var bubbleCardView: LinearLayout? = null
    private var shiftTextView: TextView? = null
    private var modeToggleTextView: TextView? = null

    private data class KeyHolder(
        val container: FrameLayout,
        val mainLabel: TextView,
        val supLabel: TextView?,
        val alphaChar: String,
        val symChar: String,
        val isLetter: Boolean
    )

    private val dynamicKeys = mutableListOf<KeyHolder>()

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
        try {
            window?.window?.apply {
                setGravity(Gravity.CENTER)
                setBackgroundDrawableResource(android.R.color.transparent)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to set centered IME window gravity", e)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        bubbleCardView = null
        shiftTextView = null
        modeToggleTextView = null
        dynamicKeys.clear()
        if (currentInstance?.get() == this) {
            currentInstance = null
        }
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    /**
     * Confine touchable IME insets strictly to [bubbleCardView] in the middle of the screen,
     * keeping the underlying TV app full-size and click-through outside the centered keyboard card.
     */
    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        val card = bubbleCardView ?: return
        val decorHeight = window?.window?.decorView?.height ?: 0
        if (card.width > 0 && card.height > 0) {
            val loc = IntArray(2)
            card.getLocationInWindow(loc)
            if (decorHeight > 0) {
                outInsets.contentTopInsets = decorHeight
                outInsets.visibleTopInsets = decorHeight
            } else {
                outInsets.contentTopInsets = loc[1]
                outInsets.visibleTopInsets = loc[1]
            }
            outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION
            outInsets.touchableRegion.set(
                loc[0],
                loc[1],
                loc[0] + card.width,
                loc[1] + card.height
            )
        }
    }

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
        dynamicKeys.clear()
        val dm = resources.displayMetrics
        val density = dm.density
        val cardWidthPx = (430f * density).toInt().coerceAtMost((dm.widthPixels * 0.92f).toInt())

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    Color.parseColor("#EC180E07"),
                    Color.parseColor("#EC100804")
                )
            ).apply {
                cornerRadius = dpF(18f)
                setStroke(dp(1.5f), Color.parseColor("#FF7A00"))
            }
            setPadding(dp(10), dp(10), dp(10), dp(10))
            elevation = dpF(18f)
            layoutParams = FrameLayout.LayoutParams(
                cardWidthPx,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }
        bubbleCardView = card

        // ========================================================
        // TOP SUGGESTION PILLS (@gmail.com, @ymail.com, @hotmail.com) + Close
        // ========================================================
        val pillRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, dp(8)) }
        }

        val domains = listOf("@gmail.com", "@ymail.com", "@hotmail.com")
        for (domain in domains) {
            pillRow.addView(createDomainPill(domain))
        }
        pillRow.addView(createClosePill())
        card.addView(pillRow)

        // ========================================================
        // ROW 1: q¹ w² e³ r⁴ t⁵ y⁶ u⁷ i⁸ o⁹ p⁰
        // ========================================================
        val row1Specs = listOf(
            Triple("Q", "1", "1"),
            Triple("W", "2", "2"),
            Triple("E", "3", "3"),
            Triple("R", "4", "4"),
            Triple("T", "5", "5"),
            Triple("Y", "6", "6"),
            Triple("U", "7", "7"),
            Triple("I", "8", "8"),
            Triple("O", "9", "9"),
            Triple("P", "0", "0")
        )
        val row1Layout = createKeyRowLayout(bottomMarginDp = 5)
        for ((alpha, sup, sym) in row1Specs) {
            row1Layout.addView(
                createGridKey(
                    alphaChar = alpha,
                    supDigit = sup,
                    symChar = sym,
                    isLetter = true,
                    weight = 1f
                )
            )
        }
        card.addView(row1Layout)

        // ========================================================
        // ROW 2: a s d f g h j k l @
        // ========================================================
        val row2Specs = listOf(
            "A" to "!",
            "S" to "@",
            "D" to "#",
            "F" to "$",
            "G" to "%",
            "H" to "^",
            "J" to "&",
            "K" to "*",
            "L" to "(",
            "@" to ")"
        )
        val row2Layout = createKeyRowLayout(bottomMarginDp = 5)
        for ((alpha, sym) in row2Specs) {
            row2Layout.addView(
                createGridKey(
                    alphaChar = alpha,
                    supDigit = null,
                    symChar = sym,
                    isLetter = alpha[0].isLetter(),
                    weight = 1f
                )
            )
        }
        card.addView(row2Layout)

        // ========================================================
        // ROW 3: ⇧  z x c v b n m  .  ⌫
        // ========================================================
        val row3Layout = createKeyRowLayout(bottomMarginDp = 5)

        val shiftCell = createStaticKey(
            label = if (isShift) "⇪" else "⇧",
            isSpecial = true,
            isPrimary = false,
            weight = 1f
        ) {
            toggleShiftState()
        }
        shiftTextView = shiftCell.second
        row3Layout.addView(shiftCell.first)

        val row3Specs = listOf(
            "Z" to "+",
            "X" to "=",
            "C" to "[",
            "V" to "]",
            "B" to ":",
            "N" to ";",
            "M" to "\"",
            "." to "/"
        )
        for ((alpha, sym) in row3Specs) {
            row3Layout.addView(
                createGridKey(
                    alphaChar = alpha,
                    supDigit = null,
                    symChar = sym,
                    isLetter = alpha[0].isLetter(),
                    weight = 1f
                )
            )
        }

        row3Layout.addView(
            createStaticKey(
                label = "⌫",
                isSpecial = true,
                isPrimary = false,
                weight = 1f
            ) {
                currentInputConnection?.deleteSurroundingText(1, 0)
            }.first
        )
        card.addView(row3Layout)

        // ========================================================
        // ROW 4: 123? | ◀ | ▶ | [ ␣ ] | - | _ | [ ➔ ]
        // ========================================================
        val row4Layout = createKeyRowLayout(bottomMarginDp = 0)

        val modeCell = createStaticKey(
            label = if (isSymbolsMode) "ABC" else "123?",
            isSpecial = true,
            isPrimary = false,
            weight = 1.25f,
            textSizeSp = 11f
        ) {
            toggleSymbolsMode()
        }
        modeToggleTextView = modeCell.second
        row4Layout.addView(modeCell.first)

        row4Layout.addView(
            createStaticKey(label = "◀", isSpecial = true, isPrimary = false, weight = 0.9f, textSizeSp = 12f) {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT)
            }.first
        )

        row4Layout.addView(
            createStaticKey(label = "▶", isSpecial = true, isPrimary = false, weight = 0.9f, textSizeSp = 12f) {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT)
            }.first
        )

        row4Layout.addView(
            createStaticKey(label = "␣", isSpecial = false, isPrimary = false, weight = 2.8f, textSizeSp = 14f) {
                currentInputConnection?.commitText(" ", 1)
            }.first
        )

        row4Layout.addView(
            createStaticKey(label = "-", isSpecial = true, isPrimary = false, weight = 0.9f, textSizeSp = 14f) {
                currentInputConnection?.commitText("-", 1)
            }.first
        )

        row4Layout.addView(
            createStaticKey(label = "_", isSpecial = true, isPrimary = false, weight = 0.9f, textSizeSp = 14f) {
                currentInputConnection?.commitText("_", 1)
            }.first
        )

        row4Layout.addView(
            createStaticKey(label = "➔", isSpecial = false, isPrimary = true, weight = 1.85f, textSizeSp = 15f) {
                sendEnterFromOverlay()
                requestHideSelf(0)
            }.first
        )

        card.addView(row4Layout)
        root.addView(card)
        return root
    }

    private fun createKeyRowLayout(bottomMarginDp: Int): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(0, 0, 0, dp(bottomMarginDp))
            }
        }
    }

    private fun createDomainPill(domain: String): TextView {
        val normalBg = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#2D1B10"), Color.parseColor("#1F120A"))
        ).apply {
            cornerRadius = dpF(14f)
            setStroke(dp(1f), Color.parseColor("#52301C"))
        }
        val focusedBg = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#FF7A00"), Color.parseColor("#FFB300"))
        ).apply {
            cornerRadius = dpF(14f)
            setStroke(dp(1.5f), Color.parseColor("#FFF8F3"))
        }

        return TextView(this).apply {
            text = domain
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#FFF8F3"))
            background = normalBg
            isFocusable = true
            isFocusableInTouchMode = true
            isClickable = true
            setPadding(dp(6), dp(5), dp(6), dp(5))
            setOnFocusChangeListener { _, hasFocus ->
                background = if (hasFocus) focusedBg else normalBg
                setTextColor(Color.parseColor(if (hasFocus) "#140B06" else "#FFF8F3"))
            }
            setOnClickListener {
                currentInputConnection?.commitText(domain, 1)
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(28), 1f).apply {
                setMargins(dp(3), 0, dp(3), 0)
            }
        }
    }

    private fun createClosePill(): TextView {
        val normalBg = GradientDrawable().apply {
            setColor(Color.parseColor("#2C190E"))
            cornerRadius = dpF(14f)
            setStroke(dp(1f), Color.parseColor("#52301C"))
        }
        val focusedBg = GradientDrawable().apply {
            setColor(Color.parseColor("#EF4444"))
            cornerRadius = dpF(14f)
            setStroke(dp(1.5f), Color.parseColor("#FFF8F3"))
        }
        return TextView(this).apply {
            text = "✕"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#FFB300"))
            background = normalBg
            isFocusable = true
            isFocusableInTouchMode = true
            isClickable = true
            setOnFocusChangeListener { _, hasFocus ->
                background = if (hasFocus) focusedBg else normalBg
                setTextColor(Color.parseColor("#FFF8F3"))
            }
            setOnClickListener {
                requestHideSelf(0)
            }
            layoutParams = LinearLayout.LayoutParams(dp(30), dp(28)).apply {
                setMargins(dp(3), 0, dp(2), 0)
            }
        }
    }

    private fun createGridKey(
        alphaChar: String,
        supDigit: String?,
        symChar: String,
        isLetter: Boolean,
        weight: Float
    ): FrameLayout {
        val normalBg = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#2E1C11"), Color.parseColor("#20120A"))
        ).apply {
            cornerRadius = dpF(8f)
            setStroke(dp(1f), Color.parseColor("#4A2B18"))
        }
        val focusedBg = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#FFF8F3"), Color.parseColor("#FFE4CC"))
        ).apply {
            cornerRadius = dpF(8f)
            setStroke(dp(2f), Color.parseColor("#FF4D00"))
        }

        val container = FrameLayout(this).apply {
            background = normalBg
            isFocusable = true
            isFocusableInTouchMode = true
            isClickable = true
            setPadding(dp(2), dp(2), dp(2), dp(2))
            layoutParams = LinearLayout.LayoutParams(0, dp(38), weight).apply {
                setMargins(dp(2), 0, dp(2), 0)
            }
        }

        val mainText = TextView(this).apply {
            text = computeDisplayLabel(alphaChar, symChar, isLetter)
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#FFF8F3"))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }
        container.addView(mainText)

        var supView: TextView? = null
        if (supDigit != null) {
            supView = TextView(this).apply {
                text = supDigit
                textSize = 8f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.parseColor("#9C7B65"))
                visibility = if (isSymbolsMode) View.GONE else View.VISIBLE
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.END
                ).apply { setMargins(0, dp(1), dp(2), 0) }
            }
            container.addView(supView)
        }

        container.setOnFocusChangeListener { _, hasFocus ->
            container.background = if (hasFocus) focusedBg else normalBg
            mainText.setTextColor(Color.parseColor(if (hasFocus) "#140B06" else "#FFF8F3"))
            supView?.setTextColor(Color.parseColor(if (hasFocus) "#EA580C" else "#9C7B65"))
        }

        container.setOnClickListener {
            val outText = computeDisplayLabel(alphaChar, symChar, isLetter)
            currentInputConnection?.commitText(outText, 1)
        }

        dynamicKeys.add(KeyHolder(container, mainText, supView, alphaChar, symChar, isLetter))
        return container
    }

    private fun createStaticKey(
        label: String,
        isSpecial: Boolean,
        isPrimary: Boolean,
        weight: Float,
        textSizeSp: Float = 14f,
        onClick: () -> Unit
    ): Pair<FrameLayout, TextView> {
        val normalBg = when {
            isPrimary -> GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#FF4D00"), Color.parseColor("#FFB300"))
            ).apply {
                cornerRadius = dpF(8f)
                setStroke(dp(1f), Color.parseColor("#FFB300"))
            }
            isSpecial -> GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#3A2012"), Color.parseColor("#27150C"))
            ).apply {
                cornerRadius = dpF(8f)
                setStroke(dp(1f), Color.parseColor("#4A2B18"))
            }
            else -> GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#2E1C11"), Color.parseColor("#20120A"))
            ).apply {
                cornerRadius = dpF(8f)
                setStroke(dp(1f), Color.parseColor("#4A2B18"))
            }
        }

        val focusedBg = if (isPrimary) {
            GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#FFF8F3"), Color.parseColor("#FFB300"))
            ).apply {
                cornerRadius = dpF(8f)
                setStroke(dp(2f), Color.parseColor("#FF4D00"))
            }
        } else {
            GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#FFF8F3"), Color.parseColor("#FFE4CC"))
            ).apply {
                cornerRadius = dpF(8f)
                setStroke(dp(2f), Color.parseColor("#FF4D00"))
            }
        }

        val container = FrameLayout(this).apply {
            background = normalBg
            isFocusable = true
            isFocusableInTouchMode = true
            isClickable = true
            layoutParams = LinearLayout.LayoutParams(0, dp(38), weight).apply {
                setMargins(dp(2), 0, dp(2), 0)
            }
        }

        val normalColor = if (isPrimary) Color.parseColor("#120A06") else Color.parseColor("#FFF8F3")
        val textView = TextView(this).apply {
            text = label
            textSize = textSizeSp
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(normalColor)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }
        container.addView(textView)

        container.setOnFocusChangeListener { _, hasFocus ->
            container.background = if (hasFocus) focusedBg else normalBg
            textView.setTextColor(if (hasFocus) Color.parseColor("#140B06") else normalColor)
        }

        container.setOnClickListener { onClick() }
        return container to textView
    }

    private fun computeDisplayLabel(alphaChar: String, symChar: String, isLetter: Boolean): String {
        if (isSymbolsMode) return symChar
        if (!isLetter) return alphaChar
        return if (isShift) alphaChar.uppercase() else alphaChar.lowercase()
    }

    private fun refreshAllDynamicKeys() {
        for (holder in dynamicKeys) {
            holder.mainLabel.text = computeDisplayLabel(holder.alphaChar, holder.symChar, holder.isLetter)
            holder.supLabel?.visibility = if (isSymbolsMode) View.GONE else View.VISIBLE
        }
    }

    private fun toggleShiftState() {
        isShift = !isShift
        shiftTextView?.text = if (isShift) "⇪" else "⇧"
        refreshAllDynamicKeys()
    }

    private fun toggleSymbolsMode() {
        isSymbolsMode = !isSymbolsMode
        modeToggleTextView?.text = if (isSymbolsMode) "ABC" else "123?"
        refreshAllDynamicKeys()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun dp(value: Float): Int = (value * resources.displayMetrics.density).toInt().coerceAtLeast(1)
    private fun dpF(value: Float): Float = value * resources.displayMetrics.density
}
