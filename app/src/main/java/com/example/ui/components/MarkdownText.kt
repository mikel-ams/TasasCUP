package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.util.ExternalUrlHelper
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal sealed interface MarkdownInline {
    data class Plain(val text: String) : MarkdownInline
    data class Bold(val text: String) : MarkdownInline
    data class Italic(val text: String) : MarkdownInline
    data class Code(val text: String) : MarkdownInline
    data class Link(val label: String, val url: String) : MarkdownInline
}

internal sealed interface MarkdownBlock {
    data class Heading(val level: Int, val inlines: List<MarkdownInline>) : MarkdownBlock
    data class Bullet(val inlines: List<MarkdownInline>) : MarkdownBlock
    data class Numbered(val number: String, val inlines: List<MarkdownInline>) : MarkdownBlock
    data class Quote(val inlines: List<MarkdownInline>) : MarkdownBlock
    data class Paragraph(val inlines: List<MarkdownInline>) : MarkdownBlock
    data object Divider : MarkdownBlock
}

private val HEADING_REGEX = Regex("""^(#{1,6})\s+(.*)$""")
private val BULLET_REGEX = Regex("""^[-*+]\s+(.*)$""")
private val NUMBERED_REGEX = Regex("""^(\d{1,3})\.\s+(.*)$""")
private val QUOTE_REGEX = Regex("""^>\s?(.*)$""")
private val DIVIDER_REGEX = Regex("""^(?:---|\*\*\*|___)\s*$""")
private val INLINE_TOKEN_REGEX = Regex(
    """\[([^\]\n]+)]\(([^)\s]+)\)|`([^`\n]+)`|\*\*([^*\n]+)\*\*|__([^_\n]+)__|\*([^*\n]+)\*|_([^_\n]+)_"""
)

internal fun isSafeMarkdownHttpsUrl(raw: String): Boolean {
    val trimmed = raw.trim()
    if (trimmed.isEmpty() || trimmed.any { it.isISOControl() }) return false
    val parsed = trimmed.toHttpUrlOrNull() ?: return false
    return parsed.scheme == "https" && parsed.username.isEmpty() && parsed.password.isEmpty()
}

internal fun parseMarkdownInlines(text: String): List<MarkdownInline> {
    if (text.isEmpty()) return emptyList()
    val result = mutableListOf<MarkdownInline>()
    var cursor = 0
    for (match in INLINE_TOKEN_REGEX.findAll(text)) {
        if (match.range.first > cursor) {
            result += MarkdownInline.Plain(text.substring(cursor, match.range.first))
        }
        val linkLabel = match.groups[1]?.value
        val linkUrl = match.groups[2]?.value
        val code = match.groups[3]?.value
        val boldStars = match.groups[4]?.value
        val boldUnders = match.groups[5]?.value
        val italicStar = match.groups[6]?.value
        val italicUnder = match.groups[7]?.value

        when {
            linkLabel != null && linkUrl != null -> {
                if (isSafeMarkdownHttpsUrl(linkUrl)) {
                    result += MarkdownInline.Link(label = linkLabel, url = linkUrl.trim())
                } else {
                    result += MarkdownInline.Plain(linkLabel)
                }
            }
            code != null -> result += MarkdownInline.Code(code)
            boldStars != null -> result += MarkdownInline.Bold(boldStars)
            boldUnders != null -> result += MarkdownInline.Bold(boldUnders)
            italicStar != null -> result += MarkdownInline.Italic(italicStar)
            italicUnder != null -> result += MarkdownInline.Italic(italicUnder)
        }
        cursor = match.range.last + 1
    }
    if (cursor < text.length) {
        result += MarkdownInline.Plain(text.substring(cursor))
    }
    return result
}

internal fun parseMarkdownBlocks(raw: String): List<MarkdownBlock> {
    val normalized = raw.replace("\r\n", "\n").replace('\r', '\n')
    val blocks = mutableListOf<MarkdownBlock>()
    val paragraphBuffer = mutableListOf<String>()

    fun flushParagraph() {
        if (paragraphBuffer.isNotEmpty()) {
            val joined = paragraphBuffer.joinToString(" ")
            blocks += MarkdownBlock.Paragraph(parseMarkdownInlines(joined))
            paragraphBuffer.clear()
        }
    }

    for (rawLine in normalized.lines()) {
        val line = rawLine.trim()
        if (line.isEmpty()) {
            flushParagraph()
            continue
        }
        if (DIVIDER_REGEX.matches(line)) {
            flushParagraph()
            blocks += MarkdownBlock.Divider
            continue
        }
        HEADING_REGEX.matchEntire(line)?.let { match ->
            flushParagraph()
            blocks += MarkdownBlock.Heading(
                level = match.groupValues[1].length,
                inlines = parseMarkdownInlines(match.groupValues[2].trim())
            )
            continue
        }
        BULLET_REGEX.matchEntire(line)?.let { match ->
            flushParagraph()
            blocks += MarkdownBlock.Bullet(parseMarkdownInlines(match.groupValues[1].trim()))
            continue
        }
        NUMBERED_REGEX.matchEntire(line)?.let { match ->
            flushParagraph()
            blocks += MarkdownBlock.Numbered(
                number = match.groupValues[1],
                inlines = parseMarkdownInlines(match.groupValues[2].trim())
            )
            continue
        }
        QUOTE_REGEX.matchEntire(line)?.let { match ->
            flushParagraph()
            blocks += MarkdownBlock.Quote(parseMarkdownInlines(match.groupValues[1].trim()))
            continue
        }
        paragraphBuffer += line
    }
    flushParagraph()
    return blocks
}

internal fun extractChangelogSection(
    raw: String,
    versionName: String? = null,
    latestOnly: Boolean = false
): String {
    val sections = raw.replace("\r\n", "\n")
        .split(Regex("(?m)(?=^## )"))
        .filter { it.trimStart().startsWith("## ") }
    if (sections.isEmpty()) return raw.trim()
    if (!versionName.isNullOrBlank()) {
        val clean = versionName.trim().removePrefix("v")
        val versionRegex = Regex("""^##\s+\[?v?${Regex.escape(clean)}(?:\]|\b)""", RegexOption.IGNORE_CASE)
        val matched = sections.firstOrNull { section ->
            versionRegex.containsMatchIn(section.lineSequence().firstOrNull().orEmpty().trim())
        }
        if (matched != null) return matched.trim()
    }
    return if (latestOnly) sections.first().trim() else raw.trim()
}

@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    baseStyle: TextStyle = MaterialTheme.typography.bodyMedium
) {
    val context = LocalContext.current
    val noBrowserMsg = stringResource(R.string.about_no_browser)
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val primaryColor = MaterialTheme.colorScheme.primary
    val codeBg = MaterialTheme.colorScheme.surfaceContainerHighest
    val quoteBar = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    val dividerColor = MaterialTheme.colorScheme.outlineVariant

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        2 -> MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        else -> MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                    }
                    val color = if (block.level <= 2) textColor else primaryColor
                    Text(
                        text = buildMarkdownAnnotatedString(
                            inlines = block.inlines,
                            linkColor = primaryColor,
                            codeBackground = codeBg,
                            onOpenUrl = { url -> ExternalUrlHelper.openSafeHttpsUrl(context, url, noBrowserMsg) }
                        ),
                        style = style,
                        color = color,
                        modifier = Modifier.padding(top = if (block.level <= 2) 4.dp else 2.dp)
                    )
                }

                is MarkdownBlock.Bullet -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "•",
                            style = baseStyle.copy(fontWeight = FontWeight.Bold),
                            color = primaryColor
                        )
                        Text(
                            text = buildMarkdownAnnotatedString(
                                inlines = block.inlines,
                                linkColor = primaryColor,
                                codeBackground = codeBg,
                                onOpenUrl = { url -> ExternalUrlHelper.openSafeHttpsUrl(context, url, noBrowserMsg) }
                            ),
                            style = baseStyle,
                            color = textColor,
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
                            style = baseStyle.copy(fontWeight = FontWeight.SemiBold),
                            color = primaryColor
                        )
                        Text(
                            text = buildMarkdownAnnotatedString(
                                inlines = block.inlines,
                                linkColor = primaryColor,
                                codeBackground = codeBg,
                                onOpenUrl = { url -> ExternalUrlHelper.openSafeHttpsUrl(context, url, noBrowserMsg) }
                            ),
                            style = baseStyle,
                            color = textColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.Quote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .background(quoteBar, RoundedCornerShape(2.dp))
                                .padding(vertical = 10.dp)
                        )
                        Text(
                            text = buildMarkdownAnnotatedString(
                                inlines = block.inlines,
                                linkColor = primaryColor,
                                codeBackground = codeBg,
                                onOpenUrl = { url -> ExternalUrlHelper.openSafeHttpsUrl(context, url, noBrowserMsg) }
                            ),
                            style = baseStyle,
                            color = textColor.copy(alpha = 0.88f),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = buildMarkdownAnnotatedString(
                            inlines = block.inlines,
                            linkColor = primaryColor,
                            codeBackground = codeBg,
                            onOpenUrl = { url -> ExternalUrlHelper.openSafeHttpsUrl(context, url, noBrowserMsg) }
                        ),
                        style = baseStyle,
                        color = textColor
                    )
                }

                MarkdownBlock.Divider -> {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = dividerColor
                    )
                }
            }
        }
    }
}

internal fun buildMarkdownAnnotatedString(
    inlines: List<MarkdownInline>,
    linkColor: Color,
    codeBackground: Color,
    onOpenUrl: (String) -> Unit
): AnnotatedString = buildAnnotatedString {
    inlines.forEach { inline ->
        when (inline) {
            is MarkdownInline.Plain -> append(inline.text)
            is MarkdownInline.Bold -> {
                val start = length
                append(inline.text)
                addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, length)
            }
            is MarkdownInline.Italic -> {
                val start = length
                append(inline.text)
                addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, length)
            }
            is MarkdownInline.Code -> {
                val start = length
                append(" ${inline.text} ")
                addStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = codeBackground
                    ),
                    start,
                    length
                )
            }
            is MarkdownInline.Link -> {
                val start = length
                append(inline.label)
                val end = length
                addLink(
                    LinkAnnotation.Clickable(
                        tag = inline.url,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline,
                                fontWeight = FontWeight.Medium
                            )
                        ),
                        linkInteractionListener = { onOpenUrl(inline.url) }
                    ),
                    start = start,
                    end = end
                )
            }
        }
    }
}
