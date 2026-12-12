package com.muteify.app.feature.common

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.muteify.app.core.design.Corners
import com.muteify.app.core.design.MuteifyColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Long-press-and-drag reordering for rows of a LazyColumn (playlist tracks, the play queue).
 * Each row's LazyColumn key must be [keyOf] of its item. While dragging, rows are
 * reordered in memory only; on release [onMove] gets the start and end index once, and the
 * new order stays on screen until the database sends it back.
 */
@Stable
class ReorderState<T> internal constructor(
    private val listState: LazyListState,
    private val scope: CoroutineScope,
    private val keyOf: (T) -> Any,
) {
    internal var source: List<T> = emptyList()
    internal var onMove: (Int, Int) -> Unit = { _, _ -> }
    internal var haptic: () -> Unit = {}

    private var dragging by mutableStateOf<List<T>?>(null)
    /** Order shown after a drop, until the stored order arrives. */
    internal var committed by mutableStateOf<List<T>?>(null)
    private var draggedKey by mutableStateOf<Any?>(null)
    private var offset by mutableFloatStateOf(0f)
    private var fromIndex = -1
    /** Row being held: its tap, which the row's click still reports on release, is not a tap. */
    private var heldKey: Any? = null

    /** True when the click on [key] ends a hold (a drag or the long press), not a tap. */
    fun wasHeld(key: Any): Boolean = heldKey == key

    /** Rows in the order to draw them. */
    val shown: List<T> get() = dragging ?: committed ?: source

    /**
     * Gesture and drag visuals for the row with [key] (its item's [keyOf]). A long press
     * released without moving is not a drag: it calls [onLongPress] instead.
     */
    fun itemModifier(scope: LazyItemScope, key: Any, onLongPress: () -> Unit = {}): Modifier {
        val isDragged = draggedKey == key
        // The gesture comes first and the chain keeps the same shape whether dragged or not,
        // so the running gesture is never recreated and its deltas are not affected by the
        // translation applied after it.
        return Modifier
            .pointerInput(key) {
                var travel = 0f
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        travel = 0f
                        heldKey = key
                        start(key)
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        travel += kotlin.math.abs(amount.y)
                        drag(amount.y)
                    },
                    // The row's click takes the release, so a hold that ends in place
                    // arrives here as a cancel more often than as an end.
                    onDragEnd = { release(travel < viewConfiguration.touchSlop, onLongPress) },
                    onDragCancel = { release(travel < viewConfiguration.touchSlop, onLongPress) },
                )
            }
            .then(
                with(scope) {
                    if (isDragged) Modifier.animateItem(null, null, null) else Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)
                },
            )
            .zIndex(if (isDragged) 1f else 0f)
            .graphicsLayer { translationY = if (isDragged) offset else 0f }
            .shadow(if (isDragged) 12.dp else 0.dp, RowShape)
            .background(if (isDragged) MuteifyColors.SurfaceHigh else Color.Transparent, RowShape)
    }

    private fun release(inPlace: Boolean, onLongPress: () -> Unit) {
        finish()
        heldKey = null
        if (inPlace) onLongPress()
    }

    private fun start(key: Any) {
        val current = shown
        fromIndex = current.indexOfFirst { keyOf(it) == key }
        if (fromIndex < 0) return
        dragging = current
        draggedKey = key
        offset = 0f
        haptic()
    }

    private fun drag(dy: Float) {
        val key = draggedKey ?: return
        val order = dragging ?: return
        offset += dy
        val items = listState.layoutInfo.visibleItemsInfo
        val me = items.firstOrNull { it.key == key } ?: return
        val index = order.indexOfFirst { keyOf(it) == key }
        if (offset > 0 && index < order.lastIndex) {
            val next = items.firstOrNull { it.key == keyOf(order[index + 1]) }
            if (next != null && offset > next.size / 2f) {
                dragging = order.swapped(index, index + 1)
                // The row's slot moved down by the neighbour's height plus the gap.
                offset -= (next.offset + next.size) - (me.offset + me.size)
            }
        } else if (offset < 0 && index > 0) {
            val previous = items.firstOrNull { it.key == keyOf(order[index - 1]) }
            if (previous != null && -offset > previous.size / 2f) {
                dragging = order.swapped(index, index - 1)
                offset += me.offset - previous.offset
            }
        }
        autoScroll(me.offset + offset, me.size)
    }

    /** Scrolls while the row is held near the top or bottom edge, keeping it under the finger. */
    private fun autoScroll(top: Float, size: Int) {
        val info = listState.layoutInfo
        val edge = size * 0.6f
        val delta = when {
            top + size > info.viewportEndOffset - info.afterContentPadding - edge -> EDGE_SCROLL
            top < info.viewportStartOffset + edge -> -EDGE_SCROLL
            else -> return
        }
        scope.launch {
            val consumed = listState.scrollBy(delta)
            offset += consumed
        }
    }

    private fun finish() {
        val key = draggedKey
        val order = dragging
        if (key != null && order != null) {
            val to = order.indexOfFirst { keyOf(it) == key }
            if (to >= 0 && to != fromIndex) {
                committed = order
                onMove(fromIndex, to)
            }
        }
        dragging = null
        draggedKey = null
        offset = 0f
        fromIndex = -1
    }

    private companion object {
        const val EDGE_SCROLL = 24f
        val RowShape = Corners.Row
    }
}

private fun <T> List<T>.swapped(a: Int, b: Int): List<T> =
    toMutableList().also { val t = it[a]; it[a] = it[b]; it[b] = t }

@Composable
fun <T> rememberReorderState(
    listState: LazyListState,
    entries: List<T>,
    keyOf: (T) -> Any,
    onMove: (from: Int, to: Int) -> Unit,
): ReorderState<T> {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val move by rememberUpdatedState(onMove)
    val state = remember(listState) { ReorderState(listState, scope, keyOf) }
    state.source = entries
    state.onMove = { from, to -> move(from, to) }
    state.haptic = { haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
    // The stored order arrived: stop showing the optimistic one.
    LaunchedEffect(entries) { state.committed = null }
    return state
}
