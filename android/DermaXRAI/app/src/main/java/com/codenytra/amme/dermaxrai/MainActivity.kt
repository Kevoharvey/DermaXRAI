package com.codenytra.amme.dermaxrai

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.PhotoCameraFront
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import androidx.compose.ui.unit.dp
import com.codenytra.amme.dermaxrai.core.utils.isOnboardingDone
import com.codenytra.amme.dermaxrai.core.utils.markOnboardingDone
import com.codenytra.amme.dermaxrai.features.chat.ChatActivity
import com.codenytra.amme.dermaxrai.features.home.HomeScreen
import com.codenytra.amme.dermaxrai.features.onboarding.OnboardingScreen
import com.codenytra.amme.dermaxrai.features.routine.RoutineScreen
import com.codenytra.amme.dermaxrai.features.scan.CameraActivity
import com.codenytra.amme.dermaxrai.features.settings.SettingsActivity
import com.codenytra.amme.dermaxrai.ui.dermaType
import com.codenytra.amme.dermaxrai.ui.navigation.CradleBottomBar
import com.codenytra.amme.dermaxrai.ui.navigation.AppDestinations
import com.codenytra.amme.dermaxrai.ui.theme.DermaXRAITheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DermaXRAITheme {
                DermaXRAIApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@PreviewScreenSizes
@Composable
fun DermaXRAIApp() {
    var currentDestination by rememberSaveable { mutableStateOf(AppDestinations.HOME) }
    val context = LocalContext.current

    Scaffold(
        modifier = Modifier.fillMaxSize(),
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
                            text =
                                when (currentDestination) {
                                    AppDestinations.HOME -> stringResource(R.string.home)
//                                    AppDestinations.SKIN -> stringResource(R.string.skin)
                                },
                            style = dermaType(12, 12, FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { ChatActivity.open(context) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Chat,
                            contentDescription = "Chat"
                        )
                    }
                    IconButton(onClick = {
                        context.startActivity(
                            Intent(
                                context,
                                SettingsActivity::class.java
                            )
                        )
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    context.startActivity(Intent(context, CameraActivity::class.java))
                }
            ) {
                Icon(
                    imageVector = Icons.Rounded.PhotoCameraFront,
                    contentDescription = "Scan"
                )
            }
        }
        /*bottomBar = {
            CradleBottomBar(
                currentDestination = currentDestination,
                onDestinationClick = { currentDestination = it },
                onFabClick = {
                    context.startActivity(
                        Intent(
                            context,
                            CameraActivity::class.java
                        )
                    )
                }
            )
        }*/
    ) { innerPadding ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {

            val bottomPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding())

            when (currentDestination) {
                AppDestinations.HOME -> HomeScreen(
                    onScanClick = {
                        context.startActivity(
                            Intent(
                                context,
                                CameraActivity::class.java
                            )
                        )
                    },
                    onDetailsClick = { },
                    onRoutineClick = { },
                    modifier = Modifier.weight(1f),
                    contentPadding = bottomPadding
                )

                /*AppDestinations.SKIN -> RoutineScreen(
                    modifier = Modifier.weight(1f),
                    contentPadding = bottomPadding,
                    onLogRoutineClick = {},
                    onStepActionClick = {},
                    onTimeClick = {}
                )*/
            }

        }

    }
}