package com.example.widget

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.PreviewSizeMode
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity as appWidgetActionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.material3.ColorProviders
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.example.MainActivity
import com.example.R
import com.example.data.local.db.TasasDatabase
import com.example.data.local.prefs.UserPreferencesStore
import com.example.data.remote.parser.ElToqueWebParser
import com.example.data.repository.RatesRepository
import com.example.data.repository.WidgetUpdater
import com.example.domain.model.AppAccentPalette
import com.example.domain.model.DataSourceType
import com.example.domain.model.RateEntry
import com.example.domain.model.RateHistoryPoint
import com.example.ui.theme.accentPrimaryColorInt
import com.example.ui.theme.darkColorSchemeFor
import com.example.ui.theme.lightColorSchemeFor
import com.example.util.Formatters
import com.example.worker.SyncScheduler
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun database(): TasasDatabase
    fun preferencesStore(): UserPreferencesStore
    fun syncScheduler(): SyncScheduler
    fun ratesRepository(): RatesRepository
}

@Singleton
class GlanceWidgetUpdater @Inject constructor(
    @ApplicationContext private val context: Context
) : WidgetUpdater {
    override suspend fun updateAllWidgets() {
        TasasGlanceWidget().updateAll(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            runCatching {
                GlanceAppWidgetManager(context).setWidgetPreviews(TasasWidgetReceiver::class)
            }
        }
    }
}

/**
 * Coordina el refresco manual del widget garantizando que el indicador de carga
 * siempre vuelva a `false` incluso ante errores de red, fallos de actualización de
 * RemoteViews o cancelación de corrutinas.
 */
object WidgetRefreshCoordinator {
    suspend fun runRefresh(
        setWidgetLoading: suspend (Boolean) -> Unit,
        updateWidgets: suspend () -> Unit,
        syncAction: suspend () -> Unit
    ) {
        try {
            setWidgetLoading(true)
            runCatchingIgnoreCancellation { updateWidgets() }
            syncAction()
        } finally {
            withContext(NonCancellable) {
                runCatching { setWidgetLoading(false) }
                runCatching { updateWidgets() }
            }
        }
    }

    private suspend inline fun runCatchingIgnoreCancellation(block: () -> Unit) {
        try {
            block()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Un error pintando el estado intermedio no debe abortar la sincronización ni la limpieza.
        }
    }
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val entryPoint = EntryPointAccessors.fromApplication(context, WidgetEntryPoint::class.java)
        val prefs = entryPoint.preferencesStore()
        WidgetRefreshCoordinator.runRefresh(
            setWidgetLoading = { loading -> prefs.setWidgetLoading(loading) },
            updateWidgets = { TasasGlanceWidget().updateAll(context) },
            syncAction = { entryPoint.ratesRepository().syncRates(forceRefresh = true) }
        )
    }
}

class CycleCurrencyAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val entryPoint = EntryPointAccessors.fromApplication(context, WidgetEntryPoint::class.java)
        val prefs = entryPoint.preferencesStore()
        val dao = entryPoint.database().tasasDao()
        val current = prefs.getPreferencesOnce().primaryCurrency
        val codes = dao.getLatestInformalSnapshotOnce()
            ?.informalRates
            ?.map { it.code }
            ?.distinct()
            ?.ifEmpty { null }
            ?: listOf("USD", "EUR", "CLA", "MLC", "CAD", "ZELLE")

        val idx = codes.indexOf(current)
        val next = codes[(idx + 1) % codes.size]
        prefs.setPrimaryCurrency(next)
        runCatching { TasasGlanceWidget().updateAll(context) }
    }
}

class TasasWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TasasGlanceWidget()
}

internal enum class WidgetLayoutBucket {
    SIZE_3X1,
    SIZE_4X1,
    SIZE_3X2,
    SIZE_4X2,
    SIZE_4X3
}

internal fun selectWidgetLayoutBucket(size: DpSize): WidgetLayoutBucket {
    val isOneRow = size.height < 110.dp
    val isThreeRows = size.height >= 195.dp
    val isFourCols = size.width >= 275.dp
    return when {
        isOneRow && !isFourCols -> WidgetLayoutBucket.SIZE_3X1
        isOneRow && isFourCols -> WidgetLayoutBucket.SIZE_4X1
        isThreeRows && isFourCols -> WidgetLayoutBucket.SIZE_4X3
        !isFourCols -> WidgetLayoutBucket.SIZE_3X2
        else -> WidgetLayoutBucket.SIZE_4X2
    }
}

internal fun shouldShowWidgetTrend(bucket: WidgetLayoutBucket): Boolean =
    bucket == WidgetLayoutBucket.SIZE_4X3

internal fun selectWidgetTimestamp(
    size: DpSize,
    micro: String,
    short: String,
    full: String
): String = when {
    size.width < 245.dp -> micro
    size.width < 300.dp -> short
    else -> full
}

internal fun selectWidgetVisibleSecondaryRows(size: DpSize): Int = when (selectWidgetLayoutBucket(size)) {
    WidgetLayoutBucket.SIZE_3X1 -> 1
    WidgetLayoutBucket.SIZE_4X1 -> 2
    WidgetLayoutBucket.SIZE_3X2 -> if (size.height >= 166.dp) 4 else 2
    WidgetLayoutBucket.SIZE_4X2 -> if (size.height >= 165.dp) 4 else 3
    WidgetLayoutBucket.SIZE_4X3 -> if (size.height >= 248.dp) 4 else 3
}

data class WidgetUiData(
    val primaryCode: String,
    val rates: List<RateEntry>,
    val source: DataSourceType,
    val microTimestampText: String,
    val shortTimestampText: String,
    val fullTimestampText: String,
    val isLoading: Boolean,
    val useDynamicColor: Boolean = false,
    val accentPalette: AppAccentPalette = AppAccentPalette.CARIBE_TEAL,
    val historyPoints: List<RateHistoryPoint>
)

class TasasGlanceWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override val previewSizeMode: PreviewSizeMode = SizeMode.Responsive(
        setOf(
            DpSize(220.dp, 64.dp),
            DpSize(316.dp, 64.dp),
            DpSize(220.dp, 144.dp),
            DpSize(316.dp, 148.dp),
            DpSize(316.dp, 232.dp)
        )
    )

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val now = ZonedDateTime.now(ElToqueWebParser.HAVANA)
        val sampleRates = listOf(
            RateEntry("USD", "Dólar Estadounidense", 970.00, 3.50, now, "web"),
            RateEntry("EUR", "Euro", 1015.00, -1.20, now, "web"),
            RateEntry("CLA", "Clásica", 960.00, 2.10, now, "web"),
            RateEntry("MLC", "Moneda Libremente Convertible", 640.36, -1.80, now, "web")
        )
        val sampleHistory = listOf(952.0, 958.0, 961.5, 966.0, 964.0, 970.0).mapIndexed { i, v ->
            RateHistoryPoint(
                code = "USD",
                cup = v,
                delta24h = null,
                timestampEpochMillis = now.minusDays((5 - i).toLong()).toInstant().toEpochMilli(),
                source = "web"
            )
        }
        val previewData = WidgetUiData(
            primaryCode = "USD",
            rates = sampleRates,
            source = DataSourceType.WEB,
            microTimestampText = Formatters.formatMicroDateTime(now),
            shortTimestampText = Formatters.formatShort24hDateTime(now),
            fullTimestampText = Formatters.formatCompactDateTime(now),
            isLoading = false,
            useDynamicColor = false,
            accentPalette = AppAccentPalette.CARIBE_TEAL,
            historyPoints = sampleHistory
        )
        provideContent {
            WidgetThemeWrapper(
                useDynamicColor = false,
                accentPalette = AppAccentPalette.CARIBE_TEAL
            ) {
                TasasWidgetContent(previewData)
            }
        }
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val entryPoint = EntryPointAccessors.fromApplication(context, WidgetEntryPoint::class.java)
        val prefsStore = entryPoint.preferencesStore()
        val dao = entryPoint.database().tasasDao()

        val prefs = prefsStore.getPreferencesOnce()
        val isLoading = prefsStore.isWidgetLoadingFlow.first()
        val latest = dao.getLatestInformalSnapshotOnce()

        val rates = latest?.informalRates.orEmpty().map { entity ->
            RateEntry(
                code = entity.code,
                name = entity.name,
                cup = entity.cup,
                delta24h = entity.delta24h,
                timestamp = Instant.ofEpochMilli(entity.timestampEpochMillis)
                    .atZone(ElToqueWebParser.HAVANA),
                source = entity.source,
                isApproximateTimestamp = entity.isApproximateTimestamp
            )
        }
        val source = latest?.snapshot?.source?.let(DataSourceType::fromId) ?: DataSourceType.WEB
        val zonedTimestamp = latest?.snapshot?.informalTimestampEpochMillis?.let {
            Instant.ofEpochMilli(it).atZone(ElToqueWebParser.HAVANA)
        }
        val microTs = zonedTimestamp?.let(Formatters::formatMicroDateTime) ?: "--"
        val shortTs = zonedTimestamp?.let(Formatters::formatShort24hDateTime) ?: "--"
        val fullTs = zonedTimestamp?.let(Formatters::formatCompactDateTime) ?: "--"

        val primaryCode = prefs.primaryCurrency
        val history = dao.observeHistoryForCurrency(primaryCode).first().takeLast(14).map {
            RateHistoryPoint(
                code = it.code,
                cup = it.cup,
                delta24h = it.delta24h,
                timestampEpochMillis = it.timestampEpochMillis,
                source = it.source
            )
        }

        val data = WidgetUiData(
            primaryCode = primaryCode,
            rates = rates,
            source = source,
            microTimestampText = microTs,
            shortTimestampText = shortTs,
            fullTimestampText = fullTs,
            isLoading = isLoading,
            useDynamicColor = prefs.useDynamicColor,
            accentPalette = prefs.accentPalette,
            historyPoints = history
        )

        provideContent {
            WidgetThemeWrapper(
                useDynamicColor = data.useDynamicColor,
                accentPalette = data.accentPalette
            ) {
                TasasWidgetContent(data)
            }
        }
    }
}

@Composable
private fun WidgetThemeWrapper(
    useDynamicColor: Boolean,
    accentPalette: AppAccentPalette,
    content: @Composable () -> Unit
) {
    val nativeProviders = ColorProviders(
        light = lightColorSchemeFor(accentPalette),
        dark = darkColorSchemeFor(accentPalette)
    )
    if (useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        GlanceTheme(content = content)
    } else {
        GlanceTheme(colors = nativeProviders, content = content)
    }
}

@Composable
private fun TasasWidgetContent(data: WidgetUiData) {
    val size = LocalSize.current
    val context = LocalContext.current
    val bucket = selectWidgetLayoutBucket(size)

    if (data.rates.isEmpty()) {
        EmptyWidgetLayout(
            isShort = size.height < 110.dp,
            isLoading = data.isLoading,
            context = context
        )
        return
    }

    when (bucket) {
        WidgetLayoutBucket.SIZE_3X1 -> Strip3x1Widget(data, context, size)
        WidgetLayoutBucket.SIZE_4X1 -> Strip4x1Widget(data, context, size)
        WidgetLayoutBucket.SIZE_3X2 -> Medium3x2Widget(data, context, size)
        WidgetLayoutBucket.SIZE_4X2 -> Wide4x2Widget(data, context, size)
        WidgetLayoutBucket.SIZE_4X3 -> Dashboard4x3Widget(data, context, size)
    }
}

@Composable
private fun EmptyWidgetLayout(
    isShort: Boolean,
    isLoading: Boolean,
    context: Context
) {
    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .cornerRadius(24.dp)
            .padding(horizontal = 14.dp, vertical = if (isShort) 8.dp else 14.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BrandBadgeIcon(size = if (isShort) 22.dp else 28.dp)
        Spacer(modifier = GlanceModifier.width(10.dp))
        Text(
            text = if (isLoading) context.getString(R.string.widget_loading)
            else context.getString(R.string.widget_no_data),
            style = TextStyle(
                color = GlanceTheme.colors.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            ),
            modifier = GlanceModifier.defaultWeight(),
            maxLines = 2
        )
        Spacer(modifier = GlanceModifier.width(8.dp))
        RefreshButton(isLoading = isLoading, context = context, buttonSize = 28.dp)
    }
}

/** 3x1: banda compacta de 2 tarjetas encabezadas por la moneda principal (sin tendencia) */
@Composable
private fun Strip3x1Widget(data: WidgetUiData, context: Context, size: DpSize) {
    val ordered = buildOrderedRates(data)
    val primary = ordered.first()
    val secondary = ordered.getOrNull(1)
    val shortSource = Formatters.sourceShortLabel(context, data.source)
    val headerStatus = if (data.isLoading) {
        context.getString(R.string.widget_loading)
    } else {
        "$shortSource · ${data.microTimestampText}"
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .cornerRadius(22.dp)
            .padding(horizontal = 9.dp, vertical = 6.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BrandBadgeIcon(size = 14.dp)
            Spacer(modifier = GlanceModifier.width(5.dp))
            Text(
                text = headerStatus,
                style = TextStyle(
                    color = GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Medium
                ),
                modifier = GlanceModifier.defaultWeight(),
                maxLines = 1
            )
            Spacer(modifier = GlanceModifier.width(4.dp))
            RefreshButton(isLoading = data.isLoading, context = context, buttonSize = 22.dp)
        }

        Spacer(modifier = GlanceModifier.height(4.dp))

        Row(
            modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WidgetCompactMiniCard(
                rate = primary,
                isPrimary = true,
                showDelta = size.width >= 238.dp && secondary == null,
                modifier = GlanceModifier.defaultWeight().fillMaxHeight()
                    .clickable(actionRunCallback<CycleCurrencyAction>())
            )
            if (secondary != null) {
                Spacer(modifier = GlanceModifier.width(5.dp))
                WidgetCompactMiniCard(
                    rate = secondary,
                    isPrimary = false,
                    showDelta = false,
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight()
                )
            }
        }
    }
}

/** 4x1: fila horizontal de hasta 3 tarjetas encabezadas por la moneda principal (sin tendencia) */
@Composable
private fun Strip4x1Widget(data: WidgetUiData, context: Context, size: DpSize) {
    val ordered = buildOrderedRates(data)
    val primary = ordered.first()
    val secondary1 = ordered.getOrNull(1)
    val secondary2 = ordered.getOrNull(2)
    val shortSource = Formatters.sourceShortLabel(context, data.source)
    val tsText = selectWidgetTimestamp(
        size = size,
        micro = data.microTimestampText,
        short = data.shortTimestampText,
        full = data.fullTimestampText
    )

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .cornerRadius(22.dp)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SourceBadgeWithIcon(
                label = "TasasCUP · $shortSource",
                modifier = GlanceModifier.defaultWeight()
            )
            Spacer(modifier = GlanceModifier.width(6.dp))
            Text(
                text = if (data.isLoading) context.getString(R.string.widget_loading) else tsText,
                style = TextStyle(
                    color = GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 9.5.sp
                ),
                maxLines = 1
            )
            Spacer(modifier = GlanceModifier.width(6.dp))
            ConverterShortcutPill(context = context, compact = true)
            Spacer(modifier = GlanceModifier.width(5.dp))
            RefreshButton(isLoading = data.isLoading, context = context, buttonSize = 24.dp)
        }

        Spacer(modifier = GlanceModifier.height(5.dp))

        Row(
            modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WidgetCompactMiniCard(
                rate = primary,
                isPrimary = true,
                showDelta = size.width >= 305.dp,
                modifier = GlanceModifier.defaultWeight().fillMaxHeight()
                    .clickable(actionRunCallback<CycleCurrencyAction>())
            )
            if (secondary1 != null) {
                Spacer(modifier = GlanceModifier.width(5.dp))
                WidgetCompactMiniCard(
                    rate = secondary1,
                    isPrimary = false,
                    showDelta = false,
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight()
                )
            }
            if (secondary2 != null) {
                Spacer(modifier = GlanceModifier.width(5.dp))
                WidgetCompactMiniCard(
                    rate = secondary2,
                    isPrimary = false,
                    showDelta = false,
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight()
                )
            }
        }
    }
}

/** 3x2: tarjeta destacada de moneda principal + grilla de tarjetas secundarias (sin tendencia) */
@Composable
private fun Medium3x2Widget(data: WidgetUiData, context: Context, size: DpSize) {
    val ordered = buildOrderedRates(data)
    val primary = ordered.first()
    val secondaryCount = selectWidgetVisibleSecondaryRows(size)
    val secondaries = ordered.drop(1).take(secondaryCount)
    val shortSource = Formatters.sourceShortLabel(context, data.source)
    val footerText = when {
        data.isLoading -> context.getString(R.string.widget_loading)
        else -> "$shortSource · ${selectWidgetTimestamp(size, data.microTimestampText, data.shortTimestampText, data.fullTimestampText)}"
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .cornerRadius(24.dp)
            .padding(11.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.Top
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SourceBadgeWithIcon(
                label = "TasasCUP · $shortSource",
                modifier = GlanceModifier.defaultWeight()
            )
            Spacer(modifier = GlanceModifier.width(6.dp))
            ConverterShortcutPill(context = context, compact = true)
            Spacer(modifier = GlanceModifier.width(5.dp))
            RefreshButton(isLoading = data.isLoading, context = context, buttonSize = 26.dp)
        }

        Spacer(modifier = GlanceModifier.height(6.dp))

        // Tarjeta destacada de la moneda predeterminada
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(GlanceTheme.colors.primaryContainer)
                .cornerRadius(16.dp)
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .clickable(actionRunCallback<CycleCurrencyAction>()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                CycleCurrencyPill(code = primary.code, compact = true)
                primary.delta24h?.let { delta ->
                    Text(
                        text = formatDeltaArrow(delta),
                        style = TextStyle(
                            color = if (delta < 0) GlanceTheme.colors.error else GlanceTheme.colors.onPrimaryContainer,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1,
                        modifier = GlanceModifier.padding(top = 3.dp)
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = Formatters.formatCup(primary.cup),
                    style = TextStyle(
                        color = GlanceTheme.colors.onPrimaryContainer,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                Text(
                    text = "$ ${context.getString(R.string.home_cup_unit)}",
                    style = TextStyle(
                        color = GlanceTheme.colors.onPrimaryContainer,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1
                )
            }
        }

        if (secondaries.isNotEmpty()) {
            Spacer(modifier = GlanceModifier.height(6.dp))
            val firstRow = secondaries.take(2)
            val secondRow = secondaries.drop(2).take(2)
            Column(
                modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WidgetCompactMiniCard(
                        rate = firstRow[0],
                        isPrimary = false,
                        showDelta = size.width >= 245.dp,
                        modifier = GlanceModifier.defaultWeight().fillMaxHeight()
                    )
                    if (firstRow.size > 1) {
                        Spacer(modifier = GlanceModifier.width(5.dp))
                        WidgetCompactMiniCard(
                            rate = firstRow[1],
                            isPrimary = false,
                            showDelta = size.width >= 245.dp,
                            modifier = GlanceModifier.defaultWeight().fillMaxHeight()
                        )
                    }
                }
                if (secondRow.isNotEmpty()) {
                    Spacer(modifier = GlanceModifier.height(5.dp))
                    Row(
                        modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WidgetCompactMiniCard(
                            rate = secondRow[0],
                            isPrimary = false,
                            showDelta = false,
                            modifier = GlanceModifier.defaultWeight().fillMaxHeight()
                        )
                        if (secondRow.size > 1) {
                            Spacer(modifier = GlanceModifier.width(5.dp))
                            WidgetCompactMiniCard(
                                rate = secondRow[1],
                                isPrimary = false,
                                showDelta = false,
                                modifier = GlanceModifier.defaultWeight().fillMaxHeight()
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = GlanceModifier.height(5.dp))
        Text(
            text = footerText,
            style = TextStyle(
                color = GlanceTheme.colors.onSurfaceVariant,
                fontSize = 9.5.sp
            ),
            maxLines = 1
        )
    }
}

/** 4x2: rejilla ancha de 2 columnas encabezada por la moneda principal y tarjetas secundarias (sin tendencia) */
@Composable
private fun Wide4x2Widget(
    data: WidgetUiData,
    context: Context,
    size: DpSize
) {
    val ordered = buildOrderedRates(data)
    val primary = ordered.first()
    val visibleRightRows = selectWidgetVisibleSecondaryRows(size)
    val others = ordered.drop(1).take(visibleRightRows)
    val shortSource = Formatters.sourceShortLabel(context, data.source)
    val compactConverter = size.width < 320.dp
    val showRightCupSuffix = size.width >= 305.dp
    val footerText = when {
        data.isLoading -> context.getString(R.string.widget_loading)
        size.width >= 295.dp -> context.getString(R.string.widget_last_record, data.fullTimestampText)
        else -> "$shortSource · ${data.shortTimestampText}"
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .cornerRadius(26.dp)
            .padding(12.dp)
            .clickable(actionStartActivity<MainActivity>())
    ) {
        // Header (7 children)
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SourceBadgeWithIcon(
                label = "TasasCUP · $shortSource",
                modifier = GlanceModifier.defaultWeight()
            )
            Spacer(modifier = GlanceModifier.width(6.dp))
            CycleCurrencyPill(code = primary.code, compact = true)
            Spacer(modifier = GlanceModifier.width(6.dp))
            ConverterShortcutPill(context = context, compact = compactConverter)
            Spacer(modifier = GlanceModifier.width(6.dp))
            RefreshButton(isLoading = data.isLoading, context = context, buttonSize = 28.dp)
        }

        Spacer(modifier = GlanceModifier.height(8.dp))

        // Split 2 columns: Left Primary hero card, Right secondary rate cards (sin tendencia)
        Row(
            modifier = GlanceModifier.defaultWeight().fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = GlanceModifier
                    .defaultWeight()
                    .fillMaxHeight()
                    .background(GlanceTheme.colors.primaryContainer)
                    .cornerRadius(18.dp)
                    .padding(horizontal = 11.dp, vertical = 9.dp)
                    .clickable(actionRunCallback<CycleCurrencyAction>()),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Formatters.currencyBadgeLabel(primary.code),
                        style = TextStyle(
                            color = GlanceTheme.colors.onPrimaryContainer,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Spacer(modifier = GlanceModifier.defaultWeight())
                    primary.delta24h?.let { delta ->
                        Text(
                            text = formatDeltaArrow(delta),
                            style = TextStyle(
                                color = if (delta < 0) GlanceTheme.colors.error else GlanceTheme.colors.onPrimaryContainer,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                    }
                }
                Spacer(modifier = GlanceModifier.height(6.dp))
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        text = Formatters.formatCup(primary.cup),
                        style = TextStyle(
                            color = GlanceTheme.colors.onPrimaryContainer,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Spacer(modifier = GlanceModifier.width(3.dp))
                    Text(
                        text = "$ ${context.getString(R.string.home_cup_unit)}",
                        style = TextStyle(
                            color = GlanceTheme.colors.onPrimaryContainer,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1
                    )
                }
                Spacer(modifier = GlanceModifier.height(3.dp))
                Text(
                    text = context.getString(R.string.home_hero_currency_label),
                    style = TextStyle(
                        color = GlanceTheme.colors.onPrimaryContainer,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1
                )
            }

            Spacer(modifier = GlanceModifier.width(8.dp))

            Column(
                modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                others.forEachIndexed { idx, rate ->
                    Box(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .padding(bottom = if (idx < others.lastIndex) 5.dp else 0.dp)
                    ) {
                        WidgetRateRow(
                            rate = rate,
                            isPrimary = false,
                            showDelta = false,
                            showCupSuffix = showRightCupSuffix,
                            compact = true
                        )
                    }
                }
            }
        }

        Spacer(modifier = GlanceModifier.height(6.dp))

        Text(
            text = footerText,
            style = TextStyle(
                color = GlanceTheme.colors.onSurfaceVariant,
                fontSize = 10.sp
            ),
            maxLines = 1
        )
    }
}

/** 4x3 MÁXIMO: dashboard completo con tarjetas encabezadas por la principal + tarjeta de tendencia */
@Composable
private fun Dashboard4x3Widget(data: WidgetUiData, context: Context, size: DpSize) {
    val visibleRows = selectWidgetVisibleSecondaryRows(size)
    val ordered = buildOrderedRates(data).take(visibleRows)
    val shortSource = Formatters.sourceShortLabel(context, data.source)
    val compactConverter = size.width < 328.dp
    val showDeltaInRow = size.width >= 268.dp
    val showCupInRow = size.width >= 242.dp
    val footerText = when {
        data.isLoading -> context.getString(R.string.widget_loading)
        size.width >= 295.dp -> context.getString(R.string.widget_last_record, data.fullTimestampText)
        else -> "$shortSource · ${data.shortTimestampText}"
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .cornerRadius(26.dp)
            .padding(12.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.Top
    ) {
        // Header (7 children)
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SourceBadgeWithIcon(
                label = "TasasCUP · $shortSource",
                modifier = GlanceModifier.defaultWeight()
            )
            Spacer(modifier = GlanceModifier.width(6.dp))
            CycleCurrencyPill(code = data.primaryCode, compact = true)
            Spacer(modifier = GlanceModifier.width(6.dp))
            ConverterShortcutPill(context = context, compact = compactConverter)
            Spacer(modifier = GlanceModifier.width(6.dp))
            RefreshButton(isLoading = data.isLoading, context = context, buttonSize = 28.dp)
        }

        Spacer(modifier = GlanceModifier.height(8.dp))

        // Rates cards list encabezada por la moneda predeterminada (max 4 children)
        Column(modifier = GlanceModifier.fillMaxWidth()) {
            ordered.forEachIndexed { idx, rate ->
                Box(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .padding(bottom = if (idx < ordered.lastIndex) 5.dp else 0.dp)
                ) {
                    WidgetRateRow(
                        rate = rate,
                        isPrimary = rate.code == data.primaryCode,
                        showDelta = showDeltaInRow,
                        showCupSuffix = showCupInRow,
                        compact = false
                    )
                }
            }
        }

        Spacer(modifier = GlanceModifier.height(8.dp))

        // Tarjeta de tendencia (exclusiva de la vista máxima 4x3)
        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
                .defaultWeight()
                .background(GlanceTheme.colors.surfaceVariant)
                .cornerRadius(16.dp)
                .padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            Text(
                text = context.getString(R.string.widget_trend_title, Formatters.currencyBadgeLabel(data.primaryCode)),
                style = TextStyle(
                    color = GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Spacer(modifier = GlanceModifier.height(4.dp))
            val strokeColor = accentPrimaryColorInt(data.accentPalette)
            val r = Color.red(strokeColor)
            val g = Color.green(strokeColor)
            val b = Color.blue(strokeColor)
            val chartBitmap = WidgetChartBitmapRenderer.renderTrendSparkline(
                points = data.historyPoints,
                lineColor = strokeColor,
                fillTopColor = Color.argb(85, r, g, b),
                fillBottomColor = Color.argb(0, r, g, b)
            )
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight()
            ) {
                Image(
                    provider = ImageProvider(chartBitmap),
                    contentDescription = context.getString(R.string.widget_trend_title, data.primaryCode),
                    modifier = GlanceModifier.fillMaxSize()
                )
            }
        }

        Spacer(modifier = GlanceModifier.height(6.dp))
        Text(
            text = footerText,
            style = TextStyle(
                color = GlanceTheme.colors.onSurfaceVariant,
                fontSize = 10.sp
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun WidgetCompactMiniCard(
    rate: RateEntry,
    isPrimary: Boolean,
    showDelta: Boolean,
    modifier: GlanceModifier = GlanceModifier
) {
    Column(
        modifier = modifier
            .background(
                if (isPrimary) GlanceTheme.colors.primaryContainer
                else GlanceTheme.colors.surfaceVariant
            )
            .cornerRadius(14.dp)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isPrimary) {
                    "${Formatters.currencySymbol(rate.code)} ${Formatters.currencyShortCode(rate.code)} ↻"
                } else {
                    Formatters.currencyBadgeLabel(rate.code)
                },
                style = TextStyle(
                    color = if (isPrimary) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSurfaceVariant,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            if (showDelta) {
                rate.delta24h?.let { delta ->
                    Spacer(modifier = GlanceModifier.defaultWeight())
                    Text(
                        text = formatDeltaArrow(delta),
                        style = TextStyle(
                            color = if (delta < 0) GlanceTheme.colors.error else GlanceTheme.colors.tertiary,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }
            }
        }
        Text(
            text = "${Formatters.formatCup(rate.cup)} $",
            style = TextStyle(
                color = if (isPrimary) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSurface,
                fontSize = if (isPrimary) 12.5.sp else 11.5.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun BrandBadgeIcon(size: Dp) {
    Image(
        provider = ImageProvider(R.drawable.ic_brand_badge),
        contentDescription = null,
        modifier = GlanceModifier.size(size)
    )
}

@Composable
private fun SourceBadgeWithIcon(
    label: String,
    modifier: GlanceModifier = GlanceModifier
) {
    Row(
        modifier = modifier
            .background(GlanceTheme.colors.primaryContainer)
            .cornerRadius(12.dp)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BrandBadgeIcon(size = 16.dp)
        Spacer(modifier = GlanceModifier.width(6.dp))
        Text(
            text = label,
            style = TextStyle(
                color = GlanceTheme.colors.onPrimaryContainer,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun CycleCurrencyPill(
    code: String,
    compact: Boolean,
    symbolOnly: Boolean = false
) {
    val label = if (symbolOnly) {
        "${Formatters.currencySymbol(code)} ↻"
    } else {
        "${Formatters.currencySymbol(code)} ${Formatters.currencyShortCode(code)} ↻"
    }
    Box(
        modifier = GlanceModifier
            .background(GlanceTheme.colors.primary)
            .cornerRadius(12.dp)
            .padding(
                horizontal = if (compact) 7.dp else 9.dp,
                vertical = if (compact) 4.dp else 5.dp
            )
            .clickable(actionRunCallback<CycleCurrencyAction>())
    ) {
        Text(
            text = label,
            style = TextStyle(
                color = GlanceTheme.colors.onPrimary,
                fontSize = if (compact) 10.sp else 11.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun ConverterShortcutPill(context: Context, compact: Boolean) {
    val converterIntent = Intent(context, MainActivity::class.java).apply {
        putExtra(MainActivity.EXTRA_START_TAB, MainActivity.TAB_CONVERTER)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    Box(
        modifier = GlanceModifier
            .background(GlanceTheme.colors.tertiaryContainer)
            .cornerRadius(12.dp)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .clickable(appWidgetActionStartActivity(converterIntent))
    ) {
        Text(
            text = if (compact) "⇄" else "⇄ ${context.getString(R.string.widget_action_converter)}",
            style = TextStyle(
                color = GlanceTheme.colors.onTertiaryContainer,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun RefreshButton(
    isLoading: Boolean,
    context: Context,
    buttonSize: Dp = 28.dp
) {
    Box(
        modifier = GlanceModifier
            .size(buttonSize)
            .background(GlanceTheme.colors.primaryContainer)
            .cornerRadius(buttonSize / 2)
            .clickable(actionRunCallback<RefreshWidgetAction>()),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            Text(
                text = "…",
                style = TextStyle(
                    color = GlanceTheme.colors.onPrimaryContainer,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            )
        } else {
            Image(
                provider = ImageProvider(R.drawable.ic_widget_refresh),
                contentDescription = context.getString(R.string.widget_refresh_cd),
                modifier = GlanceModifier.size(if (buttonSize <= 24.dp) 13.dp else 15.dp)
            )
        }
    }
}

@Composable
private fun WidgetRateRow(
    rate: RateEntry,
    isPrimary: Boolean,
    showDelta: Boolean,
    showCupSuffix: Boolean,
    compact: Boolean
) {
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .background(
                if (isPrimary) GlanceTheme.colors.primaryContainer
                else GlanceTheme.colors.surfaceVariant
            )
            .cornerRadius(13.dp)
            .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = if (compact) 5.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = Formatters.currencyBadgeLabel(rate.code),
            style = TextStyle(
                color = if (isPrimary) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSurface,
                fontSize = if (compact) 10.5.sp else 12.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
        Spacer(modifier = GlanceModifier.defaultWeight())
        if (showDelta) {
            rate.delta24h?.let { delta ->
                val arrow = formatDeltaArrow(delta)
                if (arrow.isNotEmpty()) {
                    Text(
                        text = arrow,
                        style = TextStyle(
                            color = if (delta < 0) GlanceTheme.colors.error else GlanceTheme.colors.tertiary,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Spacer(modifier = GlanceModifier.width(7.dp))
                }
            }
        }
        Text(
            text = if (showCupSuffix) "${Formatters.formatCup(rate.cup)} $" else Formatters.formatCup(rate.cup),
            style = TextStyle(
                color = if (isPrimary) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSurface,
                fontSize = if (compact) 10.5.sp else 12.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}

private fun primaryRate(data: WidgetUiData): RateEntry =
    data.rates.firstOrNull { it.code == data.primaryCode } ?: data.rates.first()

private fun formatDeltaArrow(delta: Double): String = when {
    delta > 0.005 -> "▲ ${Formatters.formatDelta(delta)}"
    delta < -0.005 -> "▼ ${Formatters.formatDelta(delta)}"
    else -> "•"
}

internal fun buildOrderedRates(data: WidgetUiData): List<RateEntry> {
    val priority = listOf(data.primaryCode, "USD", "EUR", "CLA", "MLC", "CAD", "ZELLE").distinct()
    return data.rates
        .distinctBy { it.code }
        .sortedBy { entry ->
            val idx = priority.indexOf(entry.code)
            if (idx >= 0) idx else priority.size
        }
}
