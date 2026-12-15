package me.azraftaohid.snapnote.feature.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.azraftaohid.snapnote.core.designsystem.HairlineBorder
import me.azraftaohid.snapnote.core.designsystem.ObsidianBackground
import me.azraftaohid.snapnote.core.designsystem.SurfaceScrim
import kotlin.math.roundToInt

/** Accessible touch width of the floating edge slider (visual capsule is narrower). */
internal val EdgeSliderTouchWidth: Dp = 48.dp
private val EdgeSliderVisualWidth: Dp = 28.dp
private val EdgeSliderReadoutHeight: Dp = 20.dp

/** Badge may overhang the 48dp touch column up to this width so large font scales never clip. */
private val EdgeSliderReadoutMaxWidth: Dp = 96.dp
private val EdgeSliderTrackInset: Dp = 14.dp
private val EdgeSliderMinHeight: Dp = 112.dp
private val EdgeSliderMaxHeight: Dp = 184.dp

/** Height that keeps the slider usable on short stages (IME open, landscape) without overflowing. */
internal fun edgeSliderHeightFor(stageHeight: Dp): Dp = (stageHeight - 48.dp).coerceIn(EdgeSliderMinHeight, EdgeSliderMaxHeight)

/**
 * Floating frosted vertical slider pinned to the canvas edge.
 *
 * Vertical drags and taps set the value directly (top = max) and every pointer change is consumed so
 * the gesture never reaches the sketch surface or text tap handler underneath. Exposes the same
 * `progressBarRangeInfo` + `setProgress` semantics as Material `Slider` for TalkBack and tests.
 */
@Composable
internal fun StudioVerticalEdgeSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    readout: String,
    accentColor: Color,
    contentDescription: String,
    testTag: String,
    height: Dp,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)
    val currentValue by rememberUpdatedState(value)
    val fraction = valueFraction(value, valueRange)
    val capsuleShape = RoundedCornerShape(50)
    val trackInsetPx = with(LocalDensity.current) { EdgeSliderTrackInset.toPx() }

    BoxWithConstraints(
        modifier =
            modifier
                .width(EdgeSliderTouchWidth)
                .height(height)
                .semantics {
                    this.contentDescription = contentDescription
                    progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(valueRange), valueRange)
                    if (enabled) {
                        setProgress { target ->
                            val clamped = target.coerceIn(valueRange)
                            if (clamped != currentValue) {
                                currentOnValueChange(clamped)
                            }
                            currentOnValueChangeFinished?.invoke()
                            true
                        }
                    } else {
                        disabled()
                    }
                }.pointerInput(enabled, valueRange, trackInsetPx) {
                    if (!enabled) {
                        consumeAllGestures()
                        return@pointerInput
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        currentOnValueChange(valueAtY(down.position.y, size.height.toFloat(), trackInsetPx, valueRange))
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    event.changes.forEach { it.consume() }
                                    break
                                }
                                if (change.position.y != change.previousPosition.y) {
                                    currentOnValueChange(
                                        valueAtY(change.position.y, size.height.toFloat(), trackInsetPx, valueRange),
                                    )
                                }
                                event.changes.forEach { it.consume() }
                            }
                        } finally {
                            // Drag end, lift, or cancellation all finish the continuous gesture exactly once.
                            currentOnValueChangeFinished?.invoke()
                        }
                    }
                }.testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        val contentAlpha = if (enabled) 1f else 0.38f
        Box(
            modifier =
                Modifier
                    .width(EdgeSliderVisualWidth)
                    .fillMaxHeight()
                    .clip(capsuleShape)
                    .background(SurfaceScrim, capsuleShape)
                    .border(1.dp, HairlineBorder, capsuleShape),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val top = trackInsetPx
                val bottom = size.height - trackInsetPx
                val thumbY = bottom - (bottom - top) * fraction
                val x = size.width / 2f
                val stroke = 4.dp.toPx()
                drawLine(
                    color = Color.White.copy(alpha = 0.16f),
                    start = Offset(x, top),
                    end = Offset(x, bottom),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = accentColor.copy(alpha = contentAlpha),
                    start = Offset(x, thumbY),
                    end = Offset(x, bottom),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
        }

        // Live readout pill riding the thumb position. It grows with font scale (min 20dp tall) and may
        // overhang the 48dp touch column horizontally rather than clip; it stays centred on the thumb.
        val heightPx = constraints.maxHeight.toFloat()
        val thumbCenterPx = (heightPx - trackInsetPx) - (heightPx - trackInsetPx * 2f) * fraction
        Text(
            text = readout,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, lineHeight = 14.sp),
            color = ObsidianBackground,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .layout { measurable, constraints ->
                        val maxBadgeWidth = maxOf(constraints.maxWidth, EdgeSliderReadoutMaxWidth.roundToPx())
                        val placeable = measurable.measure(constraints.copy(maxWidth = maxBadgeWidth))
                        layout(placeable.width, placeable.height) {
                            placeable.place(0, (thumbCenterPx - placeable.height / 2f).roundToInt())
                        }
                    }.heightIn(min = EdgeSliderReadoutHeight)
                    .widthIn(min = EdgeSliderVisualWidth - 4.dp)
                    .clip(capsuleShape)
                    .background(accentColor.copy(alpha = contentAlpha), capsuleShape)
                    .padding(horizontal = 4.dp, vertical = 3.dp),
        )
    }
}

private suspend fun PointerInputScope.consumeAllGestures() {
    awaitEachGesture {
        do {
            val event = awaitPointerEvent()
            event.changes.forEach { it.consume() }
        } while (event.changes.any { it.pressed })
    }
}

internal fun valueFraction(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
): Float {
    val span = valueRange.endInclusive - valueRange.start
    if (span <= 0f) return 0f
    return ((value - valueRange.start) / span).coerceIn(0f, 1f)
}

internal fun valueAtY(
    y: Float,
    heightPx: Float,
    trackInsetPx: Float,
    valueRange: ClosedFloatingPointRange<Float>,
): Float {
    val trackLength = (heightPx - trackInsetPx * 2f).coerceAtLeast(1f)
    val fraction = (1f - (y - trackInsetPx) / trackLength).coerceIn(0f, 1f)
    return valueRange.start + (valueRange.endInclusive - valueRange.start) * fraction
}
