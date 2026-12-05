package me.azraftaohid.snapnote.core.rendering

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import me.azraftaohid.snapnote.core.designsystem.AnnotationPalette
import me.azraftaohid.snapnote.core.model.AnnotationDoc
import me.azraftaohid.snapnote.core.model.BrushType
import me.azraftaohid.snapnote.core.model.NormalizedPoint
import me.azraftaohid.snapnote.core.model.SketchStroke
import me.azraftaohid.snapnote.core.model.TextBgStyle
import me.azraftaohid.snapnote.core.model.TextFontOption
import me.azraftaohid.snapnote.core.model.TextOverlayItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AnnotationRendererTest {
    private lateinit var fontProvider: FontProvider
    private lateinit var renderer: AnnotationRenderer

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        fontProvider = FontProvider(context)
        renderer = AnnotationRenderer(fontProvider)
    }

    @Test
    fun draw_producesIdenticalNormalizedPixelsAt400x500And800x1000() {
        val doc =
            AnnotationDoc(
                strokes =
                    listOf(
                        SketchStroke(
                            id = "ink",
                            points = listOf(NormalizedPoint(0.15f, 0.20f), NormalizedPoint(0.85f, 0.20f)),
                            colorArgb = 0xFFFF8A2B.toInt(),
                            strokeWidthDp = 12f,
                            brushType = BrushType.INK_PEN,
                        ),
                        SketchStroke(
                            id = "neon",
                            points = listOf(NormalizedPoint(0.20f, 0.45f), NormalizedPoint(0.80f, 0.45f)),
                            colorArgb = 0xFF38BDF8.toInt(),
                            strokeWidthDp = 10f,
                            brushType = BrushType.NEON_GLOW,
                        ),
                        SketchStroke(
                            id = "dot",
                            points = listOf(NormalizedPoint(0.25f, 0.70f)),
                            colorArgb = 0xFFFF4D6D.toInt(),
                            strokeWidthDp = 14f,
                            brushType = BrushType.INK_PEN,
                        ),
                    ),
                textOverlays =
                    listOf(
                        TextOverlayItem(
                            id = "banner",
                            text = "SNAPNOTE",
                            normalizedX = 0.5f,
                            normalizedY = 0.60f,
                            colorArgb = 0xFFFFE600.toInt(),
                            fontSizeSp = 22f,
                            bgStyle = TextBgStyle.SOLID_BANNER,
                            fontOption = TextFontOption.DISPLAY_GROTESK,
                        ),
                    ),
            )

        val small = renderOnBlack(400, 500, doc, stamp = "Mar 14, 2025, 14:35")
        val large = renderOnBlack(800, 1000, doc, stamp = "Mar 14, 2025, 14:35")

        try {
            // Sample interior normalized coordinates for ink stroke, neon core, neon halo, dot, banner, and background
            val samplePoints =
                listOf(
                    0.50f to 0.20f, // Ink pen center
                    0.50f to 0.45f, // Neon glow white core
                    0.50f to 0.43f, // Neon glow cyan halo
                    0.25f to 0.70f, // Single-point dot center
                    0.10f to 0.90f, // Untouched black background
                    0.50f to 0.57f, // Yellow solid banner interior
                )

            for ((nx, ny) in samplePoints) {
                val pSmall = small.getPixel((nx * small.width).toInt(), (ny * small.height).toInt())
                val pLarge = large.getPixel((nx * large.width).toInt(), (ny * large.height).toInt())
                assertPixelsClose("Mismatch at normalized ($nx, $ny)", pSmall, pLarge, tolerance = 18)
            }

            // Bottom-right quadrant must contain rendered timestamp pixels at both sizes
            assertTrue("Expected timestamp pixels at 400x500", hasNonBlackPixelsInRegion(small, 220, 440, 395, 495))
            assertTrue("Expected timestamp pixels at 800x1000", hasNonBlackPixelsInRegion(large, 440, 880, 790, 990))
        } finally {
            small.recycle()
            large.recycle()
        }
    }

    @Test
    fun solidBannerContrast_meetsWcagAaForAllEightPaletteColors() {
        assertEquals(8, AnnotationPalette.size)
        for (bgArgb in AnnotationPalette) {
            val fgArgb = AnnotationRenderSpec.textColorArgb(TextBgStyle.SOLID_BANNER, bgArgb)
            val ratio = AnnotationRenderSpec.contrastRatio(fgArgb, bgArgb)
            assertTrue(
                "Expected contrast >= 4.5 for bg=${Integer.toHexString(bgArgb)}, fg=${Integer.toHexString(fgArgb)}, was $ratio",
                ratio >= 4.5,
            )

            // Verify rendered banner actually contains both background fill and high-contrast foreground text pixels
            val doc =
                AnnotationDoc(
                    textOverlays =
                        listOf(
                            TextOverlayItem(
                                id = "t",
                                text = "TEST",
                                normalizedX = 0.5f,
                                normalizedY = 0.5f,
                                colorArgb = bgArgb,
                                fontSizeSp = 28f,
                                bgStyle = TextBgStyle.SOLID_BANNER,
                                fontOption = TextFontOption.DISPLAY_GROTESK,
                            ),
                        ),
                )
            val bmp = renderOnSolid(400, 400, Color.GRAY, doc)
            try {
                val bounds = renderer.measureTextOverlayBounds(doc.textOverlays.first(), 400f, 400f)!!
                val left = bounds.left.toInt().coerceIn(0, 399)
                val top = bounds.top.toInt().coerceIn(0, 399)
                val right = bounds.right.toInt().coerceIn(left + 1, 400)
                val bottom = bounds.bottom.toInt().coerceIn(top + 1, 400)

                var sawFgPixel = false
                var sawBgPixel = false
                for (y in top until bottom) {
                    for (x in left until right) {
                        val px = bmp.getPixel(x, y)
                        if (colorDistance(px, fgArgb) <= 30) sawFgPixel = true
                        if (colorDistance(px, bgArgb) <= 15) sawBgPixel = true
                    }
                }
                assertTrue("Expected banner bg pixels for ${Integer.toHexString(bgArgb)}", sawBgPixel)
                assertTrue("Expected contrasting text pixels for ${Integer.toHexString(bgArgb)}", sawFgPixel)
            } finally {
                bmp.recycle()
            }
        }
    }

    @Test
    fun neonGlow_rendersWhiteCoreAndLayeredColoredHaloWithoutBlurMaskFilter() {
        val doc =
            AnnotationDoc(
                strokes =
                    listOf(
                        SketchStroke(
                            id = "glow",
                            points = listOf(NormalizedPoint(0.2f, 0.5f), NormalizedPoint(0.8f, 0.5f)),
                            colorArgb = 0xFF38BDF8.toInt(),
                            strokeWidthDp = 12f,
                            brushType = BrushType.NEON_GLOW,
                        ),
                    ),
            )
        val bmp = renderOnBlack(400, 400, doc)
        try {
            // Core at y = 200 should be pure white
            val corePixel = bmp.getPixel(200, 200)
            assertPixelsClose("Expected white core", Color.WHITE, corePixel, tolerance = 5)

            // Halo offset ~10px vertically from center should be tinted cyan (B > R) and non-black
            val haloPixel = bmp.getPixel(200, 190)
            assertNotEquals(Color.BLACK, haloPixel)
            assertTrue("Expected blue channel > red channel in cyan halo", Color.blue(haloPixel) > Color.red(haloPixel))

            // Farther out (~15px) should be softer outer glow (dimmer than inner halo, still > 0)
            val outerHaloPixel = bmp.getPixel(200, 185)
            assertTrue("Expected outer halo > 0", Color.blue(outerHaloPixel) > 0)
            assertTrue("Expected outer halo dimmer than inner halo", Color.blue(outerHaloPixel) < Color.blue(haloPixel))
        } finally {
            bmp.recycle()
        }
    }

    @Test
    fun singlePointTap_drawsDot_andShortArrowIsDropped() {
        val dotDoc =
            AnnotationDoc(
                strokes =
                    listOf(
                        SketchStroke(
                            id = "dot",
                            points = listOf(NormalizedPoint(0.5f, 0.5f)),
                            colorArgb = 0xFFFF8A2B.toInt(),
                            strokeWidthDp = 12f,
                            brushType = BrushType.INK_PEN,
                        ),
                    ),
            )
        val dotBmp = renderOnBlack(400, 400, dotDoc)
        try {
            val centerPixel = dotBmp.getPixel(200, 200)
            assertPixelsClose("Expected amber dot at tap point", 0xFFFF8A2B.toInt(), centerPixel, tolerance = 5)
        } finally {
            dotBmp.recycle()
        }

        val shortArrowPoints = listOf(NormalizedPoint(0.5f, 0.5f), NormalizedPoint(0.505f, 0.505f))
        assertFalse(renderer.isArrowLongEnough(shortArrowPoints, 400f, 400f))
        val shortArrowDoc =
            AnnotationDoc(
                strokes =
                    listOf(
                        SketchStroke(
                            id = "short_arrow",
                            points = shortArrowPoints,
                            colorArgb = 0xFFFFFFFF.toInt(),
                            strokeWidthDp = 8f,
                            brushType = BrushType.ARROW_CALLOUT,
                        ),
                    ),
            )
        val shortArrowBmp = renderOnBlack(400, 400, shortArrowDoc)
        try {
            assertFalse(
                "Short arrow should not draw any pixels",
                hasNonBlackPixelsInRegion(shortArrowBmp, 150, 150, 250, 250),
            )
        } finally {
            shortArrowBmp.recycle()
        }

        val longArrowPoints = listOf(NormalizedPoint(0.2f, 0.5f), NormalizedPoint(0.8f, 0.5f))
        assertTrue(renderer.isArrowLongEnough(longArrowPoints, 400f, 400f))
        val longArrowDoc =
            AnnotationDoc(
                strokes =
                    listOf(
                        SketchStroke(
                            id = "long_arrow",
                            points = longArrowPoints,
                            colorArgb = 0xFFFFFFFF.toInt(),
                            strokeWidthDp = 8f,
                            brushType = BrushType.ARROW_CALLOUT,
                        ),
                    ),
            )
        val longArrowBmp = renderOnBlack(400, 400, longArrowDoc)
        try {
            assertPixelsClose("Expected arrow shaft pixel", Color.WHITE, longArrowBmp.getPixel(200, 200), tolerance = 5)
        } finally {
            longArrowBmp.recycle()
        }
    }

    private fun renderOnBlack(
        width: Int,
        height: Int,
        doc: AnnotationDoc,
        stamp: String? = null,
    ): Bitmap = renderOnSolid(width, height, Color.BLACK, doc, stamp)

    private fun renderOnSolid(
        width: Int,
        height: Int,
        bgColor: Int,
        doc: AnnotationDoc,
        stamp: String? = null,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(bgColor)
        renderer.draw(canvas, doc, width.toFloat(), height.toFloat(), stamp)
        return bitmap
    }

    private fun hasNonBlackPixelsInRegion(
        bitmap: Bitmap,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ): Boolean {
        for (y in top until bottom) {
            for (x in left until right) {
                if (bitmap.getPixel(x, y) != Color.BLACK) return true
            }
        }
        return false
    }

    private fun colorDistance(
        a: Int,
        b: Int,
    ): Int =
        maxOf(
            abs(Color.red(a) - Color.red(b)),
            abs(Color.green(a) - Color.green(b)),
            abs(Color.blue(a) - Color.blue(b)),
        )

    private fun assertPixelsClose(
        message: String,
        expected: Int,
        actual: Int,
        tolerance: Int,
    ) {
        val dist = colorDistance(expected, actual)
        assertTrue(
            "$message: expected=#${Integer.toHexString(expected)}, actual=#${Integer.toHexString(actual)}, maxDelta=$dist",
            dist <= tolerance,
        )
    }
}
