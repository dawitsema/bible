package com.example.ui.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import com.example.data.user.ReaderTheme
import com.example.ui.screens.FocusGradientPalette
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.NightBg
import com.example.ui.theme.NightInk
import com.example.ui.theme.NightInkSecondary
import com.example.ui.theme.ParchmentBg
import com.example.ui.theme.ReaderFontStyle
import com.example.ui.theme.SepiaBg
import com.example.ui.theme.SepiaInk
import com.example.ui.theme.SepiaInkMuted
import com.example.ui.theme.scriptureFontResFor
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Renders a high-resolution 1080x1920 vertical verse picture matching the active
 * Focus Reel scenic background, theme scrim, and selected font style, and saves it
 * into the device's Pictures/Tik-Bible gallery album via MediaStore.
 */
object VerseImageExporter {
    private const val WIDTH = 1080
    private const val HEIGHT = 1920
    private const val ALBUM_FOLDER = "Tik-Bible"

    suspend fun saveVerseToGallery(
        context: Context,
        referenceText: String,
        verseNumber: String,
        verseText: String,
        palette: FocusGradientPalette,
        readerTheme: ReaderTheme,
        fontStyle: ReaderFontStyle,
        translationLabel: String = "1954",
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = renderVerseBitmap(
                context = context,
                referenceText = referenceText,
                verseNumber = verseNumber,
                verseText = verseText,
                palette = palette,
                readerTheme = readerTheme,
                fontStyle = fontStyle,
                translationLabel = translationLabel,
            )
            try {
                val safeRef = referenceText
                    .replace(Regex("[^A-Za-z0-9\\u1200-\\u137F_-]+"), "_")
                    .trim('_')
                    .take(40)
                    .ifBlank { "verse" }
                val fileName = "TikBible_${safeRef}_${System.currentTimeMillis()}.jpg"
                writeBitmapToGallery(context, bitmap, fileName)
            } finally {
                bitmap.recycle()
            }
        }
    }

    internal fun renderVerseBitmap(
        context: Context,
        referenceText: String,
        verseNumber: String,
        verseText: String,
        palette: FocusGradientPalette,
        readerTheme: ReaderTheme,
        fontStyle: ReaderFontStyle,
        translationLabel: String,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val isDark = readerTheme == ReaderTheme.DARK
        val veilColor = when (readerTheme) {
            ReaderTheme.LIGHT -> ParchmentBg.toArgb()
            ReaderTheme.SEPIA -> SepiaBg.toArgb()
            ReaderTheme.DARK -> NightBg.toArgb()
        }
        val inkColor = when (readerTheme) {
            ReaderTheme.LIGHT -> InkPrimary.toArgb()
            ReaderTheme.SEPIA -> SepiaInk.toArgb()
            ReaderTheme.DARK -> NightInk.toArgb()
        }
        val mutedColor = when (readerTheme) {
            ReaderTheme.LIGHT -> InkSecondary.toArgb()
            ReaderTheme.SEPIA -> SepiaInkMuted.toArgb()
            ReaderTheme.DARK -> NightInkSecondary.toArgb()
        }
        val topTint = (if (isDark) palette.topDark else palette.topLight).toArgb()
        val bottomTint = (if (isDark) palette.bottomDark else palette.bottomLight).toArgb()

        // 1. Center-cropped scenic background image (if present)
        val bgRes = palette.imageResId
        var drewPhoto = false
        if (bgRes != null) {
            val decoded = runCatching { BitmapFactory.decodeResource(context.resources, bgRes) }.getOrNull()
            if (decoded != null) {
                try {
                    drawCenterCrop(canvas, decoded, WIDTH, HEIGHT)
                    drewPhoto = true
                } finally {
                    decoded.recycle()
                }
            }
        }

        // 2. Vertical atmospheric scrim matching FocusReelReader
        val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                0f,
                HEIGHT.toFloat(),
                intArrayOf(
                    if (drewPhoto) withAlpha(topTint, if (isDark) 0.56f else 0.34f) else topTint,
                    if (drewPhoto) withAlpha(veilColor, if (isDark) 0.70f else 0.72f) else veilColor,
                    if (drewPhoto) withAlpha(veilColor, if (isDark) 0.70f else 0.72f) else veilColor,
                    if (drewPhoto) withAlpha(bottomTint, if (isDark) 0.68f else 0.42f) else bottomTint,
                ),
                floatArrayOf(0.0f, 0.34f, 0.68f, 1.0f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), scrimPaint)

        val refTypeface = loadTypeface(context, scriptureFontResFor(referenceText, fontStyle))
        val bodyTypeface = loadTypeface(context, scriptureFontResFor(verseText, fontStyle))
        val accentTypeface = loadTypeface(context, fontStyle.latinFontRes)

        // 3. Top reference pill
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(veilColor, 0.80f)
        }
        val refPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            textSize = 40f
            typeface = Typeface.create(refTypeface, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val refWidth = refPaint.measureText(referenceText)
        val pillPadH = 44f
        val pillHeight = 84f
        val pillTop = 180f
        val pillLeft = (WIDTH - refWidth) / 2f - pillPadH
        val pillRight = (WIDTH + refWidth) / 2f + pillPadH
        canvas.drawRoundRect(
            RectF(pillLeft.coerceAtLeast(80f), pillTop, pillRight.coerceAtMost(WIDTH - 80f), pillTop + pillHeight),
            pillHeight / 2f,
            pillHeight / 2f,
            pillPaint,
        )
        val refFontMetrics = refPaint.fontMetrics
        val refBaseline = pillTop + pillHeight / 2f - (refFontMetrics.ascent + refFontMetrics.descent) / 2f
        canvas.drawText(referenceText, WIDTH / 2f, refBaseline, refPaint)

        // 4. Centered verse text with auto-fit sizing so long verses never clip
        val contentWidth = WIDTH - 176
        val maxBodyHeight = (HEIGHT - 640).toFloat()
        var bodyTextSize = 62f
        var layout: StaticLayout
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColor
            typeface = bodyTypeface
        }
        while (true) {
            bodyPaint.textSize = bodyTextSize
            layout = buildStaticLayout(verseText, bodyPaint, contentWidth)
            if (layout.height <= maxBodyHeight || bodyTextSize <= 34f) {
                break
            }
            bodyTextSize -= 3f
        }

        // 5. Centered verse number directly above the body text
        val numPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedColor
            textSize = 48f
            typeface = Typeface.create(accentTypeface, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val blockHeight = 76f + layout.height
        val blockTop = ((HEIGHT - blockHeight) / 2f).coerceAtLeast(320f)
        canvas.drawText(verseNumber, WIDTH / 2f, blockTop + 42f, numPaint)

        canvas.save()
        canvas.translate((WIDTH - contentWidth) / 2f, blockTop + 76f)
        layout.draw(canvas)
        canvas.restore()

        // 6. Subtle footer watermark
        val footerText = "Tik-Bible  •  $translationLabel"
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = withAlpha(inkColor, 0.72f)
            textSize = 34f
            typeface = Typeface.create(accentTypeface, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.08f
        }
        canvas.drawText(footerText, WIDTH / 2f, HEIGHT - 132f, footerPaint)

        return bitmap
    }

    private fun writeBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
    ): Uri {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_PICTURES}/$ALBUM_FOLDER",
                )
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                values,
            ) ?: error("Could not create MediaStore entry")

            val out = resolver.openOutputStream(uri)
                ?: error("Could not open MediaStore output stream")
            out.use { stream ->
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)) {
                    "Bitmap compression failed"
                }
            }
            val publishValues = ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }
            resolver.update(uri, publishValues, null, null)
            uri
        } else {
            @Suppress("DEPRECATION")
            val picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            val appDir = File(picturesDir, ALBUM_FOLDER).apply { mkdirs() }
            val imageFile = File(appDir, fileName)
            FileOutputStream(imageFile).use { stream ->
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)) {
                    "Bitmap compression failed"
                }
            }
            MediaScannerConnection.scanFile(
                context,
                arrayOf(imageFile.absolutePath),
                arrayOf("image/jpeg"),
                null,
            )
            Uri.fromFile(imageFile)
        }
    }

    private fun drawCenterCrop(canvas: Canvas, src: Bitmap, dstWidth: Int, dstHeight: Int) {
        val srcRatio = src.width.toFloat() / src.height.toFloat()
        val dstRatio = dstWidth.toFloat() / dstHeight.toFloat()
        val srcRect = if (srcRatio > dstRatio) {
            val cropWidth = (src.height * dstRatio).toInt()
            val left = (src.width - cropWidth) / 2
            Rect(left, 0, left + cropWidth, src.height)
        } else {
            val cropHeight = (src.width / dstRatio).toInt()
            val top = (src.height - cropHeight) / 2
            Rect(0, top, src.width, top + cropHeight)
        }
        val dstRect = Rect(0, 0, dstWidth, dstHeight)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        canvas.drawBitmap(src, srcRect, dstRect, paint)
    }

    private fun buildStaticLayout(text: String, paint: TextPaint, width: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.42f)
            .setIncludePad(false)
            .build()

    private fun loadTypeface(context: Context, fontResId: Int): Typeface =
        runCatching { ResourcesCompat.getFont(context, fontResId) }.getOrNull() ?: Typeface.DEFAULT

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        return (color and 0x00FFFFFF) or (a shl 24)
    }
}
