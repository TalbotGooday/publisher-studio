package com.fivesky.fbpublisher.ui

import com.fivesky.fbpublisher.i18n.str
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.fivesky.fbpublisher.guide.Guide
import com.fivesky.fbpublisher.guide.Markdown
import com.fivesky.fbpublisher.guide.MdBlock
import com.fivesky.fbpublisher.guide.MdSpan

/** Body of the Guides block: the tutorial itself, plus a picker once there is more than one. */
@Composable
internal fun GuidesBlock(guide: Guide, onSelect: (Guide) -> Unit) = Column(Modifier.fillMaxSize(), Arrangement.spacedBy(10.dp)) {
    if (Guide.entries.size > 1) DropdownField(str("guide.picker"), guide.title, enabled = true) { dismiss ->
        Guide.entries.forEach { g -> MenuItem(g.title) { onSelect(g); dismiss() } }
    }
    key(guide) { // a new guide starts from the top
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { GuideView(guide) }
    }
}

/** A tutorial as plain content, for the Guides block or any block's empty state. Doesn't scroll by itself. */
@Composable
internal fun GuideView(guide: Guide) = SelectionContainer {
    Column(Modifier.padding(4.dp), Arrangement.spacedBy(8.dp)) {
        guide.blocks.forEach { block ->
            if (block.fence) Text(
                block.spans.single().text,
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.shapes.extraSmall).padding(8.dp),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
            )
            else if (block.marker.isEmpty()) GuideText(block)
            else Row(Modifier.padding(start = 16.dp * block.indent), Arrangement.spacedBy(6.dp)) {
                Text(block.marker, Modifier.widthIn(min = 18.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                GuideText(block)
            }
        }
    }
}

/** Selectable message whose bare URLs can be clicked. */
@Composable
internal fun LinkedText(text: String) = SelectionContainer {
    Text(styled(Markdown.linkify(text)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun GuideText(block: MdBlock) = Text(
    styled(block.spans),
    Modifier.padding(top = if (block.heading > 1) 8.dp else 0.dp),
    style = when (block.heading) {
        0 -> MaterialTheme.typography.bodyMedium
        1 -> MaterialTheme.typography.titleLarge
        else -> MaterialTheme.typography.titleMedium
    },
)

@Composable
private fun styled(spans: List<MdSpan>): AnnotatedString {
    val colors = MaterialTheme.colorScheme
    return buildAnnotatedString {
        spans.forEach { s ->
            val url = s.url
            when {
                url != null -> withLink(
                    LinkAnnotation.Url(url, TextLinkStyles(SpanStyle(colors.primary, textDecoration = TextDecoration.Underline))),
                ) { append(s.text) }
                s.bold -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(s.text) }
                s.code -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = colors.surfaceContainerHighest)) { append(s.text) }
                else -> append(s.text)
            }
        }
    }
}
