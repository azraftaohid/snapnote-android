package me.azraftaohid.snapnote.core.designsystem

import androidx.annotation.StringRes
import me.azraftaohid.snapnote.R
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import me.azraftaohid.snapnote.core.model.PostCaptureBehavior
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption

/** Short label for the camera's thumb-zone post-capture mode rail (`Text` / `Sketch` / `Ask`). */
@StringRes
fun PostCaptureBehavior.cameraModeLabelRes(): Int =
    when (this) {
        PostCaptureBehavior.INSTANT_TEXT -> R.string.camera_mode_text
        PostCaptureBehavior.FREEHAND_SKETCH -> R.string.camera_mode_sketch
        PostCaptureBehavior.ASK_EVERY_TIME -> R.string.camera_mode_ask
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

/** Short label for Studio's compact text-style dock (SCREEN_SPECS §2.3); Settings keeps [labelRes]. */
@StringRes
fun TextBgStyle.dockLabelRes(): Int =
    when (this) {
        TextBgStyle.TRANSLUCENT_PILL -> R.string.studio_dock_text_bg_glass
        TextBgStyle.SOLID_BANNER -> R.string.studio_dock_text_bg_solid
        TextBgStyle.OUTLINE_SHADOW -> R.string.studio_dock_text_bg_shadow
        TextBgStyle.TECHNICAL_STAMP -> R.string.studio_dock_text_bg_stamp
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

/** Short label for Studio's compact brush dock (SCREEN_SPECS §2.3); Settings keeps [labelRes]. */
@StringRes
fun BrushType.dockLabelRes(): Int =
    when (this) {
        BrushType.INK_PEN -> R.string.studio_dock_brush_pen
        BrushType.HIGHLIGHTER -> R.string.studio_dock_brush_marker
        BrushType.ARROW_CALLOUT -> R.string.studio_dock_brush_arrow
        BrushType.NEON_GLOW -> R.string.studio_dock_brush_glow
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
