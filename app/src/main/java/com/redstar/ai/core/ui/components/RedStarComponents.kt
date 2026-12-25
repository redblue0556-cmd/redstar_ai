package com.redstar.ai.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.redstar.ai.R
import com.redstar.ai.core.ui.theme.CardSurface
import com.redstar.ai.core.ui.theme.CrimsonBorder
import com.redstar.ai.core.ui.theme.CrimsonRed
import com.redstar.ai.core.ui.theme.DeepWine
import com.redstar.ai.core.ui.theme.JetBrainsMono
import com.redstar.ai.core.ui.theme.PurpleAccent
import com.redstar.ai.core.ui.theme.SuccessGreen
import com.redstar.ai.core.util.copyToClipboard
import com.redstar.ai.domain.model.AiModelSpec

@Composable
fun RedStarLogo(size: Dp = 40.dp, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(id = R.drawable.ic_redstar_logo_1798178073775),
        contentDescription = "RedStar AI Logo",
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .border(1.dp, CrimsonBorder, RoundedCornerShape(size * 0.28f))
    )
}

@Composable
fun AiStatusBadge(
    label: String = "AI Online",
    active: Boolean = true,
    modifier: Modifier = Modifier
) {
    val dotColor = if (active) SuccessGreen else CrimsonRed
    Surface(
        shape = RoundedCornerShape(50),
        color = dotColor.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = dotColor,
                maxLines = 1
            )
        }
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    highlightCrimson: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val borderBrush = if (highlightCrimson) {
        Brush.linearGradient(listOf(CrimsonRed.copy(alpha = 0.65f), PurpleAccent.copy(alpha = 0.35f)))
    } else {
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.04f)))
    }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, borderBrush),
        modifier = modifier.then(
            if (onClick != null) Modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick) else Modifier
        )
    ) {
        content()
    }
}

@Composable
fun ModelOptionCard(
    spec: AiModelSpec,
    selected: Boolean,
    onSelect: () -> Unit
) {
    GlassCard(
        highlightCrimson = selected,
        onClick = if (spec.available) onSelect else null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = spec.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (spec.available) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (spec.available) DeepWine else Color.White.copy(alpha = 0.07f)
                    ) {
                        Text(
                            text = spec.statusNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (spec.available) CrimsonRed else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = spec.provider,
                    style = MaterialTheme.typography.bodySmall,
                    color = PurpleAccent
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = spec.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (spec.supportsStreaming) CapPill("Streaming")
                    if (spec.supportsVision) CapPill("Vision")
                    if (spec.supportsDocuments) CapPill("Dokumen")
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (selected) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = "Model aktif", tint = CrimsonRed)
            } else if (!spec.available) {
                Icon(Icons.Rounded.Lock, contentDescription = "Belum tersedia", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun CapPill(text: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = Color.White.copy(alpha = 0.06f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun ErrorBanner(message: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = DeepWine.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, CrimsonRed.copy(alpha = 0.55f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.ErrorOutline, contentDescription = "Error", tint = CrimsonRed)
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFFFDCE5)
            )
        }
    }
}

/**
 * Lightweight native Markdown & fenced code block renderer with copy action.
 */
@Composable
fun MarkdownTextView(
    text: String,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurface
) {
    val context = LocalContext.current
    val segments = splitCodeBlocks(text)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        segments.forEach { segment ->
            if (segment.isCode) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0A0810),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.White.copy(alpha = 0.05f))
                                .padding(horizontal = 12.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = segment.language.ifBlank { "code" },
                                style = MaterialTheme.typography.labelSmall,
                                color = PurpleAccent,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { context.copyToClipboard("Code", segment.content) }
                            ) {
                                Icon(
                                    Icons.Rounded.ContentCopy,
                                    contentDescription = "Salin kode",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Text(
                            text = segment.content.trimEnd(),
                            fontFamily = JetBrainsMono,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            color = Color(0xFFE7E2F4),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp)
                        )
                    }
                }
            } else if (segment.content.isNotBlank()) {
                Text(
                    text = parseInlineMarkdown(segment.content.trim(), textColor),
                    style = MaterialTheme.typography.bodyLarge.copy(color = textColor),
                    color = textColor
                )
            }
        }
    }
}

private data class MdSegment(val content: String, val isCode: Boolean, val language: String = "")

private fun splitCodeBlocks(raw: String): List<MdSegment> {
    val result = mutableListOf<MdSegment>()
    val regex = Regex("```([a-zA-Z0-9_+-]*)\\n?([\\s\\S]*?)```")
    var lastEnd = 0
    for (m in regex.findAll(raw)) {
        if (m.range.first > lastEnd) {
            result.add(MdSegment(raw.substring(lastEnd, m.range.first), isCode = false))
        }
        result.add(MdSegment(m.groupValues[2], isCode = true, language = m.groupValues[1]))
        lastEnd = m.range.last + 1
    }
    if (lastEnd < raw.length) {
        result.add(MdSegment(raw.substring(lastEnd), isCode = false))
    }
    return if (result.isEmpty()) listOf(MdSegment(raw, false)) else result
}

private fun parseInlineMarkdown(input: String, baseColor: Color) = buildAnnotatedString {
    val lines = input.lines()
    lines.forEachIndexed { idx, line ->
        when {
            line.startsWith("### ") -> withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 15.sp, color = CrimsonRed)) {
                append(line.removePrefix("### "))
            }
            line.startsWith("## ") -> withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 16.5.sp, color = baseColor)) {
                append(line.removePrefix("## "))
            }
            line.startsWith("# ") -> withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 18.sp, color = baseColor)) {
                append(line.removePrefix("# "))
            }
            else -> {
                var i = 0
                while (i < line.length) {
                    if (line.startsWith("**", i)) {
                        val end = line.indexOf("**", i + 2)
                        if (end > i + 2) {
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                append(line.substring(i + 2, end))
                            }
                            i = end + 2
                            continue
                        }
                    } else if (line[i] == '`') {
                        val end = line.indexOf('`', i + 1)
                        if (end > i + 1) {
                            withStyle(SpanStyle(fontFamily = FontFamily.Monospace, color = Color(0xFFFFB4C6), background = Color.White.copy(alpha = 0.08f))) {
                                append(line.substring(i + 1, end))
                            }
                            i = end + 1
                            continue
                        }
                    }
                    append(line[i])
                    i++
                }
            }
        }
        if (idx < lines.lastIndex) append('\n')
    }
}
