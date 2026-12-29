package com.codenytra.amme.dermaxrai.features.chat

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.codenytra.amme.dermaxrai.R
import com.codenytra.amme.dermaxrai.core.data.local.ModelFiles
import com.codenytra.amme.dermaxrai.core.data.local.ScanFinding
import com.codenytra.amme.dermaxrai.ui.dermaType
import com.codenytra.amme.dermaxrai.ui.theme.DermaXRAITheme

/** The chat about a scan result, or about the 20 skin conditions in general. */
class ChatActivity : ComponentActivity() {

    private val viewModel: ChatViewModel by viewModels()

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        viewModel.start(readFindings(intent))

        setContent {
            DermaXRAITheme {
                // Android's file picker, to choose the downloaded Gemma file
                val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                    if (uri != null) viewModel.importModel(uri)
                }
                Scaffold(
                    modifier = Modifier.imePadding(),
                    topBar = {
                        TopAppBar(
                            title = {
                                Column(modifier = Modifier.padding(4.dp)) {
                                    Image(
                                        painter = painterResource(R.drawable.banner),
                                        contentDescription = "DermaXRAI",
                                        modifier = Modifier.height(40.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.chat_title),
                                        style = dermaType(12, 12, FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            },
                            navigationIcon = {
                                IconButton(onClick = { finish() }) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBackIos, contentDescription = "Back")
                                }
                            }
                        )
                    }
                ) { innerPadding ->
                    val state = viewModel.modelState
                    if (state is ModelState.Ready) {
                        ChatScreen(
                            items = viewModel.items,
                            findings = viewModel.findings,
                            busy = viewModel.busy,
                            onAsk = viewModel::ask,
                            onStop = viewModel::stop,
                            modifier = Modifier.padding(innerPadding)
                        )
                    } else {
                        ModelSetupScreen(
                            state = state,
                            onDownload = {
                                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ModelFiles.GEMMA_PAGE)))
                            },
                            onPickFile = { pickFile.launch(arrayOf("*/*")) },
                            modifier = Modifier.padding(innerPadding)
                        )
                    }
                }
            }
        }
    }

    companion object {
        private const val EXTRA_LABELS = "labels"
        private const val EXTRA_PERCENTAGES = "percentages"

        /** Opens the chat; [findings] is empty when there is no photo. */
        fun open(context: Context, findings: List<ScanFinding> = emptyList()) {
            val intent = Intent(context, ChatActivity::class.java)
                .putStringArrayListExtra(EXTRA_LABELS, ArrayList(findings.map { it.label }))
                .putIntegerArrayListExtra(EXTRA_PERCENTAGES, ArrayList(findings.map { it.percent }))
            context.startActivity(intent)
        }

        private fun readFindings(intent: Intent): List<ScanFinding> {
            val labels = intent.getStringArrayListExtra(EXTRA_LABELS).orEmpty()
            val percentages = intent.getIntegerArrayListExtra(EXTRA_PERCENTAGES).orEmpty()
            return labels.zip(percentages).map { (label, percent) -> ScanFinding(label, percent) }
        }
    }
}
