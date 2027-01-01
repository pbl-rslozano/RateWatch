package com.rslozano.ratewatch.ui

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import com.rslozano.ratewatch.core.CurrencyPair
import kotlinx.coroutines.flow.collectLatest

/** Press and hold a pair, then drag it up or down the list. [order] is what to show; it is saved when the finger lifts. */
@Stable
class PairDrag(val list: LazyListState, private val haptics: HapticFeedback) {
    var order by mutableStateOf(emptyList<CurrencyPair>())
        private set
    private var held by mutableStateOf<CurrencyPair?>(null)
    /** Where the top of the held card is drawn, in list coordinates. */
    private var top by mutableFloatStateOf(0f)
    internal var save: (List<CurrencyPair>) -> Unit = {}

    val holding get() = held != null
    fun isHeld(pair: CurrencyPair) = held == pair
    fun show(pairs: List<CurrencyPair>) { if (!holding) order = pairs }

    fun handle(pair: CurrencyPair): Modifier = Modifier
        .zIndex(if (isHeld(pair)) 1f else 0f)
        .graphicsLayer { if (isHeld(pair)) translationY = shownTop(pair) - (place(pair)?.offset ?: return@graphicsLayer) }
        .pointerInput(pair) {
            detectDragGesturesAfterLongPress(
                onDragStart = {
                    place(pair)?.let { top = it.offset.toFloat(); held = pair; haptics.performHapticFeedback(HapticFeedbackType.LongPress) }
                },
                onDragEnd = ::drop, onDragCancel = ::drop,
                onDrag = { change, amount -> change.consume(); top += amount.y; settle() },
            )
        }

    /** The card stays inside the list even when the finger goes past its edge. */
    private fun shownTop(pair: CurrencyPair): Float {
        val info = list.layoutInfo
        val lowest = (info.viewportEndOffset - (place(pair)?.size ?: 0)).toFloat()
        return top.coerceIn(info.viewportStartOffset.toFloat(), maxOf(lowest, info.viewportStartOffset.toFloat()))
    }

    private fun place(pair: CurrencyPair) = list.layoutInfo.visibleItemsInfo.find { it.key == pair.toString() }

    /** Swaps places with the card that the middle of the held card is now over. */
    private fun settle() {
        val pair = held ?: return
        val middle = top + (place(pair)?.size ?: return) / 2f
        val over = list.layoutInfo.visibleItemsInfo.find { middle >= it.offset && middle < it.offset + it.size } ?: return
        val to = order.indexOfFirst { it.toString() == over.key }
        val from = order.indexOf(pair)
        if (to < 0 || to == from) return
        // The list keeps its first visible card in place by key; keep it by position instead.
        if (minOf(from, to) + (over.index - to) <= list.firstVisibleItemIndex) list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        order = order.toMutableList().apply { add(to, removeAt(from)) }
    }

    private fun drop() {
        if (!holding) return
        held = null
        save(order)
    }

    /** Pixels to scroll per frame: not 0 while the held card is past an edge of the list. */
    private fun edge(): Float {
        val size = place(held ?: return 0f)?.size ?: return 0f
        val info = list.layoutInfo
        return when {
            top < info.viewportStartOffset -> -12f
            top + size > info.viewportEndOffset -> 12f
            else -> 0f
        }
    }

    /** Lets long lists be reordered: scrolls at an edge until the card leaves it or the list ends. */
    internal suspend fun scrollAtEdges() = snapshotFlow { edge() }.collectLatest { by ->
        while (by != 0f) {
            withFrameNanos { }
            if (list.scrollBy(by) == 0f) break
            settle()
        }
    }
}

@Composable
fun rememberPairDrag(pairs: List<CurrencyPair>, save: (List<CurrencyPair>) -> Unit): PairDrag {
    val list = rememberLazyListState()
    val haptics = LocalHapticFeedback.current
    val drag = remember(list) { PairDrag(list, haptics).apply { show(pairs) } }
    drag.save = save
    LaunchedEffect(pairs) { drag.show(pairs) }
    LaunchedEffect(drag) { drag.scrollAtEdges() }
    return drag
}
