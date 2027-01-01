package com.chuishui.katago

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import io.github.composefluent.FluentTheme
import io.github.composefluent.component.Text

internal data class NoteMarkdownPalette(
    val accent: Color,
    val secondary: Color,
    val quote: Color,
    val codeBackground: Color,
    val codeForeground: Color,
)

private val inlinePattern = Regex(
    """(\*\*(.+?)\*\*)|(~~(.+?)~~)|(`([^`]+)`)|(\[([^\]]+)\]\(([^)]+)\))|(\*([^*]+)\*)|(_([^_]+)_)""",
    RegexOption.DOT_MATCHES_ALL,
)

/**
 * Small Markdown renderer for private study notes. Supports headings, bold,
 * italic, strikethrough, inline/fenced code, blockquotes, lists, task items,
 * rules and links. Raw HTML is shown as text rather than interpreted.
 */
internal fun parseReviewNoteMarkdown(text: String, palette: NoteMarkdownPalette): AnnotatedString = buildAnnotatedString {
    val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
    var inCode = false
    val code = mutableListOf<String>()
    fun appendBase(raw: String, base: SpanStyle?) {
        if (base == null) append(raw) else withStyle(base) { append(raw) }
    }
    fun appendInline(line: String, base: SpanStyle? = null) {
        var last = 0
        for (match in inlinePattern.findAll(line)) {
            if (match.range.first > last) appendBase(line.substring(last, match.range.first), base)
            val g = match.groupValues
            when {
                g[2].isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(g[2]) }
                g[4].isNotEmpty() -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { append(g[4]) }
                g[6].isNotEmpty() -> withStyle(SpanStyle(
                    fontFamily = FontFamily.Monospace, background = palette.codeBackground,
                    color = palette.codeForeground, fontSize = 13.sp,
                )) { append(g[6]) }
                g[8].isNotEmpty() -> withStyle(SpanStyle(color = palette.accent, textDecoration = TextDecoration.Underline)) { append(g[8]) }
                g[11].isNotEmpty() -> withStyle(SpanStyle(fontStyle = FontStyle.Italic, fontWeight = base?.fontWeight)) { append(g[11]) }
                g[13].isNotEmpty() -> withStyle(SpanStyle(fontStyle = FontStyle.Italic, fontWeight = base?.fontWeight)) { append(g[13]) }
            }
            last = match.range.last + 1
        }
        if (last < line.length) appendBase(line.substring(last), base)
    }
    for (line in lines) {
        if (line.trimStart().startsWith("```")) {
            if (inCode) {
                val content = code.joinToString("\n").trimEnd('\n')
                if (content.isNotEmpty()) withStyle(SpanStyle(
                    fontFamily = FontFamily.Monospace, fontSize = 13.sp,
                    background = palette.codeBackground, color = palette.codeForeground,
                )) { append(content) }
                append("\n")
                code.clear()
            }
            inCode = !inCode
            continue
        }
        if (inCode) {
            code += line
            continue
        }
        val trimmed = line.trimStart()
        when {
            trimmed.isEmpty() -> append("\n")
            Regex("""^#{1,6}\s+""").containsMatchIn(trimmed) -> {
                val level = trimmed.takeWhile { it == '#' }.length.coerceIn(1, 4)
                val title = trimmed.drop(level).trimStart()
                val style = SpanStyle(fontWeight = FontWeight.Bold, fontSize = when (level) { 1 -> 18.sp; 2 -> 16.sp; 3 -> 15.sp; else -> 14.sp })
                withStyle(style) { appendInline(title) }
                append("\n")
            }
            Regex("""^([-*_])\s*\1\s*\1[\s\-*_]*$""").matches(trimmed) -> {
                withStyle(SpanStyle(color = palette.secondary)) { append("────────") }
                append("\n")
            }
            trimmed.startsWith("> ") || trimmed == ">" -> {
                withStyle(SpanStyle(color = palette.quote)) { append("│ ") }
                appendInline(trimmed.removePrefix(">").trimStart(), SpanStyle(color = palette.quote))
                append("\n")
            }
            Regex("""^[-*+]\s+\[([ xX])](?:\s+|$)""").containsMatchIn(trimmed) -> {
                val match = Regex("""^([ \t]*)[-*+]\s+\[([ xX])](?:\s+(.*))?$""").matchEntire(line)
                if (match != null) {
                    append(match.groupValues[1] + if (match.groupValues[2].lowercase() == "x") "☑ " else "☐ ")
                    appendInline(match.groupValues[3])
                } else {
                    appendInline(line)
                }
                append("\n")
            }
            trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("+ ") -> {
                val indent = line.length - trimmed.length
                append(" ".repeat(indent) + "• ")
                appendInline(trimmed.drop(2))
                append("\n")
            }
            Regex("""^\s*\d+\.\s+""").containsMatchIn(line) -> {
                val match = Regex("""^(\s*\d+\.\s+)(.*)$""").matchEntire(line)
                if (match != null) {
                    append(match.groupValues[1])
                    appendInline(match.groupValues[2])
                } else {
                    appendInline(line)
                }
                append("\n")
            }
            else -> {
                appendInline(line)
                append("\n")
            }
        }
    }
    if (inCode && code.isNotEmpty()) {
        withStyle(SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = palette.codeForeground)) {
            append(code.joinToString("\n"))
        }
        append("\n")
    }
}

@Composable
internal fun ReviewNoteMarkdown(
    markdown: String,
    modifier: Modifier = Modifier,
    style: TextStyle = FluentTheme.typography.body,
    color: Color = FluentTheme.colors.text.text.primary,
    maxLines: Int = Int.MAX_VALUE,
) {
    val palette = NoteMarkdownPalette(
        accent = FluentTheme.colors.text.accent.primary,
        secondary = FluentTheme.colors.text.text.secondary,
        quote = FluentTheme.colors.text.text.secondary,
        codeBackground = FluentTheme.colors.background.solid.quaternary,
        codeForeground = color,
    )
    val rendered = remember(markdown, palette) { parseReviewNoteMarkdown(markdown, palette) }
    Text(
        text = rendered,
        modifier = modifier.fillMaxWidth(),
        style = style.copy(color = color),
        maxLines = maxLines,
        overflow = if (maxLines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis,
    )
}
