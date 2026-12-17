package com.vittix.drishtivnc.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vittix.drishtivnc.core.KeySyms
import com.vittix.drishtivnc.core.VncErrorKind
import com.vittix.drishtivnc.core.VncSession
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.session.SessionState
import com.vittix.drishtivnc.session.SessionViewModel

private const val LOCAL_NETWORK_SDK = 37

private fun hasLocalNetworkPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < LOCAL_NETWORK_SDK ||
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_LOCAL_NETWORK,
        ) == PackageManager.PERMISSION_GRANTED

@Composable
fun SessionScreen(
    viewModel: SessionViewModel,
    profile: ConnectionProfile,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val activeSession by viewModel.activeSession.collectAsStateWithLifecycle()
    val connectionLost by viewModel.connectionLost.collectAsStateWithLifecycle()
    val closedInBackground by viewModel.closedInBackground.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var permissionGranted by remember { mutableStateOf(hasLocalNetworkPermission(context)) }
    var showRationale by rememberSaveable { mutableStateOf(false) }
    var permissionDenied by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        showRationale = false
        permissionGranted = granted
        permissionDenied = !granted
        if (granted) viewModel.connect(profile)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.onAppForegrounded()
                Lifecycle.Event.ON_STOP -> viewModel.onAppBackgrounded()
                Lifecycle.Event.ON_RESUME -> {
                    val nowGranted = hasLocalNetworkPermission(context)
                    if (nowGranted != permissionGranted) {
                        permissionGranted = nowGranted
                        if (nowGranted) permissionDenied = false
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(profile.id) {
        if (permissionGranted) {
            if (viewModel.profile.value?.id != profile.id && viewModel.state.value is SessionState.Closed) {
                viewModel.connect(profile)
            }
        } else {
            showRationale = true
        }
    }
    LaunchedEffect(permissionGranted) {
        if (permissionGranted && viewModel.profile.value == null && viewModel.state.value is SessionState.Closed) {
            viewModel.connect(profile)
        }
    }

    fun leave() {
        viewModel.disconnect()
        onBack()
    }
    fun retry() {
        if (!permissionGranted) {
            showRationale = true
        } else {
            viewModel.connect(profile)
        }
    }
    BackHandler { leave() }

    var surfaceView by remember { mutableStateOf<RemoteSurfaceView?>(null) }
    var fitMode by remember { mutableStateOf(true) }
    var keyboardVisible by rememberSaveable { mutableStateOf(false) }
    var extraKeysVisible by rememberSaveable { mutableStateOf(false) }
    var scrollVisible by rememberSaveable { mutableStateOf(false) }
    var imeText by rememberSaveable { mutableStateOf("") }

    var ctrlHeld by remember { mutableStateOf(false) }
    var altHeld by remember { mutableStateOf(false) }
    var superHeld by remember { mutableStateOf(false) }

    fun releaseSticky() {
        val s = viewModel.activeSession.value
        if (ctrlHeld) {
            s?.sendKey(KeySyms.CONTROL_L, false)
            ctrlHeld = false
        }
        if (altHeld) {
            s?.sendKey(KeySyms.ALT_L, false)
            altHeld = false
        }
        if (superHeld) {
            s?.sendKey(KeySyms.SUPER_L, false)
            superHeld = false
        }
    }
    fun sendKeyTap(keysym: Int) {
        val s = viewModel.activeSession.value ?: return
        s.sendKey(keysym, true)
        s.sendKey(keysym, false)
    }
    fun sendNormalKey(keysym: Int) {
        if (keysym == 0) return
        sendKeyTap(keysym)
        releaseSticky()
    }
    fun toggleModifier(keysym: Int, held: Boolean, update: (Boolean) -> Unit) {
        val s = viewModel.activeSession.value ?: return
        if (held) {
            s.sendKey(keysym, false)
            update(false)
        } else {
            s.sendKey(keysym, true)
            update(true)
        }
    }
    fun sendCtrlAltDel() {
        val s = viewModel.activeSession.value ?: return
        releaseSticky()
        s.sendKey(KeySyms.CONTROL_L, true)
        s.sendKey(KeySyms.ALT_L, true)
        s.sendKey(KeySyms.DELETE, true)
        s.sendKey(KeySyms.DELETE, false)
        s.sendKey(KeySyms.ALT_L, false)
        s.sendKey(KeySyms.CONTROL_L, false)
    }

    Box(Modifier.fillMaxSize().background(Color.Black).imePadding()) {
        AndroidView(
            modifier = Modifier.fillMaxSize().testTag("sessionDesktop"),
            factory = { ctx ->
                RemoteSurfaceView(ctx).also { view ->
                    view.zoomModeListener = object : RemoteSurfaceView.ZoomModeListener {
                        override fun onZoomModeChanged(fit: Boolean) {
                            fitMode = fit
                        }
                    }
                    view.bind(viewModel)
                    surfaceView = view
                }
            },
            update = { view ->
                view.bind(viewModel)
                surfaceView = view
            },
        )

        if (state is SessionState.Running) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SessionToolbar(
                    fitMode = fitMode,
                    keyboardVisible = keyboardVisible,
                    extraKeysVisible = extraKeysVisible,
                    scrollVisible = scrollVisible,
                    onKeyboard = { keyboardVisible = !keyboardVisible },
                    onExtraKeys = { extraKeysVisible = !extraKeysVisible },
                    onScroll = { scrollVisible = !scrollVisible },
                    onZoom = { surfaceView?.toggleFit() },
                    onCtrlAltDel = { sendCtrlAltDel() },
                    onDisconnect = { leave() },
                )
                if (scrollVisible) {
                    Spacer(Modifier.height(4.dp))
                    ScrollStrip(
                        onLeft = { surfaceView?.scrollNotches(-1, 0) },
                        onUp = { surfaceView?.scrollNotches(0, -1) },
                        onDown = { surfaceView?.scrollNotches(0, 1) },
                        onRight = { surfaceView?.scrollNotches(1, 0) },
                    )
                }
                Spacer(Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xAA1E1E1E),
                ) {
                    Text(
                        "Not encrypted",
                        color = Color(0xFFFFC107),
                        fontSize = 10.sp,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp).testTag("unencryptedNotice"),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding(),
            ) {
                if (extraKeysVisible) {
                    ExtraKeysRow(
                        ctrlHeld = ctrlHeld,
                        altHeld = altHeld,
                        superHeld = superHeld,
                        onCtrl = { toggleModifier(KeySyms.CONTROL_L, ctrlHeld) { ctrlHeld = it } },
                        onAlt = { toggleModifier(KeySyms.ALT_L, altHeld) { altHeld = it } },
                        onSuper = { toggleModifier(KeySyms.SUPER_L, superHeld) { superHeld = it } },
                        onKey = { ks -> sendNormalKey(ks) },
                    )
                }
                if (keyboardVisible) {
                    ImeInputField(
                        value = imeText,
                        onValueChange = { new ->
                            val old = imeText
                            var prefix = 0
                            while (prefix < old.length && prefix < new.length && old[prefix] == new[prefix]) prefix++
                            val removed = old.length - prefix
                            val inserted = new.substring(prefix)
                            if (removed > 0) {
                                repeat(removed) { sendNormalKey(KeySyms.BACKSPACE) }
                            }
                            for (ks in KeySyms.keysymsForText(inserted)) {
                                sendNormalKey(ks)
                            }
                            imeText = new
                        },
                    )
                }
            }
        }

        val session = activeSession
        val needsSheet = state !is SessionState.Running || session == null
        if (needsSheet) {
            ConnectingSheet(
                modifier = Modifier.align(Alignment.BottomCenter),
                profile = profile,
                state = state,
                permissionDenied = permissionDenied,
                showRationale = showRationale && !permissionGranted,
                connectionLost = connectionLost,
                closedInBackground = closedInBackground,
                onRequestPermission = {
                    permissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                },
                onOpenSettings = { openAppSettings(context) },
                onSubmitPassword = { viewModel.submitPassword(it) },
                onRetry = { retry() },
                onBack = { leave() },
            )
        }
    }
}

@Composable
private fun SessionToolbar(
    fitMode: Boolean,
    keyboardVisible: Boolean,
    extraKeysVisible: Boolean,
    scrollVisible: Boolean,
    onKeyboard: () -> Unit,
    onExtraKeys: () -> Unit,
    onScroll: () -> Unit,
    onZoom: () -> Unit,
    onCtrlAltDel: () -> Unit,
    onDisconnect: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xCC1E1E1E),
    ) {
        // Two compact rows so all buttons fit a 320 dp wide screen.
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp).testTag("sessionToolbar"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ToolbarButton(if (keyboardVisible) "Hide keys" else "Keys", "keyboardButton", onKeyboard)
                ToolbarButton("Extra", "extraKeysButton", onExtraKeys, active = extraKeysVisible)
                ToolbarButton("Scroll", "scrollButton", onScroll, active = scrollVisible)
                ToolbarButton(if (fitMode) "100%" else "Fit", "zoomButton", onZoom)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                ToolbarButton("Ctrl+Alt+Del", "cadButton", onCtrlAltDel)
                ToolbarButton("Disconnect", "disconnectButton", onDisconnect)
            }
        }
    }
}

@Composable
private fun ScrollStrip(
    onLeft: () -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onRight: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xCC1E1E1E),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp).testTag("scrollStrip"),
        ) {
            ToolbarButton("◀", "scrollLeft", onLeft)
            ToolbarButton("▲", "scrollUp", onUp)
            ToolbarButton("▼", "scrollDown", onDown)
            ToolbarButton("▶", "scrollRight", onRight)
        }
    }
}

@Composable
private fun ToolbarButton(
    label: String,
    tag: String,
    onClick: () -> Unit,
    active: Boolean = false,
) {
    // Plain clickable Text (not TextButton) keeps the toolbar compact.
    Text(
        label,
        color = if (active) Color(0xFFFFC107) else Color.White,
        fontSize = 11.sp,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp)
            .testTag(tag),
    )
}

private data class ExtraKey(val label: String, val keysym: Int)

private val EXTRA_KEYS: List<ExtraKey> = listOf(
    ExtraKey("Esc", KeySyms.ESCAPE),
    ExtraKey("Tab", KeySyms.TAB),
    ExtraKey("←", KeySyms.LEFT),
    ExtraKey("↑", KeySyms.UP),
    ExtraKey("↓", KeySyms.DOWN),
    ExtraKey("→", KeySyms.RIGHT),
    ExtraKey("Home", KeySyms.HOME),
    ExtraKey("End", KeySyms.END),
    ExtraKey("PgUp", KeySyms.PAGE_UP),
    ExtraKey("PgDn", KeySyms.PAGE_DOWN),
    ExtraKey("Del", KeySyms.DELETE),
) + KeySyms.F_KEYS.mapIndexed { index, keysym -> ExtraKey("F${index + 1}", keysym) }

@Composable
private fun ExtraKeysRow(
    ctrlHeld: Boolean,
    altHeld: Boolean,
    superHeld: Boolean,
    onCtrl: () -> Unit,
    onAlt: () -> Unit,
    onSuper: () -> Unit,
    onKey: (Int) -> Unit,
) {
    Surface(color = Color(0xCC1E1E1E), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .testTag("extraKeysRow"),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StickyKey("Ctrl", ctrlHeld, "extraKey-Ctrl", onCtrl)
            StickyKey("Alt", altHeld, "extraKey-Alt", onAlt)
            StickyKey("Super", superHeld, "extraKey-Super", onSuper)
            EXTRA_KEYS.forEach { key ->
                TextButton(
                    onClick = { onKey(key.keysym) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                    modifier = Modifier.testTag("extraKey-${key.label}"),
                ) { Text(key.label, fontSize = 12.sp) }
            }
        }
    }
}

@Composable
private fun StickyKey(label: String, held: Boolean, tag: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
        colors = ButtonDefaults.textButtonColors(
            contentColor = if (held) Color.Black else Color.White,
            containerColor = if (held) Color(0xFFFFC107) else Color.Transparent,
        ),
        modifier = Modifier.testTag(tag),
    ) { Text(label, fontSize = 12.sp) }
}

@Composable
private fun ImeInputField(value: String, onValueChange: (String) -> Unit) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboard?.show()
    }
    Surface(color = Color(0xEE2A2A2A), modifier = Modifier.fillMaxWidth()) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
            cursorBrush = SolidColor(Color.White),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .focusRequester(focusRequester)
                .testTag("imeField"),
        )
    }
}

@Composable
private fun ConnectingSheet(
    modifier: Modifier,
    profile: ConnectionProfile,
    state: SessionState,
    permissionDenied: Boolean,
    showRationale: Boolean,
    connectionLost: Boolean,
    closedInBackground: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onSubmitPassword: (String) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth().padding(12.dp),
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier.padding(16.dp).testTag("connectingSheet"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                permissionDenied -> {
                    Text("Local network permission denied", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Drishti VNC cannot reach servers on your local network without it. " +
                            "Allow local network access for Drishti VNC in the app settings.",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag("permissionDeniedText"),
                    )
                    Row {
                        Button(onClick = onOpenSettings, modifier = Modifier.testTag("openSettings")) {
                            Text("Open settings")
                        }
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = onBack) { Text("Back") }
                    }
                }
                showRationale -> {
                    Text("Local network access", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Drishti VNC needs local network access to reach your VNC server.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row {
                        Button(onClick = onRequestPermission, modifier = Modifier.testTag("allowLocalNetwork")) {
                            Text("Continue")
                        }
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = onBack) { Text("Cancel") }
                    }
                }
                state is SessionState.Connecting -> {
                    Text("Connecting to ${profile.name}", style = MaterialTheme.typography.titleMedium)
                    Text("${profile.host}:${profile.port}", style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                    TextButton(onClick = onBack, modifier = Modifier.testTag("cancelConnect")) { Text("Cancel") }
                }
                state is SessionState.Authenticating -> {
                    PasswordPrompt(
                        profile = profile,
                        onSubmitPassword = onSubmitPassword,
                        onBack = onBack,
                    )
                }
                else -> {
                    val closed = state as? SessionState.Closed
                    val error = closed?.error
                    when {
                        error != null -> {
                            Text(
                                errorTitle(closed.errorKind),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.testTag("connectionError"),
                            )
                            Text(error, style = MaterialTheme.typography.bodySmall)
                            Row {
                                Button(onClick = onRetry, modifier = Modifier.testTag("retryButton")) {
                                    Text(if (closed.errorKind == VncErrorKind.AUTH_FAILED) "Try again" else "Retry")
                                }
                                Spacer(Modifier.width(8.dp))
                                TextButton(onClick = onBack) { Text("Back") }
                            }
                        }
                        closedInBackground -> {
                            Text("Disconnected while in background", style = MaterialTheme.typography.titleMedium)
                            Row {
                                Button(onClick = onRetry, modifier = Modifier.testTag("reconnectButton")) {
                                    Text("Reconnect")
                                }
                                Spacer(Modifier.width(8.dp))
                                TextButton(onClick = onBack) { Text("Back") }
                            }
                        }
                        connectionLost -> {
                            Text("Connection lost", style = MaterialTheme.typography.titleMedium)
                            Row {
                                Button(onClick = onRetry, modifier = Modifier.testTag("reconnectButton")) {
                                    Text("Reconnect")
                                }
                                Spacer(Modifier.width(8.dp))
                                TextButton(onClick = onBack) { Text("Back") }
                            }
                        }
                        else -> {
                            Text("Preparing ${profile.name}", style = MaterialTheme.typography.titleMedium)
                            Text("${profile.host}:${profile.port}", style = MaterialTheme.typography.bodyMedium)
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                            TextButton(onClick = onBack) { Text("Cancel") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PasswordPrompt(
    profile: ConnectionProfile,
    onSubmitPassword: (String) -> Unit,
    onBack: () -> Unit,
) {
    var password by rememberSaveable { mutableStateOf("") }
    Text("Password required", style = MaterialTheme.typography.titleMedium)
    Text("${profile.host}:${profile.port}", style = MaterialTheme.typography.bodyMedium)
    OutlinedTextField(
        value = password,
        onValueChange = { password = it },
        label = { Text("Password") },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth().testTag("passwordField"),
    )
    Row {
        Button(
            onClick = {
                onSubmitPassword(password)
                password = ""
            },
            modifier = Modifier.testTag("passwordSubmit"),
        ) { Text("Connect") }
        Spacer(Modifier.width(8.dp))
        TextButton(onClick = onBack, modifier = Modifier.testTag("cancelPassword")) { Text("Cancel") }
    }
    Text("The connection is not encrypted.", style = MaterialTheme.typography.bodySmall)
}

private fun errorTitle(kind: VncErrorKind?): String = when (kind) {
    VncErrorKind.AUTH_FAILED -> "Wrong password"
    VncErrorKind.CONNECTION_REFUSED -> "Connection refused"
    VncErrorKind.UNREACHABLE -> "Server not reachable"
    VncErrorKind.PROTOCOL -> "Not a compatible VNC server"
    else -> "Connection failed"
}

private fun openAppSettings(context: Context) {
    try {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (_: Throwable) {
    }
}
