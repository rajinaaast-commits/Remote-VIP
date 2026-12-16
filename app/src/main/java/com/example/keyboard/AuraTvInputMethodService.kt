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
 * Full Gboard-Style Centered TV Keyboard (System IME) in the Aura Orange + Amber Gold
 * Premium Gradient theme.
 *
 * Includes ALL keys with zero clipping:
 * - Top suggestion strip (@gmail.com, @ymail.com, @hotmail.com, CLR, HIDE)
 * - Row 1: Full Numbers (1 2 3 4 5 6 7 8 9 0)
 * - Row 2: Q W E R T Y U I O P
 * - Row 3: A S D F G H J K L @
 * - Row 4: ⇧ Z X C V B N M ⌫
 * - Row 5: ?123  ,  ◀  [ English • ␣ ]  ▶  .  [ ➔ ]
 *
 * Centered in the middle of the screen with confined touchable insets so TV apps behind
 * remain full-screen and interactive outside the card.
 */
class AuraTvInputMethodService : InputMethodService() {

    private var isShift = false
    private var isSymbolsMode = false
    private var bubbleCardView: LinearLayout? = null
    private var shiftTextView: TextView? = null
    private var modeToggleTextView: TextView? = null

    private data class KeyHolder(
        val mainLabel: TextView,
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
        val cardWidthPx = (456f * density).toInt().coerceAtMost((dm.widthPixels * 0.94f).toInt())

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(dp(6), dp(6), dp(6), dp(6))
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
                    Color.parseColor("#EE180E07"),
                    Color.parseColor("#EE100804")
                )
            ).apply {
                cornerRadius = dpF(18f)
                setStroke(dp(1.5f), Color.parseColor("#FF7A00"))
            }
            setPadding(dp(8), dp(8), dp(8), dp(8))
            elevation = dpF(18f)
            layoutParams = FrameLayout.LayoutParams(
                cardWidthPx,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }
        bubbleCardView = card

        // ========================================================
        // TOP GBOARD SUGGESTION BAR (@gmail.com, @ymail.com, @hotmail.com, CLR, ✕)
        // ========================================================
        val pillRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, dp(6)) }
        }

        for (domain in listOf("@gmail.com", "@ymail.com", "@hotmail.com")) {
            pillRow.addView(createTopPill(domain, weight = 1f) {
                currentInputConnection?.commitText(domain, 1)
            })
        }
        pillRow.addView(createTopUtilityPill("CLR") {
            val ic = currentInputConnection
            if (ic != null) {
                if (ic.performContextMenuAction(android.R.id.selectAll)) {
                    ic.commitText("", 1)
                } else {
                    ic.deleteSurroundingText(1000, 1000)
                }
            }
        })
        pillRow.addView(createTopUtilityPill("✕", isClose = true) {
            requestHideSelf(0)
        })
        card.addView(pillRow)

        // ========================================================
        // ROW 1: FULL NUMBERS (1 2 3 4 5 6 7 8 9 0)
        // ========================================================
        val numRow = createKeyRowLayout(bottomMarginDp = 4)
        for (n in listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")) {
            numRow.addView(
                createStaticKey(
                    label = n,
                    isSpecial = false,
                    isPrimary = false,
                    weight = 1f,
                    heightDp = 30,
                    textSizeSp = 12f
                ) {
                    currentInputConnection?.commitText(n, 1)
                }.first
            )
        }
        card.addView(numRow)

        // ========================================================
        // ROW 2: Q W E R T Y U I O P  (or ! @ # $ % ^ & * ( ) )
        // ========================================================
        val row2Specs = listOf(
            "Q" to "!", "W" to "@", "E" to "#", "R" to "$", "T" to "%",
            "Y" to "^", "U" to "&", "I" to "*", "O" to "(", "P" to ")"
        )
        val row2Layout = createKeyRowLayout(bottomMarginDp = 4)
        for ((alpha, sym) in row2Specs) {
            row2Layout.addView(createDynamicKey(alpha, sym, isLetter = true, weight = 1f))
        }
        card.addView(row2Layout)

        // ========================================================
        // ROW 3: A S D F G H J K L @  (or - _ + = [ ] { } : ; )
        // ========================================================
        val row3Specs = listOf(
            "A" to "-", "S" to "_", "D" to "+", "F" to "=", "G" to "[",
            "H" to "]", "J" to "{", "K" to "}", "L" to ":", "@" to ";"
        )
        val row3Layout = createKeyRowLayout(bottomMarginDp = 4)
        for ((alpha, sym) in row3Specs) {
            row3Layout.addView(createDynamicKey(alpha, sym, isLetter = alpha[0].isLetter(), weight = 1f))
        }
        card.addView(row3Layout)

        // ========================================================
        // ROW 4: ⇧ Z X C V B N M ⌫
        // ========================================================
        val row4Layout = createKeyRowLayout(bottomMarginDp = 4)

        val shiftCell = createStaticKey(
            label = if (isShift) "⇪" else "⇧",
            isSpecial = true,
            isPrimary = false,
            weight = 1.45f,
            heightDp = 35
        ) {
            toggleShiftState()
        }
        shiftTextView = shiftCell.second
        row4Layout.addView(shiftCell.first)

        val row4Specs = listOf(
            "Z" to "~", "X" to "<", "C" to ">", "V" to "\"",
            "B" to "'", "N" to "/", "M" to "?"
        )
        for ((alpha, sym) in row4Specs) {
            row4Layout.addView(createDynamicKey(alpha, sym, isLetter = true, weight = 1f))
        }

        row4Layout.addView(
            createStaticKey(
                label = "⌫",
                isSpecial = true,
                isPrimary = false,
                weight = 1.55f,
                heightDp = 35
            ) {
                currentInputConnection?.deleteSurroundingText(1, 0)
            }.first
        )
        card.addView(row4Layout)

        // ========================================================
        // ROW 5: ?123 | , | ◀ | [ English • ␣ ] | ▶ | . | [ ➔ ]
        // ========================================================
        val row5Layout = createKeyRowLayout(bottomMarginDp = 0)

        val modeCell = createStaticKey(
            label = if (isSymbolsMode) "ABC" else "?123",
            isSpecial = true,
            isPrimary = false,
            weight = 1.35f,
            heightDp = 35,
            textSizeSp = 11f
        ) {
            toggleSymbolsMode()
        }
        modeToggleTextView = modeCell.second
        row5Layout.addView(modeCell.first)

        row5Layout.addView(
            createStaticKey(label = ",", isSpecial = true, isPrimary = false, weight = 0.85f, heightDp = 35) {
                currentInputConnection?.commitText(",", 1)
            }.first
        )

        row5Layout.addView(
            createStaticKey(label = "◀", isSpecial = true, isPrimary = false, weight = 0.85f, heightDp = 35, textSizeSp = 11f) {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT)
            }.first
        )

        row5Layout.addView(
            createStaticKey(label = "English • ␣", isSpecial = false, isPrimary = false, weight = 3.15f, heightDp = 35, textSizeSp = 11f) {
                currentInputConnection?.commitText(" ", 1)
            }.first
        )

        row5Layout.addView(
            createStaticKey(label = "▶", isSpecial = true, isPrimary = false, weight = 0.85f, heightDp = 35, textSizeSp = 11f) {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT)
            }.first
        )

        row5Layout.addView(
            createStaticKey(label = ".", isSpecial = true, isPrimary = false, weight = 0.85f, heightDp = 35) {
                currentInputConnection?.commitText(".", 1)
            }.first
        )

        row5Layout.addView(
            createStaticKey(label = "➔", isSpecial = false, isPrimary = true, weight = 1.7f, heightDp = 35, textSizeSp = 15f) {
                sendEnterFromOverlay()
                requestHideSelf(0)
            }.first
        )

        card.addView(row5Layout)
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

    private fun createTopPill(label: String, weight: Float, onClick: () -> Unit): TextView {
        val normalBg = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#2D1B10"), Color.parseColor("#1F120A"))
        ).apply {
            cornerRadius = dpF(13f)
            setStroke(dp(1f), Color.parseColor("#52301C"))
        }
        val focusedBg = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#FF7A00"), Color.parseColor("#FFB300"))
        ).apply {
            cornerRadius = dpF(13f)
            setStroke(dp(1.5f), Color.parseColor("#FFF8F3"))
        }

        return TextView(this).apply {
            text = label
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
            setTextColor(Color.parseColor("#FFF8F3"))
            background = normalBg
            isFocusable = true
            isFocusableInTouchMode = true
            isClickable = true
            setPadding(dp(4), dp(4), dp(4), dp(4))
            setOnFocusChangeListener { _, hasFocus ->
                background = if (hasFocus) focusedBg else normalBg
                setTextColor(Color.parseColor(if (hasFocus) "#140B06" else "#FFF8F3"))
            }
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(0, dp(26), weight).apply {
                setMargins(dp(2), 0, dp(2), 0)
            }
        }
    }

    private fun createTopUtilityPill(label: String, isClose: Boolean = false, onClick: () -> Unit): TextView {
        val normalBg = GradientDrawable().apply {
            setColor(Color.parseColor("#2C190E"))
            cornerRadius = dpF(13f)
            setStroke(dp(1f), Color.parseColor("#52301C"))
        }
        val focusedBg = GradientDrawable().apply {
            setColor(Color.parseColor(if (isClose) "#EF4444" else "#FF7A00"))
            cornerRadius = dpF(13f)
            setStroke(dp(1.5f), Color.parseColor("#FFF8F3"))
        }
        val normalColor = Color.parseColor(if (isClose) "#EF4444" else "#FFB300")
        return TextView(this).apply {
            text = label
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(normalColor)
            background = normalBg
            isFocusable = true
            isFocusableInTouchMode = true
            isClickable = true
            setOnFocusChangeListener { _, hasFocus ->
                background = if (hasFocus) focusedBg else normalBg
                setTextColor(if (hasFocus) Color.parseColor("#FFF8F3") else normalColor)
            }
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(dp(if (isClose) 28 else 36), dp(26)).apply {
                setMargins(dp(2), 0, dp(2), 0)
            }
        }
    }

    private fun createDynamicKey(
        alphaChar: String,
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
            layoutParams = LinearLayout.LayoutParams(0, dp(35), weight).apply {
                setMargins(dp(2), 0, dp(2), 0)
            }
        }

        val mainText = TextView(this).apply {
            text = computeDisplayLabel(alphaChar, symChar, isLetter)
            textSize = 14f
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

        container.setOnFocusChangeListener { _, hasFocus ->
            container.background = if (hasFocus) focusedBg else normalBg
            mainText.setTextColor(Color.parseColor(if (hasFocus) "#140B06" else "#FFF8F3"))
        }

        container.setOnClickListener {
            val outText = computeDisplayLabel(alphaChar, symChar, isLetter)
            currentInputConnection?.commitText(outText, 1)
        }

        dynamicKeys.add(KeyHolder(mainText, alphaChar, symChar, isLetter))
        return container
    }

    private fun createStaticKey(
        label: String,
        isSpecial: Boolean,
        isPrimary: Boolean,
        weight: Float,
        heightDp: Int = 35,
        textSizeSp: Float = 13f,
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
            layoutParams = LinearLayout.LayoutParams(0, dp(heightDp), weight).apply {
                setMargins(dp(2), 0, dp(2), 0)
            }
        }

        val normalColor = if (isPrimary) Color.parseColor("#120A06") else Color.parseColor("#FFF8F3")
        val textView = TextView(this).apply {
            text = label
            textSize = textSizeSp
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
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

    private fun toggleShiftState() {
        isShift = !isShift
        shiftTextView?.text = if (isShift) "⇪" else "⇧"
        for (holder in dynamicKeys) {
            holder.mainLabel.text = computeDisplayLabel(holder.alphaChar, holder.symChar, holder.isLetter)
        }
    }

    private fun toggleSymbolsMode() {
        isSymbolsMode = !isSymbolsMode
        modeToggleTextView?.text = if (isSymbolsMode) "ABC" else "?123"
        for (holder in dynamicKeys) {
            holder.mainLabel.text = computeDisplayLabel(holder.alphaChar, holder.symChar, holder.isLetter)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun dp(value: Float): Int = (value * resources.displayMetrics.density).toInt().coerceAtLeast(1)
    private fun dpF(value: Float): Float = value * resources.displayMetrics.density
}
