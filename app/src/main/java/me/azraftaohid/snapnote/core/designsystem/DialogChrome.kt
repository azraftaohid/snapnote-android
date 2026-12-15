package me.azraftaohid.snapnote.core.designsystem

import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Corner shape for every SnapNote `AlertDialog` (Studio and Settings): 20.dp radius. */
val SnapNoteDialogShape = RoundedCornerShape(20.dp)

/** Hairline edge drawn around a SnapNote dialog; pair with `shape = SnapNoteDialogShape`. */
val SnapNoteDialogModifier: Modifier = Modifier.border(1.dp, HairlineBorder, SnapNoteDialogShape)
