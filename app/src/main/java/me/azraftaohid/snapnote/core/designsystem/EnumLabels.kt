package me.azraftaohid.snapnote.core.designsystem

import androidx.annotation.StringRes
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption

@StringRes
fun PostCaptureBehavior.titleRes(): Int =
    when (this) {
        PostCaptureBehavior.INSTANT_TEXT -> R.string.post_capture_instant_text_title
        PostCaptureBehavior.FREEHAND_SKETCH -> R.string.post_capture_freehand_sketch_title
        PostCaptureBehavior.ASK_EVERY_TIME -> R.string.post_capture_ask_every_time_title
    }

@StringRes
fun PostCaptureBehavior.shortBadgeRes(): Int =
    when (this) {
        PostCaptureBehavior.INSTANT_TEXT -> R.string.post_capture_instant_text_badge
        PostCaptureBehavior.FREEHAND_SKETCH -> R.string.post_capture_freehand_sketch_badge
        PostCaptureBehavior.ASK_EVERY_TIME -> R.string.post_capture_ask_every_time_badge
    }

@StringRes
fun PostCaptureBehavior.descriptionRes(): Int =
    when (this) {
        PostCaptureBehavior.INSTANT_TEXT -> R.string.post_capture_instant_text_description
        PostCaptureBehavior.FREEHAND_SKETCH -> R.string.post_capture_freehand_sketch_description
        PostCaptureBehavior.ASK_EVERY_TIME -> R.string.post_capture_ask_every_time_description
    }

@StringRes
fun TextBgStyle.labelRes(): Int =
    when (this) {
        TextBgStyle.TRANSLUCENT_PILL -> R.string.text_bg_style_translucent_pill
        TextBgStyle.SOLID_BANNER -> R.string.text_bg_style_solid_banner
        TextBgStyle.OUTLINE_SHADOW -> R.string.text_bg_style_outline_shadow
        TextBgStyle.TECHNICAL_STAMP -> R.string.text_bg_style_technical_stamp
    }

@StringRes
fun TextFontOption.labelRes(): Int =
    when (this) {
        TextFontOption.DISPLAY_GROTESK -> R.string.text_font_display_grotesk
        TextFontOption.CLEAN_SANS -> R.string.text_font_clean_sans
        TextFontOption.MARKER_HAND -> R.string.text_font_marker_hand
        TextFontOption.MONO_CODE -> R.string.text_font_mono_code
    }

@StringRes
fun BrushType.labelRes(): Int =
    when (this) {
        BrushType.INK_PEN -> R.string.brush_type_ink_pen
        BrushType.HIGHLIGHTER -> R.string.brush_type_highlighter
        BrushType.ARROW_CALLOUT -> R.string.brush_type_arrow_callout
        BrushType.NEON_GLOW -> R.string.brush_type_neon_glow
    }

@StringRes
fun CameraAspectRatio.labelRes(): Int =
    when (this) {
        CameraAspectRatio.RATIO_4_3 -> R.string.aspect_ratio_4_3
        CameraAspectRatio.RATIO_16_9 -> R.string.aspect_ratio_16_9
        CameraAspectRatio.RATIO_1_1 -> R.string.aspect_ratio_1_1
        CameraAspectRatio.FULL -> R.string.aspect_ratio_full
    }

@StringRes
fun CameraAspectRatio.hudLabelRes(): Int =
    when (this) {
        CameraAspectRatio.RATIO_4_3 -> R.string.aspect_ratio_4_3
        CameraAspectRatio.RATIO_16_9 -> R.string.aspect_ratio_16_9
        CameraAspectRatio.RATIO_1_1 -> R.string.aspect_ratio_1_1
        CameraAspectRatio.FULL -> R.string.aspect_ratio_full_hud
    }
