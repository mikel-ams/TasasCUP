package com.example.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.repository.RatesBundle
import com.example.domain.model.RateEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.ceil

data class SummaryImagePalette(
    val canvasBackground: Int,
    val cardGradientStart: Int,
    val cardGradientEnd: Int,
    val onCard: Int,
    val onCardMuted: Int,
    val accent: Int,
    val onAccent: Int,
    val pillSurface: Int,
    val divider: Int,
    val trendUp: Int,
    val trendDown: Int,
    val trendNeutral: Int,
    val useGranateIcon: Boolean = false
)

object SummaryImageSharer {
    private const val SHARED_SUMMARY_DIR = "shared_summary"
    private const val SUMMARY_FILE_NAME = "elCAMBIO-resumen.png"
    private const val IMAGE_WIDTH_PX = 1080

    suspend fun renderAndSaveSummaryPng(
        context: Context,
        bundle: RatesBundle,
        primaryCode: String,
        palette: SummaryImagePalette
    ): File? = withContext(Dispatchers.IO) {
        if (bundle.informal.isEmpty()) return@withContext null
        runCatching {
            val bitmap = renderSummaryBitmap(
                context = context,
                bundle = bundle,
                primaryCode = primaryCode,
                palette = palette
            )
            try {
                val targetDir = File(context.cacheDir, SHARED_SUMMARY_DIR).apply { mkdirs() }
                val outFile = File(targetDir, SUMMARY_FILE_NAME)
                FileOutputStream(outFile).use { stream ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                        throw java.io.IOException("Unable to encode summary")
                    }
                }
                outFile
            } finally {
                bitmap.recycle()
            }
        }.getOrNull()
    }

    fun uriForSummaryFile(context: Context, file: File): Uri =
        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )

    fun buildShareImageIntent(context: Context, imageFile: File, subject: String): Intent {
        val uri = uriForSummaryFile(context, imageFile)
        return Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            clipData = ClipData.newRawUri(subject, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    suspend fun shareSummaryImage(
        context: Context,
        bundle: RatesBundle,
        primaryCode: String,
        palette: SummaryImagePalette,
        chooserTitle: String,
        errorMessage: String
    ) {
        val pngFile = renderAndSaveSummaryPng(context, bundle, primaryCode, palette)
        if (pngFile == null) {
            Toast.makeText(context, errorMessage, Toast.LENGTH_SHORT).show()
            return
        }
        val appName = context.getString(R.string.app_name)
        val shareIntent = runCatching {
            buildShareImageIntent(context, pngFile, appName)
        }.getOrNull()
        if (shareIntent == null) {
            Toast.makeText(context, errorMessage, Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
            val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(chooser)
        }.onFailure {
            Toast.makeText(context, errorMessage, Toast.LENGTH_SHORT).show()
        }
    }

    private fun renderSummaryBitmap(
        context: Context,
        bundle: RatesBundle,
        primaryCode: String,
        palette: SummaryImagePalette
    ): Bitmap {
        val primary = bundle.informal.firstOrNull { it.code.equals(primaryCode, ignoreCase = true) }
            ?: bundle.informal.first()
        val secondary = bundle.informal
            .filter { it.code != primary.code }
            .take(8)

        val outerPad = 44f
        val innerPad = 56f
        val rowHeight = 108f
        val rowGap = 20f
        val gridRows = if (secondary.isEmpty()) 0 else ceil(secondary.size / 2.0).toInt()
        val gridHeight = if (gridRows == 0) 0f else (gridRows * rowHeight + (gridRows - 1) * rowGap + 48f)
        val cardHeight = 468f + gridHeight + 128f
        val totalHeight = (cardHeight + outerPad * 2f).toInt()

        val bitmap = Bitmap.createBitmap(IMAGE_WIDTH_PX, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(palette.canvasBackground)

        val cardRect = RectF(outerPad, outerPad, IMAGE_WIDTH_PX - outerPad, outerPad + cardHeight)
        val cardRadius = 64f
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cardRect.left,
                cardRect.top,
                cardRect.right,
                cardRect.bottom,
                palette.cardGradientStart,
                palette.cardGradientEnd,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(cardRect, cardRadius, cardRadius, cardPaint)

        // Borde especular superior sutil similar a glassTopHighlight
        val borderPath = Path().apply {
            addRoundRect(cardRect, cardRadius, cardRadius, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(borderPath)
        val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            shader = LinearGradient(
                0f,
                cardRect.top,
                0f,
                cardRect.top + 140f,
                Color.argb(140, 255, 255, 255),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(cardRect, cardRadius, cardRadius, highlightPaint)
        canvas.restore()

        val baseTypeface = runCatching {
            ResourcesCompat.getFont(context, R.font.google_sans_flex_variable)
        }.getOrNull() ?: Typeface.DEFAULT
        val boldTypeface = Typeface.create(baseTypeface, Typeface.BOLD)
        val semiBoldTypeface = Typeface.create(baseTypeface, Typeface.BOLD)

        val contentLeft = cardRect.left + innerPad
        val contentRight = cardRect.right - innerPad
        val topY = cardRect.top + innerPad

        // Badge de marca elCAMBIO
        val badgeSize = 84f
        val badgeRect = RectF(contentLeft, topY, contentLeft + badgeSize, topY + badgeSize)
        val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor(if (palette.useGranateIcon) "#FDF2F4" else "#EBF3FD")
        }
        canvas.drawRoundRect(badgeRect, 24f, 24f, badgeBgPaint)
        val badgeRes = if (palette.useGranateIcon) R.drawable.ic_brand_badge_granate else R.drawable.ic_brand_badge
        ContextCompat.getDrawable(context, badgeRes)?.let { drawable ->
            val inset = 6
            drawable.setBounds(
                badgeRect.left.toInt() + inset,
                badgeRect.top.toInt() + inset,
                badgeRect.right.toInt() - inset,
                badgeRect.bottom.toInt() - inset
            )
            drawable.draw(canvas)
        }

        val appName = context.getString(R.string.app_name)
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onCard
            textSize = 40f
            typeface = boldTypeface
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onCardMuted
            textSize = 26f
            typeface = baseTypeface
        }
        val sourceStr = Formatters.sourceLabel(context, bundle.informalSource)
        val tsStr = bundle.informalTimestamp?.let { Formatters.formatDateTime(it) } ?: "--"
        canvas.drawText(appName, badgeRect.right + 24f, topY + 38f, titlePaint)
        canvas.drawText(tsStr, badgeRect.right + 24f, topY + 74f, subtitlePaint)

        // Etiqueta "<DIVISA> · Moneda principal"
        val primaryPillLabel = formatPrimaryPillLabel(
            primaryCode = primary.code,
            baseLabel = context.getString(R.string.home_hero_currency_label)
        )
        val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onAccent
            textSize = 22f
            typeface = semiBoldTypeface
        }
        val pillW = pillTextPaint.measureText(primaryPillLabel) + 40f
        val pillH = 48f
        val pillRect = RectF(contentRight - pillW, topY + 18f, contentRight, topY + 18f + pillH)
        val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.accent }
        canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, pillBgPaint)
        canvas.drawText(primaryPillLabel, pillRect.left + 20f, pillRect.centerY() + 8f, pillTextPaint)

        // Línea de moneda principal y delta
        val currencyLineY = topY + 168f
        val currencyTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onCard
            textSize = 36f
            typeface = semiBoldTypeface
        }
        val primaryTitle = "1 ${Formatters.currencyShortCode(primary.code)} · ${primary.name}"
        canvas.drawText(primaryTitle, contentLeft, currencyLineY, currencyTitlePaint)
        drawDeltaPill(
            canvas = canvas,
            entry = primary,
            rightX = contentRight,
            centerY = currencyLineY - 10f,
            palette = palette,
            typeface = boldTypeface
        )

        // Número principal gigante estilo HeroRateCard
        val numberStr = Formatters.formatCup(primary.cup)
        val ratePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onCard
            textSize = 152f
            typeface = boldTypeface
            fontFeatureSettings = "tnum"
        }
        val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onCardMuted
            textSize = 44f
            typeface = baseTypeface
        }
        val rateBaselineY = currencyLineY + 148f
        canvas.drawText(numberStr, contentLeft, rateBaselineY, ratePaint)
        val numberWidth = ratePaint.measureText(numberStr)
        canvas.drawText(context.getString(R.string.home_cup_unit), contentLeft + numberWidth + 18f, rateBaselineY - 8f, unitPaint)

        // Divisor sutil y cuadrícula de divisas secundarias
        var cursorY = rateBaselineY + 46f
        if (secondary.isNotEmpty()) {
            val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.divider
                strokeWidth = 2f
            }
            canvas.drawLine(contentLeft, cursorY, contentRight, cursorY, divPaint)
            cursorY += 36f

            val colGap = 20f
            val colWidth = (contentRight - contentLeft - colGap) / 2f
            val itemBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.pillSurface }
            val codePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.onCard
                textSize = 30f
                typeface = boldTypeface
            }
            val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.onCard
                textSize = 34f
                typeface = boldTypeface
                fontFeatureSettings = "tnum"
            }

            secondary.forEachIndexed { index, entry ->
                val row = index / 2
                val col = index % 2
                val left = contentLeft + col * (colWidth + colGap)
                val top = cursorY + row * (rowHeight + rowGap)
                val rect = RectF(left, top, left + colWidth, top + rowHeight)
                canvas.drawRoundRect(rect, 28f, 28f, itemBgPaint)

                canvas.drawText(Formatters.currencyShortCode(entry.code), left + 26f, top + 44f, codePaint)
                canvas.drawText("${Formatters.formatCup(entry.cup)} CUP", left + 26f, top + 86f, valuePaint)

                val deltaColor = deltaColorFor(entry.delta24h, palette)
                val deltaText = Formatters.formatDelta(entry.delta24h)
                val smallDeltaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = deltaColor
                    textSize = 24f
                    typeface = boldTypeface
                    fontFeatureSettings = "tnum"
                    textAlign = Paint.Align.RIGHT
                }
                canvas.drawText(deltaText, rect.right - 24f, top + 44f, smallDeltaPaint)
            }
            cursorY += gridRows * (rowHeight + rowGap) - rowGap + 30f
        } else {
            cursorY += 16f
        }

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onCardMuted
            textSize = 24f
            typeface = baseTypeface
            textAlign = Paint.Align.CENTER
        }
        val footerSourcePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.onCardMuted
            textSize = 22f
            typeface = baseTypeface
            textAlign = Paint.Align.CENTER
        }
        val footerText = "$appName · ${context.getString(R.string.home_subtitle)}"
        val footerSourceText = context.getString(R.string.share_summary_source_footer, sourceStr)
        canvas.drawText(footerText, cardRect.centerX(), cardRect.bottom - 68f, footerPaint)
        canvas.drawText(footerSourceText, cardRect.centerX(), cardRect.bottom - 34f, footerSourcePaint)

        return bitmap
    }

    internal fun formatPrimaryPillLabel(primaryCode: String, baseLabel: String): String =
        "${Formatters.currencyShortCode(primaryCode)} · $baseLabel"

    private fun drawDeltaPill(
        canvas: Canvas,
        entry: RateEntry,
        rightX: Float,
        centerY: Float,
        palette: SummaryImagePalette,
        typeface: Typeface
    ) {
        val deltaColor = deltaColorFor(entry.delta24h, palette)
        val prefix = when {
            entry.delta24h == null -> ""
            entry.delta24h > 0.005 -> "▲ "
            entry.delta24h < -0.005 -> "▼ "
            else -> "• "
        }
        val label = "$prefix${Formatters.formatDelta(entry.delta24h)}"
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = deltaColor
            textSize = 28f
            this.typeface = typeface
            fontFeatureSettings = "tnum"
        }
        val w = textPaint.measureText(label) + 42f
        val h = 54f
        val rect = RectF(rightX - w, centerY - h / 2f, rightX, centerY + h / 2f)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.pillSurface }
        canvas.drawRoundRect(rect, h / 2f, h / 2f, bgPaint)
        canvas.drawText(label, rect.left + 21f, rect.centerY() + 10f, textPaint)
    }

    private fun deltaColorFor(delta: Double?, palette: SummaryImagePalette): Int = when {
        delta == null || abs(delta) <= 0.005 -> palette.trendNeutral
        delta > 0.005 -> palette.trendUp
        else -> palette.trendDown
    }
}
