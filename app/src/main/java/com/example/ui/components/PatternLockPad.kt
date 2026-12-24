package com.example.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.DangerCrimson
import kotlin.math.hypot

/**
 * Interactive 3x3 tactile pattern lock grid.
 * Connects nodes 0..8 as the user drags, reports completed pattern on release.
 */
@Composable
fun PatternLockPad(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isError: Boolean = false,
    minNodes: Int = 4,
    onPatternComplete: (List<Int>) -> Unit
) {
    val view = LocalView.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val glowColor = MaterialTheme.colorScheme.secondary
    val idleDotColor = MaterialTheme.colorScheme.outline
    val idleRingColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val activeColor = if (isError) DangerCrimson else primaryColor
    val currentOnComplete by rememberUpdatedState(onPatternComplete)
    val currentEnabled by rememberUpdatedState(enabled)

    var selectedNodes by remember { mutableStateOf<List<Int>>(emptyList()) }
    var dragPosition by remember { mutableStateOf<Offset?>(null) }

    Canvas(
        modifier = modifier
            .widthIn(max = 290.dp)
            .fillMaxWidth()
            .aspectRatio(1f)
            .testTag("pattern_lock_pad")
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { start ->
                        if (!currentEnabled) return@detectDragGestures
                        dragPosition = start
                        val centers = computeNodeCenters(size.width.toFloat(), size.height.toFloat())
                        val hitRadius = minOf(size.width, size.height) * 0.145f
                        val hit = findNodeAt(start, centers, hitRadius)
                        if (hit != null) {
                            selectedNodes = listOf(hit)
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        } else {
                            selectedNodes = emptyList()
                        }
                    },
                    onDrag = { change, _ ->
                        if (!currentEnabled) return@detectDragGestures
                        change.consume()
                        val pos = change.position
                        dragPosition = pos
                        val centers = computeNodeCenters(size.width.toFloat(), size.height.toFloat())
                        val hitRadius = minOf(size.width, size.height) * 0.145f
                        val hit = findNodeAt(pos, centers, hitRadius)
                        if (hit != null && hit !in selectedNodes) {
                            // Automatically include skipped middle node if crossing straight through it
                            val toAdd = mutableListOf<Int>()
                            val last = selectedNodes.lastOrNull()
                            if (last != null) {
                                val mid = skippedMiddleNode(last, hit)
                                if (mid != null && mid !in selectedNodes) {
                                    toAdd.add(mid)
                                }
                            }
                            toAdd.add(hit)
                            selectedNodes = selectedNodes + toAdd
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                    },
                    onDragEnd = {
                        val completed = selectedNodes
                        dragPosition = null
                        selectedNodes = emptyList()
                        if (currentEnabled && completed.isNotEmpty()) {
                            currentOnComplete(completed)
                        }
                    },
                    onDragCancel = {
                        dragPosition = null
                        selectedNodes = emptyList()
                    }
                )
            }
    ) {
        val centers = computeNodeCenters(size.width, size.height)
        val lineWidth = size.minDimension * 0.024f
        val outerRadius = size.minDimension * 0.088f
        val innerRadius = size.minDimension * 0.032f

        // Connecting lines between selected nodes
        if (selectedNodes.size > 1) {
            for (i in 0 until selectedNodes.size - 1) {
                val p1 = centers[selectedNodes[i]]
                val p2 = centers[selectedNodes[i + 1]]
                drawLine(
                    color = activeColor.copy(alpha = 0.3f),
                    start = p1,
                    end = p2,
                    strokeWidth = lineWidth * 2.2f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = activeColor,
                    start = p1,
                    end = p2,
                    strokeWidth = lineWidth,
                    cap = StrokeCap.Round
                )
            }
        }

        // Trailing line to active finger
        val currentDrag = dragPosition
        if (selectedNodes.isNotEmpty() && currentDrag != null) {
            drawLine(
                color = activeColor.copy(alpha = 0.55f),
                start = centers[selectedNodes.last()],
                end = currentDrag,
                strokeWidth = lineWidth * 0.85f,
                cap = StrokeCap.Round
            )
        }

        // Draw 9 grid nodes
        centers.forEachIndexed { index, center ->
            val isSelected = index in selectedNodes
            drawCircle(
                color = if (isSelected) activeColor.copy(alpha = 0.22f) else idleRingColor.copy(alpha = 0.55f),
                radius = if (isSelected) outerRadius * 1.15f else outerRadius,
                center = center
            )
            if (isSelected) {
                drawCircle(
                    color = glowColor.copy(alpha = 0.85f),
                    radius = innerRadius * 1.6f,
                    center = center
                )
            }
            drawCircle(
                color = if (isSelected) activeColor else idleDotColor,
                radius = if (isSelected) innerRadius * 1.25f else innerRadius,
                center = center
            )
        }
    }
}

private fun computeNodeCenters(width: Float, height: Float): List<Offset> {
    val stepX = width / 3f
    val stepY = height / 3f
    val centers = ArrayList<Offset>(9)
    for (row in 0..2) {
        for (col in 0..2) {
            centers.add(Offset(col * stepX + stepX / 2f, row * stepY + stepY / 2f))
        }
    }
    return centers
}

private fun findNodeAt(point: Offset, centers: List<Offset>, radius: Float): Int? {
    centers.forEachIndexed { index, c ->
        if (hypot((point.x - c.x).toDouble(), (point.y - c.y).toDouble()) <= radius) {
            return index
        }
    }
    return null
}

private fun skippedMiddleNode(a: Int, b: Int): Int? {
    val ra = a / 3
    val ca = a % 3
    val rb = b / 3
    val cb = b % 3
    val midRow = if ((ra + rb) % 2 == 0) (ra + rb) / 2 else return null
    val midCol = if ((ca + cb) % 2 == 0) (ca + cb) / 2 else return null
    val mid = midRow * 3 + midCol
    return if (mid != a && mid != b) mid else null
}
