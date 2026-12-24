package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.EditorialSerifFamily
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.keyChatColors
import kotlinx.coroutines.delay

sealed interface MarkdownBlock {
  data class Paragraph(val text: String) : MarkdownBlock
  data class Heading(val level: Int, val text: String) : MarkdownBlock
  data class CodeBlock(val language: String, val code: String) : MarkdownBlock
  data class BulletItem(val marker: String, val text: String, val indent: Int = 0) : MarkdownBlock
  data class BlockQuote(val text: String) : MarkdownBlock
  data object Divider : MarkdownBlock
}

fun parseMarkdownBlocks(raw: String): List<MarkdownBlock> {
  if (raw.isEmpty()) return emptyList()
  val lines = raw.replace("\r\n", "\n").split("\n")
  val blocks = mutableListOf<MarkdownBlock>()
  var i = 0
  val paragraphBuffer = mutableListOf<String>()

  fun flushParagraph() {
    if (paragraphBuffer.isNotEmpty()) {
      blocks.add(MarkdownBlock.Paragraph(paragraphBuffer.joinToString("\n")))
      paragraphBuffer.clear()
    }
  }

  while (i < lines.size) {
    val line = lines[i]
    val trimmed = line.trim()

    if (trimmed.startsWith("```")) {
      flushParagraph()
      val lang = trimmed.removePrefix("```").trim()
      val codeLines = mutableListOf<String>()
      i++
      while (i < lines.size && !lines[i].trim().startsWith("```")) {
        codeLines.add(lines[i])
        i++
      }
      blocks.add(MarkdownBlock.CodeBlock(language = lang, code = codeLines.joinToString("\n")))
      i++
      continue
    }

    if (trimmed.isEmpty()) {
      flushParagraph()
      i++
      continue
    }

    if (trimmed.matches(Regex("^(---|\\*\\*\\*|___)$"))) {
      flushParagraph()
      blocks.add(MarkdownBlock.Divider)
      i++
      continue
    }

    val headingMatch = Regex("^(#{1,4})\\s+(.*)$").find(trimmed)
    if (headingMatch != null) {
      flushParagraph()
      blocks.add(MarkdownBlock.Heading(headingMatch.groupValues[1].length, headingMatch.groupValues[2]))
      i++
      continue
    }

    if (trimmed.startsWith("> ")) {
      flushParagraph()
      val quoteLines = mutableListOf<String>()
      while (i < lines.size && lines[i].trim().startsWith(">")) {
        quoteLines.add(lines[i].trim().removePrefix(">").trimStart())
        i++
      }
      blocks.add(MarkdownBlock.BlockQuote(quoteLines.joinToString("\n")))
      continue
    }

    val bulletMatch = Regex("^(\\s*)([-*•]|\\d+\\.)\\s+(.*)$").find(line)
    if (bulletMatch != null) {
      flushParagraph()
      val indent = (bulletMatch.groupValues[1].length / 2).coerceIn(0, 3)
      val rawMarker = bulletMatch.groupValues[2]
      val marker = if (rawMarker.endsWith(".")) rawMarker else "•"
      blocks.add(MarkdownBlock.BulletItem(marker = marker, text = bulletMatch.groupValues[3], indent = indent))
      i++
      continue
    }

    paragraphBuffer.add(line)
    i++
  }
  flushParagraph()
  return blocks
}

@Composable
fun MarkdownText(
  text: String,
  modifier: Modifier = Modifier,
  showCursor: Boolean = false
) {
  val blocks = remember(text) { parseMarkdownBlocks(text) }
  val colors = MaterialTheme.keyChatColors
  val inlineCodeBg = colors.inlineCodeBg
  val inkColor = MaterialTheme.colorScheme.onBackground

  SelectionContainer(modifier = modifier) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      blocks.forEachIndexed { idx, block ->
        val isLast = idx == blocks.lastIndex
        when (block) {
          is MarkdownBlock.Heading -> {
            val style = when (block.level) {
              1 -> MaterialTheme.typography.headlineMedium.copy(fontSize = 21.sp, lineHeight = 28.sp)
              2 -> MaterialTheme.typography.titleLarge.copy(
                fontFamily = EditorialSerifFamily,
                fontSize = 18.5.sp,
                lineHeight = 25.sp
              )
              else -> MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, lineHeight = 22.sp)
            }
            Text(
              text = formatInlineMarkdown(block.text, inlineCodeBg, inkColor),
              style = style,
              color = inkColor,
              modifier = Modifier.padding(top = if (idx == 0) 0.dp else 4.dp)
            )
          }

          is MarkdownBlock.Paragraph -> {
            val base = formatInlineMarkdown(block.text, inlineCodeBg, inkColor)
            Text(
              text = if (showCursor && isLast) appendStreamingDot(base, MaterialTheme.colorScheme.primary) else base,
              style = MaterialTheme.typography.bodyLarge,
              color = inkColor
            )
          }

          is MarkdownBlock.BulletItem -> {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(start = (block.indent * 14).dp)
            ) {
              Text(
                text = block.marker,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = if (block.marker == "•") MaterialTheme.colorScheme.primary else colors.mutedInk,
                modifier = Modifier.padding(end = 10.dp)
              )
              val base = formatInlineMarkdown(block.text, inlineCodeBg, inkColor)
              Text(
                text = if (showCursor && isLast) appendStreamingDot(base, MaterialTheme.colorScheme.primary) else base,
                style = MaterialTheme.typography.bodyLarge,
                color = inkColor,
                modifier = Modifier.weight(1f)
              )
            }
          }

          is MarkdownBlock.BlockQuote -> {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(colors.userBubble.copy(alpha = 0.5f))
                .padding(vertical = 8.dp, horizontal = 12.dp)
            ) {
              Box(
                modifier = Modifier
                  .width(3.dp)
                  .height(22.dp)
                  .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
              )
              Spacer(modifier = Modifier.width(10.dp))
              Text(
                text = formatInlineMarkdown(block.text, inlineCodeBg, colors.mutedInk),
                style = MaterialTheme.typography.bodyLarge.copy(fontStyle = FontStyle.Italic),
                color = colors.mutedInk
              )
            }
          }

          is MarkdownBlock.CodeBlock -> {
            CodeBlockCard(language = block.language, code = block.code)
          }

          MarkdownBlock.Divider -> {
            HorizontalDivider(
              modifier = Modifier.padding(vertical = 4.dp),
              color = colors.border
            )
          }
        }
      }

      if (blocks.isEmpty() && showCursor) {
        Text(
          text = "●",
          color = MaterialTheme.colorScheme.primary,
          fontSize = 14.sp
        )
      }
    }
  }
}

@Composable
private fun CodeBlockCard(language: String, code: String) {
  val colors = MaterialTheme.keyChatColors
  val context = LocalContext.current
  var copied by remember { mutableStateOf(false) }

  LaunchedEffect(copied) {
    if (copied) {
      delay(1800)
      copied = false
    }
  }

  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(14.dp),
    color = colors.codeBg,
    border = BorderStroke(1.dp, colors.border.copy(alpha = if (colors.isDark) 0.7f else 0.15f))
  ) {
    Column {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .background(colors.codeHeader)
          .padding(start = 14.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        Text(
          text = language.ifBlank { "code" }.lowercase(),
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
          color = colors.codeText.copy(alpha = 0.75f)
        )
        Row(
          modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable {
              if (ClipboardHelper.copyText(context, "code", code)) {
                copied = true
              }
            }
            .padding(horizontal = 10.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
          Icon(
            imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
            contentDescription = if (copied) "Copied" else "Copy code",
            tint = if (copied) colors.success else colors.codeText.copy(alpha = 0.8f),
            modifier = Modifier.size(14.dp)
          )
          Text(
            text = if (copied) "Copied" else "Copy",
            style = MaterialTheme.typography.labelSmall,
            color = if (copied) colors.success else colors.codeText.copy(alpha = 0.8f)
          )
        }
      }
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .padding(14.dp)
      ) {
        Text(
          text = code,
          style = MaterialTheme.typography.bodyMedium.copy(
            fontFamily = MonoFontFamily,
            fontSize = 13.sp,
            lineHeight = 19.sp
          ),
          color = colors.codeText
        )
      }
    }
  }
}

@Composable
fun ThinkingAccordion(
  thinking: String,
  isStreaming: Boolean,
  modifier: Modifier = Modifier
) {
  if (thinking.isBlank()) return
  val colors = MaterialTheme.keyChatColors
  var expanded by remember { mutableStateOf(false) }

  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(14.dp),
    color = colors.sidebar.copy(alpha = 0.85f),
    border = BorderStroke(1.dp, colors.border)
  ) {
    Column {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clickable { expanded = !expanded }
          .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Icon(
          imageVector = Icons.Rounded.Psychology,
          contentDescription = null,
          tint = if (isStreaming) MaterialTheme.colorScheme.primary else colors.mutedInk,
          modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = if (isStreaming) "Thinking…" else "Thought process",
          style = MaterialTheme.typography.labelMedium,
          color = colors.mutedInk,
          modifier = Modifier.weight(1f)
        )
        Icon(
          imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
          contentDescription = if (expanded) "Collapse thought process" else "Expand thought process",
          tint = colors.mutedInk,
          modifier = Modifier.size(18.dp)
        )
      }
      AnimatedVisibility(
        visible = expanded,
        enter = expandVertically(),
        exit = shrinkVertically()
      ) {
        Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
          HorizontalDivider(color = colors.border, modifier = Modifier.padding(bottom = 8.dp))
          SelectionContainer {
            Text(
              text = thinking.trim(),
              style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
              color = colors.mutedInk
            )
          }
        }
      }
    }
  }
}

private fun appendStreamingDot(base: AnnotatedString, accentColor: Color): AnnotatedString {
  return buildAnnotatedString {
    append(base)
    append(" ")
    withStyle(SpanStyle(color = accentColor, fontSize = 13.sp)) {
      append("●")
    }
  }
}

private fun formatInlineMarkdown(
  input: String,
  inlineCodeBg: Color,
  defaultInk: Color
): AnnotatedString = buildAnnotatedString {
  var i = 0
  val len = input.length
  while (i < len) {
    when {
      input.startsWith("**", i) -> {
        val end = input.indexOf("**", i + 2)
        if (end != -1) {
          withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = defaultInk)) {
            append(input.substring(i + 2, end))
          }
          i = end + 2
        } else {
          append("**")
          i += 2
        }
      }

      input[i] == '`' -> {
        val end = input.indexOf('`', i + 1)
        if (end != -1) {
          withStyle(
            SpanStyle(
              fontFamily = MonoFontFamily,
              background = inlineCodeBg,
              fontSize = 13.5.sp,
              color = defaultInk
            )
          ) {
            append(" ${input.substring(i + 1, end)} ")
          }
          i = end + 1
        } else {
          append('`')
          i++
        }
      }

      input[i] == '*' && i + 1 < len && input[i + 1] != ' ' -> {
        val end = input.indexOf('*', i + 1)
        if (end != -1 && end > i + 1) {
          withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
            append(input.substring(i + 1, end))
          }
          i = end + 1
        } else {
          append('*')
          i++
        }
      }

      else -> {
        append(input[i])
        i++
      }
    }
  }
}
