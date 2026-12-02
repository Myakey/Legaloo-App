package org.ambatujudge.legaloo.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.ambatujudge.legaloo.data.ChatMessage
import org.ambatujudge.legaloo.data.ChatStatus
import org.ambatujudge.legaloo.ui.theme.LegalooTheme
import org.ambatujudge.legaloo.viewmodel.ChatViewModel

private val Suggestions = listOf(
    "Apa itu hak anak?",
    "Kalau aku dirundung di sekolah, harus bagaimana?",
    "Kenapa harus pakai helm?",
)

/** Tanya Legaloo: ask Pak Singa about the law. Answers stream in as plain text. */
@Composable
fun ChatScreen(viewModel: ChatViewModel, modifier: Modifier = Modifier) {
    val messages by viewModel.messages.collectAsState()
    val input by viewModel.input.collectAsState()
    val answering = messages.any { it.status == ChatStatus.STREAMING }
    val listState = rememberLazyListState()
    // Follow the conversation: new bubbles and growing answers.
    val lastLength = messages.lastOrNull()?.text?.length ?: 0
    LaunchedEffect(messages.size, lastLength) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size) // the item after the last bubble keeps it in view
    }

    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text("Tanya Legaloo", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
            Text(
                "Jawaban AI bisa keliru. Untuk masalah serius, bicarakan dengan orang tua atau guru.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (messages.isEmpty()) {
                item { Welcome(onSuggestion = { viewModel.send(it) }) }
            }
            items(messages, key = { it.id }) { Bubble(it) }
            item { Spacer(Modifier.height(4.dp)) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = viewModel::onInputChange,
                modifier = Modifier.weight(1f),
                placeholder = { Text("Tulis pertanyaanmu…") },
                maxLines = 4,
                shape = RoundedCornerShape(24.dp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { viewModel.send() }),
                colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = MaterialTheme.colorScheme.surface, focusedContainerColor = MaterialTheme.colorScheme.surface),
            )
            Spacer(Modifier.width(8.dp))
            val canSend = input.isNotBlank() && !answering
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .background(if (canSend) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                    .clickable(enabled = canSend) { viewModel.send() }
                    .semantics { contentDescription = "Kirim" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
            }
        }
    }
}

@Composable
private fun Welcome(onSuggestion: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Avatar()
            Spacer(Modifier.width(8.dp))
            Box(Modifier.clip(BotShape).background(MaterialTheme.colorScheme.surfaceVariant).padding(12.dp)) {
                Text(
                    "Halo! Aku Pak Singa. Tanyakan apa saja tentang hukum, hak, dan aturan sehari-hari. Aku jelaskan dengan bahasa yang mudah.",
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("Coba tanya:", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        Suggestions.forEach { s ->
            Text(
                s, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 6.dp).clip(RoundedCornerShape(16.dp))
                    .border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp))
                    .clickable { onSuggestion(s) }.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

private val UserShape = RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp)
private val BotShape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp)

@Composable
private fun Bubble(message: ChatMessage) {
    val colors = MaterialTheme.colorScheme
    if (message.fromUser) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Box(Modifier.widthIn(max = 300.dp).clip(UserShape).background(colors.primary).padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(message.text, style = MaterialTheme.typography.bodyLarge, color = colors.onPrimary)
            }
        }
        return
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Avatar()
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.widthIn(max = 300.dp).clip(BotShape)
                .background(if (message.status == ChatStatus.ERROR) colors.errorContainer else colors.surfaceVariant)
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            if (message.text.isEmpty() && message.status == ChatStatus.STREAMING) {
                TypingDots()
            } else {
                // Shown as plain text, exactly as streamed (no markdown).
                Text(
                    message.text,
                    style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 23.sp),
                    color = if (message.status == ChatStatus.ERROR) colors.onErrorContainer else colors.onSurface,
                )
            }
        }
    }
}

@Composable
private fun Avatar() {
    Box(Modifier.size(36.dp).background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.3f), CircleShape), contentAlignment = Alignment.Center) {
        Text("🦁", fontSize = 20.sp)
    }
}

/** Three bouncing dots until the first byte of the answer arrives. */
@Composable
private fun TypingDots() {
    val transition = rememberInfiniteTransition(label = "typing")
    Row(Modifier.padding(vertical = 6.dp).semantics { contentDescription = "Pak Singa sedang mengetik" }, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        for (i in 0 until 3) {
            val a by transition.animateFloat(
                initialValue = 0.25f, targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(450, delayMillis = i * 150), RepeatMode.Reverse),
                label = "dot$i",
            )
            Box(Modifier.size(8.dp).alpha(a).background(MaterialTheme.colorScheme.onSurfaceVariant, CircleShape))
        }
    }
}

@Preview(showBackground = true, widthDp = 395, heightDp = 600)
@Composable
private fun ChatBubblesPreview() {
    LegalooTheme {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Bubble(ChatMessage(1, true, "Apa itu hak anak?"))
            Bubble(ChatMessage(2, false, "Hak anak adalah hal-hal yang harus didapat setiap anak, misalnya hak bermain dan bersekolah."))
            Bubble(ChatMessage(3, true, "Kalau dirundung?"))
            Bubble(ChatMessage(4, false, "", ChatStatus.STREAMING))
        }
    }
}
