package me.azraftaohid.snapnote.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object CameraKey : NavKey

@Serializable
data object CapturesKey : NavKey

@Serializable
data class StudioKey(
    val draftId: String,
    val snapId: String? = null,
) : NavKey

@Serializable
data object SettingsKey : NavKey
