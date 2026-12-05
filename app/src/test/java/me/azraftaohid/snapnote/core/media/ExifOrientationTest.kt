package me.azraftaohid.snapnote.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import me.azraftaohid.snapnote.core.common.AppResult
import me.azraftaohid.snapnote.core.model.CameraAspectRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExifOrientationTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var decoder: DefaultBoundedBitmapDecoder

    private enum class CornerColor {
        RED,
        GREEN,
        BLUE,
        YELLOW,
    }

    private data class OrientationExpectation(
        val exifOrientation: Int,
        val expectedWidth: Int,
        val expectedHeight: Int,
        val topLeft: CornerColor,
        val topRight: CornerColor,
        val bottomLeft: CornerColor,
        val bottomRight: CornerColor,
    )

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        decoder = DefaultBoundedBitmapDecoder(context, Dispatchers.IO)
    }

    @Test
    fun allEightExifOrientations_placeAllFourCornerPixelsCorrectly() =
        runBlocking {
            // Raw source image is 160x100 with 4 distinct quadrants:
            // TL = RED, TR = GREEN, BL = BLUE, BR = YELLOW
            val rawW = 160
            val rawH = 100

            val expectations =
                listOf(
                    OrientationExpectation(
                        exifOrientation = ExifInterface.ORIENTATION_NORMAL,
                        expectedWidth = rawW,
                        expectedHeight = rawH,
                        topLeft = CornerColor.RED,
                        topRight = CornerColor.GREEN,
                        bottomLeft = CornerColor.BLUE,
                        bottomRight = CornerColor.YELLOW,
                    ),
                    OrientationExpectation(
                        exifOrientation = ExifInterface.ORIENTATION_FLIP_HORIZONTAL,
                        expectedWidth = rawW,
                        expectedHeight = rawH,
                        topLeft = CornerColor.GREEN,
                        topRight = CornerColor.RED,
                        bottomLeft = CornerColor.YELLOW,
                        bottomRight = CornerColor.BLUE,
                    ),
                    OrientationExpectation(
                        exifOrientation = ExifInterface.ORIENTATION_ROTATE_180,
                        expectedWidth = rawW,
                        expectedHeight = rawH,
                        topLeft = CornerColor.YELLOW,
                        topRight = CornerColor.BLUE,
                        bottomLeft = CornerColor.GREEN,
                        bottomRight = CornerColor.RED,
                    ),
                    OrientationExpectation(
                        exifOrientation = ExifInterface.ORIENTATION_FLIP_VERTICAL,
                        expectedWidth = rawW,
                        expectedHeight = rawH,
                        topLeft = CornerColor.BLUE,
                        topRight = CornerColor.YELLOW,
                        bottomLeft = CornerColor.RED,
                        bottomRight = CornerColor.GREEN,
                    ),
                    OrientationExpectation(
                        exifOrientation = ExifInterface.ORIENTATION_TRANSPOSE,
                        expectedWidth = rawH,
                        expectedHeight = rawW,
                        topLeft = CornerColor.RED,
                        topRight = CornerColor.BLUE,
                        bottomLeft = CornerColor.GREEN,
                        bottomRight = CornerColor.YELLOW,
                    ),
                    OrientationExpectation(
                        exifOrientation = ExifInterface.ORIENTATION_ROTATE_90,
                        expectedWidth = rawH,
                        expectedHeight = rawW,
                        topLeft = CornerColor.BLUE,
                        topRight = CornerColor.RED,
                        bottomLeft = CornerColor.YELLOW,
                        bottomRight = CornerColor.GREEN,
                    ),
                    OrientationExpectation(
                        exifOrientation = ExifInterface.ORIENTATION_TRANSVERSE,
                        expectedWidth = rawH,
                        expectedHeight = rawW,
                        topLeft = CornerColor.YELLOW,
                        topRight = CornerColor.GREEN,
                        bottomLeft = CornerColor.BLUE,
                        bottomRight = CornerColor.RED,
                    ),
                    OrientationExpectation(
                        exifOrientation = ExifInterface.ORIENTATION_ROTATE_270,
                        expectedWidth = rawH,
                        expectedHeight = rawW,
                        topLeft = CornerColor.GREEN,
                        topRight = CornerColor.YELLOW,
                        bottomLeft = CornerColor.RED,
                        bottomRight = CornerColor.BLUE,
                    ),
                )

            for (spec in expectations) {
                val jpeg = writeQuadrantJpeg(rawW, rawH, spec.exifOrientation)
                val result = decoder.decodeFile(jpeg, CameraAspectRatio.FULL)
                assertTrue("Decode failed for orientation ${spec.exifOrientation}", result is AppResult.Success)
                val decoded = (result as AppResult.Success).value
                try {
                    assertEquals(
                        "Width mismatch for orientation ${spec.exifOrientation}",
                        spec.expectedWidth,
                        decoded.width,
                    )
                    assertEquals(
                        "Height mismatch for orientation ${spec.exifOrientation}",
                        spec.expectedHeight,
                        decoded.height,
                    )

                    val insetX = decoded.width / 4
                    val insetY = decoded.height / 4
                    assertEquals(
                        "TL mismatch for orientation ${spec.exifOrientation}",
                        spec.topLeft,
                        classifyColor(decoded.bitmap.getPixel(insetX, insetY)),
                    )
                    assertEquals(
                        "TR mismatch for orientation ${spec.exifOrientation}",
                        spec.topRight,
                        classifyColor(decoded.bitmap.getPixel(decoded.width - insetX, insetY)),
                    )
                    assertEquals(
                        "BL mismatch for orientation ${spec.exifOrientation}",
                        spec.bottomLeft,
                        classifyColor(decoded.bitmap.getPixel(insetX, decoded.height - insetY)),
                    )
                    assertEquals(
                        "BR mismatch for orientation ${spec.exifOrientation}",
                        spec.bottomRight,
                        classifyColor(decoded.bitmap.getPixel(decoded.width - insetX, decoded.height - insetY)),
                    )
                } finally {
                    decoded.bitmap.recycle()
                }
            }
        }

    private fun writeQuadrantJpeg(
        width: Int,
        height: Int,
        exifOrientation: Int,
    ): File {
        val file = tempFolder.newFile("exif_$exifOrientation.jpg")
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            val paint = Paint()
            val halfW = width / 2f
            val halfH = height / 2f
            paint.color = Color.RED
            canvas.drawRect(0f, 0f, halfW, halfH, paint)
            paint.color = Color.GREEN
            canvas.drawRect(halfW, 0f, width.toFloat(), halfH, paint)
            paint.color = Color.BLUE
            canvas.drawRect(0f, halfH, halfW, height.toFloat(), paint)
            paint.color = Color.YELLOW
            canvas.drawRect(halfW, halfH, width.toFloat(), height.toFloat(), paint)
            FileOutputStream(file).use { out ->
                assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 100, out))
            }
        } finally {
            bitmap.recycle()
        }

        ExifInterface(file).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, exifOrientation.toString())
            saveAttributes()
        }
        return file
    }

    private fun classifyColor(pixel: Int): CornerColor {
        val r = Color.red(pixel)
        val g = Color.green(pixel)
        val b = Color.blue(pixel)
        return when {
            r > 180 && g > 180 && b < 100 -> CornerColor.YELLOW
            r > 180 && g < 100 && b < 100 -> CornerColor.RED
            g > 180 && r < 100 && b < 100 -> CornerColor.GREEN
            b > 180 && r < 100 && g < 100 -> CornerColor.BLUE
            else -> error("Unexpected pixel color rgb=($r,$g,$b)")
        }
    }
}
