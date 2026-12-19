package com.jarvis.aiagent.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.aiagent.model.TranscriptItem
import com.jarvis.aiagent.ui.theme.JarvisIcons
import com.jarvis.aiagent.ui.theme.JarvisTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private sealed class MarkdownBlock {
    data class TextBlock(val text: String) : MarkdownBlock()
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock()
}

private fun parseMarkdownBlocks(raw: String): List<MarkdownBlock> {
    val result = mutableListOf<MarkdownBlock>()
    val fenceRegex = Regex("```([a-zA-Z0-9_+#.-]*)\\s*\\n([\\s\\S]*?)```")
    var lastIndex = 0
    for (match in fenceRegex.findAll(raw)) {
        if (match.range.first > lastIndex) {
            val prose = raw.substring(lastIndex, match.range.first).trim('\n')
            if (prose.isNotBlank()) result.add(MarkdownBlock.TextBlock(prose))
        }
        val lang = match.groupValues[1].ifBlank { "code" }
        val code = match.groupValues[2].trimEnd()
        result.add(MarkdownBlock.CodeBlock(lang, code))
        lastIndex = match.range.last + 1
    }
    if (lastIndex < raw.length) {
        val tail = raw.substring(lastIndex).trim('\n')
        if (tail.isNotBlank()) result.add(MarkdownBlock.TextBlock(tail))
    }
    if (result.isEmpty() && raw.isNotBlank()) {
        result.add(MarkdownBlock.TextBlock(raw))
    }
    return result
}

private val CODE_KEYWORDS = setOf(
    "fun", "val", "var", "class", "object", "interface", "return", "if", "else", "when", "for",
    "while", "import", "package", "private", "public", "override", "suspend", "true", "false",
    "null", "def", "from", "async", "await", "const", "let", "function", "export", "try", "catch",
    "throw", "new", "in", "is", "as", "by", "this", "super", "final", "static", "void", "int",
    "string", "boolean", "float", "double", "elif", "lambda", "with", "yield", "break", "continue"
)

@Composable
private fun highlightCode(code: String): AnnotatedString {
    val colors = JarvisTheme.colors
    val keywordColor = colors.magenta
    val stringColor = colors.success
    val commentColor = colors.secondaryText
    val numberColor = colors.warning
    val plainColor = colors.primaryText

    return buildAnnotatedString {
        var i = 0
        while (i < code.length) {
            val ch = code[i]
            when {
                // Line comment // or #
                (ch == '/' && i + 1 < code.length && code[i + 1] == '/') || ch == '#' -> {
                    val end = code.indexOf('\n', i).let { if (it == -1) code.length else it }
                    withStyle(SpanStyle(color = commentColor, fontStyle = FontStyle.Italic)) {
                        append(code.substring(i, end))
                    }
                    i = end
                }
                // Strings "..." or '...'
                ch == '"' || ch == '\'' -> {
                    val quote = ch
                    var j = i + 1
                    while (j < code.length) {
                        if (code[j] == '\\' && j + 1 < code.length) {
                            j += 2
                            continue
                        }
                        if (code[j] == quote) {
                            j++
                            break
                        }
                        j++
                    }
                    withStyle(SpanStyle(color = stringColor)) {
                        append(code.substring(i, j))
                    }
                    i = j
                }
                // Identifiers / keywords
                ch.isLetter() || ch == '_' -> {
                    var j = i + 1
                    while (j < code.length && (code[j].isLetterOrDigit() || code[j] == '_')) j++
                    val word = code.substring(i, j)
                    val styleColor = if (word in CODE_KEYWORDS) keywordColor else plainColor
                    withStyle(SpanStyle(color = styleColor, fontWeight = if (word in CODE_KEYWORDS) FontWeight.SemiBold else FontWeight.Normal)) {
                        append(word)
                    }
                    i = j
                }
                // Numbers
                ch.isDigit() -> {
                    var j = i + 1
                    while (j < code.length && (code[j].isDigit() || code[j] == '.')) j++
                    withStyle(SpanStyle(color = numberColor)) {
                        append(code.substring(i, j))
                    }
                    i = j
                }
                else -> {
                    withStyle(SpanStyle(color = plainColor)) { append(ch) }
                    i++
                }
            }
        }
    }
}

@Composable
private fun renderInlineMarkdown(line: String, baseColor: Color, codeBg: Color, codeColor: Color): AnnotatedString {
    val inlineRegex = Regex("(\\*\\*[^*]+\\*\\*|`[^`]+`|\\*[^*]+\\*)")
    return buildAnnotatedString {
        var idx = 0
        for (m in inlineRegex.findAll(line)) {
            if (m.range.first > idx) {
                withStyle(SpanStyle(color = baseColor)) {
                    append(line.substring(idx, m.range.first))
                }
            }
            val token = m.value
            when {
                token.startsWith("**") && token.endsWith("**") -> {
                    withStyle(SpanStyle(color = baseColor, fontWeight = FontWeight.Bold)) {
                        append(token.removeSurrounding("**"))
                    }
                }
                token.startsWith("`") && token.endsWith("`") -> {
                    withStyle(
                        SpanStyle(
                            color = codeColor,
                            background = codeBg,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.5.sp
                        )
                    ) {
                        append(" ${token.removeSurrounding("`")} ")
                    }
                }
                token.startsWith("*") && token.endsWith("*") -> {
                    withStyle(SpanStyle(color = baseColor, fontStyle = FontStyle.Italic)) {
                        append(token.removeSurrounding("*"))
                    }
                }
            }
            idx = m.range.last + 1
        }
        if (idx < line.length) {
            withStyle(SpanStyle(color = baseColor)) {
                append(line.substring(idx))
            }
        }
    }
}

@Composable
private fun MarkdownContent(text: String, textColor: Color) {
    val colors = JarvisTheme.colors
    val clipboard = LocalClipboardManager.current
    val blocks = remember(text) { parseMarkdownBlocks(text) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.CodeBlock -> {
                    var copied by remember { mutableStateOf(false) }
                    Surface(
                        color = colors.background,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.elevatedSurface.copy(alpha = 0.7f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = block.language.uppercase(),
                                    color = colors.cyan,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 9.5.sp
                                )
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            clipboard.setText(AnnotatedString(block.code))
                                            copied = true
                                        }
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (copied) JarvisIcons.Check else JarvisIcons.Copy,
                                        contentDescription = "Copy code",
                                        tint = if (copied) colors.success else colors.secondaryText,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = if (copied) "Copied" else "Copy",
                                        color = if (copied) colors.success else colors.secondaryText,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                            Text(
                                text = highlightCode(block.code),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(10.dp)
                            )
                        }
                    }
                }
                is MarkdownBlock.TextBlock -> {
                    val lines = block.text.lines()
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        lines.forEach { rawLine ->
                            val line = rawLine.trimEnd()
                            when {
                                line.startsWith("### ") -> Text(
                                    text = renderInlineMarkdown(line.removePrefix("### "), colors.primaryText, colors.elevatedSurface, colors.cyan),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                line.startsWith("## ") || line.startsWith("# ") -> Text(
                                    text = renderInlineMarkdown(line.trimStart('#', ' '), colors.cyan, colors.elevatedSurface, colors.cyan),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                line.startsWith("> ") -> Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(2.5.dp)
                                            .height(18.dp)
                                            .background(colors.magenta.copy(alpha = 0.7f))
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = renderInlineMarkdown(line.removePrefix("> "), colors.secondaryText, colors.elevatedSurface, colors.cyan),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontStyle = FontStyle.Italic
                                    )
                                }
                                line.startsWith("- ") || line.startsWith("* ") -> Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text("•", color = colors.cyan, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(
                                        text = renderInlineMarkdown(line.drop(2), textColor, colors.elevatedSurface, colors.cyan),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp
                                    )
                                }
                                line.isNotBlank() -> Text(
                                    text = renderInlineMarkdown(line, textColor, colors.elevatedSurface, colors.cyan),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatTime(timestampMs: Long): String =
    runCatching { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestampMs)) }
        .getOrDefault("")

@Composable
fun ChatBubble(
    item: TranscriptItem.ChatBubble,
    modifier: Modifier = Modifier,
    canRegenerate: Boolean = false,
    onRegenerate: (() -> Unit)? = null
) {
    val colors = JarvisTheme.colors
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    val isUser = item.isUser
    val bubbleColor = when {
        item.isError -> colors.error.copy(alpha = 0.12f)
        isUser -> colors.elevatedSurface
        else -> colors.surface
    }
    val borderColor = when {
        item.isError -> colors.error.copy(alpha = 0.55f)
        isUser -> colors.magentaBorder
        else -> colors.cyanBorder.copy(alpha = 0.35f)
    }
    val shape = RoundedCornerShape(
        topStart = if (isUser) 16.dp else 4.dp,
        topEnd = if (isUser) 4.dp else 16.dp,
        bottomStart = 16.dp,
        bottomEnd = 16.dp
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            color = bubbleColor,
            shape = shape,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.widthIn(max = 330.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (isUser) "YOU" else if (item.isError) "SYSTEM ALERT" else "JARVIS",
                        color = when {
                            item.isError -> colors.error
                            isUser -> colors.magenta
                            else -> colors.cyan
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (item.isVoice) {
                        Icon(
                            JarvisIcons.Voice,
                            contentDescription = "Voice",
                            tint = colors.secondaryText,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                    Text(
                        text = formatTime(item.timestampMs),
                        color = colors.secondaryText.copy(alpha = 0.7f),
                        fontSize = 9.5.sp
                    )
                }

                if (!item.attachmentName.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        color = colors.background.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, colors.border)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(JarvisIcons.Attach, contentDescription = null, tint = colors.cyan, modifier = Modifier.size(12.dp))
                            Text(
                                text = item.attachmentName,
                                color = colors.primaryText,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                if (isUser) {
                    Text(
                        text = item.text,
                        color = colors.primaryText,
                        style = MaterialTheme.typography.bodyLarge,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                } else {
                    MarkdownContent(text = item.text, textColor = colors.primaryText)
                }

                if (!isUser) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    clipboard.setText(AnnotatedString(item.text))
                                    copied = true
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (copied) JarvisIcons.Check else JarvisIcons.Copy,
                                contentDescription = "Copy response",
                                tint = if (copied) colors.success else colors.secondaryText,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = if (copied) "Copied" else "Copy",
                                color = if (copied) colors.success else colors.secondaryText,
                                fontSize = 10.5.sp
                            )
                        }
                        if (canRegenerate && onRegenerate != null) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onRegenerate() }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = JarvisIcons.Refresh,
                                    contentDescription = "Regenerate",
                                    tint = colors.secondaryText,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "Regenerate",
                                    color = colors.secondaryText,
                                    fontSize = 10.5.sp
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
fun MessageComposer(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    onVoiceClick: () -> Unit,
    onAttachClick: () -> Unit,
    busy: Boolean,
    isListening: Boolean,
    modifier: Modifier = Modifier,
    onStopClick: (() -> Unit)? = null,
    attachmentName: String? = null,
    onClearAttachment: (() -> Unit)? = null,
    placeholder: String = "Command Jarvis…",
    applyNavBarsPadding: Boolean = false
) {
    val colors = JarvisTheme.colors
    Surface(
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        modifier = modifier
            .fillMaxWidth()
            .then(if (applyNavBarsPadding) Modifier.navigationBarsPadding() else Modifier)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            AnimatedVisibility(visible = !attachmentName.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.elevatedSurface)
                        .border(1.dp, colors.cyanBorder, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(JarvisIcons.Attach, contentDescription = null, tint = colors.cyan, modifier = Modifier.size(14.dp))
                    Text(
                        text = attachmentName.orEmpty(),
                        color = colors.primaryText,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (onClearAttachment != null) {
                        Icon(
                            JarvisIcons.Close,
                            contentDescription = "Remove attachment",
                            tint = colors.secondaryText,
                            modifier = Modifier
                                .size(14.dp)
                                .clickable { onClearAttachment() }
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onAttachClick,
                    enabled = !busy,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(colors.elevatedSurface)
                ) {
                    Icon(
                        JarvisIcons.Attach,
                        contentDescription = "Attach file",
                        tint = if (busy) colors.secondaryText.copy(alpha = 0.4f) else colors.secondaryText,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(colors.background)
                        .border(
                            1.dp,
                            if (isListening) colors.magenta else colors.border,
                            RoundedCornerShape(20.dp)
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (value.isEmpty()) {
                        Text(
                            text = if (isListening) "Listening…" else placeholder,
                            color = if (isListening) colors.magenta else colors.secondaryText,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        maxLines = 4,
                        textStyle = TextStyle(
                            color = colors.primaryText,
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        ),
                        cursorBrush = SolidColor(colors.cyan),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                IconButton(
                    onClick = onVoiceClick,
                    enabled = !busy,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (isListening) colors.magenta.copy(alpha = 0.2f) else colors.elevatedSurface)
                        .border(
                            1.dp,
                            if (isListening) colors.magenta else colors.border,
                            CircleShape
                        )
                ) {
                    Icon(
                        JarvisIcons.Voice,
                        contentDescription = "Voice input",
                        tint = if (isListening) colors.magenta else colors.cyan,
                        modifier = Modifier.size(18.dp)
                    )
                }

                if (busy && onStopClick != null) {
                    IconButton(
                        onClick = onStopClick,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colors.error.copy(alpha = 0.18f))
                            .border(1.dp, colors.error, CircleShape)
                    ) {
                        Icon(
                            JarvisIcons.Stop,
                            contentDescription = "Stop",
                            tint = colors.error,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    val canSend = !busy && (value.isNotBlank() || !attachmentName.isNullOrBlank())
                    IconButton(
                        onClick = onSend,
                        enabled = canSend,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (canSend) colors.cyan else colors.elevatedSurface)
                    ) {
                        Icon(
                            JarvisIcons.Send,
                            contentDescription = "Send",
                            tint = if (canSend) colors.background else colors.secondaryText.copy(alpha = 0.5f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
