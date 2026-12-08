package io.github.frank94chan.bastionterm.feature.terminal.ui

import android.animation.ValueAnimator
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.util.AttributeSet
import android.util.LruCache
import android.util.TypedValue
import android.view.GestureDetector
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputContentInfo
import android.view.inputmethod.InputMethodManager
import android.widget.OverScroller
import androidx.core.graphics.toColorInt
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.isVisible
import io.github.frank94chan.bastionterm.core.designsystem.theme.SelectionVisualColors
import io.github.frank94chan.bastionterm.core.designsystem.theme.TerminalColorScheme
import io.github.frank94chan.bastionterm.core.designsystem.theme.TerminalColorSchemes
import io.github.frank94chan.bastionterm.core.model.BackspaceMode
import io.github.frank94chan.bastionterm.core.model.DisplayRefreshRatePlanner
import io.github.frank94chan.bastionterm.core.model.HighlightRule
import io.github.frank94chan.bastionterm.core.model.RefreshRatePolicy
import io.github.frank94chan.bastionterm.core.model.SelectionHighlightStyle
import io.github.frank94chan.bastionterm.core.model.TerminalFontDefaults
import io.github.frank94chan.bastionterm.core.network.transport.TerminalTransport
import io.github.frank94chan.bastionterm.core.terminal.KeyMapper
import io.github.frank94chan.bastionterm.core.terminal.TerminalBuffer
import io.github.frank94chan.bastionterm.core.terminal.TerminalColorEncoding
import io.github.frank94chan.bastionterm.core.terminal.TerminalLine
import io.github.frank94chan.bastionterm.core.terminal.UnicodeWidth
import io.github.frank94chan.bastionterm.feature.terminal.font.FontManager
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingDeque
import java.util.concurrent.atomic.AtomicBoolean
import java.util.regex.Pattern
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * 高性能原生 Android SSH 终端渲染与交互视口视图：
 * - 支持 TerminalColorSchemes 6 套动态配色与 ANSI 语义重绘；
 * - ViewportSnapshot 零分配视口镜像 + 行版本号 LruCache 缓存高亮规则（DrawAllocation 零告警）；
 * - 全语言 IME 中文拼音缓冲防中间态透传 + 实体/软键盘修饰键 (Ctrl/Alt) + DECCKM + Bracketed Paste。
 */
class TerminalView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var buffer: TerminalBuffer = TerminalBuffer(80, 24)
        set(value) {
            if (field === value) return
            field = value
            lineHighlightCache.evictAll()
            recalculateDimensions()
            postInvalidateOnAnimation()
        }

    private var isRecalculating = false

    var transport: TerminalTransport? = null

    var predictedEchoOverlay: String = ""
        set(value) {
            if (field != value) {
                field = value
                postInvalidateOnAnimation()
            }
        }

    var colorSchemeName: String = TerminalFontDefaults.DEFAULT_COLOR_SCHEME
        set(value) {
            if (field == value) return
            field = value
            activeColorScheme = TerminalColorSchemes.resolve(value)
            updateThemePaints()
            postInvalidateOnAnimation()
        }

    var selectionHighlightStyle: SelectionHighlightStyle = SelectionHighlightStyle.THEME_ACCENT
        set(value) {
            if (field == value) return
            field = value
            updateThemePaints()
            postInvalidateOnAnimation()
        }

    var selectionHighlightAlphaPercent: Int = 65
        set(value) {
            val clamped = value.coerceIn(35, 95)
            if (field == clamped) return
            field = clamped
            updateThemePaints()
            postInvalidateOnAnimation()
        }

    private var activeColorScheme: TerminalColorScheme = TerminalColorSchemes.CatppuccinMocha
    private val cachedPalette256 = IntArray(256)
    private var activeSelectionVisuals: SelectionVisualColors = TerminalColorSchemes.resolveSelectionVisuals(
        scheme = activeColorScheme,
        style = SelectionHighlightStyle.THEME_ACCENT,
        alphaPercent = 65
    )

    var fontSizeSp: Float = 14f
        set(value) {
            val clamped = value.coerceIn(6f, 36f)
            if (abs(field - clamped) > 0.05f) {
                field = clamped
                recalculateFontMetricsOnly()
                if (!isPinchScaling) {
                    scheduleDebouncedBufferReflow()
                }
                postInvalidateOnAnimation()
            }
        }

    var customFontName: String? = null
        set(value) {
            if (field == value) return
            field = value
            updateTypeface()
            recalculateDimensions()
            postInvalidateOnAnimation()
        }

    var backspaceMode: BackspaceMode = BackspaceMode.DEL_ASCII_127

    var cursorBlinkingEnabled: Boolean = true
        set(value) {
            if (field != value) {
                field = value
                updateCursorBlinkState()
            }
        }

    var terminalHapticFeedbackEnabled: Boolean = true

    var refreshRatePolicy: RefreshRatePolicy = RefreshRatePolicy.ADAPTIVE_VRR
        set(value) {
            if (field != value) {
                field = value
                applyBaselineFrameRate()
            }
        }

    var targetPeakRefreshRateHz: Float = 120f
        set(value) {
            val clamped = value.coerceIn(
                DisplayRefreshRatePlanner.MIN_SUPPORTED_HZ,
                DisplayRefreshRatePlanner.MAX_SUPPORTED_HZ
            )
            if (abs(field - clamped) > 0.1f) {
                field = clamped
                applyBaselineFrameRate()
            }
        }

    // IME 输入模式与修饰键联动状态（默认 TYPE_NULL 纯英文无联想直出，可切换至中/EN 全语种输入法）
    var forceAsciiInput: Boolean = true
        set(value) {
            if (field != value) {
                activeInputConnection?.flushPendingComposing()
                field = value
                val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.restartInput(this)
            }
        }

    var isCtrlActiveProvider: () -> Boolean = { false }
    var isAltActiveProvider: () -> Boolean = { false }
    var onModifiersConsumed: (() -> Unit)? = null
    var onRequestComposeClearFocus: (() -> Unit)? = null

    private var activeInputConnection: TerminalBaseInputConnection? = null
    private var composingOverlayText: String = ""
        set(value) {
            if (field != value) {
                field = value
                notifyInputSent()
            }
        }

    private val redrawPending = AtomicBoolean(false)
    @Volatile
    private var pendingOutputFrameBoost = false
    private var isHighFrameRateActive = false
    private val idleFrameRateCooldownRunnable = Runnable { applyBaselineFrameRate() }

    private val inputHandler = TerminalInputHandler(
        sendRaw = { payload -> transport?.write(payload) },
        getBackspaceSequence = { getBackspaceSequence() },
        getArrowSequence = { keyCode -> buildArrowSequence(keyCode) },
        isCtrlActive = { isCtrlActiveProvider() },
        isAltActive = { isAltActiveProvider() },
        onModifiersConsumed = { onModifiersConsumed?.invoke() },
        onBeforeSend = {
            scrollToBottom()
            notifyInputSent()
        }
    )

    fun getBackspaceSequence(): String {
        return when (backspaceMode) {
            BackspaceMode.CTRL_H_ASCII_8 -> "\u0008"
            BackspaceMode.DEL_ASCII_127, BackspaceMode.AUTO_ADAPT -> "\u007F"
        }
    }

    fun sendBackspace() {
        transport?.write(getBackspaceSequence())
    }

    fun sendCtrlH() {
        transport?.write("\u0008")
    }

    var sizingMode: TerminalSizingMode = TerminalSizingMode.AUTO_FREE_ZOOM
        set(value) {
            if (field != value) {
                field = value
                recalculateDimensions()
                scheduleDebouncedPtyResize()
                postInvalidateOnAnimation()
            }
        }

    var targetFixedColumns: Int = 80
        set(value) {
            val clamped = value.coerceIn(40, 240)
            if (field != clamped) {
                field = clamped
                if (sizingMode == TerminalSizingMode.FIXED_COLUMNS) {
                    recalculateDimensions()
                    scheduleDebouncedPtyResize()
                    postInvalidateOnAnimation()
                }
            }
        }

    data class TerminalSearchMatch(
        val lineIndex: Int,
        val startCol: Int,
        val endCol: Int
    )

    private var _scrollOffset: Int = 0
    private var scrollOffsetPx: Float = 0f
    private var subLineOffsetPx: Float = 0f

    var scrollOffset: Int
        get() = _scrollOffset
        set(value) {
            val maxOffset = buffer.getScrollbackSize()
            val clamped = value.coerceIn(0, maxOffset)
            if (charHeightPx > 0f) {
                setScrollPositionPx(clamped * charHeightPx, revealScrollbar = clamped != _scrollOffset)
            } else if (_scrollOffset != clamped) {
                _scrollOffset = clamped
                scrollOffsetPx = 0f
                subLineOffsetPx = 0f
                onScrollStateChanged?.invoke(clamped, 0f)
                postInvalidateOnAnimation()
            }
        }

    var onScrollStateChanged: ((scrollOffsetLines: Int, scrollOffsetPx: Float) -> Unit)? = null

    private fun setScrollPositionPx(
        targetPx: Float,
        revealScrollbar: Boolean = true,
        forceNotify: Boolean = true
    ) {
        val maxOffset = buffer.getScrollbackSize()
        val decomposed = TerminalScrollMath.decomposePixelOffset(targetPx, charHeightPx, maxOffset)
        val changed = decomposed.clampedPx != scrollOffsetPx || decomposed.lineOffset != _scrollOffset
        scrollOffsetPx = decomposed.clampedPx
        subLineOffsetPx = decomposed.subLinePx
        _scrollOffset = decomposed.lineOffset
        if (changed) {
            if (forceNotify) {
                onScrollStateChanged?.invoke(decomposed.lineOffset, decomposed.clampedPx)
            }
            if (revealScrollbar && maxOffset > 0 && !buffer.isAlternateBufferActive) {
                showScrollbar()
            }
            postInvalidateOnAnimation()
        } else if (revealScrollbar && maxOffset > 0 && !buffer.isAlternateBufferActive) {
            showScrollbar()
        }
    }

    var searchMatches: List<TerminalSearchMatch> = emptyList()
        set(value) {
            if (field == value) return
            field = value
            postInvalidateOnAnimation()
        }

    var currentSearchMatchIndex: Int = -1
        set(value) {
            if (field == value) return
            field = value
            postInvalidateOnAnimation()
        }

    fun scrollToLine(globalLineIndex: Int) {
        scroller.forceFinished(true)
        residualFlingVelocity = 0f
        altFlingActive = false
        val scrollbackSize = buffer.getScrollbackSize()
        val targetRowInScreen = (buffer.rows / 3).coerceAtLeast(0)
        val targetStartIndex = (globalLineIndex - targetRowInScreen).coerceAtLeast(0)
        val newOffset = (scrollbackSize - targetStartIndex).coerceIn(0, scrollbackSize)
        setScrollPositionPx(newOffset * charHeightPx, revealScrollbar = true)
    }

    fun scrollToBottom() {
        scroller.forceFinished(true)
        residualFlingVelocity = 0f
        altFlingActive = false
        if (scrollOffsetPx != 0f || scrollOffset != 0) {
            setScrollPositionPx(0f, revealScrollbar = false)
        }
    }

    fun smoothScrollToBottom() {
        scroller.forceFinished(true)
        residualFlingVelocity = 0f
        altFlingActive = false
        val startY = scrollOffsetPx.roundToInt()
        if (startY <= 0) {
            setScrollPositionPx(0f, revealScrollbar = false)
            return
        }
        scroller.startScroll(0, startY, 0, -startY, 260)
        showScrollbar()
        postInvalidateOnAnimation()
    }

    fun restoreScrollPosition(lines: Int, px: Float) {
        scroller.forceFinished(true)
        residualFlingVelocity = 0f
        altFlingActive = false
        isDraggingScrollbar = false
        scrollbarDragMoved = false
        val maxOffset = buffer.getScrollbackSize()
        val targetPx = if (charHeightPx > 0f) {
            if (px > 0f) px else lines.coerceIn(0, maxOffset) * charHeightPx
        } else {
            0f
        }
        setScrollPositionPx(targetPx, revealScrollbar = false, forceNotify = false)
        if (charHeightPx <= 0f) {
            scrollOffset = lines
        }
    }

    var onDimensionsChangedListener: ((cols: Int, rows: Int, fontSizeSp: Float) -> Unit)? = null

    // 文本选择与手柄状态
    var isSelectionActive: Boolean = false
        private set

    var selectionStartLine: Int = 0
    var selectionStartCol: Int = 0
    var selectionEndLine: Int = 0
    var selectionEndCol: Int = 0

    private var startHandleX = 0f
    private var startHandleY = 0f
    private var endHandleX = 0f
    private var endHandleY = 0f

    private enum class DragHandle { NONE, START, END }
    private var activeDragHandle = DragHandle.NONE
    private var lastDragX = 0f
    private var lastDragY = 0f

    var onSelectionChanged: ((selectedText: String, startPx: PointF, endPx: PointF, isActive: Boolean) -> Unit)? = null
    var onTerminalLongPress: ((x: Float, y: Float) -> Unit)? = null

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bgPaint = Paint()
    private val cursorPaint = Paint().apply { style = Paint.Style.FILL }
    private val searchMatchPaint = Paint().apply {
        color = 0x88FAB387.toInt()
        style = Paint.Style.FILL
    }
    private val activeSearchMatchPaint = Paint().apply {
        color = 0xFFF38BA8.toInt()
        style = Paint.Style.FILL
    }
    private val selectionHighlightPaint = Paint().apply { style = Paint.Style.FILL }
    private val selectionEdgePaint = Paint().apply { style = Paint.Style.FILL }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val handleInnerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val scrollbarPaint = Paint().apply { style = Paint.Style.FILL }

    private var charWidthPx: Float = 20f
    private var charHeightPx: Float = 40f
    private var actualFontSizePx: Float = 28f

    private var lastSentPtyCols: Int = 0
    private var lastSentPtyRows: Int = 0

    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingPtyResizeRunnable: Runnable? = null
    private var pendingBufferReflowRunnable: Runnable? = null
    private var isPinchScaling = false

    private val touchSlopPx = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val maxFlingVelocityPx = ViewConfiguration.get(context).scaledMaximumFlingVelocity.toFloat() * 3f
    private val scroller = OverScroller(context).apply {
        setFriction(ViewConfiguration.getScrollFriction() * 0.45f)
    }
    private var residualFlingVelocity = 0f
    private var lastFlingSign = 1f
    private var altFlingActive = false
    private var altFlingLastY = 0
    private var accumulatedAltScrollY = 0f

    private var scrollbarAlpha = 0f
    private var isDraggingScrollbar = false
    private var scrollbarDragMoved = false
    private var scrollbarDownY = 0f
    private var scrollbarFadeAnimator: ValueAnimator? = null
    private val scrollbarFadeRunnable = Runnable { startScrollbarFadeOut() }

    private val gestureDetector: GestureDetector
    private val scaleGestureDetector: ScaleGestureDetector

    private var isCursorVisible: Boolean = true
    private val cursorBlinkRunnable = object : Runnable {
        override fun run() {
            if (cursorBlinkingEnabled && isAttachedToWindow && hasWindowFocus() && isVisible) {
                isCursorVisible = !isCursorVisible
                postInvalidateOnAnimation()
                mainHandler.postDelayed(this, 530)
            } else {
                isCursorVisible = true
            }
        }
    }

    private var edgeScrollVelocity = 0
    private var lastEdgeScrollFrameMs = 0L
    private val edgeScrollRunnable = object : Runnable {
        override fun run() {
            if (activeDragHandle != DragHandle.NONE && edgeScrollVelocity != 0) {
                val nowMs = android.os.SystemClock.uptimeMillis()
                val dtSec = if (lastEdgeScrollFrameMs > 0L) {
                    (nowMs - lastEdgeScrollFrameMs).coerceIn(1L, 64L) / 1000f
                } else {
                    1f / 60f
                }
                lastEdgeScrollFrameMs = nowMs
                if (charHeightPx > 0f && !buffer.isAlternateBufferActive) {
                    val deltaPx = edgeScrollVelocity * 14f * charHeightPx * dtSec
                    setScrollPositionPx(scrollOffsetPx + deltaPx, revealScrollbar = true)
                    updateSelectionCoordinates(lastDragX, lastDragY)
                    notifySelectionChanged()
                }
                postOnAnimation(this)
            }
        }
    }

    private var singleTapTriggered = false

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        requestFocus()

        // Default hardware-accelerated layer avoids rebuilding an offscreen FBO texture on every keystroke/blink.
        setLayerType(LAYER_TYPE_NONE, null)
        applyBaselineFrameRate()

        updateThemePaints()
        updateTypeface()

        gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean {
                accumulatedAltScrollY = 0f
                if (!scroller.isFinished) {
                    residualFlingVelocity = if (!altFlingActive && !buffer.isAlternateBufferActive) {
                        scroller.currVelocity * lastFlingSign
                    } else {
                        0f
                    }
                    scroller.forceFinished(true)
                } else {
                    residualFlingVelocity = 0f
                }
                altFlingActive = false
                return true
            }

            override fun onSingleTapUp(e: MotionEvent): Boolean {
                singleTapTriggered = true
                onRequestComposeClearFocus?.invoke()
                if (isSelectionActive) {
                    clearSelection()
                } else {
                    showSoftKeyboard()
                }
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                if (charWidthPx <= 0f || charHeightPx <= 0f) return
                val (globalLine, col) = screenPointToBufferCell(e.x, e.y)

                val bounds = buffer.getWordBounds(globalLine, col)
                selectionStartLine = globalLine
                selectionStartCol = bounds.first
                selectionEndLine = globalLine
                selectionEndCol = bounds.second
                isSelectionActive = true

                if (terminalHapticFeedbackEnabled) {
                    performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                }
                postInvalidateOnAnimation()
                notifySelectionChanged()
                onTerminalLongPress?.invoke(e.x, e.y)
            }

            override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
                if (isSelectionActive && activeDragHandle != DragHandle.NONE) return true
                if (charHeightPx <= 0f) return true
                if (buffer.isAlternateBufferActive) {
                    handleAlternateScreenDrag(distanceY)
                    return true
                }
                val maxOffset = buffer.getScrollbackSize()
                if (maxOffset > 0) {
                    // distanceY = prevY - currY: dragging down gives negative distanceY, which increases scrollOffsetPx
                    if (residualFlingVelocity * (-distanceY) < 0f) {
                        residualFlingVelocity = 0f
                    }
                    setScrollPositionPx(scrollOffsetPx - distanceY)
                }
                return true
            }

            override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                if (isSelectionActive && activeDragHandle != DragHandle.NONE) return false
                if (charHeightPx <= 0f) return false
                if (buffer.isAlternateBufferActive) {
                    altFlingActive = true
                    altFlingLastY = 0
                    val maxAltPx = (buffer.rows * 4 * charHeightPx).roundToInt().coerceAtLeast(1000)
                    val clampedV = velocityY.coerceIn(-maxFlingVelocityPx, maxFlingVelocityPx).roundToInt()
                    scroller.forceFinished(true)
                    scroller.fling(0, 0, 0, clampedV, 0, 0, -maxAltPx, maxAltPx)
                    postInvalidateOnAnimation()
                    return true
                }
                val maxOffset = buffer.getScrollbackSize()
                if (maxOffset <= 0) return false
                val maxPx = (maxOffset * charHeightPx).roundToInt()
                val combinedV = TerminalScrollMath.combineFlingVelocity(
                    newVelocityY = velocityY,
                    residualVelocityY = residualFlingVelocity,
                    maxVelocityPx = maxFlingVelocityPx
                )
                residualFlingVelocity = 0f
                lastFlingSign = if (combinedV >= 0f) 1f else -1f
                altFlingActive = false
                scroller.forceFinished(true)
                scroller.fling(
                    0, scrollOffsetPx.roundToInt(),
                    0, combinedV.roundToInt(),
                    0, 0,
                    0, maxPx
                )
                showScrollbar()
                postInvalidateOnAnimation()
                return true
            }
        })

        scaleGestureDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            private var lastSpan = 0f

            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                isPinchScaling = true
                pendingBufferReflowRunnable?.let { mainHandler.removeCallbacks(it) }
                lastSpan = detector.currentSpan
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val span = detector.currentSpan
                if (abs(span - lastSpan) > 8f) {
                    val factor = detector.scaleFactor
                    val newSize = (fontSizeSp * factor).coerceIn(8f, 32f)
                    if (abs(newSize - fontSizeSp) >= 0.4f) {
                        fontSizeSp = newSize
                        lastSpan = span
                        if (terminalHapticFeedbackEnabled) {
                            performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                        }
                    }
                }
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                isPinchScaling = false
                pendingBufferReflowRunnable?.let { mainHandler.removeCallbacks(it) }
                recalculateDimensions()
                scheduleDebouncedPtyResize()
                postInvalidateOnAnimation()
            }
        })
    }

    private fun updateThemePaints() {
        for (i in 0 until 256) {
            cachedPalette256[i] = activeColorScheme.resolve256Color(i)
        }
        cursorPaint.color = (activeColorScheme.cursorArgb and 0x00FF_FFFF) or 0xA600_0000.toInt()
        val visuals = TerminalColorSchemes.resolveSelectionVisuals(
            scheme = activeColorScheme,
            style = selectionHighlightStyle,
            alphaPercent = selectionHighlightAlphaPercent
        )
        activeSelectionVisuals = visuals
        selectionHighlightPaint.color = visuals.fillArgb
        selectionEdgePaint.color = visuals.edgeArgb
        handlePaint.color = if (
            selectionHighlightStyle == SelectionHighlightStyle.THEME_ACCENT ||
            selectionHighlightStyle == SelectionHighlightStyle.INVERSE
        ) {
            activeColorScheme.accentArgb
        } else {
            visuals.edgeArgb or 0xFF00_0000.toInt()
        }
        handleInnerPaint.color = activeColorScheme.backgroundArgb
        scrollbarPaint.color = (activeColorScheme.foregroundArgb and 0x00FF_FFFF) or 0x5500_0000
    }

    private fun isCellInSelection(
        globalLine: Int,
        col: Int,
        startLine: Int,
        startCol: Int,
        endLine: Int,
        endCol: Int
    ): Boolean {
        return when {
            globalLine in (startLine + 1) until endLine -> true
            globalLine == startLine && globalLine == endLine -> col in startCol..endCol
            globalLine == startLine -> col >= startCol
            globalLine == endLine -> col <= endCol
            else -> false
        }
    }

    private fun handleAlternateScreenDrag(distanceY: Float) {
        if (charHeightPx <= 0f) return
        accumulatedAltScrollY += distanceY
        val stepPx = charHeightPx * 1.1f
        val lines = (accumulatedAltScrollY / stepPx).toInt()
        if (lines != 0) {
            if (lines > 0) {
                sendAlternateScrollSteps(upCount = 0, downCount = lines.coerceAtMost(12))
            } else {
                sendAlternateScrollSteps(upCount = (-lines).coerceAtMost(12), downCount = 0)
            }
            accumulatedAltScrollY -= lines * stepPx
        }
    }

    private fun sendAlternateScrollSteps(upCount: Int, downCount: Int) {
        val activeTransport = transport ?: return
        if (upCount > 0) {
            val seq = buildArrowSequence(KeyEvent.KEYCODE_DPAD_UP) ?: return
            activeTransport.write(seq.repeat(upCount))
        }
        if (downCount > 0) {
            val seq = buildArrowSequence(KeyEvent.KEYCODE_DPAD_DOWN) ?: return
            activeTransport.write(seq.repeat(downCount))
        }
    }

    private fun showScrollbar() {
        mainHandler.removeCallbacks(scrollbarFadeRunnable)
        scrollbarFadeAnimator?.cancel()
        scrollbarAlpha = 1f
        if (!isDraggingScrollbar) {
            mainHandler.postDelayed(scrollbarFadeRunnable, 1500L)
        }
        postInvalidateOnAnimation()
    }

    private fun scheduleScrollbarFade() {
        mainHandler.removeCallbacks(scrollbarFadeRunnable)
        mainHandler.postDelayed(scrollbarFadeRunnable, 1500L)
    }

    private fun startScrollbarFadeOut() {
        if (isDraggingScrollbar) return
        scrollbarFadeAnimator?.cancel()
        if (scrollbarAlpha <= 0f) return
        scrollbarFadeAnimator = ValueAnimator.ofFloat(scrollbarAlpha, 0f).apply {
            duration = 250L
            addUpdateListener { anim ->
                scrollbarAlpha = anim.animatedValue as Float
                postInvalidateOnAnimation()
            }
            start()
        }
    }

    override fun computeScroll() {
        super.computeScroll()
        if (scroller.computeScrollOffset()) {
            if (altFlingActive) {
                if (!buffer.isAlternateBufferActive || charHeightPx <= 0f) {
                    scroller.forceFinished(true)
                    altFlingActive = false
                    return
                }
                val currY = scroller.currY
                val stepPx = charHeightPx * 1.15f
                val deltaLines = ((currY - altFlingLastY) / stepPx).toInt()
                if (deltaLines != 0) {
                    altFlingLastY += (deltaLines * stepPx).roundToInt()
                    if (deltaLines > 0) {
                        sendAlternateScrollSteps(upCount = deltaLines.coerceAtMost(12), downCount = 0)
                    } else {
                        sendAlternateScrollSteps(upCount = 0, downCount = (-deltaLines).coerceAtMost(12))
                    }
                }
                postInvalidateOnAnimation()
            } else {
                setScrollPositionPx(scroller.currY.toFloat())
                boostFrameRateForInteraction()
                postInvalidateOnAnimation()
            }
        } else if (altFlingActive) {
            altFlingActive = false
        }
    }

    private fun applyBaselineFrameRate() {
        mainHandler.removeCallbacks(idleFrameRateCooldownRunnable)
        when (refreshRatePolicy) {
            RefreshRatePolicy.POWER_SAVE_60HZ -> {
                isHighFrameRateActive = false
                setRequestedFrameRate(DisplayRefreshRatePlanner.MIN_SUPPORTED_HZ)
            }
            RefreshRatePolicy.LOCK_MAX -> {
                isHighFrameRateActive = true
                setRequestedFrameRate(targetPeakRefreshRateHz)
            }
            RefreshRatePolicy.ADAPTIVE_VRR -> {
                isHighFrameRateActive = false
                setRequestedFrameRate(View.REQUESTED_FRAME_RATE_CATEGORY_NORMAL)
            }
        }
    }

    private fun boostFrameRateForInteraction() {
        when (refreshRatePolicy) {
            RefreshRatePolicy.POWER_SAVE_60HZ -> {
                if (requestedFrameRate != DisplayRefreshRatePlanner.MIN_SUPPORTED_HZ) {
                    setRequestedFrameRate(DisplayRefreshRatePlanner.MIN_SUPPORTED_HZ)
                }
            }
            RefreshRatePolicy.LOCK_MAX -> {
                if (!isHighFrameRateActive || abs(requestedFrameRate - targetPeakRefreshRateHz) > 0.5f) {
                    isHighFrameRateActive = true
                    setRequestedFrameRate(targetPeakRefreshRateHz)
                }
            }
            RefreshRatePolicy.ADAPTIVE_VRR -> {
                if (!isHighFrameRateActive || abs(requestedFrameRate - targetPeakRefreshRateHz) > 0.5f) {
                    isHighFrameRateActive = true
                    setRequestedFrameRate(targetPeakRefreshRateHz)
                }
                mainHandler.removeCallbacks(idleFrameRateCooldownRunnable)
                mainHandler.postDelayed(idleFrameRateCooldownRunnable, 1500L)
            }
        }
    }

    private fun updateCursorBlinkState() {
        mainHandler.removeCallbacks(cursorBlinkRunnable)
        if (cursorBlinkingEnabled && isAttachedToWindow && hasWindowFocus() && isVisible) {
            isCursorVisible = true
            mainHandler.postDelayed(cursorBlinkRunnable, 530)
        } else {
            isCursorVisible = true
        }
        postInvalidateOnAnimation()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        applyBaselineFrameRate()
        updateCursorBlinkState()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        redrawPending.set(false)
        pendingOutputFrameBoost = false
        clearPendingHighlightWork(shutdownExecutor = true)
        mainHandler.removeCallbacks(cursorBlinkRunnable)
        mainHandler.removeCallbacks(scrollbarFadeRunnable)
        mainHandler.removeCallbacks(idleFrameRateCooldownRunnable)
        pendingPtyResizeRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingBufferReflowRunnable?.let { mainHandler.removeCallbacks(it) }
        isPinchScaling = false
        scrollbarFadeAnimator?.cancel()
        scroller.forceFinished(true)
        altFlingActive = false
        stopEdgeScroll()
    }

    /**
     * Thread-safe coalesced redraw trigger for IO reader loops: at most one pending VSync
     * invalidation per frame until [onDraw] executes.
     */
    fun requestTerminalRedraw() {
        if (!isAttachedToWindow) return
        pendingOutputFrameBoost = true
        if (redrawPending.compareAndSet(false, true)) {
            postInvalidateOnAnimation()
        }
    }

    private fun requestHighlightRefreshRedraw() {
        if (!isAttachedToWindow) return
        if (redrawPending.compareAndSet(false, true)) {
            postInvalidateOnAnimation()
        }
    }

    /**
     * Keeps the cursor solidly visible right after local input/composing updates so keystrokes feel immediate.
     */
    private fun notifyInputSent() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            isCursorVisible = true
            if (cursorBlinkingEnabled && isAttachedToWindow && hasWindowFocus() && isVisible) {
                mainHandler.removeCallbacks(cursorBlinkRunnable)
                mainHandler.postDelayed(cursorBlinkRunnable, 530)
            }
            postInvalidateOnAnimation()
        } else {
            mainHandler.post { notifyInputSent() }
        }
    }

    fun flushComposingText() {
        activeInputConnection?.flushPendingComposing()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        updateCursorBlinkState()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        updateCursorBlinkState()
    }

    private fun startEdgeScroll(velocity: Int) {
        if (edgeScrollVelocity == velocity) return
        edgeScrollVelocity = velocity
        lastEdgeScrollFrameMs = 0L
        removeCallbacks(edgeScrollRunnable)
        boostFrameRateForInteraction()
        postOnAnimation(edgeScrollRunnable)
    }

    private fun stopEdgeScroll() {
        edgeScrollVelocity = 0
        lastEdgeScrollFrameMs = 0L
        removeCallbacks(edgeScrollRunnable)
    }

    private fun scheduleDebouncedPtyResize() {
        pendingPtyResizeRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            sendPtyResize(buffer.columns, buffer.rows)
        }
        pendingPtyResizeRunnable = r
        mainHandler.postDelayed(r, 350)
    }

    fun sendPtyResize(cols: Int, rows: Int) {
        if (cols > 0 && rows > 0 && (cols != lastSentPtyCols || rows != lastSentPtyRows)) {
            lastSentPtyCols = cols
            lastSentPtyRows = rows
            transport?.resizePty(cols, rows)
        }
    }

    private fun updateTypeface() {
        textPaint.typeface = FontManager.getTypeface(context, customFontName)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        recalculateDimensions()
        if ((oldw != 0 || oldh != 0) && (w != oldw || h != oldh)) {
            scheduleDebouncedPtyResize()
        }
    }

    private fun scheduleDebouncedBufferReflow() {
        pendingBufferReflowRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            pendingBufferReflowRunnable = null
            recalculateDimensions()
            scheduleDebouncedPtyResize()
            postInvalidateOnAnimation()
        }
        pendingBufferReflowRunnable = r
        mainHandler.postDelayed(r, 120L)
    }

    private fun recalculateFontMetricsOnly() {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val metrics = resources.displayMetrics
        fun spToPx(sp: Float): Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, metrics)
        if (sizingMode == TerminalSizingMode.FIXED_COLUMNS && targetFixedColumns > 0) {
            charWidthPx = w / targetFixedColumns.toFloat()
            val proportionalFontSize = (charWidthPx / 0.60f).coerceIn(spToPx(6f), spToPx(36f))
            actualFontSizePx = proportionalFontSize
            textPaint.textSize = actualFontSizePx
            charHeightPx = actualFontSizePx * 1.25f
        } else {
            actualFontSizePx = spToPx(fontSizeSp)
            textPaint.textSize = actualFontSizePx
            val measuredW = textPaint.measureText("M")
            charWidthPx = if (measuredW > 0f) measuredW else actualFontSizePx * 0.6f
            charHeightPx = actualFontSizePx * 1.25f
        }
    }

    fun recalculateDimensions() {
        if (isRecalculating) return
        pendingBufferReflowRunnable?.let {
            mainHandler.removeCallbacks(it)
            pendingBufferReflowRunnable = null
        }
        isRecalculating = true
        try {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            val prevCharHeight = charHeightPx
            val prevLineRatio = if (prevCharHeight > 0f && scrollOffsetPx > 0f) {
                scrollOffsetPx / prevCharHeight
            } else {
                _scrollOffset.toFloat()
            }

            val metrics = resources.displayMetrics
            fun spToPx(sp: Float): Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, metrics)

            if (sizingMode == TerminalSizingMode.FIXED_COLUMNS && targetFixedColumns > 0) {
                charWidthPx = w / targetFixedColumns.toFloat()
                val proportionalFontSize = (charWidthPx / 0.60f).coerceIn(spToPx(6f), spToPx(36f))
                actualFontSizePx = proportionalFontSize
                textPaint.textSize = actualFontSizePx
                charHeightPx = actualFontSizePx * 1.25f
            } else {
                actualFontSizePx = spToPx(fontSizeSp)
                textPaint.textSize = actualFontSizePx
                val measuredW = textPaint.measureText("M")
                charWidthPx = if (measuredW > 0f) measuredW else actualFontSizePx * 0.6f
                charHeightPx = actualFontSizePx * 1.25f
            }

            textPaint.textSize = actualFontSizePx

            val cols = (w / charWidthPx).toInt().coerceAtLeast(20)
            val rows = (h / charHeightPx).toInt().coerceAtLeast(10)

            if (cols != buffer.columns || rows != buffer.rows) {
                buffer.resize(cols, rows)
                lineHighlightCache.evictAll()
                onDimensionsChangedListener?.invoke(cols, rows, fontSizeSp)
            }
            if (prevLineRatio > 0f || scrollOffsetPx > 0f) {
                setScrollPositionPx(prevLineRatio * charHeightPx, revealScrollbar = false, forceNotify = false)
            }
        } finally {
            isRecalculating = false
        }
    }

    private data class CachedHighlightRule(
        val pattern: Pattern,
        val fgColor: Int,
        val bgColor: Int,
        val isBold: Boolean,
        val isUnderline: Boolean
    )

    private class CachedLineHighlight(
        val lineVersion: Long,
        val rulesVersion: Int,
        val colCount: Int,
        val hasMatches: Boolean,
        val fgOverride: IntArray,
        val bgOverride: IntArray,
        val boldOverride: BooleanArray,
        val underlineOverride: BooleanArray
    )

    private class HighlightTask(
        val lineId: Long,
        val lineVersion: Long,
        val rulesVersion: Int,
        val colCount: Int,
        val lineText: String,
        val colMapping: IntArray,
        val charCount: Int,
        val rules: List<CachedHighlightRule>
    )

    @Volatile
    private var highlightRulesVersion = 0
    var highlightRules: List<HighlightRule> = emptyList()
        set(value) {
            if (field == value) return
            field = value
            highlightRulesVersion++
            clearPendingHighlightWork(shutdownExecutor = false)
            lineHighlightCache.evictAll()
            cachedHighlights = value.filter { it.isEnabled }.mapNotNull { rule ->
                try {
                    val flags = if (rule.isCaseSensitive) 0 else Pattern.CASE_INSENSITIVE
                    val pattern = if (rule.isRegex) {
                        val trimmed = rule.pattern.trim()
                        if (trimmed.isEmpty() || trimmed.length > MAX_HIGHLIGHT_REGEX_LENGTH) null
                        else Pattern.compile(trimmed, flags)
                    } else {
                        if (rule.pattern.isEmpty() || rule.pattern.length > MAX_HIGHLIGHT_REGEX_LENGTH) null
                        else Pattern.compile(Pattern.quote(rule.pattern), flags)
                    } ?: return@mapNotNull null
                    val fg = rule.fgColorHex?.let { runCatching { it.toColorInt() }.getOrDefault(0) } ?: 0
                    val bg = rule.bgColorHex?.let { runCatching { it.toColorInt() }.getOrDefault(0) } ?: 0
                    CachedHighlightRule(pattern, fg, bg, rule.isBold, rule.isUnderline)
                } catch (_: Exception) {
                    null
                }
            }
            postInvalidateOnAnimation()
        }

    @Volatile
    private var cachedHighlights: List<CachedHighlightRule> = emptyList()
    private val lineHighlightCache = LruCache<Long, CachedLineHighlight>(512)
    private val pendingHighlightQueue = LinkedBlockingDeque<HighlightTask>(MAX_PENDING_HIGHLIGHT_TASKS)
    private val queuedHighlightVersions = ConcurrentHashMap<Long, Long>()
    private val highlightWorkerScheduled = AtomicBoolean(false)
    private val highlightExecutorLock = Any()
    @Volatile
    private var highlightExecutor: ExecutorService? = null

    // 预分配复用容器（零 DrawAllocation）
    private val snapshotState = TerminalBuffer.ViewportSnapshotState()
    private var runCharBuffer = CharArray(512)
    private val reusableLineSb = StringBuilder(256)

    private fun ensureRunCharCapacity(cols: Int) {
        if (runCharBuffer.size < cols) {
            runCharBuffer = CharArray(cols)
        }
    }

    private fun clearPendingHighlightWork(shutdownExecutor: Boolean) {
        pendingHighlightQueue.clear()
        queuedHighlightVersions.clear()
        highlightWorkerScheduled.set(false)
        if (shutdownExecutor) {
            synchronized(highlightExecutorLock) {
                highlightExecutor?.shutdownNow()
                highlightExecutor = null
            }
        }
    }

    private fun ensureHighlightExecutor(): ExecutorService {
        highlightExecutor?.takeIf { !it.isShutdown }?.let { return it }
        return synchronized(highlightExecutorLock) {
            highlightExecutor?.takeIf { !it.isShutdown } ?: Executors.newSingleThreadExecutor { r ->
                Thread(r, "terminal-highlight").apply { isDaemon = true }
            }.also { highlightExecutor = it }
        }
    }

    /**
     * 主线程零正则快速查表：
     * - 命中缓存直接返回高亮样式；
     * - 空行当场写入 no-match 哨兵缓存（0 后台任务）；
     * - 非空未命中行压入后台有界队列异步匹配并在命中时合并刷新视图，确保 120Hz 首帧不被正则阻塞。
     */
    private fun getOrComputeLineHighlight(lineId: Long, line: TerminalLine): CachedLineHighlight? {
        val rules = cachedHighlights
        if (rules.isEmpty()) return null

        val rulesVer = highlightRulesVersion
        val colCount = line.columnCount
        val lineVer = line.version
        val cached = lineHighlightCache.get(lineId)
        if (cached != null &&
            cached.lineVersion == lineVer &&
            cached.rulesVersion == rulesVer &&
            cached.colCount == colCount
        ) {
            return if (cached.hasMatches) cached else null
        }

        if (line.getTrimmedLength() <= 0) {
            lineHighlightCache.put(
                lineId,
                CachedLineHighlight(
                    lineVersion = lineVer,
                    rulesVersion = rulesVer,
                    colCount = colCount,
                    hasMatches = false,
                    fgOverride = EMPTY_INT_ARRAY,
                    bgOverride = EMPTY_INT_ARRAY,
                    boldOverride = EMPTY_BOOL_ARRAY,
                    underlineOverride = EMPTY_BOOL_ARRAY
                )
            )
            return null
        }

        if (queuedHighlightVersions[lineId] == lineVer) {
            return null
        }

        reusableLineSb.setLength(0)
        val trimmedLen = line.getTrimmedLength().coerceAtMost(colCount)
        val colMapping = IntArray(trimmedLen)
        var charCount = 0
        for (col in 0 until trimmedLen) {
            if (line.getWidth(col) != 0) {
                colMapping[charCount++] = col
                val ch = line.getChar(col)
                reusableLineSb.append(if (ch == '\u0000') ' ' else ch)
                if (reusableLineSb.length >= MAX_HIGHLIGHT_LINE_CHARS) break
            }
        }
        if (reusableLineSb.isBlank()) {
            lineHighlightCache.put(
                lineId,
                CachedLineHighlight(
                    lineVersion = lineVer,
                    rulesVersion = rulesVer,
                    colCount = colCount,
                    hasMatches = false,
                    fgOverride = EMPTY_INT_ARRAY,
                    bgOverride = EMPTY_INT_ARRAY,
                    boldOverride = EMPTY_BOOL_ARRAY,
                    underlineOverride = EMPTY_BOOL_ARRAY
                )
            )
            return null
        }

        val task = HighlightTask(
            lineId = lineId,
            lineVersion = lineVer,
            rulesVersion = rulesVer,
            colCount = colCount,
            lineText = reusableLineSb.toString(),
            colMapping = colMapping,
            charCount = charCount,
            rules = rules
        )
        queuedHighlightVersions[lineId] = lineVer
        while (!pendingHighlightQueue.offerLast(task)) {
            val dropped = pendingHighlightQueue.pollFirst() ?: break
            queuedHighlightVersions.remove(dropped.lineId, dropped.lineVersion)
        }
        scheduleHighlightWorker()
        return null
    }

    private fun scheduleHighlightWorker() {
        if (!isAttachedToWindow) return
        if (highlightWorkerScheduled.compareAndSet(false, true)) {
            try {
                ensureHighlightExecutor().execute { drainHighlightQueue() }
            } catch (_: Throwable) {
                highlightWorkerScheduled.set(false)
            }
        }
    }

    private fun drainHighlightQueue() {
        try {
            while (true) {
                highlightWorkerScheduled.set(false)
                var anyMatched = false
                while (isAttachedToWindow) {
                    val task = pendingHighlightQueue.pollFirst() ?: break
                    queuedHighlightVersions.remove(task.lineId, task.lineVersion)
                    if (task.rulesVersion != highlightRulesVersion) continue

                    val entry = computeHighlightEntryOffUiThread(task)
                    if (task.rulesVersion == highlightRulesVersion) {
                        lineHighlightCache.put(task.lineId, entry)
                        if (entry.hasMatches) {
                            anyMatched = true
                        }
                    }
                }
                if (anyMatched) {
                    requestHighlightRefreshRedraw()
                }
                if (pendingHighlightQueue.isEmpty() || !isAttachedToWindow) break
                if (!highlightWorkerScheduled.compareAndSet(false, true)) break
            }
        } catch (_: InterruptedException) {
            highlightWorkerScheduled.set(false)
        }
    }

    private fun computeHighlightEntryOffUiThread(task: HighlightTask): CachedLineHighlight {
        val colCount = task.colCount
        var fgOverride: IntArray? = null
        var bgOverride: IntArray? = null
        var boldOverride: BooleanArray? = null
        var underlineOverride: BooleanArray? = null
        val scanText = task.lineText
        val scannedLimit = scanText.length
        var matchedAny = false

        for (rule in task.rules) {
            runCatching {
                val guardedInput = BoundedCharSequence(scanText, MAX_REGEX_CHAR_READS_PER_LINE)
                val matcher = rule.pattern.matcher(guardedInput)
                while (matcher.find()) {
                    val startCharIdx = matcher.start().coerceIn(0, scannedLimit)
                    val endCharIdx = matcher.end().coerceIn(startCharIdx, scannedLimit)
                    if (endCharIdx == startCharIdx) break
                    matchedAny = true
                    for (ci in startCharIdx until endCharIdx) {
                        if (ci < task.charCount) {
                            val col = task.colMapping[ci]
                            if (rule.fgColor != 0) {
                                val arr = fgOverride ?: IntArray(colCount).also { fgOverride = it }
                                arr[col] = rule.fgColor
                            }
                            if (rule.bgColor != 0) {
                                val arr = bgOverride ?: IntArray(colCount).also { bgOverride = it }
                                arr[col] = rule.bgColor
                            }
                            if (rule.isBold) {
                                val arr = boldOverride ?: BooleanArray(colCount).also { boldOverride = it }
                                arr[col] = true
                            }
                            if (rule.isUnderline) {
                                val arr = underlineOverride ?: BooleanArray(colCount).also { underlineOverride = it }
                                arr[col] = true
                            }
                        }
                    }
                }
            }
        }

        return CachedLineHighlight(
            lineVersion = task.lineVersion,
            rulesVersion = task.rulesVersion,
            colCount = colCount,
            hasMatches = matchedAny,
            fgOverride = fgOverride ?: EMPTY_INT_ARRAY,
            bgOverride = bgOverride ?: EMPTY_INT_ARRAY,
            boldOverride = boldOverride ?: EMPTY_BOOL_ARRAY,
            underlineOverride = underlineOverride ?: EMPTY_BOOL_ARRAY
        )
    }

    private class RegexWorkLimitExceededException : RuntimeException()

    /**
     * 通过限制正则引擎在单行上读取字符的步数上限，防止恶意灾难性回溯正则 (ReDoS) 阻塞高亮后台线程。
     */
    private class BoundedCharSequence(
        private val delegate: CharSequence,
        private val maxReads: Int
    ) : CharSequence {
        private var reads = 0

        override val length: Int
            get() = delegate.length

        override fun get(index: Int): Char {
            if (++reads > maxReads) {
                throw RegexWorkLimitExceededException()
            }
            return delegate[index]
        }

        override fun subSequence(startIndex: Int, endIndex: Int): CharSequence {
            return BoundedCharSequence(delegate.subSequence(startIndex, endIndex), maxReads - reads)
        }

        override fun toString(): String = delegate.toString()
    }

    private companion object {
        private const val MAX_HIGHLIGHT_REGEX_LENGTH = 512
        private const val MAX_HIGHLIGHT_LINE_CHARS = 512
        private const val MAX_REGEX_CHAR_READS_PER_LINE = 25_000
        private const val MAX_PENDING_HIGHLIGHT_TASKS = 128
        private val EMPTY_INT_ARRAY = IntArray(0)
        private val EMPTY_BOOL_ARRAY = BooleanArray(0)
    }

    private fun resolveCellColor(encoded: Int, isForeground: Boolean): Int {
        if (TerminalColorEncoding.isDefault(encoded)) {
            return if (isForeground) activeColorScheme.foregroundArgb else 0
        }
        if (TerminalColorEncoding.isAnsiIndex(encoded)) {
            return cachedPalette256[TerminalColorEncoding.extractAnsiIndex(encoded)]
        }
        return encoded
    }

    override fun onDraw(canvas: Canvas) {
        redrawPending.set(false)
        if (pendingOutputFrameBoost) {
            pendingOutputFrameBoost = false
            boostFrameRateForInteraction()
        }
        super.onDraw(canvas)

        val scheme = activeColorScheme
        canvas.drawColor(scheme.backgroundArgb)

        val isAltActive = buffer.isAlternateBufferActive
        val effectiveScrollOffset = if (isAltActive) 0 else scrollOffset
        val effectiveSubLinePx = if (isAltActive) 0f else subLineOffsetPx
        val extraTopRows = if (effectiveSubLinePx > 0.5f) 1 else 0

        val snapshotAcquired = buffer.snapshotViewport(
            effectiveScrollOffset,
            snapshotState,
            extraTopRows = extraTopRows,
            waitLockTimeoutMs = 2L
        )
        if (!snapshotAcquired && redrawPending.compareAndSet(false, true)) {
            postInvalidateOnAnimation()
        }
        val visibleLines = snapshotState.rows
        val scrollbackSize = snapshotState.scrollbackSize
        val actualExtraTop = (snapshotState.activeRowCount - snapshotState.rowCount).coerceAtLeast(0)
        val renderTopOffsetPx = effectiveSubLinePx - actualExtraTop * charHeightPx

        val fontMetrics = textPaint.fontMetrics
        val textVerticalOffset = -fontMetrics.ascent + (charHeightPx - (fontMetrics.descent - fontMetrics.ascent)) / 2f

        val normStartLine: Int
        val normStartCol: Int
        val normEndLine: Int
        val normEndCol: Int
        if (selectionStartLine < selectionEndLine || (selectionStartLine == selectionEndLine && selectionStartCol <= selectionEndCol)) {
            normStartLine = selectionStartLine
            normStartCol = selectionStartCol
            normEndLine = selectionEndLine
            normEndCol = selectionEndCol
        } else {
            normStartLine = selectionEndLine
            normStartCol = selectionEndCol
            normEndLine = selectionStartLine
            normEndCol = selectionStartCol
        }

        var renderedStartHandle = false
        var renderedEndHandle = false
        val selectionVisuals = activeSelectionVisuals
        val selectionEdgeThicknessPx = (resources.displayMetrics.density * 1.15f).coerceAtLeast(1.5f)

        val matchesSnapshot = searchMatches
        val hasMatches = matchesSnapshot.isNotEmpty()
        var nextMatchCursor = if (hasMatches && snapshotState.activeRowCount > 0) {
            val startGlobal = snapshotState.startGlobalIndex
            var lo = 0
            var hi = matchesSnapshot.size
            while (lo < hi) {
                val mid = (lo + hi) ushr 1
                if (matchesSnapshot[mid].lineIndex < startGlobal) lo = mid + 1 else hi = mid
            }
            lo
        } else {
            0
        }

        for (y in 0 until snapshotState.activeRowCount) {
            if (y >= visibleLines.size) break
            val line = visibleLines[y]
            val colCount = line.columnCount
            val posY = y * charHeightPx + renderTopOffsetPx
            val baseline = posY + textVerticalOffset
            val currentGlobalLine = snapshotState.startGlobalIndex + y

            val sourceId = if (y < snapshotState.sourceLineIds.size) snapshotState.sourceLineIds[y] else -1L
            val highlightEntry = if (sourceId >= 0) getOrComputeLineHighlight(sourceId, line) else null
            val fgOv = highlightEntry?.fgOverride
            val bgOv = highlightEntry?.bgOverride
            val boldOv = highlightEntry?.boldOverride
            val ulOv = highlightEntry?.underlineOverride

            // 阶段 1A：合并同行连续相同背景色并批绘制 drawRect（单次读取 styleBits + LUT 加速）
            var bgRunColor = 0
            var bgRunStartX = 0f
            var bgRunEndX = 0f
            for (x in 0 until colCount) {
                val posX = x * charWidthPx
                val styleBits = line.getStyleBits(x)
                val cellWidth = styleBits and TerminalLine.STYLE_WIDTH_MASK
                val cellW = if (cellWidth == 2) charWidthPx * 2f else charWidthPx

                val ovBg = if (bgOv != null && x < bgOv.size) bgOv[x] else 0
                val effectiveBg = if ((styleBits and TerminalLine.STYLE_INVERSE) != 0) {
                    val ovFg = if (fgOv != null && x < fgOv.size) fgOv[x] else 0
                    if (ovFg != 0) ovFg else resolveCellColor(line.getFgColor(x), isForeground = true)
                } else {
                    if (ovBg != 0) ovBg else resolveCellColor(line.getBgColor(x), isForeground = false)
                }
                if (effectiveBg != 0) {
                    if (bgRunColor == effectiveBg && kotlin.math.abs(posX - bgRunEndX) <= 0.5f) {
                        bgRunEndX = posX + cellW
                    } else {
                        if (bgRunColor != 0) {
                            bgPaint.color = bgRunColor
                            canvas.drawRect(bgRunStartX, posY, bgRunEndX, posY + charHeightPx, bgPaint)
                        }
                        bgRunColor = effectiveBg
                        bgRunStartX = posX
                        bgRunEndX = posX + cellW
                    }
                } else if (bgRunColor != 0) {
                    bgPaint.color = bgRunColor
                    canvas.drawRect(bgRunStartX, posY, bgRunEndX, posY + charHeightPx, bgPaint)
                    bgRunColor = 0
                }
            }
            if (bgRunColor != 0) {
                bgPaint.color = bgRunColor
                canvas.drawRect(bgRunStartX, posY, bgRunEndX, posY + charHeightPx, bgPaint)
            }

            // 阶段 1B：按行有序游标 O(1) 绘制该行命中的搜索高亮区间
            if (hasMatches) {
                while (nextMatchCursor < matchesSnapshot.size && matchesSnapshot[nextMatchCursor].lineIndex < currentGlobalLine) {
                    nextMatchCursor++
                }
                var mIdx = nextMatchCursor
                while (mIdx < matchesSnapshot.size && matchesSnapshot[mIdx].lineIndex == currentGlobalLine) {
                    val match = matchesSnapshot[mIdx]
                    val startCol = match.startCol.coerceIn(0, colCount)
                    val endCol = match.endCol.coerceIn(startCol, colCount)
                    if (endCol > startCol) {
                        val paint = if (mIdx == currentSearchMatchIndex) activeSearchMatchPaint else searchMatchPaint
                        canvas.drawRect(
                            startCol * charWidthPx,
                            posY,
                            endCol * charWidthPx,
                            posY + charHeightPx,
                            paint
                        )
                    }
                    mIdx++
                }
                nextMatchCursor = mIdx
            }

            // 阶段 1C：划选选区高亮与拖拽手柄定位（仅当选区激活且落在当前行区间内执行）
            if (isSelectionActive && currentGlobalLine in normStartLine..normEndLine) {
                for (x in 0 until colCount) {
                    val isSelected = isCellInSelection(
                        globalLine = currentGlobalLine,
                        col = x,
                        startLine = normStartLine,
                        startCol = normStartCol,
                        endLine = normEndLine,
                        endCol = normEndCol
                    )
                    val posX = x * charWidthPx
                    val cellW = if (line.getWidth(x) == 2) charWidthPx * 2f else charWidthPx
                    if (isSelected) {
                        canvas.drawRect(posX, posY, posX + cellW, posY + charHeightPx, selectionHighlightPaint)
                        if (!isCellInSelection(currentGlobalLine - 1, x, normStartLine, normStartCol, normEndLine, normEndCol)) {
                            canvas.drawRect(posX, posY, posX + cellW, posY + selectionEdgeThicknessPx, selectionEdgePaint)
                        }
                        if (!isCellInSelection(currentGlobalLine + 1, x, normStartLine, normStartCol, normEndLine, normEndCol)) {
                            canvas.drawRect(posX, posY + charHeightPx - selectionEdgeThicknessPx, posX + cellW, posY + charHeightPx, selectionEdgePaint)
                        }
                    }
                    if (currentGlobalLine == normStartLine && x == normStartCol) {
                        startHandleX = posX
                        startHandleY = posY
                        renderedStartHandle = true
                    }
                    if (currentGlobalLine == normEndLine && x == normEndCol) {
                        endHandleX = posX + cellW
                        endHandleY = posY + charHeightPx
                        renderedEndHandle = true
                    }
                }
            }

            // 阶段 2：Run 合并文本绘制（直接读取原始数组，零 TerminalCell 对象分配）
            ensureRunCharCapacity(colCount)

            var runLen = 0
            var runStartX = 0f
            var currentRunFg = 0
            var currentRunBold = false
            var currentRunItalic = false
            var currentRunUnderline = false
            var currentRunStrike = false

            fun flushTextRun() {
                if (runLen > 0) {
                    textPaint.color = currentRunFg
                    textPaint.isFakeBoldText = currentRunBold
                    textPaint.textSkewX = if (currentRunItalic) -0.22f else 0f
                    textPaint.isUnderlineText = currentRunUnderline
                    textPaint.isStrikeThruText = currentRunStrike
                    canvas.drawText(runCharBuffer, 0, runLen, runStartX, baseline, textPaint)
                    runLen = 0
                }
            }

            val rowInSelection = isSelectionActive && currentGlobalLine in normStartLine..normEndLine
            val maxScanCol = line.getTrimmedLength().coerceAtMost(colCount)
            var col = 0
            while (col < maxScanCol) {
                val styleBits = line.getStyleBits(col)
                val cellWidth = styleBits and TerminalLine.STYLE_WIDTH_MASK
                val cellChar = line.getChar(col)
                val cellSurrogate = line.getSurrogate(col)
                val isCellInverse = (styleBits and TerminalLine.STYLE_INVERSE) != 0
                val isCellSelected = rowInSelection &&
                    isCellInSelection(currentGlobalLine, col, normStartLine, normStartCol, normEndLine, normEndCol)
                val ovFg = if (fgOv != null && col < fgOv.size) fgOv[col] else 0
                val rawFg = if (ovFg != 0) ovFg else resolveCellColor(line.getFgColor(col), isForeground = true)
                val rawBg = if (isCellInverse || isCellSelected) {
                    val ovBg = if (bgOv != null && col < bgOv.size) bgOv[col] else 0
                    if (ovBg != 0) ovBg else resolveCellColor(line.getBgColor(col), isForeground = false)
                } else {
                    0
                }
                var effectiveFg = if (isCellInverse) {
                    if (rawBg != 0) rawBg else scheme.backgroundArgb
                } else {
                    rawFg
                }
                if ((styleBits and TerminalLine.STYLE_DIM) != 0) {
                    effectiveFg = (effectiveFg and 0x00FF_FFFF) or 0xAA00_0000.toInt()
                }
                if (isCellSelected) {
                    val cellUnderlyingBg = if (isCellInverse) rawFg else rawBg
                    val compositeSelBg = if (selectionVisuals.isInverse || cellUnderlyingBg == 0) {
                        selectionVisuals.compositeBgArgb
                    } else {
                        TerminalColorSchemes.blendArgbOver(cellUnderlyingBg, selectionVisuals.fillArgb)
                    }
                    effectiveFg = TerminalColorSchemes.pickContrastingForegroundArgb(
                        originalFgArgb = effectiveFg,
                        compositeBgArgb = compositeSelBg,
                        themeBackgroundArgb = scheme.backgroundArgb,
                        isInverse = selectionVisuals.isInverse
                    )
                }
                val effectiveBold = (boldOv != null && col < boldOv.size && boldOv[col]) ||
                    (styleBits and TerminalLine.STYLE_BOLD) != 0
                val effectiveUnderline = (ulOv != null && col < ulOv.size && ulOv[col]) ||
                    (styleBits and TerminalLine.STYLE_UNDERLINE) != 0
                val effectiveItalic = (styleBits and TerminalLine.STYLE_ITALIC) != 0
                val effectiveStrike = (styleBits and TerminalLine.STYLE_STRIKETHROUGH) != 0

                if (cellWidth == 1 && cellChar != ' ' && cellChar != '\u0000' && cellSurrogate == '\u0000') {
                    if (runLen > 0 && (
                            effectiveFg != currentRunFg ||
                                effectiveBold != currentRunBold ||
                                effectiveItalic != currentRunItalic ||
                                effectiveUnderline != currentRunUnderline ||
                                effectiveStrike != currentRunStrike ||
                                runLen >= runCharBuffer.size
                            )
                    ) {
                        flushTextRun()
                    }
                    if (runLen == 0) {
                        runStartX = col * charWidthPx
                        currentRunFg = effectiveFg
                        currentRunBold = effectiveBold
                        currentRunItalic = effectiveItalic
                        currentRunUnderline = effectiveUnderline
                        currentRunStrike = effectiveStrike
                    }
                    runCharBuffer[runLen++] = cellChar
                } else {
                    flushTextRun()
                    if (cellWidth != 0 && cellChar != ' ' && cellChar != '\u0000') {
                        textPaint.color = effectiveFg
                        textPaint.isFakeBoldText = effectiveBold
                        textPaint.textSkewX = if (effectiveItalic) -0.22f else 0f
                        textPaint.isUnderlineText = effectiveUnderline
                        textPaint.isStrikeThruText = effectiveStrike
                        if (cellSurrogate != '\u0000') {
                            runCharBuffer[0] = cellChar
                            runCharBuffer[1] = cellSurrogate
                            canvas.drawText(runCharBuffer, 0, 2, col * charWidthPx, baseline, textPaint)
                        } else {
                            runCharBuffer[0] = cellChar
                            canvas.drawText(runCharBuffer, 0, 1, col * charWidthPx, baseline, textPaint)
                        }
                    }
                }
                col++
            }
            flushTextRun()
        }

        // 重置 Paint 倾斜/删除线状态
        textPaint.textSkewX = 0f
        textPaint.isStrikeThruText = false
        textPaint.isFakeBoldText = false
        textPaint.isUnderlineText = false

        if (isSelectionActive) {
            val handleRadius = 8f * resources.displayMetrics.density
            val handlePinWidth = 2.5f * resources.displayMetrics.density
            if (renderedStartHandle) {
                canvas.drawRect(startHandleX - handlePinWidth / 2f, startHandleY, startHandleX + handlePinWidth / 2f, startHandleY + charHeightPx, handlePaint)
                canvas.drawCircle(startHandleX, startHandleY, handleRadius, handlePaint)
                canvas.drawCircle(startHandleX, startHandleY, handleRadius * 0.4f, handleInnerPaint)
            }
            if (renderedEndHandle) {
                canvas.drawRect(endHandleX - handlePinWidth / 2f, endHandleY - charHeightPx, endHandleX + handlePinWidth / 2f, endHandleY, handlePaint)
                canvas.drawCircle(endHandleX, endHandleY, handleRadius, handlePaint)
                canvas.drawCircle(endHandleX, endHandleY, handleRadius * 0.4f, handleInnerPaint)
            }
        }

        if (effectiveScrollOffset == 0 && !isSelectionActive && snapshotState.cursorVisible) {
            val cX = snapshotState.cursorX
            val cY = snapshotState.cursorY
            val cursorLeft = cX * charWidthPx
            val cursorTop = cY * charHeightPx + effectiveSubLinePx
            val cursorSnapshotRow = actualExtraTop + cY

            if (!cursorBlinkingEnabled || isCursorVisible) {
                val isWideCursor = cursorSnapshotRow in visibleLines.indices &&
                    cX in 0 until visibleLines[cursorSnapshotRow].columnCount &&
                    visibleLines[cursorSnapshotRow].getWidth(cX) == 2
                val cursorWidth = if (isWideCursor) charWidthPx * 2f else charWidthPx

                canvas.drawRect(
                    cursorLeft,
                    cursorTop,
                    cursorLeft + cursorWidth,
                    cursorTop + charHeightPx,
                    cursorPaint
                )
            }

            // Render local IME composing preview or Mosh echo prediction at cursor without waiting for round-trip
            val composing = composingOverlayText
            if (composing.isNotEmpty() && charWidthPx > 0f && cursorSnapshotRow in visibleLines.indices) {
                drawCursorOverlayText(
                    canvas = canvas,
                    text = composing,
                    startCol = cX,
                    cursorTop = cursorTop,
                    textVerticalOffset = textVerticalOffset,
                    fgColor = activeColorScheme.accentArgb,
                    alpha = 240,
                    bgColor = scheme.backgroundArgb
                )
            } else {
                val overlay = predictedEchoOverlay
                if (overlay.isNotEmpty() && charWidthPx > 0f && cursorSnapshotRow in visibleLines.indices) {
                    drawCursorOverlayText(
                        canvas = canvas,
                        text = overlay,
                        startCol = (cX + 1).coerceAtMost(buffer.columns),
                        cursorTop = cursorTop,
                        textVerticalOffset = textVerticalOffset,
                        fgColor = scheme.foregroundArgb,
                        alpha = 155,
                        bgColor = 0
                    )
                }
            }
        }

        if (scrollbackSize > 0 && (scrollbarAlpha > 0.01f || isDraggingScrollbar)) {
            val totalLines = scrollbackSize + snapshotState.rowCount
            val viewHeight = height.toFloat()
            val maxScrollPx = scrollbackSize * charHeightPx
            if (viewHeight > 0f && totalLines > 0 && maxScrollPx > 0f) {
                val density = resources.displayMetrics.density
                val geom = TerminalScrollMath.computeScrollbarGeometry(
                    scrollOffsetPx = scrollOffsetPx,
                    maxScrollPx = maxScrollPx,
                    visibleRows = snapshotState.rowCount,
                    totalLines = totalLines,
                    viewHeight = viewHeight,
                    minThumbHeightPx = 32f * density
                )
                val scrollbarW = if (isDraggingScrollbar) 7.5f * density else 3.5f * density
                val scrollbarR = width.toFloat() - 3f * density
                val scrollbarL = scrollbarR - scrollbarW
                val radius = scrollbarW / 2f
                scrollbarPaint.color = if (isDraggingScrollbar) {
                    (activeColorScheme.accentArgb and 0x00FF_FFFF) or (0xDC shl 24)
                } else {
                    val alphaByte = (0x75 * scrollbarAlpha.coerceIn(0f, 1f)).toInt().coerceIn(0, 255)
                    (activeColorScheme.foregroundArgb and 0x00FF_FFFF) or (alphaByte shl 24)
                }
                canvas.drawRoundRect(scrollbarL, geom.thumbTop, scrollbarR, geom.thumbTop + geom.thumbHeight, radius, radius, scrollbarPaint)
            }
        }
    }

    override fun performClick(): Boolean {
        return super.performClick()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        boostFrameRateForInteraction()
        scaleGestureDetector.onTouchEvent(event)
        if (scaleGestureDetector.isInProgress) {
            return true
        }

        if (isSelectionActive) {
            val touchRadius = 36f * resources.displayMetrics.density
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    val distStart = hypot(event.x - startHandleX, event.y - startHandleY)
                    val distEnd = hypot(event.x - endHandleX, event.y - endHandleY)
                    if (distStart <= touchRadius && distStart <= distEnd) {
                        activeDragHandle = DragHandle.START
                        parent?.requestDisallowInterceptTouchEvent(true)
                        return true
                    } else if (distEnd <= touchRadius) {
                        activeDragHandle = DragHandle.END
                        parent?.requestDisallowInterceptTouchEvent(true)
                        return true
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    if (activeDragHandle != DragHandle.NONE && charWidthPx > 0f && charHeightPx > 0f) {
                        lastDragX = event.x
                        lastDragY = event.y
                        val density = resources.displayMetrics.density
                        val edgeThreshold = 60f * density
                        when {
                            event.y < edgeThreshold -> startEdgeScroll(1)
                            event.y > height - edgeThreshold -> startEdgeScroll(-1)
                            else -> stopEdgeScroll()
                        }
                        updateSelectionCoordinates(event.x, event.y)
                        postInvalidateOnAnimation()
                        notifySelectionChanged()
                        return true
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (activeDragHandle != DragHandle.NONE) {
                        activeDragHandle = DragHandle.NONE
                        stopEdgeScroll()
                        parent?.requestDisallowInterceptTouchEvent(false)
                        return true
                    }
                }
            }
        }

        if (handleScrollbarTouchEvent(event)) {
            return true
        }

        singleTapTriggered = false
        gestureDetector.onTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_UP && singleTapTriggered) {
            performClick()
        }
        return true
    }

    private fun handleScrollbarTouchEvent(event: MotionEvent): Boolean {
        if (isSelectionActive || buffer.isAlternateBufferActive || charHeightPx <= 0f || height <= 0) {
            if (isDraggingScrollbar) {
                isDraggingScrollbar = false
                scrollbarDragMoved = false
                parent?.requestDisallowInterceptTouchEvent(false)
                scheduleScrollbarFade()
            }
            return false
        }
        val scrollbackSize = buffer.getScrollbackSize()
        if (scrollbackSize <= 0) return false

        val density = resources.displayMetrics.density
        val viewHeight = height.toFloat()
        val maxScrollPx = scrollbackSize * charHeightPx
        val totalLines = scrollbackSize + buffer.rows
        val geom = TerminalScrollMath.computeScrollbarGeometry(
            scrollOffsetPx = scrollOffsetPx,
            maxScrollPx = maxScrollPx,
            visibleRows = buffer.rows,
            totalLines = totalLines,
            viewHeight = viewHeight,
            minThumbHeightPx = 32f * density
        )

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val edgeZonePx = 28f * density
                val thumbHitPadPx = 24f * density
                val nearThumb = event.y in (geom.thumbTop - thumbHitPadPx)..(geom.thumbTop + geom.thumbHeight + thumbHitPadPx)
                if (event.x >= width - edgeZonePx && (nearThumb || scrollbarAlpha > 0.05f)) {
                    isDraggingScrollbar = true
                    scrollbarDragMoved = false
                    scrollbarDownY = event.y
                    scroller.forceFinished(true)
                    residualFlingVelocity = 0f
                    parent?.requestDisallowInterceptTouchEvent(true)
                    showScrollbar()
                    return true
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (isDraggingScrollbar) {
                    if (!scrollbarDragMoved && abs(event.y - scrollbarDownY) > touchSlopPx * 0.5f) {
                        scrollbarDragMoved = true
                    }
                    if (scrollbarDragMoved) {
                        val targetPx = TerminalScrollMath.thumbYToScrollOffsetPx(
                            touchY = event.y,
                            viewHeight = viewHeight,
                            thumbHeight = geom.thumbHeight,
                            maxScrollPx = maxScrollPx
                        )
                        setScrollPositionPx(targetPx)
                    }
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (isDraggingScrollbar) {
                    val wasMoved = scrollbarDragMoved
                    isDraggingScrollbar = false
                    scrollbarDragMoved = false
                    parent?.requestDisallowInterceptTouchEvent(false)
                    scheduleScrollbarFade()
                    if (!wasMoved && event.actionMasked == MotionEvent.ACTION_UP) {
                        showSoftKeyboard()
                        performClick()
                    }
                    return true
                }
            }
        }
        return false
    }

    private fun screenPointToBufferCell(x: Float, y: Float): Pair<Int, Int> {
        val col = (x / charWidthPx).toInt().coerceIn(0, (buffer.columns - 1).coerceAtLeast(0))
        val scrollbackSize = buffer.getScrollbackSize()
        val totalLines = buffer.getTotalLineCount()
        val isAlt = buffer.isAlternateBufferActive
        val baseStart = if (isAlt) scrollbackSize else (scrollbackSize - scrollOffset)
        val effectiveSubLine = if (isAlt) 0f else subLineOffsetPx
        val rowFromBase = floor(((y - effectiveSubLine) / charHeightPx).toDouble()).toInt()
        val globalLine = if (isAlt) {
            (scrollbackSize + rowFromBase.coerceIn(0, (buffer.rows - 1).coerceAtLeast(0)))
                .coerceIn(0, (totalLines - 1).coerceAtLeast(0))
        } else {
            (baseStart + rowFromBase).coerceIn(0, (totalLines - 1).coerceAtLeast(0))
        }
        return Pair(globalLine, col)
    }

    private fun updateSelectionCoordinates(x: Float, y: Float) {
        if (charWidthPx <= 0f || charHeightPx <= 0f) return
        val (globalLine, col) = screenPointToBufferCell(x, y)

        if (activeDragHandle == DragHandle.START) {
            selectionStartLine = globalLine
            selectionStartCol = col
        } else if (activeDragHandle == DragHandle.END) {
            selectionEndLine = globalLine
            selectionEndCol = col
        }
    }

    private fun notifySelectionChanged() {
        val text = getSelectedText()
        onSelectionChanged?.invoke(text, PointF(startHandleX, startHandleY), PointF(endHandleX, endHandleY), isSelectionActive)
    }

    fun selectAll() {
        val totalLines = buffer.getTotalLineCount()
        if (totalLines <= 0) return
        selectionStartLine = 0
        selectionStartCol = 0
        selectionEndLine = totalLines - 1
        selectionEndCol = buffer.columns - 1
        isSelectionActive = true
        postInvalidateOnAnimation()
        notifySelectionChanged()
    }

    fun clearSelection() {
        isSelectionActive = false
        activeDragHandle = DragHandle.NONE
        stopEdgeScroll()
        postInvalidateOnAnimation()
        notifySelectionChanged()
    }

    fun getSelectedText(): String {
        if (!isSelectionActive) return ""
        return buffer.getSelectedText(selectionStartLine, selectionStartCol, selectionEndLine, selectionEndCol)
    }

    fun copySelectedText(): String {
        val text = getSelectedText()
        clearSelection()
        return text
    }

    fun copyAllText(): String = buffer.getAllText()

    fun pasteText(text: String) {
        if (text.isEmpty()) return
        val sanitized = TerminalInputHandler.sanitizeClipboardPasteText(text)
        if (sanitized.isEmpty()) return
        scrollToBottom()
        val payload = if (buffer.bracketedPasteEnabled) {
            "\u001B[200~${sanitized}\u001B[201~"
        } else {
            sanitized
        }
        transport?.write(payload)
    }

    private fun drawCursorOverlayText(
        canvas: Canvas,
        text: String,
        startCol: Int,
        cursorTop: Float,
        textVerticalOffset: Float,
        fgColor: Int,
        alpha: Int,
        bgColor: Int
    ) {
        if (text.isEmpty() || startCol >= buffer.columns) return
        val cursorBaseline = cursorTop + textVerticalOffset
        val savedAlpha = textPaint.alpha
        val savedColor = textPaint.color
        val savedUnderline = textPaint.isUnderlineText

        var col = startCol
        var i = 0
        while (i < text.length && col < buffer.columns) {
            val cp = Character.codePointAt(text, i)
            val charCount = Character.charCount(cp)
            val cellWidthCols = UnicodeWidth.getCharWidth(cp).coerceAtLeast(1)
            if (col + cellWidthCols > buffer.columns) break

            val left = col * charWidthPx
            if (bgColor != 0) {
                bgPaint.color = bgColor
                canvas.drawRect(left, cursorTop, left + cellWidthCols * charWidthPx, cursorTop + charHeightPx, bgPaint)
            }
            for (k in 0 until charCount) {
                runCharBuffer[k] = text[i + k]
            }
            textPaint.color = fgColor
            textPaint.alpha = alpha
            textPaint.isUnderlineText = true
            canvas.drawText(runCharBuffer, 0, charCount, left, cursorBaseline, textPaint)

            col += cellWidthCols
            i += charCount
        }

        textPaint.alpha = savedAlpha
        textPaint.color = savedColor
        textPaint.isUnderlineText = savedUnderline
    }

    private fun buildArrowSequence(keyCode: Int): String? {
        val prefix = if (buffer.applicationCursorKeys) "\u001BO" else "\u001B["
        val suffix = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> "A"
            KeyEvent.KEYCODE_DPAD_DOWN -> "B"
            KeyEvent.KEYCODE_DPAD_RIGHT -> "C"
            KeyEvent.KEYCODE_DPAD_LEFT -> "D"
            else -> return null
        }
        return "$prefix$suffix"
    }

    override fun onCheckIsTextEditor(): Boolean = true

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.initialSelStart = 0
        outAttrs.initialSelEnd = 0
        val baseImeOptions = EditorInfo.IME_ACTION_NONE or
            EditorInfo.IME_FLAG_NO_FULLSCREEN or
            EditorInfo.IME_FLAG_NO_EXTRACT_UI
        if (forceAsciiInput) {
            // 参考 Termux 默认配置：EN 模式使用 TYPE_NULL 彻底关闭输入法词语联想与候选词缓冲，
            // 同时不伪装成密码字段，保留 Gboard 工具栏剪贴板图标粘贴能力。
            outAttrs.inputType = InputType.TYPE_NULL
            outAttrs.imeOptions = baseImeOptions or EditorInfo.IME_FLAG_FORCE_ASCII
        } else {
            // 中/EN 模式切回标准文本编辑器标记以支持中文拼音选词缓冲。
            outAttrs.inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            outAttrs.imeOptions = baseImeOptions
        }
        EditorInfoCompat.setContentMimeTypes(outAttrs, arrayOf("text/plain"))

        // Always pass fullEditor=true so BaseInputConnection stays out of mFallbackMode (which would
        // synthesize KeyEvents inside super.commitText() and double-dispatch characters).
        return TerminalBaseInputConnection().also {
            activeInputConnection = it
            composingOverlayText = ""
        }
    }

    private inner class TerminalBaseInputConnection :
        BaseInputConnection(this@TerminalView, true) {

        private fun syncImmSelectionReset() {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.updateSelection(this@TerminalView, 0, 0, -1, -1)
        }

        private fun currentComposingSpanText(): String {
            val ed = editable ?: return ""
            val start = getComposingSpanStart(ed)
            val end = getComposingSpanEnd(ed)
            return when {
                start >= 0 && end > start && end <= ed.length -> ed.subSequence(start, end).toString()
                ed.isNotEmpty() -> ed.toString()
                else -> ""
            }
        }

        private fun hasComposingSpan(): Boolean {
            val ed = editable ?: return false
            val start = getComposingSpanStart(ed)
            val end = getComposingSpanEnd(ed)
            return (start >= 0 && end > start) || ed.isNotEmpty()
        }

        private fun refreshComposingOverlay() {
            composingOverlayText = currentComposingSpanText()
        }

        private fun clearEditableAndOverlay(notifyImm: Boolean = true) {
            val ed = editable
            if (ed != null && (ed.isNotEmpty() || getComposingSpanStart(ed) >= 0)) {
                ed.clear()
                removeComposingSpans(ed)
                if (notifyImm) {
                    syncImmSelectionReset()
                }
            }
            composingOverlayText = ""
        }

        fun flushPendingComposing() {
            val pending = currentComposingSpanText()
            clearEditableAndOverlay(notifyImm = true)
            if (pending.isNotEmpty()) {
                inputHandler.sendWithModifiers(pending)
            }
        }

        override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean {
            return when (inputHandler.handleSetComposingText(text)) {
                TerminalInputHandler.ActionResult.Handled -> {
                    clearEditableAndOverlay(notifyImm = true)
                    true
                }
                TerminalInputHandler.ActionResult.DelegateToEditable -> {
                    val res = super.setComposingText(text, newCursorPosition)
                    refreshComposingOverlay()
                    res
                }
                TerminalInputHandler.ActionResult.Ignored -> false
            }
        }

        override fun setComposingRegion(start: Int, end: Int): Boolean {
            val res = super.setComposingRegion(start, end)
            refreshComposingOverlay()
            return res
        }

        override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
            val hadEditable = hasComposingSpan() || composingOverlayText.isNotEmpty()
            clearEditableAndOverlay(notifyImm = hadEditable)
            if (TerminalInputHandler.shouldTreatCommitAsPaste(text)) {
                pasteText(text.toString())
            } else {
                inputHandler.handleCommitText(text)
            }
            return true
        }

        override fun performContextMenuAction(id: Int): Boolean {
            if (id == android.R.id.paste || id == android.R.id.pasteAsPlainText) {
                flushPendingComposing()
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    ?: return false
                val clip = clipboard.primaryClip
                    ?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)
                    ?.coerceToText(context)
                    ?.toString()
                if (!clip.isNullOrEmpty()) {
                    pasteText(clip)
                }
                return true
            }
            return super.performContextMenuAction(id)
        }

        override fun commitContent(
            inputContentInfo: InputContentInfo,
            flags: Int,
            opts: Bundle?
        ): Boolean {
            if (!inputContentInfo.description.hasMimeType("text/plain")) {
                return false
            }
            val needPermission = (flags and InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION) != 0
            if (needPermission) {
                try {
                    inputContentInfo.requestPermission()
                } catch (_: Exception) {
                    return false
                }
            }
            return try {
                val maxBytes = 1024 * 1024
                val text = context.contentResolver.openInputStream(inputContentInfo.contentUri)?.use { stream ->
                    val buf = ByteArray(4096)
                    val out = java.io.ByteArrayOutputStream()
                    while (out.size() < maxBytes) {
                        val read = stream.read(buf, 0, minOf(buf.size, maxBytes - out.size()))
                        if (read <= 0) break
                        out.write(buf, 0, read)
                    }
                    out.toString(Charsets.UTF_8.name())
                }
                if (!text.isNullOrEmpty()) {
                    flushPendingComposing()
                    pasteText(text)
                    true
                } else {
                    false
                }
            } catch (_: Exception) {
                false
            } finally {
                if (needPermission) {
                    runCatching { inputContentInfo.releasePermission() }
                }
            }
        }

        override fun finishComposingText(): Boolean {
            val pending = currentComposingSpanText()
            val hadEditable = hasComposingSpan() || composingOverlayText.isNotEmpty()
            clearEditableAndOverlay(notifyImm = hadEditable)
            if (pending.isNotEmpty()) {
                inputHandler.sendWithModifiers(pending)
            }
            return true
        }

        override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
            val hasComposing = hasComposingSpan()
            return when (inputHandler.handleDeleteSurroundingText(beforeLength, hasComposing)) {
                TerminalInputHandler.ActionResult.DelegateToEditable -> {
                    val res = super.deleteSurroundingText(beforeLength, afterLength)
                    refreshComposingOverlay()
                    res
                }
                TerminalInputHandler.ActionResult.Handled -> true
                TerminalInputHandler.ActionResult.Ignored -> true
            }
        }

        override fun sendKeyEvent(event: KeyEvent?): Boolean {
            if (event != null && event.action == KeyEvent.ACTION_DOWN) {
                if (event.keyCode == KeyEvent.KEYCODE_DEL && hasComposingSpan()) {
                    val ed = editable
                    if (ed != null && ed.isNotEmpty()) {
                        val len = ed.length
                        val cpBefore = Character.codePointBefore(ed, len)
                        ed.delete(len - Character.charCount(cpBefore), len)
                        refreshComposingOverlay()
                        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                        val newLen = ed.length
                        imm?.updateSelection(this@TerminalView, newLen, newLen, 0, newLen)
                        return true
                    }
                }
                if (handleTerminalKeyDown(event.keyCode, event)) {
                    return true
                }
            }
            return super.sendKeyEvent(event)
        }

        override fun performEditorAction(editorAction: Int): Boolean {
            flushPendingComposing()
            inputHandler.sendWithModifiers("\r")
            return true
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (event != null && event.action == KeyEvent.ACTION_DOWN) {
            if (handleTerminalKeyDown(keyCode, event)) {
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun handleTerminalKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val hasComposing = composingOverlayText.isNotEmpty()
        val result = inputHandler.handleKeyDown(
            keyCode = keyCode,
            unicodeChar = event.unicodeChar,
            isCtrlPressed = event.isCtrlPressed,
            hasComposing = hasComposing,
            flushComposing = { activeInputConnection?.flushPendingComposing() }
        )
        return result == TerminalInputHandler.ActionResult.Handled
    }

    fun showSoftKeyboard() {
        onRequestComposeClearFocus?.invoke()
        requestFocus()
        post {
            requestFocus()
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
            windowInsetsController?.show(android.view.WindowInsets.Type.ime())
        }
    }

    fun hideSoftKeyboard() {
        windowInsetsController?.hide(android.view.WindowInsets.Type.ime())
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(windowToken, 0)
    }

    fun isSoftKeyboardVisible(): Boolean {
        return rootWindowInsets?.isVisible(android.view.WindowInsets.Type.ime()) == true
    }

    fun toggleSoftKeyboard() {
        if (isSoftKeyboardVisible()) {
            hideSoftKeyboard()
        } else {
            showSoftKeyboard()
        }
    }
}
