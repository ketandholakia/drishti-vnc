package com.vittix.drishtivnc.ui

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.vittix.drishtivnc.BuildConfig
import com.vittix.drishtivnc.R
import com.vittix.drishtivnc.core.VncLibrary

/**
 * About screen: application identity, the native build string, and the licence
 * texts loaded from assets (GPLv3 for this app; notices for LibVNCClient,
 * OpenSSL, libjpeg-turbo and zlib).
 */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val notices = remember(context) { readAsset(context, "THIRD_PARTY_NOTICES.txt") }
    val license = remember(context) { readAsset(context, "gpl-3.0.txt") }
    var showLicense by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .wrapContentWidth()
            .widthIn(max = AdaptiveLayout.READABLE_MAX_WIDTH_DP.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DrishtiIconButton(
                icon = DrishtiIcons.Back,
                contentDescription = stringResource(R.string.profile_back),
                onClick = onBack,
                testTag = "aboutBack",
            )
            Text(
                stringResource(R.string.connection_about),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
        }

        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium)
            Text(
                "Native: ${VncLibrary.buildInfo()}",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "Drishti VNC is free software under the GNU General Public License, " +
                    "version 3 or later.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        PrimaryTabRow(selectedTabIndex = if (showLicense) 1 else 0) {
            Tab(
                selected = !showLicense,
                onClick = { showLicense = false },
                text = { Text("Notices") },
            )
            Tab(
                selected = showLicense,
                onClick = { showLicense = true },
                text = { Text("GPLv3") },
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            SelectionContainer {
                Text(
                    text = if (showLicense) license else notices,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                )
            }
        }
    }
}

private fun readAsset(context: Context, name: String): String = try {
    context.assets.open(name).bufferedReader().use { it.readText() }
} catch (t: Throwable) {
    "Could not load $name: ${t.message}"
}
