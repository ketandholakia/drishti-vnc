package com.vittix.drishtivnc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vittix.drishtivnc.session.SessionState
import com.vittix.drishtivnc.session.SessionViewModel

@Composable
fun TestScreen(viewModel: SessionViewModel, onAbout: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val connected = state !is SessionState.Closed
    // Delegated locals cannot be smart-cast, so extract the message here.
    val errorText = (state as? SessionState.Closed)?.error

    var host by rememberSaveable { mutableStateOf(viewModel.initialHost) }
    var port by rememberSaveable { mutableStateOf(viewModel.initialPort.toString()) }
    var password by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Drishti VNC", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onAbout, enabled = !connected) {
                Text("About")
            }
        }

        OutlinedTextField(
            value = host,
            onValueChange = { host = it },
            label = { Text("Host") },
            singleLine = true,
            enabled = !connected,
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = port,
            onValueChange = { value -> port = value.filter(Char::isDigit).take(5) },
            label = { Text("Port") },
            singleLine = true,
            enabled = !connected,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password") },
            singleLine = true,
            enabled = !connected,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
                    if (state is SessionState.Closed) {
                        viewModel.connect(host, port.toIntOrNull() ?: 0, password)
                        password = ""
                    } else {
                        viewModel.disconnect()
                    }
                },
                enabled = connected || host.isNotBlank(),
            ) {
                Text(if (connected) "Disconnect" else "Connect")
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = statusLabel(state),
                style = MaterialTheme.typography.bodyMedium,
                color = if (errorText != null) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }

        VncSurface(
            viewModel = viewModel,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color.Black),
        )
    }
}

private fun statusLabel(state: SessionState): String = when (state) {
    SessionState.Connecting -> "Connecting..."
    SessionState.Authenticating -> "Authenticating..."
    SessionState.Running -> "Running"
    is SessionState.Closed -> state.error ?: "Closed"
}

@Composable
private fun VncSurface(viewModel: SessionViewModel, modifier: Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { VncSurfaceView(it).also { view -> view.bind(viewModel) } },
        update = { view -> view.bind(viewModel) },
    )
}
