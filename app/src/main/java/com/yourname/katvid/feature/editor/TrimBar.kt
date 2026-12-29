package com.yourname.katvid.feature.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.yourname.katvid.core.util.Formatters
import kotlin.math.roundToInt

private val BarHeight = 64.dp
private val HandleWidth = 22.dp
private val FrameStroke = 3.dp

/**
 * A strip of thumbnails with a draggable start handle and end handle.
 * The parts outside the selection are darkened. A thin white line shows the play position.
 * Tapping the strip moves the play position.
 *
 * Like any timeline, the bar always runs left to right.
 */
@Composable
fun TrimBar(
    durationMs: Long,
    startMs: Long,
    endMs: Long,
    positionMs: Long,
    minLengthMs: Long,
    thumbnails: List<Bitmap?>,
    startLabel: String,
    endLabel: String,
    onDragStarted: () -> Unit,
    onStartChanged: (Long) -> Unit,
    onEndChanged: (Long) -> Unit,
    onDragEnded: () -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(
            modifier = modifier
                .fillMaxWidth()
                .height(BarHeight),
        ) {
            val handlePx = with(LocalDensity.current) { HandleWidth.toPx() }
            val trackPx = (constraints.maxWidth - 2 * handlePx).coerceAtLeast(1f)
            val duration = durationMs.coerceAtLeast(1L)

            /** Time (ms) -> x position (px) on the whole bar. */
            fun xOf(ms: Long): Float = handlePx + ms.toFloat() / duration * trackPx

            // Gesture code runs over time, so it must read the newest values, not old copies.
            val latestStart by rememberUpdatedState(startMs)
            val latestEnd by rememberUpdatedState(endMs)
            val latestDuration by rememberUpdatedState(duration)
            val latestTrackPx by rememberUpdatedState(trackPx)

            val scrim = Color.Black.copy(alpha = 0.6f)
            val frameColor = MaterialTheme.colorScheme.primary

            // 1. Thumbnails across the track.
            val images = remember(thumbnails) { thumbnails.map { it?.asImageBitmap() } }
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = HandleWidth)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            onSeek((offset.x / latestTrackPx * latestDuration).toLong())
                        }
                    },
            ) {
                images.forEach { image ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        if (image != null) {
                            Image(
                                bitmap = image,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }

            // 2. Darken cut-off parts, frame the selection, draw the playhead.
            Canvas(modifier = Modifier.fillMaxSize()) {
                val startX = xOf(startMs)
                val endX = xOf(endMs)
                val stroke = FrameStroke.toPx()

                drawRect(scrim, Offset(handlePx, 0f), Size(startX - handlePx, size.height))
                drawRect(scrim, Offset(endX, 0f), Size(size.width - handlePx - endX, size.height))
                drawRect(frameColor, Offset(startX, 0f), Size(endX - startX, stroke))
                drawRect(frameColor, Offset(startX, size.height - stroke), Size(endX - startX, stroke))

                if (positionMs in startMs..endMs) {
                    val lineWidth = 2.dp.toPx()
                    drawRect(
                        Color.White,
                        Offset(xOf(positionMs) - lineWidth / 2, 0f),
                        Size(lineWidth, size.height),
                    )
                }
            }

            // 3. Handles. The start handle sits just left of the start; the end handle just right of the end.
            TrimHandle(
                offsetPx = (xOf(startMs) - handlePx).roundToInt(),
                shape = RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp),
                label = startLabel,
                valueMs = startMs,
                rangeMs = 0L..(endMs - minLengthMs).coerceAtLeast(0L),
                onSetValue = onStartChanged,
                dragModifier = Modifier.pointerInput(Unit) {
                    var dragMs = 0f
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragMs = latestStart.toFloat()
                            onDragStarted()
                        },
                        onDragEnd = onDragEnded,
                        onDragCancel = onDragEnded,
                        onHorizontalDrag = { change, dx ->
                            change.consume()
                            dragMs += dx / latestTrackPx * latestDuration
                            onStartChanged(dragMs.toLong())
                        },
                    )
                },
            )

            TrimHandle(
                offsetPx = xOf(endMs).roundToInt(),
                shape = RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp),
                label = endLabel,
                valueMs = endMs,
                rangeMs = (startMs + minLengthMs).coerceAtMost(durationMs)..durationMs,
                onSetValue = onEndChanged,
                dragModifier = Modifier.pointerInput(Unit) {
                    var dragMs = 0f
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragMs = latestEnd.toFloat()
                            onDragStarted()
                        },
                        onDragEnd = onDragEnded,
                        onDragCancel = onDragEnded,
                        onHorizontalDrag = { change, dx ->
                            change.consume()
                            dragMs += dx / latestTrackPx * latestDuration
                            onEndChanged(dragMs.toLong())
                        },
                    )
                },
            )
        }
    }
}

/**
 * One trim handle. Screen readers announce it as an adjustable control
 * (swipe up/down to move it), with its time as the value.
 */
@Composable
private fun TrimHandle(
    offsetPx: Int,
    shape: Shape,
    label: String,
    valueMs: Long,
    rangeMs: LongRange,
    onSetValue: (Long) -> Unit,
    dragModifier: Modifier,
) {
    val rangeStart = rangeMs.first.toFloat()
    val rangeEnd = rangeMs.last.toFloat().coerceAtLeast(rangeStart)

    Box(
        modifier = Modifier
            .offset { IntOffset(offsetPx, 0) }
            .width(HandleWidth)
            .fillMaxHeight()
            .clip(shape)
            .background(MaterialTheme.colorScheme.primary)
            .then(dragModifier)
            .semantics {
                contentDescription = label
                stateDescription = Formatters.duration(valueMs)
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = valueMs.toFloat().coerceIn(rangeStart, rangeEnd),
                    range = rangeStart..rangeEnd,
                )
                setProgress { target ->
                    onSetValue(target.toLong())
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = 3.dp, height = 20.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.onPrimary),
        )
    }
}
