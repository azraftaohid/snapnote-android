package me.azraftaohid.snapnote.core.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class DialogChromeTest {
    @Test
    fun dialogShape_is20dpRoundedCorners() {
        assertEquals(RoundedCornerShape(20.dp), SnapNoteDialogShape)
    }
}
