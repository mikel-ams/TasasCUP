package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.example.BuildConfig
import com.example.R
import com.example.ui.theme.CondensedHeroBadgeFontFamily
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.LocalTrendColors
import com.example.ui.theme.TabularNumericStyle
import com.example.ui.theme.TitleBarFontFamily
import com.example.util.ExternalUrlHelper
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

internal enum class ChangelogCategoryKind {
    ADDED,
    CHANGED,
    FIXED,
    REMOVED,
    GENERAL
}

internal data class ChangelogCategoryGroup(
    val title: String?,
    val kind: ChangelogCategoryKind,
    val blocks: List<MarkdownBlock>
)

internal data class ChangelogVersionEntry(
    val version: String,
    val dateLabel: String?,
    val buildLabel: String?,
    val groups: List<ChangelogCategoryGroup>
)

private val VERSION_SECTION_SPLIT_REGEX = Regex("(?m)(?=^## )")
private val CATEGORY_HEADING_REGEX = Regex("""^#{3,4}\s+(.+)$""")
private val ISO_DATE_REGEX = Regex("""\b(\d{4})-(\d{2})-(\d{2})\b""")
private val ES_DATE_REGEX = Regex("""\b(\d{2}/\d{2}/\d{4})\b""")
private val BUILD_LABEL_REGEX = Regex("""\b(Build\s+\d+)\b""", RegexOption.IGNORE_CASE)
private val BRACKETED_VERSION_REGEX = Regex("""^\[?v?([^\]\s—–|]+)\]?(.*)$""", RegexOption.IGNORE_CASE)

internal fun classifyChangelogCategory(rawHeading: String): ChangelogCategoryKind {
    val normalized = rawHeading.trim().lowercase()
    return when {
        normalized.startsWith("añad") ||
            normalized.startsWith("anad") ||
            normalized.startsWith("nuev") ||
            normalized.startsWith("novedad") ||
            normalized.startsWith("added") ||
            normalized.startsWith("new") -> ChangelogCategoryKind.ADDED

        normalized.startsWith("camb") ||
            normalized.startsWith("mejor") ||
            normalized.startsWith("actualiz") ||
            normalized.startsWith("changed") ||
            normalized.startsWith("improved") ||
            normalized.startsWith("updated") -> ChangelogCategoryKind.CHANGED

        normalized.startsWith("correg") ||
            normalized.startsWith("correcc") ||
            normalized.startsWith("arregl") ||
            normalized.startsWith("solucion") ||
            normalized.startsWith("fixed") ||
            normalized.startsWith("bugfix") -> ChangelogCategoryKind.FIXED

        normalized.startsWith("elimin") ||
            normalized.startsWith("remov") ||
            normalized.startsWith("seguridad") ||
            normalized.startsWith("deprec") ||
            normalized.startsWith("security") -> ChangelogCategoryKind.REMOVED

        else -> ChangelogCategoryKind.GENERAL
    }
}

internal fun parseChangelogEntries(raw: String): List<ChangelogVersionEntry> {
    val normalized = raw.replace("\r\n", "\n").replace('\r', '\n')
    val sections = normalized.split(VERSION_SECTION_SPLIT_REGEX)
        .filter { it.trimStart().startsWith("## ") }
    if (sections.isEmpty()) return emptyList()

    return sections.mapNotNull { section ->
        val lines = section.lines()
        val headerContent = lines.firstOrNull()?.removePrefix("##")?.trim().orEmpty()
        if (headerContent.isEmpty()) return@mapNotNull null

        val match = BRACKETED_VERSION_REGEX.matchEntire(headerContent)
        val rawVersion = match?.groupValues?.get(1)?.trim()?.trimEnd(']') ?: headerContent
        val version = rawVersion.ifBlank { return@mapNotNull null }
        val remainder = match?.groupValues?.get(2).orEmpty()

        val dateLabel = ISO_DATE_REGEX.find(remainder)?.let { iso ->
            "${iso.groupValues[3]}/${iso.groupValues[2]}/${iso.groupValues[1]}"
        } ?: ES_DATE_REGEX.find(remainder)?.groupValues?.get(1)

        val buildLabel = BUILD_LABEL_REGEX.find(remainder)?.groupValues?.get(1)
            ?.replace(Regex("\\s+"), " ")
            ?.replaceFirstChar { it.uppercaseChar() }

        val bodyLines = lines.drop(1)
        val groups = mutableListOf<ChangelogCategoryGroup>()
        var currentTitle: String? = null
        val buffer = mutableListOf<String>()

        fun flushGroup() {
            val joined = buffer.joinToString("\n").trim()
            if (joined.isNotEmpty()) {
                val blocks = parseMarkdownBlocks(joined)
                if (blocks.isNotEmpty()) {
                    groups += ChangelogCategoryGroup(
                        title = currentTitle,
                        kind = currentTitle?.let(::classifyChangelogCategory) ?: ChangelogCategoryKind.GENERAL,
                        blocks = blocks
                    )
                }
            }
            buffer.clear()
        }

        for (line in bodyLines) {
            val trimmed = line.trim()
            val headingMatch = CATEGORY_HEADING_REGEX.matchEntire(trimmed)
            if (headingMatch != null) {
                flushGroup()
                currentTitle = headingMatch.groupValues[1].trim()
            } else {
                buffer += line
            }
        }
        flushGroup()

        ChangelogVersionEntry(
            version = version,
            dateLabel = dateLabel,
            buildLabel = buildLabel,
            groups = groups
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangelogBottomSheet(
    title: String,
    markdown: String?,
    showFullHistory: Boolean,
    onShowFullHistory: () -> Unit,
    onDismiss: () -> Unit,
    installedVersionName: String = BuildConfig.VERSION_NAME
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val reduceMotion = LocalReduceMotion.current
    val entries = remember(markdown) {
        markdown?.takeIf { it.isNotBlank() }?.let(::parseChangelogEntries).orEmpty()
    }
    val expandedVersions = remember(entries.size) { mutableStateMapOf<String, Boolean>() }

    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val sheetContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
    val isDarkSurface = sheetContainerColor.luminance() < 0.4f
    val density = LocalDensity.current
    var headerHeight by remember { mutableStateOf(92.dp) }
    val headerHazeState = rememberHazeState()
    val headerHazeStyle = remember(sheetContainerColor) {
        HazeStyle(
            backgroundColor = sheetContainerColor,
            blurRadius = 22.dp,
            noiseFactor = 0.0f,
            tint = HazeTint(sheetContainerColor.copy(alpha = 0.16f)),
            fallbackTint = HazeTint(sheetContainerColor.copy(alpha = 0.82f))
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = sheetShape,
        containerColor = sheetContainerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        // Handle y cabecera se dibujan dentro del overlay para que el difuminado alpha 80% → 0%
        // cubra toda la zona superior sin dejar una franja sólida.
        dragHandle = null,
        // Evita la franja sólida que Material 3 añade sobre la barra de navegación del sistema.
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        // Mantiene el borde redondeado superior y el dragHandle bajo la barra de estado/recorte.
        modifier = Modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            .testTag("changelog_bottom_sheet")
    ) {
        val view = LocalView.current
        SideEffect {
            val dialogWindow = (view.parent as? DialogWindowProvider)?.window
            if (dialogWindow != null) {
                WindowCompat.setDecorFitsSystemWindows(dialogWindow, false)
                @Suppress("DEPRECATION")
                dialogWindow.navigationBarColor = AndroidColor.TRANSPARENT
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    dialogWindow.isNavigationBarContrastEnforced = false
                }
                WindowCompat.getInsetsController(dialogWindow, dialogWindow.decorView)
                    .isAppearanceLightNavigationBars = !isDarkSurface
            }
        }

        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .hazeSource(state = headerHazeState)
            ) {
            when {
                markdown == null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                top = headerHeight + 36.dp,
                                bottom = navBarBottom + 48.dp
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                markdown.isBlank() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = 24.dp,
                                end = 24.dp,
                                top = headerHeight + 28.dp,
                                bottom = navBarBottom + 40.dp
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.updates_history_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                entries.isEmpty() -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(
                            start = 20.dp,
                            end = 20.dp,
                            top = headerHeight + 8.dp,
                            bottom = navBarBottom + 28.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            MarkdownText(
                                markdown = markdown,
                                baseStyle = MaterialTheme.typography.bodyMedium
                            )
                        }
                        if (!showFullHistory) {
                            item {
                                ViewFullHistoryButton(onClick = onShowFullHistory)
                            }
                        }
                        item {
                            ChangelogBrandFooter()
                        }
                    }
                }

                else -> {
                    val featured = entries.first()
                    val previous = if (showFullHistory) entries.drop(1) else emptyList()
                    val cleanInstalled = installedVersionName.trim().removePrefix("v").removePrefix("V")
                    val isFeaturedCurrent = featured.version.equals(cleanInstalled, ignoreCase = true) ||
                        !showFullHistory

                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(
                            start = 18.dp,
                            end = 18.dp,
                            top = headerHeight + 6.dp,
                            bottom = navBarBottom + 24.dp
                        )
                    ) {
                        item(key = "featured_${featured.version}") {
                            FeaturedChangelogCard(
                                entry = featured,
                                isCurrent = isFeaturedCurrent
                            )
                        }

                        if (!showFullHistory) {
                            item(key = "view_full_history") {
                                Spacer(modifier = Modifier.height(14.dp))
                                ViewFullHistoryButton(onClick = onShowFullHistory)
                            }
                        }

                        if (previous.isNotEmpty()) {
                            item(key = "previous_section_header") {
                                Spacer(modifier = Modifier.height(22.dp))
                                Text(
                                    text = stringResource(R.string.updates_history_previous_section),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                        .testTag("changelog_previous_section")
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                            }

                            itemsIndexed(
                                items = previous,
                                key = { index, item -> "prev_${item.version}_$index" }
                            ) { index, entry ->
                                val isExpanded = expandedVersions[entry.version] == true
                                TimelineChangelogRow(
                                    entry = entry,
                                    isFirst = index == 0,
                                    isLast = index == previous.lastIndex,
                                    isExpanded = isExpanded,
                                    reduceMotion = reduceMotion,
                                    onToggle = {
                                        expandedVersions[entry.version] = !isExpanded
                                    }
                                )
                            }
                        }

                        item(key = "brand_footer") {
                            ChangelogBrandFooter()
                        }
                    }
                }
            }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .clip(sheetShape)
                    .onSizeChanged { size ->
                        if (size.height > 0) {
                            headerHeight = with(density) { size.height.toDp() }
                        }
                    }
                    .testTag("changelog_header_overlay")
            ) {
                // Desenfoque progresivo Haze en el 50% superior (empieza a la mitad del difuminado)
                Spacer(
                    modifier = Modifier
                        .matchParentSize()
                        .padding(bottom = headerHeight * 0.5f)
                        .clipToBounds()
                        .hazeEffect(state = headerHazeState, style = headerHazeStyle) {
                            progressive = HazeProgressive.verticalGradient(
                                startIntensity = 1f,
                                endIntensity = 0f
                            )
                        }
                )
                // Difuminado vertical 80% → 0% mezclado sobre el desenfoque
                Spacer(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to sheetContainerColor.copy(alpha = 0.80f),
                                0.55f to sheetContainerColor.copy(alpha = 0.62f),
                                0.82f to sheetContainerColor.copy(alpha = 0.28f),
                                1.0f to sheetContainerColor.copy(alpha = 0.0f)
                            )
                        )
                )
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        BottomSheetDefaults.DragHandle(
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        )
                    }
                    ChangelogSheetHeader(
                        title = title,
                        onDismiss = onDismiss
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun ChangelogSheetHeader(
    title: String,
    onDismiss: () -> Unit
) {
    val closeCd = stringResource(R.string.updates_history_close_cd)
    val iconShape = CircleShape
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 10.dp, top = 2.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = iconShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier
                .size(42.dp)
                .glassTopHighlight(shape = iconShape, fadeDistance = 12.dp, strokeWidthPx = 1.2f)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium.copy(
                fontFamily = TitleBarFontFamily,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.sp
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        IconButton(
            onClick = onDismiss,
            modifier = Modifier
                .semantics { contentDescription = closeCd }
                .testTag("changelog_close_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun FeaturedChangelogCard(
    entry: ChangelogVersionEntry,
    isCurrent: Boolean
) {
    val cardShape = RoundedCornerShape(26.dp)
    val containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.62f)
    val borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)

    Surface(
        shape = cardShape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .glassTopHighlight(shape = cardShape, fadeDistance = 24.dp)
            .testTag("changelog_featured_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = entry.version,
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontFamily = TitleBarFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 28.sp,
                        lineHeight = 32.sp
                    ).merge(TabularNumericStyle),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isCurrent) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                text = stringResource(R.string.updates_history_current_badge),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = CondensedHeroBadgeFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp
                                ),
                                color = MaterialTheme.colorScheme.onPrimary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    val metaText = listOfNotNull(entry.dateLabel, entry.buildLabel)
                        .joinToString(" · ")
                    if (metaText.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.25f),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.26f)
                            )
                        ) {
                            Text(
                                text = metaText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = CondensedHeroBadgeFontFamily,
                                    fontWeight = FontWeight.SemiBold
                                ).merge(TabularNumericStyle),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            if (entry.groups.isNotEmpty()) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.16f)
                )

                ChangelogGroupsList(
                    groups = entry.groups,
                    bodyTextColor = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun TimelineChangelogRow(
    entry: ChangelogVersionEntry,
    isFirst: Boolean,
    isLast: Boolean,
    isExpanded: Boolean,
    reduceMotion: Boolean,
    onToggle: () -> Unit
) {
    val lineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)
    val dotColor = if (isExpanded) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    }
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "changelog_chevron_rotation"
    )
    val toggleCd = stringResource(
        if (isExpanded) R.string.updates_history_collapse_cd else R.string.updates_history_expand_cd,
        entry.version
    )
    val cardShape = RoundedCornerShape(22.dp)
    val metaLabel = listOfNotNull(entry.dateLabel, entry.buildLabel).joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        Canvas(
            modifier = Modifier
                .width(24.dp)
                .fillMaxHeight()
        ) {
            val centerX = size.width / 2f
            val dotY = 28.dp.toPx().coerceAtMost(size.height / 2f)
            val strokePx = 2.dp.toPx()
            val dotRadius = (if (isExpanded) 5.5.dp else 4.5.dp).toPx()

            if (!isFirst) {
                drawLine(
                    color = lineColor,
                    start = Offset(centerX, 0f),
                    end = Offset(centerX, (dotY - dotRadius - 2.dp.toPx()).coerceAtLeast(0f)),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round
                )
            }
            if (!isLast) {
                drawLine(
                    color = lineColor,
                    start = Offset(centerX, (dotY + dotRadius + 2.dp.toPx()).coerceAtMost(size.height)),
                    end = Offset(centerX, size.height),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round
                )
            }
            drawCircle(
                color = dotColor,
                radius = dotRadius,
                center = Offset(centerX, dotY)
            )
        }

        Spacer(modifier = Modifier.width(6.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = if (isLast) 0.dp else 10.dp)
        ) {
            Surface(
                shape = cardShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(
                    1.dp,
                    if (isExpanded) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .glassTopHighlight(shape = cardShape, fadeDistance = 14.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable(
                                role = Role.Button,
                                onClickLabel = toggleCd,
                                onClick = onToggle
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("changelog_version_row_${entry.version}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = entry.version,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold
                            ).merge(TabularNumericStyle),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        if (metaLabel.isNotEmpty()) {
                            Text(
                                text = metaLabel,
                                style = MaterialTheme.typography.labelSmall.merge(TabularNumericStyle),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(20.dp)
                                .rotate(chevronRotation)
                        )
                    }

                    AnimatedVisibility(
                        visible = isExpanded,
                        enter = if (reduceMotion) {
                            fadeIn(snap())
                        } else {
                            expandVertically(tween(220)) + fadeIn(tween(180))
                        },
                        exit = if (reduceMotion) {
                            fadeOut(snap())
                        } else {
                            shrinkVertically(tween(180)) + fadeOut(tween(120))
                        }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                            )
                            ChangelogGroupsList(
                                groups = entry.groups,
                                bodyTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChangelogGroupsList(
    groups: List<ChangelogCategoryGroup>,
    bodyTextColor: Color
) {
    val context = LocalContext.current
    val noBrowserMsg = stringResource(R.string.about_no_browser)
    val linkColor = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val onOpenUrl: (String) -> Unit = { url ->
        ExternalUrlHelper.openSafeHttpsUrl(context, url, noBrowserMsg)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        groups.forEach { group ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!group.title.isNullOrBlank()) {
                    ChangelogCategoryPill(
                        label = group.title,
                        kind = group.kind
                    )
                }

                val bulletDotColor = categoryAccentColor(group.kind)

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    group.blocks.forEach { block ->
                        when (block) {
                            is MarkdownBlock.Bullet -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 8.dp)
                                            .size(5.dp)
                                            .background(
                                                color = bulletDotColor.copy(alpha = 0.85f),
                                                shape = CircleShape
                                            )
                                    )
                                    Text(
                                        text = buildMarkdownAnnotatedString(
                                            inlines = block.inlines,
                                            linkColor = linkColor,
                                            codeBackground = codeBg,
                                            onOpenUrl = onOpenUrl
                                        ),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = bodyTextColor,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            is MarkdownBlock.Numbered -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = "${block.number}.",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ).merge(TabularNumericStyle),
                                        color = bulletDotColor
                                    )
                                    Text(
                                        text = buildMarkdownAnnotatedString(
                                            inlines = block.inlines,
                                            linkColor = linkColor,
                                            codeBackground = codeBg,
                                            onOpenUrl = onOpenUrl
                                        ),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = bodyTextColor,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            is MarkdownBlock.Paragraph -> {
                                Text(
                                    text = buildMarkdownAnnotatedString(
                                        inlines = block.inlines,
                                        linkColor = linkColor,
                                        codeBackground = codeBg,
                                        onOpenUrl = onOpenUrl
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = bodyTextColor
                                )
                            }

                            is MarkdownBlock.Heading -> {
                                Text(
                                    text = buildMarkdownAnnotatedString(
                                        inlines = block.inlines,
                                        linkColor = linkColor,
                                        codeBackground = codeBg,
                                        onOpenUrl = onOpenUrl
                                    ),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = bulletDotColor
                                )
                            }

                            is MarkdownBlock.Quote -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.25f),
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(3.dp)
                                            .height(18.dp)
                                            .background(bulletDotColor.copy(alpha = 0.65f), RoundedCornerShape(2.dp))
                                    )
                                    Text(
                                        text = buildMarkdownAnnotatedString(
                                            inlines = block.inlines,
                                            linkColor = linkColor,
                                            codeBackground = codeBg,
                                            onOpenUrl = onOpenUrl
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = bodyTextColor.copy(alpha = 0.9f),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            MarkdownBlock.Divider -> {
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 2.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun categoryAccentColor(kind: ChangelogCategoryKind): Color {
    val scheme = MaterialTheme.colorScheme
    val trend = LocalTrendColors.current
    return when (kind) {
        ChangelogCategoryKind.ADDED -> scheme.primary
        ChangelogCategoryKind.CHANGED -> scheme.tertiary
        ChangelogCategoryKind.FIXED -> trend.upAccent
        ChangelogCategoryKind.REMOVED -> scheme.error
        ChangelogCategoryKind.GENERAL -> scheme.secondary
    }
}

@Composable
private fun ChangelogCategoryPill(
    label: String,
    kind: ChangelogCategoryKind
) {
    val scheme = MaterialTheme.colorScheme
    val trend = LocalTrendColors.current
    val (container, content, border) = when (kind) {
        ChangelogCategoryKind.ADDED -> Triple(
            scheme.primaryContainer.copy(alpha = 0.7f),
            scheme.onPrimaryContainer,
            scheme.primary.copy(alpha = 0.48f)
        )
        ChangelogCategoryKind.CHANGED -> Triple(
            scheme.tertiaryContainer.copy(alpha = 0.75f),
            scheme.onTertiaryContainer,
            scheme.tertiary.copy(alpha = 0.5f)
        )
        ChangelogCategoryKind.FIXED -> Triple(
            trend.upContainer.copy(alpha = 0.85f),
            trend.onUpContainer,
            trend.upAccent.copy(alpha = 0.5f)
        )
        ChangelogCategoryKind.REMOVED -> Triple(
            scheme.errorContainer.copy(alpha = 0.8f),
            scheme.onErrorContainer,
            scheme.error.copy(alpha = 0.45f)
        )
        ChangelogCategoryKind.GENERAL -> Triple(
            scheme.secondaryContainer.copy(alpha = 0.8f),
            scheme.onSecondaryContainer,
            scheme.outline.copy(alpha = 0.4f)
        )
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = container,
        border = BorderStroke(1.dp, border)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = CondensedHeroBadgeFontFamily,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp
            ),
            color = content,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ViewFullHistoryButton(
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("changelog_view_full_history_button")
    ) {
        Icon(
            imageVector = Icons.Rounded.History,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.size(ButtonDefaults.IconSpacing))
        Text(stringResource(R.string.updates_modal_view_full_history))
    }
}

@Composable
private fun ChangelogBrandFooter() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp, bottom = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineLarge.copy(
                fontFamily = TitleBarFontFamily,
                fontWeight = FontWeight.Normal,
                fontSize = 26.sp,
                letterSpacing = 0.4.sp
            ),
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.24f)
        )
    }
}
