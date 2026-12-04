package com.qdash.presentation.ai.components

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import com.qdash.domain.model.Account
import com.qdash.domain.model.Category
import com.qdash.domain.model.Transaction
import com.qdash.domain.model.TransactionType
import com.qdash.domain.model.SavingGoal
import com.qdash.domain.model.RecentActivitySummary
import com.qdash.domain.model.WalletDistributionSuggestion
import com.qdash.domain.model.LowBalanceAlertState
import com.qdash.domain.model.TransferDraftState
import com.qdash.domain.model.SelectedAccountDetailsState
import com.qdash.domain.model.QuickImpactPreviewState
import com.qdash.presentation.ai.AiChatMessage
import com.qdash.presentation.ai.DraftField
import com.qdash.ui.theme.TextGray
import kotlinx.coroutines.launch
import com.qdash.core.utils.FormatterUtils
import androidx.compose.ui.text.style.TextOverflow
import com.qdash.ui.designsystem.components.*
import com.qdash.ui.designsystem.tokens.*

import com.qdash.presentation.ai.AiModelInfo
import com.qdash.presentation.ai.AiErrorState
import com.qdash.presentation.ai.components.AppErrorBanner

fun parseMarkdown(text: String, baseColor: Color): AnnotatedString {
    val cleanedText = text.replace("[\u200B-\u200D\u200E\u200F\uFEFF]".toRegex(), "")
    return buildAnnotatedString {
        var i = 0
        val length = cleanedText.length
        while (i < length) {
            when {
                // Strikethrough: ~~text~~
                i + 1 < length && cleanedText[i] == '~' && cleanedText[i+1] == '~' -> {
                    val end = cleanedText.indexOf("~~", i + 2)
                    if (end != -1) {
                        pushStyle(SpanStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough))
                        append(cleanedText.substring(i + 2, end))
                        pop()
                        i = end + 2
                    } else {
                        append("~~")
                        i += 2
                    }
                }
                // Bold: **text**
                i + 1 < length && cleanedText[i] == '*' && cleanedText[i+1] == '*' -> {
                    val end = cleanedText.indexOf("**", i + 2)
                    if (end != -1) {
                        pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                        // Recursively parse inner content for nested formatting
                        val inner = cleanedText.substring(i + 2, end)
                        append(parseMarkdownInner(inner, baseColor))
                        pop()
                        i = end + 2
                    } else {
                        append("**")
                        i += 2
                    }
                }
                // Italic: *text*
                cleanedText[i] == '*' -> {
                    val end = cleanedText.indexOf('*', i + 1)
                    if (end != -1) {
                        pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                        append(cleanedText.substring(i + 1, end))
                        pop()
                        i = end + 1
                    } else {
                        append("*")
                        i++
                    }
                }
                // Inline Code: `code`
                cleanedText[i] == '`' -> {
                    val end = cleanedText.indexOf('`', i + 1)
                    if (end != -1) {
                        pushStyle(
                            SpanStyle(
                                fontFamily = FontFamily.Monospace,
                                background = baseColor.copy(alpha = 0.08f),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                letterSpacing = 0.3.sp
                            )
                        )
                        append(" ")
                        append(cleanedText.substring(i + 1, end))
                        append(" ")
                        pop()
                        i = end + 1
                    } else {
                        append("`")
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

// Inner parser that avoids infinite recursion for nested inline styles
private fun parseMarkdownInner(text: String, baseColor: Color): AnnotatedString {
    return buildAnnotatedString {
        var i = 0
        val length = text.length
        while (i < length) {
            when {
                text[i] == '`' -> {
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
                        append(" ")
                        append(text.substring(i + 1, end))
                        append(" ")
                        pop()
                        i = end + 1
                    } else {
                        append("`")
                        i++
                    }
                }
                else -> {
                    append(text[i])
                    i++
                }
            }
        }
    }
}

@Composable
fun CodeBlock(code: String, language: String = "") {
    val accentColor = MaterialTheme.colorScheme.primary
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        // Language label header
        if (language.isNotEmpty()) {
            Surface(
                color = accentColor.copy(alpha = 0.12f),
                shape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)
            ) {
                Text(
                    text = language,
                    color = accentColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.5.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }
        Surface(
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
            shape = if (language.isNotEmpty())
                RoundedCornerShape(topStart = 0.dp, topEnd = 10.dp, bottomStart = 10.dp, bottomEnd = 10.dp)
            else
                RoundedCornerShape(10.dp),
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
        ) {
            Text(
                text = code,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

@Composable
fun MarkdownMessageText(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    color: Color,
    modifier: Modifier = Modifier
) {
    val lines = text.split("\n")
    val accentColor = MaterialTheme.colorScheme.primary
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        var inCodeBlock = false
        var codeBlockLanguage = ""
        val codeBlockLines = mutableListOf<String>()

        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val cleanLine = line.replace("[\u200B-\u200D\u200E\u200F\uFEFF]".toRegex(), "")
            val trimmed = cleanLine.trim()

            if (trimmed.startsWith("|") && trimmed.endsWith("|") && !inCodeBlock) {
                val tableLines = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().startsWith("|") && lines[i].trim().endsWith("|")) {
                    tableLines.add(lines[i])
                    i++
                }
                RenderMarkdownTable(tableLines, color)
            } else {
                if (trimmed.startsWith("```")) {
                    if (inCodeBlock) {
                        val codeText = codeBlockLines.joinToString("\n")
                        CodeBlock(codeText, codeBlockLanguage)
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
                    when {
                        // Blockquote / Financial Insight Callout: > text
                        trimmed.startsWith("> ") || trimmed.startsWith(">") -> {
                            val quoteContent = trimmed.removePrefix(">").trim()
                            if (quoteContent.isNotEmpty()) {
                                Surface(
                                    color = accentColor.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(0.5.dp, accentColor.copy(alpha = 0.22f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(3.dp)
                                                .height(20.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(accentColor)
                                        )
                                        Text(
                                            text = parseMarkdown(quoteContent, color),
                                            style = style.copy(
                                                color = color,
                                                fontWeight = FontWeight.Medium,
                                                lineHeight = 21.sp
                                            ),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                        // Horizontal rule: --- or *** or ___
                        trimmed.matches("^[-*_]{3,}$".toRegex()) -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp)
                                    .height(1.dp)
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(
                                                color.copy(alpha = 0f),
                                                color.copy(alpha = 0.2f),
                                                color.copy(alpha = 0.2f),
                                                color.copy(alpha = 0f)
                                            )
                                        )
                                    )
                            )
                        }
                        // H1
                        trimmed.startsWith("# ") -> {
                            Column(modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)) {
                                Text(
                                    text = parseMarkdown(trimmed.removePrefix("# "), color),
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        color = color,
                                        lineHeight = 28.sp
                                    )
                                )
                                // Decorative accent line under H1
                                Box(
                                    modifier = Modifier
                                        .width(40.dp)
                                        .padding(top = 4.dp)
                                        .height(2.5.dp)
                                        .background(
                                            Brush.horizontalGradient(
                                                colors = listOf(accentColor, accentColor.copy(alpha = 0.3f))
                                            ),
                                            shape = RoundedCornerShape(2.dp)
                                        )
                                )
                            }
                        }
                        // H2
                        trimmed.startsWith("## ") -> {
                            Column(modifier = Modifier.padding(top = 4.dp, bottom = 1.dp)) {
                                Text(
                                    text = parseMarkdown(trimmed.removePrefix("## "), color),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = color,
                                        lineHeight = 24.sp
                                    )
                                )
                                Box(
                                    modifier = Modifier
                                        .width(28.dp)
                                        .padding(top = 3.dp)
                                        .height(2.dp)
                                        .background(
                                            Brush.horizontalGradient(
                                                colors = listOf(accentColor.copy(alpha = 0.6f), accentColor.copy(alpha = 0.1f))
                                            ),
                                            shape = RoundedCornerShape(2.dp)
                                        )
                                )
                            }
                        }
                        // H3
                        trimmed.startsWith("### ") -> {
                            Text(
                                text = parseMarkdown(trimmed.removePrefix("### "), color),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = color,
                                    lineHeight = 22.sp
                                ),
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        // Numbered list: 1. item, 2. item, etc.
                        trimmed.matches("^\\d+[.):]\\s+.*".toRegex()) -> {
                            val match = "^(\\d+)[.):]\\s+(.*)".toRegex().find(trimmed)
                            if (match != null) {
                                val number = match.groupValues[1]
                                val content = match.groupValues[2]
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    modifier = Modifier.padding(start = 4.dp, top = 1.dp)
                                ) {
                                    Surface(
                                        color = accentColor.copy(alpha = 0.1f),
                                        shape = RoundedCornerShape(4.dp),
                                        modifier = Modifier.padding(end = 6.dp, top = 2.dp)
                                    ) {
                                        Text(
                                            text = number,
                                            style = style.copy(
                                                color = accentColor,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp
                                            ),
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                    Text(
                                        text = parseMarkdown(content, color),
                                        style = style.copy(color = color),
                                        lineHeight = style.lineHeight
                                    )
                                }
                            }
                        }
                        // Bullet list
                        trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ") || trimmed.matches("^[-*•]\\s+.*".toRegex()) -> {
                            val content = trimmed.replaceFirst("^[-*•]\\s+".toRegex(), "")
                            Row(
                                verticalAlignment = Alignment.Top,
                                modifier = Modifier.padding(start = 4.dp, top = 1.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 7.dp, end = 8.dp)
                                        .size(5.dp)
                                        .background(accentColor.copy(alpha = 0.6f), shape = CircleShape)
                                )
                                Text(
                                    text = parseMarkdown(content, color),
                                    style = style.copy(color = color),
                                    lineHeight = style.lineHeight
                                )
                            }
                        }
                        // Blockquote
                        trimmed.startsWith("> ") -> {
                            val content = trimmed.removePrefix("> ")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(IntrinsicSize.Min)
                                        .defaultMinSize(minHeight = 20.dp)
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(accentColor, accentColor.copy(alpha = 0.3f))
                                            ),
                                            shape = RoundedCornerShape(2.dp)
                                        )
                                )
                                Surface(
                                    color = color.copy(alpha = 0.04f),
                                    shape = RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 8.dp)
                                ) {
                                    Text(
                                        text = parseMarkdown(content, color),
                                        style = style.copy(color = color.copy(alpha = 0.85f), fontStyle = FontStyle.Italic),
                                        lineHeight = style.lineHeight,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                        trimmed.isEmpty() -> {
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                        else -> {
                            Text(
                                text = parseMarkdown(line, color),
                                style = style.copy(color = color),
                                lineHeight = style.lineHeight
                            )
                        }
                    }
                }
                i++
            }
        }

        if (inCodeBlock && codeBlockLines.isNotEmpty()) {
            CodeBlock(codeBlockLines.joinToString("\n"), codeBlockLanguage)
            codeBlockLines.clear()
        }
    }
}

@Composable
private fun RenderMarkdownTable(tableLines: List<String>, color: Color) {
    val parsedRows = tableLines.map { line ->
        line.split("|")
            .map { it.trim() }
            .filterIndexed { index, _ -> index > 0 && index < line.split("|").lastIndex }
    }
    val dataRows = parsedRows.filter { row ->
        row.none { cell -> cell.all { it == '-' || it == ':' || it == ' ' } }
    }
    val columnsCount = dataRows.firstOrNull()?.size ?: 0
    if (columnsCount > 0) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
                .border(BorderStroke(1.dp, color.copy(alpha = 0.2f)), RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
        ) {
            dataRows.forEachIndexed { rowIndex, row ->
                val isHeader = rowIndex == 0
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (isHeader) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                            } else if (rowIndex % 2 == 0) {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.05f)
                            } else {
                                Color.Transparent
                            }
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    row.forEach { cell ->
                        Text(
                            text = parseMarkdown(cell, color),
                            style = if (isHeader) {
                                MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            } else {
                                MaterialTheme.typography.bodySmall.copy(color = color)
                            },
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center
                        )
                    }
                }
                if (rowIndex < dataRows.lastIndex) {
                    HorizontalDivider(color = color.copy(alpha = 0.15f))
                }
            }
        }
    }
}

