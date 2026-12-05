package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalOpenHarnexColors
import kotlinx.coroutines.delay

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
    data class Quote(val text: String) : MarkdownBlock
    data class BulletItem(val bullet: String, val text: String) : MarkdownBlock
    data object Divider : MarkdownBlock
}

fun parseMarkdownBlocks(raw: String): List<MarkdownBlock> {
    if (raw.isBlank()) return emptyList()
    val lines = raw.replace("\r\n", "\n").split('\n')
    val blocks = mutableListOf<MarkdownBlock>()
    val paragraphBuffer = mutableListOf<String>()
    var inCode = false
    var codeLang = ""
    val codeBuffer = mutableListOf<String>()

    fun flushParagraph() {
        if (paragraphBuffer.isNotEmpty()) {
            blocks.add(MarkdownBlock.Paragraph(paragraphBuffer.joinToString("\n")))
            paragraphBuffer.clear()
        }
    }

    for (line in lines) {
        val trimmed = line.trimStart()
        if (trimmed.startsWith("```")) {
            if (!inCode) {
                flushParagraph()
                inCode = true
                codeLang = trimmed.removePrefix("```").trim().ifEmpty { "text" }
                codeBuffer.clear()
            } else {
                blocks.add(MarkdownBlock.CodeBlock(codeLang, codeBuffer.joinToString("\n")))
                inCode = false
                codeLang = ""
                codeBuffer.clear()
            }
            continue
        }
        if (inCode) {
            codeBuffer.add(line)
            continue
        }

        when {
            trimmed.isBlank() -> flushParagraph()
            trimmed == "---" || trimmed == "***" -> {
                flushParagraph()
                blocks.add(MarkdownBlock.Divider)
            }
            trimmed.startsWith("### ") -> {
                flushParagraph()
                blocks.add(MarkdownBlock.Heading(3, trimmed.removePrefix("### ").trim()))
            }
            trimmed.startsWith("## ") -> {
                flushParagraph()
                blocks.add(MarkdownBlock.Heading(2, trimmed.removePrefix("## ").trim()))
            }
            trimmed.startsWith("# ") -> {
                flushParagraph()
                blocks.add(MarkdownBlock.Heading(1, trimmed.removePrefix("# ").trim()))
            }
            trimmed.startsWith("> ") -> {
                flushParagraph()
                blocks.add(MarkdownBlock.Quote(trimmed.removePrefix("> ").trim()))
            }
            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                flushParagraph()
                blocks.add(MarkdownBlock.BulletItem("•", trimmed.drop(2).trim()))
            }
            Regex("^\\d+\\.\\s+").containsMatchIn(trimmed) -> {
                flushParagraph()
                val match = Regex("^(\\d+\\.)\\s+(.*)$").find(trimmed)
                if (match != null) {
                    blocks.add(MarkdownBlock.BulletItem(match.groupValues[1], match.groupValues[2]))
                }
            }
            else -> paragraphBuffer.add(line)
        }
    }

    if (inCode && codeBuffer.isNotEmpty()) {
        blocks.add(MarkdownBlock.CodeBlock(codeLang, codeBuffer.joinToString("\n")))
    }
    flushParagraph()
    return blocks
}

@Composable
fun MarkdownRenderer(
    content: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalOpenHarnexColors.current
    val blocks = remember(content) { parseMarkdownBlocks(content) }

    SelectionContainer(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            blocks.forEach { block ->
                when (block) {
                    is MarkdownBlock.Heading -> {
                        val size = when (block.level) {
                            1 -> 19.sp
                            2 -> 16.5.sp
                            else -> 14.5.sp
                        }
                        Text(
                            text = formatInlineMarkdown(block.text, colors.primary, colors.surface3),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = size,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.foreground
                            ),
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    is MarkdownBlock.Paragraph -> {
                        Text(
                            text = formatInlineMarkdown(block.text, colors.primary, colors.surface3),
                            style = MaterialTheme.typography.bodyLarge.copy(
                                color = colors.foregroundSoft,
                                fontSize = 14.5.sp,
                                lineHeight = 22.sp
                            )
                        )
                    }
                    is MarkdownBlock.Quote -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surface2.copy(alpha = 0.6f))
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(18.dp)
                                    .background(colors.primary, RoundedCornerShape(2.dp))
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = formatInlineMarkdown(block.text, colors.primary, colors.surface3),
                                style = MaterialTheme.typography.bodyMedium.copy(color = colors.muted)
                            )
                        }
                    }
                    is MarkdownBlock.BulletItem -> {
                        Row(modifier = Modifier.fillMaxWidth().padding(start = 4.dp)) {
                            Text(
                                text = block.bullet,
                                color = colors.primary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                modifier = Modifier.width(22.dp)
                            )
                            Text(
                                text = formatInlineMarkdown(block.text, colors.primary, colors.surface3),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    color = colors.foregroundSoft,
                                    fontSize = 14.5.sp,
                                    lineHeight = 21.sp
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    MarkdownBlock.Divider -> {
                        HorizontalDivider(color = colors.border, thickness = 1.dp)
                    }
                    is MarkdownBlock.CodeBlock -> {
                        CodeBlockCard(language = block.language, code = block.code)
                    }
                }
            }
        }
    }
}

@Composable
fun CodeBlockCard(
    language: String,
    code: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalOpenHarnexColors.current
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1500)
            copied = false
        }
    }

    val highlighted = remember(code, colors.isDark) {
        highlightCodeSyntax(
            code = code,
            isDark = colors.isDark,
            keywordColor = colors.primary,
            stringColor = colors.success,
            commentColor = colors.faint,
            numberColor = colors.accentCyan
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface1)
            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface2.copy(alpha = 0.7f))
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    imageVector = Icons.Outlined.Code,
                    contentDescription = null,
                    tint = colors.faint,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = language,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.muted
                )
            }
            IconButton(
                onClick = {
                    clipboard.setText(AnnotatedString(code))
                    copied = true
                },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                    contentDescription = "Copy code",
                    tint = if (copied) colors.success else colors.muted,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        HorizontalDivider(color = colors.border, thickness = 1.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.codeBg)
                .horizontalScroll(rememberScrollState())
                .padding(12.dp)
        ) {
            Text(
                text = highlighted,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.5.sp,
                lineHeight = 19.sp,
                color = colors.foregroundSoft
            )
        }
    }
}

private fun formatInlineMarkdown(text: String, primary: Color, codeBg: Color): AnnotatedString {
    return buildAnnotatedString {
        var i = 0
        while (i < text.length) {
            when {
                text.startsWith("**", i) -> {
                    val end = text.indexOf("**", i + 2)
                    if (end > i + 2) {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                            append(text.substring(i + 2, end))
                        }
                        i = end + 2
                    } else {
                        append(text[i])
                        i++
                    }
                }
                text[i] == '`' -> {
                    val end = text.indexOf('`', i + 1)
                    if (end > i + 1) {
                        withStyle(
                            SpanStyle(
                                fontFamily = FontFamily.Monospace,
                                background = codeBg,
                                color = primary
                            )
                        ) {
                            append(" ${text.substring(i + 1, end)} ")
                        }
                        i = end + 1
                    } else {
                        append(text[i])
                        i++
                    }
                }
                text[i] == '*' && !text.startsWith("**", i) -> {
                    val end = text.indexOf('*', i + 1)
                    if (end > i + 1) {
                        withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                            append(text.substring(i + 1, end))
                        }
                        i = end + 1
                    } else {
                        append(text[i])
                        i++
                    }
                }
                text[i] == '[' -> {
                    val closeBracket = text.indexOf(']', i + 1)
                    val openParen = if (closeBracket > i && closeBracket + 1 < text.length && text[closeBracket + 1] == '(') closeBracket + 1 else -1
                    val closeParen = if (openParen > 0) text.indexOf(')', openParen + 1) else -1
                    if (closeBracket > i && openParen > 0 && closeParen > openParen) {
                        val label = text.substring(i + 1, closeBracket)
                        withStyle(SpanStyle(color = primary, textDecoration = TextDecoration.Underline)) {
                            append(label)
                        }
                        i = closeParen + 1
                    } else {
                        append(text[i])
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

private val KEYWORDS_REGEX = Regex(
    "\\b(fun|val|var|class|interface|object|data|sealed|enum|suspend|return|if|else|when|for|while|import|package|const|let|function|async|await|export|default|type|def|struct|impl|pub|use|try|catch|throw|true|false|null|nil)\\b"
)
private val STRING_REGEX = Regex("(\"[^\"\\n]*\"|'[^'\\n]*')")
private val NUMBER_REGEX = Regex("\\b\\d+(\\.\\d+)?\\b")
private val COMMENT_REGEX = Regex("(//[^\\n]*|#[^\\n]*)")

private fun highlightCodeSyntax(
    code: String,
    isDark: Boolean,
    keywordColor: Color,
    stringColor: Color,
    commentColor: Color,
    numberColor: Color
): AnnotatedString = buildAnnotatedString {
    append(code)
    KEYWORDS_REGEX.findAll(code).forEach {
        addStyle(SpanStyle(color = keywordColor, fontWeight = FontWeight.Medium), it.range.first, it.range.last + 1)
    }
    NUMBER_REGEX.findAll(code).forEach {
        addStyle(SpanStyle(color = numberColor), it.range.first, it.range.last + 1)
    }
    STRING_REGEX.findAll(code).forEach {
        addStyle(SpanStyle(color = stringColor), it.range.first, it.range.last + 1)
    }
    COMMENT_REGEX.findAll(code).forEach {
        addStyle(SpanStyle(color = commentColor, fontStyle = FontStyle.Italic), it.range.first, it.range.last + 1)
    }
}
