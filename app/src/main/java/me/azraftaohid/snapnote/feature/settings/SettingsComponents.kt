package me.azraftaohid.snapnote.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.azraftaohid.snapnote.core.designsystem.HairlineBorder
import me.azraftaohid.snapnote.core.designsystem.ObsidianElevated
import me.azraftaohid.snapnote.core.designsystem.ObsidianSurfaceVariant
import me.azraftaohid.snapnote.core.designsystem.OnShutterAmber
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.SnapNoteDialogModifier
import me.azraftaohid.snapnote.core.designsystem.SnapNoteDialogShape
import me.azraftaohid.snapnote.core.designsystem.TextMutedDark
import me.azraftaohid.snapnote.core.designsystem.TextPrimaryDark
import me.azraftaohid.snapnote.core.designsystem.TextSecondaryDark
import kotlin.math.roundToInt

internal val SettingsDialogShape = SnapNoteDialogShape
private val SettingsPillShape = RoundedCornerShape(50)
private val SettingsRowHorizontalPadding = 16.dp

/** Dialog chrome shared by every Settings confirmation: the app-wide SnapNote dialog shape and hairline edge. */
internal val SettingsDialogModifier: Modifier = SnapNoteDialogModifier

/** One option of a [SettingsPillRow]. */
internal data class SettingsPill<T>(
    val value: T,
    val label: String,
    val testTag: String,
    val fontFamily: FontFamily? = null,
)

/**
 * Flat row inside a section group: a compact [label] on the start edge followed by [content].
 * Keeps a 56.dp minimum height so inline 48.dp controls never crowd the hairline dividers.
 */
@Composable
internal fun SettingsControlRow(
    label: String,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = SettingsRowHorizontalPadding, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = TextSecondaryDark,
            modifier =
                Modifier
                    .widthIn(min = 48.dp)
                    .padding(end = 12.dp),
        )
        content()
    }
}

/**
 * Labelled, end-aligned, horizontally scrollable group of compact pills. Each pill is a
 * `>= 48.dp` `Role.RadioButton` target with a slimmer visual capsule; the active one fills with
 * [activeColor] and inks with [activeContentColor].
 */
@Composable
internal fun <T> SettingsPillRow(
    label: String,
    pills: List<SettingsPill<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    activeColor: Color = ShutterAmber,
    activeContentColor: Color = OnShutterAmber,
) {
    val scrollState = rememberScrollState()
    var viewportWidth by remember { mutableIntStateOf(0) }
    var selectedSpan by remember { mutableStateOf<IntRange?>(null) }
    // Keep the active pill visible (e.g. "Neon Glow" on a 320dp phone) by scrolling only this row,
    // never the enclosing list, which bringIntoView would also move.
    LaunchedEffect(selectedSpan, viewportWidth) {
        val span = selectedSpan ?: return@LaunchedEffect
        if (viewportWidth <= 0) return@LaunchedEffect
        val target =
            when {
                span.first < scrollState.value -> span.first
                span.last > scrollState.value + viewportWidth -> span.last - viewportWidth
                else -> return@LaunchedEffect
            }
        scrollState.animateScrollTo(target)
    }
    SettingsControlRow(label = label) {
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Row(
                modifier =
                    Modifier
                        .onSizeChanged { viewportWidth = it.width }
                        .horizontalScroll(scrollState)
                        .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                pills.forEach { pill ->
                    val isSelected = pill.value == selected
                    SettingsPillItem(
                        pill = pill,
                        selected = isSelected,
                        activeColor = activeColor,
                        activeContentColor = activeContentColor,
                        onClick = { onSelect(pill.value) },
                        modifier =
                            if (isSelected) {
                                Modifier.onPlaced { coordinates ->
                                    val start = coordinates.positionInParent().x.roundToInt()
                                    selectedSpan = start..(start + coordinates.size.width)
                                }
                            } else {
                                Modifier
                            },
                    )
                }
            }
        }
    }
}

@Composable
private fun <T> SettingsPillItem(
    pill: SettingsPill<T>,
    selected: Boolean,
    activeColor: Color,
    activeContentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .heightIn(min = 48.dp)
                .widthIn(min = 48.dp)
                .clip(SettingsPillShape)
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .testTag(pill.testTag),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .heightIn(min = 32.dp)
                    .clip(SettingsPillShape)
                    .background(if (selected) activeColor else Color.Transparent, SettingsPillShape)
                    .border(1.dp, if (selected) activeColor else HairlineBorder, SettingsPillShape)
                    .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = pill.label,
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = pill.fontFamily,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) activeContentColor else TextSecondaryDark,
                maxLines = 1,
            )
        }
    }
}

/**
 * Flat switch row inside a section group. The whole row is one `Role.Switch` TalkBack node;
 * the child [Switch] is display-only (`onCheckedChange = null`).
 */
@Composable
internal fun SettingSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit,
    horizontalPadding: Dp = SettingsRowHorizontalPadding,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(
                    value = checked,
                    role = Role.Switch,
                    onValueChange = onCheckedChange,
                ).padding(horizontal = horizontalPadding, vertical = 12.dp)
                .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TextSecondaryDark,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimaryDark,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondaryDark,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = OnShutterAmber,
                    checkedTrackColor = ShutterAmber,
                    checkedBorderColor = ShutterAmber,
                    uncheckedThumbColor = TextSecondaryDark,
                    uncheckedTrackColor = ObsidianSurfaceVariant,
                    uncheckedBorderColor = HairlineBorder,
                ),
        )
    }
}

/**
 * Flat list action inside a section group: leading [icon], [title] with optional [subtitle], and a
 * trailing chevron. Disabled rows dim and keep their label; [busyStateDescription] is announced
 * while a related operation runs.
 */
@Composable
internal fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    iconTint: Color = ShutterAmber,
    titleColor: Color = TextPrimaryDark,
    busyStateDescription: String? = null,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics {
                    if (busyStateDescription != null) {
                        stateDescription = busyStateDescription
                    }
                }.padding(horizontal = SettingsRowHorizontalPadding, vertical = 10.dp)
                .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) iconTint else TextMutedDark,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (enabled) titleColor else TextMutedDark,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (enabled) TextSecondaryDark else TextMutedDark,
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = TextMutedDark,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** Inner padding for non-row content (segmented control, previews, captions) inside a group. */
internal val SettingsGroupContentPadding = PaddingValues(horizontal = SettingsRowHorizontalPadding, vertical = 14.dp)

@Composable
internal fun SettingsConfirmDialog(
    title: String,
    message: String,
    cancelLabel: String,
    confirmLabel: String,
    confirmColor: Color,
    cancelTestTag: String,
    confirmTestTag: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    dialogTestTag: String? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier =
            SettingsDialogModifier.then(
                if (dialogTestTag != null) Modifier.testTag(dialogTestTag) else Modifier,
            ),
        containerColor = ObsidianElevated,
        titleContentColor = TextPrimaryDark,
        textContentColor = TextSecondaryDark,
        shape = SettingsDialogShape,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier =
                    Modifier
                        .heightIn(min = 48.dp)
                        .testTag(cancelTestTag),
            ) {
                Text(
                    text = cancelLabel,
                    color = TextSecondaryDark,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier =
                    Modifier
                        .heightIn(min = 48.dp)
                        .testTag(confirmTestTag),
            ) {
                Text(
                    text = confirmLabel,
                    color = confirmColor,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        },
    )
}
