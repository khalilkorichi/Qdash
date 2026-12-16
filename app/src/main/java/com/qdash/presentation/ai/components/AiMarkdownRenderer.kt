package com.qdash.presentation.ai.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val INVISIBLE_CHARS_REGEX = Regex("[\u200B-\u200D\u200E\u200F\uFEFF]")
private val HR_REGEX = Regex("^[-*_]{3,}$")
private val NUMBERED_LIST_REGEX = Regex("^(\\d+)[.):]\\s+(.*)")
private val BULLET_PREFIX_REGEX = Regex("^[-*•]\\s+")

fun parseMarkdown(text: String, baseColor: Color): AnnotatedString {
    val cleanedText = INVISIBLE_CHARS_REGEX.replace(text, "")
    return buildAnnotatedString {
        var i = 0
        val length = cleanedText.length
        while (i < length) {
            when {
                i + 1 < length && cleanedText[i] == '~' && cleanedText[i + 1] == '~' -> {
                    val end = cleanedText.indexOf("~~", i + 2)
                    if (end != -1) {
                        pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                        append(cleanedText.substring(i + 2, end))
                        pop()
                        i = end + 2
                    } else {
                        append("~~")
                        i += 2
                    }
                }
                i + 1 < length && cleanedText[i] == '*' && cleanedText[i + 1] == '*' -> {
                    val end = cleanedText.indexOf("**", i + 2)
                    if (end != -1) {
                        pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                        append(parseMarkdownInner(cleanedText.substring(i + 2, end), baseColor))
                        pop()
                        i = end + 2
                    } else {
                        append("**")
                        i += 2
                    }
                }
                cleanedText[i] == '*' && i + 1 < length && cleanedText[i + 1] != ' ' -> {
                    val end = cleanedText.indexOf('*', i + 1)
                    if (end != -1 && cleanedText[end - 1] != ' ') {
                        pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                        append(cleanedText.substring(i + 1, end))
                        pop()
                        i = end + 1
                    } else {
                        append('*')
                        i++
                    }
                }
                cleanedText[i] == '`' -> {
                    val end = cleanedText.indexOf('`', i + 1)
                    if (end != -1) {
                        pushStyle(
                            SpanStyle(
                                fontFamily = FontFamily.Monospace,
                                background = baseColor.copy(alpha = 0.08f),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                letterSpacing = 0.2.sp
                            )
                        )
                        append(' ')
                        append(cleanedText.substring(i + 1, end))
                        append(' ')
                        pop()
                        i = end + 1
                    } else {
                        append('`')
                        i++
                    }
                }
                else -> {
                    append(cleanedText[i])
                    i++
                }
            }
        }
    }
}

private fun parseMarkdownInner(text: String, baseColor: Color): AnnotatedString {
    return buildAnnotatedString {
        var i = 0
        val length = text.length
        while (i < length) {
            if (text[i] == '`') {
                val end = text.indexOf('`', i + 1)
                if (end != -1) {
                    pushStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = baseColor.copy(alpha = 0.08f),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    )
                    append(' ')
                    append(text.substring(i + 1, end))
                    append(' ')
                    pop()
                    i = end + 1
                    continue
                }
            }
            append(text[i])
            i++
        }
    }
}

@Composable
fun CodeBlock(code: String, language: String = "") {
    val accentColor = MaterialTheme.colorScheme.primary
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(accentColor.copy(alpha = 0.08f))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = language.ifBlank { "code" },
                color = accentColor,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            IconButton(
                onClick = {
                    clipboard.setText(AnnotatedString(code))
                    Toast.makeText(context, "تم نسخ الكود", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.size(22.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = "نسخ الكود",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
        Text(
            text = code,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.5.sp,
            lineHeight = 17.sp,
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(12.dp)
        )
    }
}

@Composable
fun MarkdownMessageText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier
) {
    val lines = remember(text) { text.split("\n") }
    val accentColor = MaterialTheme.colorScheme.primary
    val rtlStyle = remember(style) {
        style.copy(textAlign = TextAlign.Start, textDirection = TextDirection.ContentOrRtl)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        var inCodeBlock = false
        var codeBlockLanguage = ""
        val codeBlockLines = mutableListOf<String>()

        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val trimmed = INVISIBLE_CHARS_REGEX.replace(line, "").trim()

            if (!inCodeBlock && trimmed.startsWith("|") && trimmed.endsWith("|") && trimmed.count { it == '|' } >= 2) {
                val tableLines = mutableListOf<String>()
                while (i < lines.size) {
                    val t = INVISIBLE_CHARS_REGEX.replace(lines[i], "").trim()
                    if (t.startsWith("|") && t.endsWith("|") && t.count { it == '|' } >= 2) {
                        tableLines.add(t)
                        i++
                    } else break
                }
                RenderMarkdownTable(tableLines, color)
                continue
            }

            if (trimmed.startsWith("```")) {
                if (inCodeBlock) {
                    CodeBlock(codeBlockLines.joinToString("\n"), codeBlockLanguage)
                    codeBlockLines.clear()
                    codeBlockLanguage = ""
                    inCodeBlock = false
                } else {
                    codeBlockLanguage = trimmed.removePrefix("```").trim()
                    inCodeBlock = true
                }
            } else if (inCodeBlock) {
                codeBlockLines.add(line)
            } else {
                RenderMarkdownLine(trimmed = trimmed, rawLine = line, style = rtlStyle, color = color, accentColor = accentColor)
            }
            i++
        }

        if (inCodeBlock && codeBlockLines.isNotEmpty()) {
            CodeBlock(codeBlockLines.joinToString("\n"), codeBlockLanguage)
        }
    }
}

@Composable
private fun RenderMarkdownLine(
    trimmed: String,
    rawLine: String,
    style: TextStyle,
    color: Color,
    accentColor: Color
) {
    when {
        trimmed.startsWith(">") -> {
            val quoteContent = trimmed.removePrefix(">").trim()
            if (quoteContent.isNotEmpty()) {
                val annotated = remember(quoteContent, color) { parseMarkdown(quoteContent, color) }
                Surface(
                    color = accentColor.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(0.5.dp, accentColor.copy(alpha = 0.22f)),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(2.dp))
                                .background(accentColor)
                        )
                        Text(
                            text = annotated,
                            style = style.copy(color = color, fontWeight = FontWeight.Medium, lineHeight = 21.sp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
        HR_REGEX.matches(trimmed) -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(color.copy(alpha = 0f), color.copy(alpha = 0.22f), color.copy(alpha = 0.22f), color.copy(alpha = 0f))
                        )
                    )
            )
        }
        trimmed.startsWith("#### ") -> {
            val content = trimmed.removePrefix("#### ")
            val annotated = remember(content, color) { parseMarkdown(content, color) }
            Text(
                text = annotated,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, color = color),
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        trimmed.startsWith("### ") -> {
            val content = trimmed.removePrefix("### ")
            val annotated = remember(content, color) { parseMarkdown(content, color) }
            Text(
                text = annotated,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold, color = color, lineHeight = 22.sp),
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        trimmed.startsWith("## ") -> {
            val content = trimmed.removePrefix("## ")
            val annotated = remember(content, color) { parseMarkdown(content, color) }
            Column(modifier = Modifier.padding(top = 4.dp, bottom = 1.dp)) {
                Text(
                    text = annotated,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = color, lineHeight = 24.sp)
                )
                Box(
                    modifier = Modifier
                        .width(28.dp)
                        .padding(top = 3.dp)
                        .height(2.dp)
                        .background(accentColor.copy(alpha = 0.55f), RoundedCornerShape(2.dp))
                )
            }
        }
        trimmed.startsWith("# ") -> {
            val content = trimmed.removePrefix("# ")
            val annotated = remember(content, color) { parseMarkdown(content, color) }
            Column(modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)) {
                Text(
                    text = annotated,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold, color = color, lineHeight = 28.sp)
                )
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .padding(top = 4.dp)
                        .height(2.5.dp)
                        .background(accentColor, RoundedCornerShape(2.dp))
                )
            }
        }
        NUMBERED_LIST_REGEX.matches(trimmed) -> {
            val match = NUMBERED_LIST_REGEX.find(trimmed) ?: return
            val number = match.groupValues[1]
            val content = match.groupValues[2]
            val annotated = remember(content, color) { parseMarkdown(content, color) }
            Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(start = 4.dp, top = 1.dp)) {
                Surface(
                    color = accentColor.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier.padding(end = 6.dp, top = 2.dp)
                ) {
                    Text(
                        text = number,
                        style = style.copy(color = accentColor, fontWeight = FontWeight.Bold, fontSize = 10.sp),
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
                Text(text = annotated, style = style.copy(color = color), lineHeight = style.lineHeight)
            }
        }
        BULLET_PREFIX_REGEX.containsMatchIn(trimmed) -> {
            val content = BULLET_PREFIX_REGEX.replaceFirst(trimmed, "")
            val annotated = remember(content, color) { parseMarkdown(content, color) }
            Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(start = 4.dp, top = 1.dp)) {
                Box(
                    modifier = Modifier
                        .padding(top = 7.dp, end = 8.dp)
                        .size(5.dp)
                        .background(accentColor.copy(alpha = 0.65f), CircleShape)
                )
                Text(text = annotated, style = style.copy(color = color), lineHeight = style.lineHeight)
            }
        }
        trimmed.isEmpty() -> Spacer(modifier = Modifier.height(4.dp))
        else -> {
            val annotated = remember(rawLine, color) { parseMarkdown(rawLine, color) }
            Text(text = annotated, style = style.copy(color = color), lineHeight = style.lineHeight)
        }
    }
}

@Composable
private fun RenderMarkdownTable(tableLines: List<String>, color: Color) {
    val parsedRows = remember(tableLines) {
        tableLines.mapNotNull { line ->
            val parts = line.split("|")
            if (parts.size < 3) null
            else parts.subList(1, parts.lastIndex).map { it.trim() }
        }.filterNot { row ->
            row.isNotEmpty() && row.all { cell ->
                cell.isNotEmpty() && cell.all { it == '-' || it == ':' || it == ' ' }
            }
        }
    }
    val columnsCount = parsedRows.maxOfOrNull { it.size } ?: 0
    if (columnsCount == 0) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(BorderStroke(1.dp, color.copy(alpha = 0.2f)), RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f))
    ) {
        parsedRows.forEachIndexed { rowIndex, row ->
            val isHeader = rowIndex == 0
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        when {
                            isHeader -> MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                            rowIndex % 2 == 0 -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.06f)
                            else -> Color.Transparent
                        }
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (col in 0 until columnsCount) {
                    val cell = row.getOrElse(col) { "" }
                    val annotated = remember(cell, color) { parseMarkdown(cell, color) }
                    Text(
                        text = annotated,
                        style = if (isHeader) {
                            MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        } else {
                            MaterialTheme.typography.bodySmall.copy(color = color)
                        },
                        modifier = Modifier.weight(1f).padding(horizontal = 2.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }
            if (rowIndex < parsedRows.lastIndex) {
                HorizontalDivider(color = color.copy(alpha = 0.15f))
            }
        }
    }
}
