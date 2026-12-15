package me.azraftaohid.snapnote.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val SegmentPillShape = RoundedCornerShape(50)
private const val DISABLED_CONTENT_ALPHA = 0.38f
private const val DISABLED_CONTAINER_ALPHA = 0.12f

/**
 * Fill for one segment. A disabled selected segment drops its accent for a muted neutral fill
 * (`TextPrimaryDark` @ 12%) so it reads as inactive rather than as a full-strength amber/cyan pill.
 */
internal fun segmentContainerColor(
    selected: Boolean,
    enabled: Boolean,
    activeContainerColor: Color,
): Color =
    when {
        !selected -> Color.Transparent
        enabled -> activeContainerColor
        else -> TextPrimaryDark.copy(alpha = DISABLED_CONTAINER_ALPHA)
    }

/**
 * Ink for one segment. Disabled segments use 38% ink; the selected one switches to light ink
 * because its accent-specific dark ink would vanish on the muted neutral fill.
 */
internal fun segmentContentColor(
    selected: Boolean,
    enabled: Boolean,
    activeContentColor: Color,
    inactiveContentColor: Color,
): Color =
    when {
        enabled -> if (selected) activeContentColor else inactiveContentColor
        selected -> TextPrimaryDark.copy(alpha = DISABLED_CONTENT_ALPHA)
        else -> inactiveContentColor.copy(alpha = DISABLED_CONTENT_ALPHA)
    }

/**
 * One option of a [StudioSegmentedControl].
 *
 * @param label localized label; also the TalkBack description when [iconOnly] is true.
 * @param icon optional leading icon (decorative when the label is visible).
 * @param iconOnly render only [icon] (required) and expose [label] as the content description.
 * @param testTag optional tag applied to this segment's 48.dp touch target.
 */
@Immutable
data class StudioSegment<T>(
    val value: T,
    val label: String,
    val icon: ImageVector? = null,
    val iconOnly: Boolean = false,
    val testTag: String? = null,
) {
    init {
        require(!iconOnly || icon != null) { "iconOnly segments need an icon" }
    }
}

/**
 * Matte-carbon pill track holding mutually exclusive [segments]. Each segment is a
 * `>= 48.dp` selectable target exposing [role] (RadioButton by default, or [Role.Tab]); the
 * active segment fills with [activeContainerColor] and inks with [activeContentColor].
 *
 * Use `ShutterAmber`/`OnShutterAmber` (default) for primary choices and
 * `StudioCyan`/`OnStudioCyan` for Sketch-mode controls.
 *
 * @param fillWidth stretch segments equally across the available width; otherwise wrap content.
 * @param segmentHorizontalPadding inner side padding of each labelled segment (icon-only segments keep 12.dp).
 */
@Composable
fun <T> StudioSegmentedControl(
    segments: List<StudioSegment<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    role: Role = Role.RadioButton,
    fillWidth: Boolean = true,
    activeContainerColor: Color = ShutterAmber,
    activeContentColor: Color = OnShutterAmber,
    inactiveContentColor: Color = TextSecondaryDark,
    segmentHorizontalPadding: Dp = 14.dp,
) {
    Row(
        modifier =
            modifier
                .clip(SegmentPillShape)
                .background(ObsidianSurfaceVariant, SegmentPillShape)
                .border(width = 1.dp, color = HairlineBorder, shape = SegmentPillShape)
                .padding(4.dp)
                .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        segments.forEach { segment ->
            StudioSegmentItem(
                segment = segment,
                selected = segment.value == selected,
                enabled = enabled,
                role = role,
                activeContainerColor = activeContainerColor,
                activeContentColor = activeContentColor,
                inactiveContentColor = inactiveContentColor,
                horizontalPadding = segmentHorizontalPadding,
                onClick = { onSelect(segment.value) },
                modifier = if (fillWidth) Modifier.weight(1f) else Modifier,
            )
        }
    }
}

@Composable
private fun <T> StudioSegmentItem(
    segment: StudioSegment<T>,
    selected: Boolean,
    enabled: Boolean,
    role: Role,
    activeContainerColor: Color,
    activeContentColor: Color,
    inactiveContentColor: Color,
    horizontalPadding: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor by animateColorAsState(
        targetValue = segmentContainerColor(selected, enabled, activeContainerColor),
        label = "segmentContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = segmentContentColor(selected, enabled, activeContentColor, inactiveContentColor),
        label = "segmentContent",
    )

    Box(
        modifier =
            modifier
                .heightIn(min = 48.dp)
                .widthIn(min = 48.dp)
                .clip(SegmentPillShape)
                .background(containerColor, SegmentPillShape)
                .then(
                    if (segment.iconOnly) {
                        Modifier.semantics { contentDescription = segment.label }
                    } else {
                        Modifier
                    },
                ).selectable(selected = selected, enabled = enabled, role = role, onClick = onClick)
                .then(if (segment.testTag != null) Modifier.testTag(segment.testTag) else Modifier)
                .padding(horizontal = if (segment.iconOnly) 12.dp else horizontalPadding),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            segment.icon?.let { icon ->
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (!segment.iconOnly) {
                Text(
                    text = segment.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
