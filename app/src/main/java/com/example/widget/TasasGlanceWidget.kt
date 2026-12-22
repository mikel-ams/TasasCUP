package com.example.widget

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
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
import com.example.data.repository.RatesRepository
import com.example.util.HavanaTime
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

private suspend fun updateAllTasasWidgets(context: Context) {
    TasasGlanceWidget().updateAll(context)
    TasasGlanceWidget2x1().updateAll(context)
    TasasGlanceWidget2x2().updateAll(context)
    TasasGlanceWidget2x4().updateAll(context)
}

@Singleton
class GlanceWidgetUpdater @Inject constructor(
    @ApplicationContext private val context: Context
) : WidgetUpdater {
    override suspend fun updateAllWidgets() {
        updateAllTasasWidgets(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val manager = GlanceAppWidgetManager(context)
            runCatchingIgnoreCancellation { manager.setWidgetPreviews(TasasWidgetReceiver::class) }
            runCatchingIgnoreCancellation { manager.setWidgetPreviews(TasasWidget2x1Receiver::class) }
            runCatchingIgnoreCancellation { manager.setWidgetPreviews(TasasWidget2x2Receiver::class) }
            runCatchingIgnoreCancellation { manager.setWidgetPreviews(TasasWidget2x4Receiver::class) }
        }
    }
}

private suspend inline fun runCatchingIgnoreCancellation(block: () -> Unit) {
    try {
        block()
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: Throwable) {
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
        prefs.setWidgetLoading(true)
        try {
            updateAllTasasWidgets(context)
            entryPoint.syncScheduler().triggerImmediateSync(forceRefresh = true)
        } catch (ce: CancellationException) {
            withContext(NonCancellable) { prefs.setWidgetLoading(false) }
            throw ce
        } catch (_: Exception) {
            prefs.setWidgetLoading(false)
            updateAllTasasWidgets(context)
        }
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
        runCatchingIgnoreCancellation { updateAllTasasWidgets(context) }
    }
}

class TasasWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TasasGlanceWidget()
}

class TasasWidget2x1Receiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TasasGlanceWidget2x1()
}

class TasasWidget2x2Receiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TasasGlanceWidget2x2()
}

class TasasWidget2x4Receiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TasasGlanceWidget2x4()
}

internal enum class WidgetLayoutBucket {
    SIZE_2X1,
    SIZE_3X1,
    SIZE_4X1,
    SIZE_2X2,
    SIZE_3X2,
    SIZE_4X2,
    SIZE_TALL_2X3,
    SIZE_4X3
}

internal fun selectWidgetLayoutBucket(size: DpSize): WidgetLayoutBucket {
    val isOneRow = size.height < 105.dp
    val isThreePlusRows = size.height >= 195.dp
    val isTwoCols = size.width < 190.dp
    val isFourCols = size.width >= 275.dp
    return when {
        isOneRow && isTwoCols -> WidgetLayoutBucket.SIZE_2X1
        isOneRow && !isFourCols -> WidgetLayoutBucket.SIZE_3X1
        isOneRow -> WidgetLayoutBucket.SIZE_4X1
        isThreePlusRows && size.width >= 250.dp -> WidgetLayoutBucket.SIZE_4X3
        isThreePlusRows -> WidgetLayoutBucket.SIZE_TALL_2X3
        isTwoCols -> WidgetLayoutBucket.SIZE_2X2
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
    WidgetLayoutBucket.SIZE_2X1 -> 0
    WidgetLayoutBucket.SIZE_3X1 -> 1
    WidgetLayoutBucket.SIZE_4X1 -> 2
    WidgetLayoutBucket.SIZE_2X2 -> 1
    WidgetLayoutBucket.SIZE_3X2 -> 3
    WidgetLayoutBucket.SIZE_4X2 -> 3
    WidgetLayoutBucket.SIZE_TALL_2X3 -> 3
    WidgetLayoutBucket.SIZE_4X3 -> 3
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
    val historyPoints: List<RateHistoryPoint>,
    val isStale: Boolean = false
)

open class TasasGlanceWidget(
    private val previewSizes: Set<DpSize> = DEFAULT_PREVIEW_SIZES
) : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override val previewSizeMode: PreviewSizeMode = SizeMode.Responsive(previewSizes)

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val now = ZonedDateTime.now(HavanaTime.ZONE_ID)
        val sampleRates = listOf(
            RateEntry("USD", "Dólar Estadounidense", 365.00, 3.50, now, "api"),
            RateEntry("EUR", "Euro", 380.00, -1.20, now, "api"),
            RateEntry("CLA", "Clásica", 358.00, 2.10, now, "api"),
            RateEntry("MLC", "Moneda Libremente Convertible", 265.00, -1.80, now, "api")
        )
        val sampleHistory = listOf(354.0, 358.0, 360.5, 362.0, 361.5, 365.0).mapIndexed { i, v ->
            RateHistoryPoint(
                code = "USD",
                cup = v,
                delta24h = null,
                timestampEpochMillis = now.minusDays((5 - i).toLong()).toInstant().toEpochMilli(),
                source = "api"
            )
        }
        val previewData = WidgetUiData(
            primaryCode = "USD",
            rates = sampleRates,
            source = DataSourceType.API,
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
                code = com.example.domain.model.AlertCurrencies.normalizeCode(entity.code),
                name = entity.name,
                cup = entity.cup,
                delta24h = entity.delta24h,
                timestamp = Instant.ofEpochMilli(checkNotNull(latest).snapshot.informalTimestampEpochMillis)
                    .let { it.atZone(HavanaTime.displayZoneFor(it)) },
                source = checkNotNull(latest).snapshot.source,
                isApproximateTimestamp = checkNotNull(latest).snapshot.isInformalApproximate
            )
        }
        val source = latest?.snapshot?.source?.let(DataSourceType::fromId) ?: DataSourceType.CACHE
        val zonedTimestamp = latest?.snapshot?.informalTimestampEpochMillis?.let {
            val instant = Instant.ofEpochMilli(it)
            instant.atZone(HavanaTime.displayZoneFor(instant))
        }
        val freshness = com.example.data.repository.RatesFreshnessPolicy.evaluate(
            source = source,
            publicationTimestampMillis = latest?.snapshot?.informalTimestampEpochMillis,
            nowMillis = System.currentTimeMillis(),
            apiStatus = prefs.workerStatus,
            apiReportedStale = prefs.workerStale,
            isApproximate = latest?.snapshot?.isInformalApproximate ?: false
        )
        val isStale = rates.isNotEmpty() && (prefs.workerStale || freshness.isStale)
        val staleSuffix = if (isStale) " · ant." else ""
        val microTs = (zonedTimestamp?.let(Formatters::formatMicroDateTime) ?: "--") + staleSuffix
        val shortTs = (zonedTimestamp?.let(Formatters::formatShort24hDateTime) ?: "--") + staleSuffix
        val fullTs = (zonedTimestamp?.let(Formatters::formatCompactDateTime) ?: "--") + staleSuffix

        val primaryCode = com.example.domain.model.AlertCurrencies.normalizeCode(prefs.primaryCurrency)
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
            historyPoints = history,
            isStale = isStale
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

    companion object {
        val DEFAULT_PREVIEW_SIZES = setOf(
            DpSize(142.dp, 62.dp),
            DpSize(150.dp, 146.dp),
            DpSize(236.dp, 146.dp),
            DpSize(316.dp, 150.dp),
            DpSize(316.dp, 248.dp)
        )
    }
}

class TasasGlanceWidget2x1 : TasasGlanceWidget(setOf(DpSize(142.dp, 62.dp)))
class TasasGlanceWidget2x2 : TasasGlanceWidget(setOf(DpSize(150.dp, 146.dp)))
class TasasGlanceWidget2x4 : TasasGlanceWidget(setOf(DpSize(316.dp, 150.dp)))

private val LocalWidgetUseGranateIcon = staticCompositionLocalOf { false }

@Composable
private fun WidgetThemeWrapper(
    useDynamicColor: Boolean,
    accentPalette: AppAccentPalette,
    content: @Composable () -> Unit
) {
    val useGranateIcon = !useDynamicColor && accentPalette == AppAccentPalette.EURO_CLASICO
    val nativeProviders = ColorProviders(
        light = lightColorSchemeFor(accentPalette),
        dark = darkColorSchemeFor(accentPalette)
    )
    CompositionLocalProvider(LocalWidgetUseGranateIcon provides useGranateIcon) {
        if (useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            GlanceTheme(content = content)
        } else {
            GlanceTheme(colors = nativeProviders, content = content)
        }
    }
}

@Composable
private fun TasasWidgetContent(data: WidgetUiData) {
    val size = LocalSize.current
    val context = LocalContext.current
    val bucket = selectWidgetLayoutBucket(size)
    val typeScale = computeWidgetTypeScale(context, size, bucket)

    if (data.rates.isEmpty()) {
        EmptyWidgetLayout(
            isShort = size.height < 105.dp,
            isLoading = data.isLoading,
            typeScale = typeScale,
            context = context
        )
        return
    }

    when (bucket) {
        WidgetLayoutBucket.SIZE_2X1 -> Compact2x1Widget(data, context, size, typeScale)
        WidgetLayoutBucket.SIZE_3X1 -> Strip3x1Widget(data, context, size, typeScale)
        WidgetLayoutBucket.SIZE_4X1 -> Strip4x1Widget(data, context, size, typeScale)
        WidgetLayoutBucket.SIZE_2X2 -> Compact2x2Widget(data, context, size, typeScale)
        WidgetLayoutBucket.SIZE_3X2,
        WidgetLayoutBucket.SIZE_4X2 -> FourCardsSplitWidget(data, context, size, typeScale)
        WidgetLayoutBucket.SIZE_TALL_2X3 -> Tall2x3Widget(data, context, size, typeScale)
        WidgetLayoutBucket.SIZE_4X3 -> Dashboard4x3PlusWidget(data, context, size, typeScale)
    }
}

@Composable
private fun EmptyWidgetLayout(
    isShort: Boolean,
    isLoading: Boolean,
    typeScale: WidgetTypeScale,
    context: Context
) {
    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .cornerRadius(22.dp)
            .padding(horizontal = 12.dp, vertical = if (isShort) 6.dp else 12.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BrandBadgeIcon(size = if (isShort) 20.dp else 26.dp)
        Spacer(modifier = GlanceModifier.width(8.dp))
        Text(
            text = if (isLoading) context.getString(R.string.widget_loading)
            else context.getString(R.string.widget_no_data),
            style = TextStyle(
                color = GlanceTheme.colors.onSurfaceVariant,
                fontSize = typeScale.cardCodeSp,
                fontWeight = FontWeight.Medium
            ),
            modifier = GlanceModifier.defaultWeight(),
            maxLines = 2
        )
        Spacer(modifier = GlanceModifier.width(6.dp))
        RefreshButton(isLoading = isLoading, context = context, buttonSize = 26.dp)
    }
}

/** 2x1: tarjeta compacta enfocada en la divisa principal con número grande y claro */
@Composable
private fun Compact2x1Widget(
    data: WidgetUiData,
    context: Context,
    size: DpSize,
    typeScale: WidgetTypeScale
) {
    val primary = buildOrderedRates(data).first()
    val compactValue = typeScale.useShortDecimals || (primary.cup >= 1000.0 && size.width < 168.dp)
    val valueText = formatWidgetCupValue(primary.cup, compactValue)
    val showDelta = size.width >= 170.dp && primary.delta24h != null
    val isShort = size.height < 60.dp

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .cornerRadius(18.dp)
            .padding(horizontal = typeScale.outerPad, vertical = if (isShort) 4.dp else 6.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (size.width >= 138.dp) {
                BrandBadgeIcon(size = 14.dp)
                Spacer(modifier = GlanceModifier.width(4.dp))
            }
            CycleCurrencyPill(
                code = primary.code,
                fontSize = typeScale.metaSp,
                compact = true
            )
            Spacer(modifier = GlanceModifier.defaultWeight())
            RefreshButton(
                isLoading = data.isLoading,
                context = context,
                buttonSize = if (isShort) 20.dp else 22.dp
            )
        }

        Spacer(modifier = GlanceModifier.height(if (isShort) 2.dp else 4.dp))

        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .defaultWeight()
                .background(GlanceTheme.colors.primaryContainer)
                .cornerRadius(12.dp)
                .padding(horizontal = typeScale.cardPadH, vertical = if (isShort) 2.dp else 3.dp)
                .clickable(actionRunCallback<CycleCurrencyAction>()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = valueText,
                style = TextStyle(
                    color = GlanceTheme.colors.onPrimaryContainer,
                    fontSize = typeScale.heroValueSp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Spacer(modifier = GlanceModifier.width(3.dp))
            Text(
                text = context.getString(R.string.home_cup_unit),
                style = TextStyle(
                    color = GlanceTheme.colors.onPrimaryContainer,
                    fontSize = typeScale.heroUnitSp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1
            )
            if (showDelta) {
                Spacer(modifier = GlanceModifier.defaultWeight())
                primary.delta24h?.let { delta ->
                    Text(
                        text = formatDeltaCompact(delta),
                        style = TextStyle(
                            color = if (delta < 0) GlanceTheme.colors.error else GlanceTheme.colors.onPrimaryContainer,
                            fontSize = typeScale.deltaSp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private fun widgetHeaderLabel(context: Context, shortSource: String): String {
    val appName = context.getString(R.string.app_name)
    return if (shortSource.equals(appName, ignoreCase = true)) appName else "$appName · $shortSource"
}

/** 3x1: banda compacta de 2 tarjetas encabezadas por la moneda principal */
@Composable
private fun Strip3x1Widget(
    data: WidgetUiData,
    context: Context,
    size: DpSize,
    typeScale: WidgetTypeScale
) {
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
            .padding(horizontal = typeScale.outerPad, vertical = 6.dp)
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
                    fontSize = typeScale.metaSp,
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
                typeScale = typeScale,
                modifier = GlanceModifier.defaultWeight().fillMaxHeight()
                    .clickable(actionRunCallback<CycleCurrencyAction>())
            )
            if (secondary != null) {
                Spacer(modifier = GlanceModifier.width(5.dp))
                WidgetCompactMiniCard(
                    rate = secondary,
                    isPrimary = false,
                    showDelta = false,
                    typeScale = typeScale,
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight()
                )
            }
        }
    }
}

/** 4x1: fila horizontal de hasta 3 tarjetas encabezadas por la moneda principal */
@Composable
private fun Strip4x1Widget(
    data: WidgetUiData,
    context: Context,
    size: DpSize,
    typeScale: WidgetTypeScale
) {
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
            .padding(horizontal = typeScale.outerPad, vertical = 6.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SourceBadgeWithIcon(
                label = widgetHeaderLabel(context, shortSource),
                fontSize = typeScale.headerSp,
                modifier = GlanceModifier.defaultWeight()
            )
            Spacer(modifier = GlanceModifier.width(5.dp))
            Text(
                text = if (data.isLoading) context.getString(R.string.widget_loading) else tsText,
                style = TextStyle(
                    color = GlanceTheme.colors.onSurfaceVariant,
                    fontSize = typeScale.metaSp
                ),
                maxLines = 1
            )
            Spacer(modifier = GlanceModifier.width(5.dp))
            ConverterShortcutPill(context = context, compact = true, fontSize = typeScale.headerSp)
            Spacer(modifier = GlanceModifier.width(4.dp))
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
                showDelta = size.width >= 315.dp,
                typeScale = typeScale,
                modifier = GlanceModifier.defaultWeight().fillMaxHeight()
                    .clickable(actionRunCallback<CycleCurrencyAction>())
            )
            if (secondary1 != null) {
                Spacer(modifier = GlanceModifier.width(5.dp))
                WidgetCompactMiniCard(
                    rate = secondary1,
                    isPrimary = false,
                    showDelta = false,
                    typeScale = typeScale,
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight()
                )
            }
            if (secondary2 != null) {
                Spacer(modifier = GlanceModifier.width(5.dp))
                WidgetCompactMiniCard(
                    rate = secondary2,
                    isPrimary = false,
                    showDelta = false,
                    typeScale = typeScale,
                    modifier = GlanceModifier.defaultWeight().fillMaxHeight()
                )
            }
        }
    }
}

/** 2x2: únicamente 2 tarjetas — tarjeta principal destacada + 1 divisa secundaria + hora compacta */
@Composable
private fun Compact2x2Widget(
    data: WidgetUiData,
    context: Context,
    size: DpSize,
    typeScale: WidgetTypeScale
) {
    val ordered = buildOrderedRates(data)
    val primary = ordered.first()
    val secondary = ordered.getOrNull(1)
    val shortSource = Formatters.sourceShortLabel(context, data.source)
    val footerText = if (data.isLoading) {
        context.getString(R.string.widget_loading)
    } else {
        "$shortSource · ${data.microTimestampText}"
    }
    val isShortHeight = size.height < 132.dp
    val isVeryShortHeight = size.height < 122.dp
    val showDelta = size.width >= 142.dp && primary.delta24h != null
    val compactPrimary = typeScale.useShortDecimals || (primary.cup >= 1000.0 && size.width < 164.dp)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .cornerRadius(22.dp)
            .padding(typeScale.outerPad)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.Top
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BrandBadgeIcon(size = if (isVeryShortHeight) 14.dp else 15.dp)
            Spacer(modifier = GlanceModifier.width(5.dp))
            Text(
                text = "elCAMBIO",
                style = TextStyle(
                    color = GlanceTheme.colors.onSurface,
                    fontSize = typeScale.headerSp,
                    fontWeight = FontWeight.Bold
                ),
                modifier = GlanceModifier.defaultWeight(),
                maxLines = 1
            )
            RefreshButton(
                isLoading = data.isLoading,
                context = context,
                buttonSize = when {
                    isVeryShortHeight -> 20.dp
                    isShortHeight -> 21.dp
                    else -> 24.dp
                }
            )
        }

        Spacer(modifier = GlanceModifier.height(if (isVeryShortHeight) 3.dp else if (isShortHeight) 4.dp else 6.dp))

        // Tarjeta 1: Moneda principal (única con defaultWeight para asegurar altura para sus 2 filas)
        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
                .defaultWeight()
                .background(GlanceTheme.colors.primaryContainer)
                .cornerRadius(15.dp)
                .padding(
                    horizontal = typeScale.cardPadH,
                    vertical = when {
                        isVeryShortHeight -> 2.dp
                        isShortHeight -> 3.dp
                        else -> 5.dp
                    }
                )
                .clickable(actionRunCallback<CycleCurrencyAction>()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${Formatters.currencyShortCode(primary.code)} ↻",
                    style = TextStyle(
                        color = GlanceTheme.colors.onPrimaryContainer,
                        fontSize = typeScale.cardCodeSp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                if (showDelta) {
                    Spacer(modifier = GlanceModifier.defaultWeight())
                    primary.delta24h?.let { delta ->
                        Text(
                            text = formatDeltaCompact(delta),
                            style = TextStyle(
                                color = if (delta < 0) GlanceTheme.colors.error else GlanceTheme.colors.onPrimaryContainer,
                                fontSize = typeScale.deltaSp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
            Spacer(modifier = GlanceModifier.height(if (isShortHeight) 1.dp else 2.dp))
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = formatWidgetCupValue(primary.cup, compactPrimary),
                    style = TextStyle(
                        color = GlanceTheme.colors.onPrimaryContainer,
                        fontSize = typeScale.heroValueSp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                Spacer(modifier = GlanceModifier.width(3.dp))
                Text(
                    text = context.getString(R.string.home_cup_unit),
                    style = TextStyle(
                        color = GlanceTheme.colors.onPrimaryContainer,
                        fontSize = typeScale.heroUnitSp,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1
                )
            }
        }

        if (secondary != null) {
            Spacer(modifier = GlanceModifier.height(if (isVeryShortHeight) 3.dp else if (isShortHeight) 4.dp else 5.dp))
            // Tarjeta 2: 1 divisa secundaria sin weight para no competir en altura con la tarjeta principal
            WidgetRateRow(
                rate = secondary,
                isPrimary = false,
                showDelta = false,
                showCupSuffix = false,
                typeScale = typeScale,
                compactCode = size.width < 168.dp,
                modifier = GlanceModifier.fillMaxWidth()
            )
        }

        Spacer(modifier = GlanceModifier.height(if (isVeryShortHeight) 2.dp else if (isShortHeight) 3.dp else 4.dp))
        Text(
            text = footerText,
            style = TextStyle(
                color = GlanceTheme.colors.onSurfaceVariant,
                fontSize = typeScale.metaSp
            ),
            maxLines = 1
        )
    }
}

/**
 * 2x3 (3x2) y 2x4 (4x2): 4 tarjetas — 1 tarjeta principal GRANDE siempre a la IZQUIERDA
 * y 3 secundarias apiladas a la DERECHA con fuentes adaptadas sin cortes.
 */
@Composable
private fun FourCardsSplitWidget(
    data: WidgetUiData,
    context: Context,
    size: DpSize,
    typeScale: WidgetTypeScale
) {
    val ordered = buildOrderedRates(data)
    val primary = ordered.first()
    val secondaryThree = ordered.drop(1).take(3)
    val shortSource = Formatters.sourceShortLabel(context, data.source)
    val isShortHeight = size.height < 132.dp
    val compactConverter = size.width < 320.dp
    val showConverter = size.width >= 245.dp
    val footerText = when {
        data.isLoading -> context.getString(R.string.widget_loading)
        size.width >= 300.dp -> context.getString(R.string.widget_last_record, data.fullTimestampText)
        else -> "$shortSource · ${selectWidgetTimestamp(size, data.microTimestampText, data.shortTimestampText, data.fullTimestampText)}"
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .cornerRadius(24.dp)
            .padding(typeScale.outerPad)
            .clickable(actionStartActivity<MainActivity>())
    ) {
        // Header (max 7 children)
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SourceBadgeWithIcon(
                label = if (size.width >= 240.dp) widgetHeaderLabel(context, shortSource) else context.getString(R.string.app_name),
                fontSize = typeScale.headerSp,
                compactVertical = isShortHeight,
                modifier = GlanceModifier.defaultWeight()
            )
            if (showConverter) {
                Spacer(modifier = GlanceModifier.width(5.dp))
                ConverterShortcutPill(
                    context = context,
                    compact = compactConverter,
                    fontSize = typeScale.headerSp,
                    compactVertical = isShortHeight
                )
            }
            Spacer(modifier = GlanceModifier.width(5.dp))
            RefreshButton(
                isLoading = data.isLoading,
                context = context,
                buttonSize = if (isShortHeight) 22.dp else if (size.width >= 275.dp) 26.dp else 24.dp
            )
        }

        Spacer(modifier = GlanceModifier.height(if (isShortHeight) 4.dp else 6.dp))

        // 4 tarjetas: 1 tarjeta principal GRANDE a la IZQUIERDA + 3 secundarias a la DERECHA
        FourCardsSplitBody(
            primary = primary,
            secondaryThree = secondaryThree,
            size = size,
            typeScale = typeScale,
            context = context,
            modifier = GlanceModifier.fillMaxWidth().defaultWeight()
        )

        Spacer(modifier = GlanceModifier.height(if (isShortHeight) 3.dp else 5.dp))
        Text(
            text = footerText,
            style = TextStyle(
                color = GlanceTheme.colors.onSurfaceVariant,
                fontSize = typeScale.metaSp
            ),
            maxLines = 1
        )
    }
}

/** Cuerpo reutilizable de 4 tarjetas: 1 principal grande a la IZQUIERDA + 3 apiladas a la DERECHA */
@Composable
private fun FourCardsSplitBody(
    primary: RateEntry,
    secondaryThree: List<RateEntry>,
    size: DpSize,
    typeScale: WidgetTypeScale,
    context: Context,
    modifier: ModifierAlias = GlanceModifier
) {
    val isShortHeight = size.height < 132.dp
    val compactRightCode = size.width < 320.dp
    val showRightCupSuffix = size.width >= 355.dp
    val showPrimaryDelta = size.width >= 265.dp && size.height >= 122.dp
    val compactPrimary = typeScale.useShortDecimals || (primary.cup >= 1000.0 && size.width < 270.dp)
    val rowGap = if (isShortHeight) 3.dp else 5.dp

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Izquierda: 1 tarjeta grande de la divisa principal (siempre a la izquierda)
        Column(
            modifier = GlanceModifier
                .defaultWeight()
                .fillMaxHeight()
                .background(GlanceTheme.colors.primaryContainer)
                .cornerRadius(18.dp)
                .padding(
                    horizontal = typeScale.cardPadH + 1.dp,
                    vertical = if (isShortHeight) 4.dp else typeScale.cardPadV + 2.dp
                )
                .clickable(actionRunCallback<CycleCurrencyAction>()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CycleCurrencyPill(
                    code = primary.code,
                    fontSize = typeScale.metaSp,
                    compact = size.width < 305.dp
                )
                if (showPrimaryDelta) {
                    Spacer(modifier = GlanceModifier.defaultWeight())
                    primary.delta24h?.let { delta ->
                        Text(
                            text = formatDeltaCompact(delta),
                            style = TextStyle(
                                color = if (delta < 0) GlanceTheme.colors.error else GlanceTheme.colors.onPrimaryContainer,
                                fontSize = typeScale.deltaSp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
            Spacer(modifier = GlanceModifier.height(if (isShortHeight) 3.dp else 5.dp))
            Text(
                text = formatWidgetCupValue(primary.cup, compactPrimary),
                style = TextStyle(
                    color = GlanceTheme.colors.onPrimaryContainer,
                    fontSize = typeScale.heroValueSp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            Spacer(modifier = GlanceModifier.height(1.dp))
            Text(
                text = if (size.width >= 260.dp) {
                    "${context.getString(R.string.home_cup_unit)} · ${Formatters.currencyShortCode(primary.code)}"
                } else {
                    context.getString(R.string.home_cup_unit)
                },
                style = TextStyle(
                    color = GlanceTheme.colors.onPrimaryContainer,
                    fontSize = typeScale.heroUnitSp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1
            )
        }

        Spacer(modifier = GlanceModifier.width(6.dp))

        // Derecha: 3 tarjetas secundarias apiladas equitativamente
        Column(
            modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            secondaryThree.forEachIndexed { idx, rate ->
                Box(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .defaultWeight()
                        .padding(bottom = if (idx < secondaryThree.lastIndex) rowGap else 0.dp)
                ) {
                    WidgetRateRow(
                        rate = rate,
                        isPrimary = false,
                        showDelta = false,
                        showCupSuffix = showRightCupSuffix,
                        typeScale = typeScale,
                        compactCode = compactRightCode,
                        modifier = GlanceModifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

private typealias ModifierAlias = GlanceModifier

/** Vertical angosto 2x3 / 2x4: tarjeta principal + 3 secundarias (+ tendencia si hay altura) */
@Composable
private fun Tall2x3Widget(
    data: WidgetUiData,
    context: Context,
    size: DpSize,
    typeScale: WidgetTypeScale
) {
    val ordered = buildOrderedRates(data)
    val primary = ordered.first()
    val secondaries = ordered.drop(1).take(3)
    val shortSource = Formatters.sourceShortLabel(context, data.source)
    val showSparkline = size.height >= 270.dp && data.historyPoints.size >= 2
    val footerText = if (data.isLoading) {
        context.getString(R.string.widget_loading)
    } else {
        "$shortSource · ${data.microTimestampText}"
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .cornerRadius(24.dp)
            .padding(typeScale.outerPad)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.Top
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BrandBadgeIcon(size = 16.dp)
            Spacer(modifier = GlanceModifier.width(5.dp))
            Text(
                text = "elCAMBIO",
                style = TextStyle(
                    color = GlanceTheme.colors.onSurface,
                    fontSize = typeScale.headerSp,
                    fontWeight = FontWeight.Bold
                ),
                modifier = GlanceModifier.defaultWeight(),
                maxLines = 1
            )
            RefreshButton(isLoading = data.isLoading, context = context, buttonSize = 24.dp)
        }

        Spacer(modifier = GlanceModifier.height(6.dp))

        // Principal grande
        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(GlanceTheme.colors.primaryContainer)
                .cornerRadius(16.dp)
                .padding(horizontal = typeScale.cardPadH + 1.dp, vertical = 7.dp)
                .clickable(actionRunCallback<CycleCurrencyAction>())
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CycleCurrencyPill(code = primary.code, fontSize = typeScale.metaSp, compact = true)
                Spacer(modifier = GlanceModifier.defaultWeight())
                primary.delta24h?.let { delta ->
                    Text(
                        text = formatDeltaCompact(delta),
                        style = TextStyle(
                            color = if (delta < 0) GlanceTheme.colors.error else GlanceTheme.colors.onPrimaryContainer,
                            fontSize = typeScale.deltaSp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }
            }
            Spacer(modifier = GlanceModifier.height(3.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = formatWidgetCupValue(primary.cup, typeScale.useShortDecimals),
                    style = TextStyle(
                        color = GlanceTheme.colors.onPrimaryContainer,
                        fontSize = typeScale.heroValueSp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                Spacer(modifier = GlanceModifier.width(4.dp))
                Text(
                    text = context.getString(R.string.home_cup_unit),
                    style = TextStyle(
                        color = GlanceTheme.colors.onPrimaryContainer,
                        fontSize = typeScale.heroUnitSp,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = GlanceModifier.height(6.dp))

        // 3 tarjetas secundarias
        Column(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            secondaries.forEachIndexed { idx, rate ->
                Box(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .padding(bottom = if (idx < secondaries.lastIndex) 4.dp else 0.dp)
                ) {
                    WidgetRateRow(
                        rate = rate,
                        isPrimary = false,
                        showDelta = false,
                        showCupSuffix = false,
                        typeScale = typeScale,
                        compactCode = size.width < 175.dp
                    )
                }
            }
        }

        if (showSparkline) {
            Spacer(modifier = GlanceModifier.height(6.dp))
            WidgetTrendCard(
                data = data,
                typeScale = typeScale,
                context = context,
                modifier = GlanceModifier.fillMaxWidth().defaultWeight()
            )
        } else {
            Spacer(modifier = GlanceModifier.defaultWeight())
        }

        Spacer(modifier = GlanceModifier.height(5.dp))
        Text(
            text = footerText,
            style = TextStyle(
                color = GlanceTheme.colors.onSurfaceVariant,
                fontSize = typeScale.metaSp
            ),
            maxLines = 1
        )
    }
}

/** 3x3, 4x3, 3x4 y 4x4: bloque superior de 4 tarjetas (3 izquierda + 1 principal grande) + tarjeta de tendencia */
@Composable
private fun Dashboard4x3PlusWidget(
    data: WidgetUiData,
    context: Context,
    size: DpSize,
    typeScale: WidgetTypeScale
) {
    val ordered = buildOrderedRates(data)
    val primary = ordered.first()
    val leftThree = ordered.drop(1).take(3)
    val shortSource = Formatters.sourceShortLabel(context, data.source)
    val compactConverter = size.width < 328.dp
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
            .padding(typeScale.outerPad)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.Top
    ) {
        // Header (5 children)
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SourceBadgeWithIcon(
                label = widgetHeaderLabel(context, shortSource),
                fontSize = typeScale.headerSp,
                modifier = GlanceModifier.defaultWeight()
            )
            Spacer(modifier = GlanceModifier.width(6.dp))
            ConverterShortcutPill(
                context = context,
                compact = compactConverter,
                fontSize = typeScale.headerSp
            )
            Spacer(modifier = GlanceModifier.width(6.dp))
            RefreshButton(isLoading = data.isLoading, context = context, buttonSize = 28.dp)
        }

        Spacer(modifier = GlanceModifier.height(8.dp))

        // Bloque superior de 4 tarjetas: 1 principal grande a la izquierda + 3 secundarias a la derecha
        FourCardsSplitBody(
            primary = primary,
            secondaryThree = leftThree,
            size = size,
            typeScale = typeScale,
            context = context,
            modifier = GlanceModifier.fillMaxWidth().height(if (size.height >= 300.dp) 146.dp else 118.dp)
        )

        Spacer(modifier = GlanceModifier.height(8.dp))

        // Tarjeta de tendencia (ocupa el resto del espacio hasta 3x4 / 4x4)
        WidgetTrendCard(
            data = data,
            typeScale = typeScale,
            context = context,
            modifier = GlanceModifier.fillMaxWidth().defaultWeight()
        )

        Spacer(modifier = GlanceModifier.height(6.dp))
        Text(
            text = footerText,
            style = TextStyle(
                color = GlanceTheme.colors.onSurfaceVariant,
                fontSize = typeScale.metaSp
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun WidgetTrendCard(
    data: WidgetUiData,
    typeScale: WidgetTypeScale,
    context: Context,
    modifier: GlanceModifier = GlanceModifier
) {
    Column(
        modifier = modifier
            .background(GlanceTheme.colors.surfaceVariant)
            .cornerRadius(16.dp)
            .padding(horizontal = 10.dp, vertical = 7.dp)
    ) {
        Text(
            text = context.getString(R.string.widget_trend_title, Formatters.currencyBadgeLabel(data.primaryCode)),
            style = TextStyle(
                color = GlanceTheme.colors.onSurfaceVariant,
                fontSize = typeScale.metaSp,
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
}

@Composable
private fun WidgetCompactMiniCard(
    rate: RateEntry,
    isPrimary: Boolean,
    showDelta: Boolean,
    typeScale: WidgetTypeScale,
    modifier: GlanceModifier = GlanceModifier
) {
    Column(
        modifier = modifier
            .background(
                if (isPrimary) GlanceTheme.colors.primaryContainer
                else GlanceTheme.colors.surfaceVariant
            )
            .cornerRadius(14.dp)
            .padding(horizontal = typeScale.cardPadH, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isPrimary) {
                    "${Formatters.currencyShortCode(rate.code)} ↻"
                } else {
                    Formatters.currencyShortCode(rate.code)
                },
                style = TextStyle(
                    color = if (isPrimary) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSurfaceVariant,
                    fontSize = typeScale.cardCodeSp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            if (showDelta) {
                rate.delta24h?.let { delta ->
                    Spacer(modifier = GlanceModifier.defaultWeight())
                    Text(
                        text = formatDeltaCompact(delta),
                        style = TextStyle(
                            color = if (delta < 0) GlanceTheme.colors.error else GlanceTheme.colors.tertiary,
                            fontSize = typeScale.deltaSp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                }
            }
        }
        Text(
            text = formatWidgetCupValue(rate.cup, typeScale.useShortDecimals),
            style = TextStyle(
                color = if (isPrimary) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSurface,
                fontSize = if (isPrimary) typeScale.heroValueSp else typeScale.cardValueSp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun BrandBadgeIcon(size: Dp) {
    val useGranate = LocalWidgetUseGranateIcon.current
    Image(
        provider = ImageProvider(
            if (useGranate) R.drawable.ic_brand_badge_granate else R.drawable.ic_brand_badge
        ),
        contentDescription = null,
        modifier = GlanceModifier.size(size)
    )
}

@Composable
private fun SourceBadgeWithIcon(
    label: String,
    fontSize: TextUnit,
    compactVertical: Boolean = false,
    modifier: GlanceModifier = GlanceModifier
) {
    Row(
        modifier = modifier
            .background(GlanceTheme.colors.primaryContainer)
            .cornerRadius(12.dp)
            .padding(horizontal = 8.dp, vertical = if (compactVertical) 2.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BrandBadgeIcon(size = if (compactVertical) 14.dp else 16.dp)
        Spacer(modifier = GlanceModifier.width(5.dp))
        Text(
            text = label,
            style = TextStyle(
                color = GlanceTheme.colors.onPrimaryContainer,
                fontSize = fontSize,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun CycleCurrencyPill(
    code: String,
    fontSize: TextUnit,
    compact: Boolean
) {
    val label = if (compact) {
        "${Formatters.currencyShortCode(code)} ↻"
    } else {
        "${Formatters.currencySymbol(code)} ${Formatters.currencyShortCode(code)} ↻"
    }
    Box(
        modifier = GlanceModifier
            .background(GlanceTheme.colors.primary)
            .cornerRadius(12.dp)
            .padding(
                horizontal = if (compact) 6.dp else 8.dp,
                vertical = if (compact) 2.dp else 4.dp
            )
            .clickable(actionRunCallback<CycleCurrencyAction>())
    ) {
        Text(
            text = label,
            style = TextStyle(
                color = GlanceTheme.colors.onPrimary,
                fontSize = fontSize,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun ConverterShortcutPill(
    context: Context,
    compact: Boolean,
    fontSize: TextUnit,
    compactVertical: Boolean = false
) {
    val converterIntent = Intent(context, MainActivity::class.java).apply {
        putExtra(MainActivity.EXTRA_START_TAB, MainActivity.TAB_CONVERTER)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    Box(
        modifier = GlanceModifier
            .background(GlanceTheme.colors.tertiaryContainer)
            .cornerRadius(12.dp)
            .padding(horizontal = 7.dp, vertical = if (compactVertical) 2.dp else 4.dp)
            .clickable(appWidgetActionStartActivity(converterIntent))
    ) {
        Text(
            text = if (compact) "⇄" else "⇄ ${context.getString(R.string.widget_action_converter)}",
            style = TextStyle(
                color = GlanceTheme.colors.onTertiaryContainer,
                fontSize = fontSize,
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
    typeScale: WidgetTypeScale,
    compactCode: Boolean = false,
    modifier: GlanceModifier = GlanceModifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                if (isPrimary) GlanceTheme.colors.primaryContainer
                else GlanceTheme.colors.surfaceVariant
            )
            .cornerRadius(13.dp)
            .padding(horizontal = typeScale.cardPadH, vertical = typeScale.cardPadV),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (compactCode) Formatters.currencyShortCode(rate.code) else Formatters.currencyBadgeLabel(rate.code),
            style = TextStyle(
                color = if (isPrimary) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSurface,
                fontSize = typeScale.cardCodeSp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
        Spacer(modifier = GlanceModifier.defaultWeight())
        if (showDelta) {
            rate.delta24h?.let { delta ->
                val arrow = formatDeltaCompact(delta)
                if (arrow.isNotEmpty()) {
                    Text(
                        text = arrow,
                        style = TextStyle(
                            color = if (delta < 0) GlanceTheme.colors.error else GlanceTheme.colors.tertiary,
                            fontSize = typeScale.deltaSp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Spacer(modifier = GlanceModifier.width(5.dp))
                }
            }
        }
        val formattedVal = formatWidgetCupValue(rate.cup, typeScale.useShortDecimals)
        Text(
            text = if (showCupSuffix) "$formattedVal $" else formattedVal,
            style = TextStyle(
                color = if (isPrimary) GlanceTheme.colors.onPrimaryContainer else GlanceTheme.colors.onSurface,
                fontSize = typeScale.cardValueSp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}

private fun formatDeltaCompact(delta: Double): String = when {
    delta > 0.005 -> "▲${Formatters.formatDelta(delta)}"
    delta < -0.005 -> "▼${Formatters.formatDelta(delta)}"
    else -> "•"
}

internal fun buildOrderedRates(data: WidgetUiData): List<RateEntry> {
    val normalizedPrimary = com.example.domain.model.AlertCurrencies.normalizeCode(data.primaryCode)
    val priority = listOf(normalizedPrimary, "USD", "EUR", "CLA", "MLC", "CAD", "ZELLE").distinct()
    return data.rates
        .distinctBy { com.example.domain.model.AlertCurrencies.normalizeCode(it.code) }
        .sortedBy { entry ->
            val idx = priority.indexOf(com.example.domain.model.AlertCurrencies.normalizeCode(entry.code))
            if (idx >= 0) idx else priority.size
        }
}
