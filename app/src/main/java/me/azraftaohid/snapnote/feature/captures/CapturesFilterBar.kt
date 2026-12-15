package me.azraftaohid.snapnote.feature.captures

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterAltOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.designsystem.HairlineBorder
import me.azraftaohid.snapnote.core.designsystem.ObsidianSurfaceVariant
import me.azraftaohid.snapnote.core.designsystem.OnShutterAmber
import me.azraftaohid.snapnote.core.designsystem.OnStudioCyan
import me.azraftaohid.snapnote.core.designsystem.ShutterAmber
import me.azraftaohid.snapnote.core.designsystem.StudioCyan
import me.azraftaohid.snapnote.core.designsystem.TextMutedDark
import me.azraftaohid.snapnote.core.designsystem.TextSecondaryDark

private data class FilterPillSpec(
    val filter: CapturesFilter,
    @param:StringRes val labelRes: Int,
    val testTag: String,
    val activeContainer: Color,
    val activeContent: Color,
)

private val FilterPills =
    listOf(
        FilterPillSpec(CapturesFilter.ALL, R.string.captures_filter_all, "captures_filter_all", ShutterAmber, OnShutterAmber),
        FilterPillSpec(CapturesFilter.TEXT, R.string.captures_filter_text, "captures_filter_text", ShutterAmber, OnShutterAmber),
        FilterPillSpec(CapturesFilter.SKETCH, R.string.captures_filter_sketch, "captures_filter_sketch", StudioCyan, OnStudioCyan),
    )

/**
 * Single-select `All` / `Text` / `Sketch` pill row; each pill is a 48.dp radio touch target.
 *
 * [centeringPadding] is added to both sides so the pills start on the same leading edge as the
 * [CapturesContentMaxWidth]-capped header, grid, and list on wide screens (see [capturesCenteringPadding]).
 */
@Composable
internal fun CapturesFilterBar(
    selectedFilter: CapturesFilter,
    onSelectFilter: (CapturesFilter) -> Unit,
    horizontalInsets: PaddingValues,
    modifier: Modifier = Modifier,
    centeringPadding: Dp = 0.dp,
) {
    val layoutDirection = LocalLayoutDirection.current
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(
                    start = horizontalInsets.calculateLeftPadding(layoutDirection) + CapturesContentGutter + centeringPadding,
                    end = horizontalInsets.calculateRightPadding(layoutDirection) + CapturesContentGutter + centeringPadding,
                    top = 2.dp,
                    bottom = 2.dp,
                ).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterPills.forEach { spec ->
            CapturesFilterPill(
                spec = spec,
                selected = selectedFilter == spec.filter,
                onClick = { onSelectFilter(spec.filter) },
            )
        }
    }
}

@Composable
private fun CapturesFilterPill(
    spec: FilterPillSpec,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val pillShape = RoundedCornerShape(50)
    Box(
        modifier =
            Modifier
                .heightIn(min = 48.dp)
                .widthIn(min = 48.dp)
                .clip(pillShape)
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .testTag(spec.testTag),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .height(36.dp)
                    .clip(pillShape)
                    .background(if (selected) spec.activeContainer else ObsidianSurfaceVariant, pillShape)
                    .border(1.dp, if (selected) Color.Transparent else HairlineBorder, pillShape)
                    .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(spec.labelRes),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = if (selected) spec.activeContent else TextSecondaryDark,
                maxLines = 1,
            )
        }
    }
}

/** Shown when saved snaps exist but none match the active filter. */
@Composable
internal fun CapturesFilterEmptyState(
    navAndHorizontalCutout: PaddingValues,
    onShowAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val layoutDirection = LocalLayoutDirection.current
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = navAndHorizontalCutout.calculateLeftPadding(layoutDirection) + 24.dp,
                    end = navAndHorizontalCutout.calculateRightPadding(layoutDirection) + 24.dp,
                    top = 24.dp,
                    bottom = navAndHorizontalCutout.calculateBottomPadding() + 24.dp,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier =
                    Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(ObsidianSurfaceVariant)
                        .border(1.dp, HairlineBorder, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.FilterAltOff,
                    contentDescription = null,
                    tint = TextMutedDark,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.captures_filter_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondaryDark,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onShowAll,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = ObsidianSurfaceVariant,
                        contentColor = ShutterAmber,
                    ),
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
                modifier =
                    Modifier
                        .heightIn(min = 48.dp)
                        .border(1.dp, HairlineBorder, RoundedCornerShape(50))
                        .testTag("captures_filter_reset_button"),
            ) {
                Text(
                    text = stringResource(R.string.captures_filter_show_all),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
