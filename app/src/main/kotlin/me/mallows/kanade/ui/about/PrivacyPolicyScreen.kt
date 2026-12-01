package me.mallows.kanade.ui.about

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import me.mallows.kanade.R
import me.mallows.kanade.ui.selection.navigationBarHeight

private enum class BlockKind { HEADING, PARAGRAPH, ITEM }

private class Block(val kind: BlockKind, val text: AnnotatedString)

private val BLOCK = Regex("<(h2|p|li)>(.*?)</\\1>", RegexOption.DOT_MATCHES_ALL)

/** 原文はWebでもそのまま公開する完全なHTMLなので、`<article>` の中だけを、見出し・段落・箇条書きに分けて読む */
private fun parse(html: String, links: TextLinkStyles): List<Block> =
  BLOCK.findAll(html.substringAfter("<article>").substringBefore("</article>")).map { m ->
    val kind = when (m.groupValues[1]) {
      "h2" -> BlockKind.HEADING
      "li" -> BlockKind.ITEM
      else -> BlockKind.PARAGRAPH
    }
    Block(kind, AnnotatedString.fromHtml(m.groupValues[2].trim(), linkStyles = links))
  }.toList()

@Composable
fun PrivacyPolicyScreen(onBack: () -> Unit) {
  val res = LocalResources.current
  val linkColor = MaterialTheme.colorScheme.primary
  val blocks = remember(linkColor) {
    val html = res.openRawResource(R.raw.privacy_policy).bufferedReader().use { it.readText() }
    parse(html, TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)))
  }
  Column(Modifier.fillMaxSize().statusBarsPadding()) {
    AboutHeader(stringResource(R.string.privacy_policy_title), onBack)
    LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp + navigationBarHeight())) {
      items(blocks) { block ->
        when (block.kind) {
          BlockKind.HEADING -> Text(
            block.text,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(top = 20.dp, bottom = 8.dp),
          )
          BlockKind.PARAGRAPH -> Text(block.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 8.dp))
          BlockKind.ITEM -> Row(Modifier.padding(start = 4.dp, bottom = 6.dp)) {
            Text("•", style = MaterialTheme.typography.bodyMedium)
            Text(block.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 8.dp).weight(1f))
          }
        }
      }
    }
  }
}
