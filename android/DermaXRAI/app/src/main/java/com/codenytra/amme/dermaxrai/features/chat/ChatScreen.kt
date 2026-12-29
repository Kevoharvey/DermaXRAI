package com.codenytra.amme.dermaxrai.features.chat

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.codenytra.amme.dermaxrai.R
import com.codenytra.amme.dermaxrai.core.data.local.ScanFinding
import com.codenytra.amme.dermaxrai.core.data.local.SkinCase
import com.codenytra.amme.dermaxrai.ui.IconCircle
import com.codenytra.amme.dermaxrai.ui.Panel
import com.codenytra.amme.dermaxrai.ui.dermaType
import com.codenytra.amme.dermaxrai.ui.theme.DermaXRAITheme
import com.codenytra.amme.dermaxrai.ui.theme.derma
import kotlin.math.roundToInt

// ───────────────────────── Chat ─────────────────────────

@Composable
fun ChatScreen(
    items: List<ChatItem>,
    findings: List<ScanFinding>,
    busy: Boolean,
    onAsk: (String) -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    var question by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    // Show the newest question when it is added
    LaunchedEffect(items.size) {
        if (items.isNotEmpty()) listState.animateScrollToItem(items.size)
    }

    fun send() {
        if (busy || question.isBlank()) return
        onAsk(question)
        question = ""
    }

    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item { ChatIntro(findings, showExamples = items.isEmpty(), onAsk = onAsk) }
            itemsIndexed(items) { _, item -> QuestionAndAnswer(item) }
        }

        // The question field, with the disclaimer always in view below it
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = question,
                onValueChange = { question = it.take(500) },
                placeholder = { Text(stringResource(R.string.chat_field_hint), style = dermaType(14, 20)) },
                shape = RoundedCornerShape(24.dp),
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { if (busy) onStop() else send() }) {
                Icon(
                    imageVector = if (busy) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.Send,
                    contentDescription = stringResource(if (busy) R.string.chat_stop else R.string.chat_send),
                    tint = MaterialTheme.derma.peach
                )
            }
        }
        Text(
            text = stringResource(R.string.chat_disclaimer),
            style = dermaType(11, 16),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)
        )
    }
}

/** What the chat is about, and example questions while it is empty. */
@Composable
private fun ChatIntro(findings: List<ScanFinding>, showExamples: Boolean, onAsk: (String) -> Unit) {
    val derma = MaterialTheme.derma
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = if (findings.isEmpty()) {
                stringResource(R.string.chat_intro_general)
            } else {
                stringResource(R.string.chat_intro_scan, findings.joinToString(", ") { "${it.label} ${it.percent}%" })
            },
            style = dermaType(13, 20),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (showExamples) {
            // With a photo, the examples name its most likely condition
            val topic = findings.firstOrNull()?.label ?: stringResource(R.string.chat_example_topic)
            val examples = listOf(
                stringResource(R.string.chat_example_look, topic),
                stringResource(R.string.chat_example_cause, topic),
                stringResource(R.string.chat_example_contagious, topic)
            )
            examples.forEach { example ->
                Panel(shape = RoundedCornerShape(18.dp), color = derma.chipSoft, onClick = { onAsk(example) }) {
                    Text(
                        text = example,
                        style = dermaType(13, 20),
                        color = derma.heading,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun QuestionAndAnswer(item: ChatItem) {
    val derma = MaterialTheme.derma
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // The question, on the right
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Panel(shape = RoundedCornerShape(20.dp), color = derma.chipStrong, modifier = Modifier.widthIn(max = 300.dp)) {
                Text(
                    text = item.question,
                    style = dermaType(14, 21),
                    color = derma.heading,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }

        // The answer, growing while Gemma writes
        Panel(shape = RoundedCornerShape(20.dp), color = derma.card, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                if (item.answer.isNotEmpty()) {
                    SelectionContainer {
                        // Gemma sometimes writes **bold**; the stars are not shown
                        Text(
                            text = item.answer.replace("**", "").trim(),
                            style = dermaType(14, 22),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                if (!item.finished && item.answer.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(if (item.cases.isEmpty()) R.string.chat_searching else R.string.chat_reading),
                            style = dermaType(13, 20),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (item.error != null) {
                    Text(stringResource(item.error), style = dermaType(13, 20), color = derma.alertTitle)
                }
                if (item.finished && item.cases.isNotEmpty() && item.error == null) CaseList(item.cases)
            }
        }
    }
}

/** The cases behind the answer; their numbers match the [1], [2] in the text. */
@Composable
private fun CaseList(cases: List<SkinCase>) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column {
        Text(
            text = stringResource(if (open) R.string.chat_cases_hide else R.string.chat_cases_show, cases.size),
            style = dermaType(12, 18, FontWeight.Medium),
            color = MaterialTheme.derma.peach,
            modifier = Modifier.clickable { open = !open }.padding(vertical = 8.dp)
        )
        if (open) {
            cases.forEachIndexed { index, case ->
                Text(
                    text = "[${index + 1}] ${case.label}: ${case.text}",
                    style = dermaType(12, 18),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }
        }
    }
}

// ───────────────────────── First use: get Gemma ─────────────────────────

@Composable
fun ModelSetupScreen(
    state: ModelState,
    onDownload: () -> Unit,
    onPickFile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val derma = MaterialTheme.derma
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        IconCircle(icon = Icons.Rounded.AutoAwesome, size = 56.dp, container = derma.circleSoft, tint = derma.iconTint, iconSize = 28.dp)
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.chat_setup_title),
            style = dermaType(18, 24, FontWeight.Medium),
            color = colors.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(if (state is ModelState.NotSupported) R.string.chat_not_supported else R.string.chat_setup_body),
            style = dermaType(13, 20),
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))

        // Do not offer the large download when the chat cannot run
        if (state is ModelState.NotSupported) return@Column
        if (state is ModelState.Copying) {
            // Copying 2.5 GB takes a while
            LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.chat_setup_copying, (state.progress * 100).roundToInt()),
                style = dermaType(13, 20),
                color = colors.onSurfaceVariant
            )
        } else {
            Button(onClick = onDownload, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.chat_setup_download)) }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onPickFile, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.chat_setup_pick)) }
        }
        // Google's terms ask that every user is told about them
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.chat_setup_terms), style = dermaType(11, 16), color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
        if (state is ModelState.Failed) {
            Spacer(Modifier.height(16.dp))
            Text(stringResource(state.message), style = dermaType(13, 20), color = derma.alertTitle, textAlign = TextAlign.Center)
        }
    }
}

// ───────────────────────── Previews ─────────────────────────

@Preview(showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun ChatPreview() {
    val case = SkinCase(1, "eczema", "Eczema often appears in the elbow creases.")
    DermaXRAITheme {
        ChatScreen(
            items = listOf(ChatItem("Why does it itch?", "Eczema can itch a lot [1].", listOf(case), finished = true)),
            findings = listOf(ScanFinding("eczema", 90)),
            busy = false, onAsk = {}, onStop = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun SetupPreview() {
    DermaXRAITheme { ModelSetupScreen(ModelState.Missing, onDownload = {}, onPickFile = {}) }
}
