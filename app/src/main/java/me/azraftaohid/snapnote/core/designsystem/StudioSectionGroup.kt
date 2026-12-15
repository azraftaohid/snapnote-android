package me.azraftaohid.snapnote.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp

private val SectionCardShape = RoundedCornerShape(20.dp)

/**
 * A titled group of sibling rows: an uppercase monospace [eyebrow] heading above one unified
 * matte-carbon card. Never nest full cards inside; separate rows with [StudioHairlineDivider].
 */
@Composable
fun StudioSectionGroup(
    eyebrow: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    Column(modifier = modifier.fillMaxWidth()) {
        // Uppercase is purely visual: expose the natural-case title so TalkBack reads it as words
        // instead of spelling out an all-caps string.
        Box(
            modifier =
                Modifier
                    .padding(start = 4.dp, bottom = 8.dp)
                    .clearAndSetSemantics {
                        heading()
                        text = AnnotatedString(eyebrow)
                    },
        ) {
            Text(
                text = eyebrow.uppercase(locale),
                style = MaterialTheme.typography.labelSmall,
                color = TextMutedDark,
            )
        }
        Surface(
            shape = SectionCardShape,
            color = ObsidianSurface,
            contentColor = TextPrimaryDark,
            border = BorderStroke(1.dp, HairlineBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(content = content)
        }
    }
}

/** 1.dp hairline separating sibling rows inside a [StudioSectionGroup]. */
@Composable
fun StudioHairlineDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier = modifier, thickness = 1.dp, color = HairlineDivider)
}
