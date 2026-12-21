package com.vittix.drishtivnc.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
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
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.key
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
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vittix.drishtivnc.core.KeySyms
import com.vittix.drishtivnc.core.VncErrorKind
import com.vittix.drishtivnc.core.VncSecurityState
import com.vittix.drishtivnc.core.VncSession
import com.vittix.drishtivnc.data.ClipboardPolicy
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.session.PendingPrompt
import com.vittix.drishtivnc.session.PromptId
import com.vittix.drishtivnc.session.SessionPrompt
import com.vittix.drishtivnc.session.SessionState
import com.vittix.drishtivnc.session.SessionViewModel
import java.text.DateFormat
import java.util.Date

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
    val pendingPrompt by viewModel.pendingPrompt.collectAsStateWithLifecycle()
    val passwordPromptId by viewModel.passwordPromptId.collectAsStateWithLifecycle()
    val secretNotice by viewModel.secretNotice.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val securityState by viewModel.securityState.collectAsStateWithLifecycle()
    val ardSession by viewModel.ardSession.collectAsStateWithLifecycle()
    val clipboardMode by viewModel.clipboardMode.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Connecting sheet, credential prompts and remote content share the session
    // window; protect it for the whole time this screen is displayed.
    SecureScreen()

    var permissionGranted by remember { mutableStateOf(hasLocalNetworkPermission(context)) }
    var showRationale by rememberSaveable { mutableStateOf(false) }
    var permissionDenied by rememberSaveable { mutableStateOf(false) }
    var resumed by remember { mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        showRationale = false
        permissionGranted = granted
        permissionDenied = !granted
        if (granted) viewModel.connect(profile)
    }

    fun pushClipboardFromPhone() {
        if (!viewModel.canUploadClipboard()) return
        val text = readPhoneClipboard(context) ?: return
        viewModel.sendClipboard(text)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.onAppForegrounded()
                Lifecycle.Event.ON_STOP -> {
                    viewModel.onAppBackgrounded()
                    resumed = false
                }
                Lifecycle.Event.ON_PAUSE -> resumed = false
                Lifecycle.Event.ON_RESUME -> {
                    resumed = true
                    val nowGranted = hasLocalNetworkPermission(context)
                    if (nowGranted != permissionGranted) {
                        permissionGranted = nowGranted
                        if (nowGranted) permissionDenied = false
                    }
                    pushClipboardFromPhone()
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

    // Push the local clipboard once the first frame is up when this session
    // allows upload. Only foreground composition runs; the clipboard is never
    // read when upload consent is absent.
    LaunchedEffect(profile.id, clipboardMode, state is SessionState.Running, resumed) {
        if (state is SessionState.Running && resumed && viewModel.canUploadClipboard()) {
            pushClipboardFromPhone()
        }
    }

    // Server-to-phone cut text: put it on the Android clipboard only while the
    // session allows download and the app is in the foreground.
    LaunchedEffect(profile.id, clipboardMode, resumed) {
        viewModel.clipboardEvents.collect { text ->
            if (resumed && viewModel.canDownloadClipboard()) {
                setPhoneClipboard(context, text)
            }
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
    fun sendToolbarClipboard() {
        if (!viewModel.canUploadClipboard()) {
            val message = if (clipboardMode.upload) {
                "Clipboard sharing is paused while the app is in the background"
            } else {
                "Phone-to-remote clipboard sharing is off for this session"
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            return
        }
        val text = readPhoneClipboard(context)
        if (text == null) {
            Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
            return
        }
        viewModel.sendClipboard(text)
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
                    onSendClipboard = { sendToolbarClipboard() },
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
                if (clipboardMode != ClipboardPolicy.DISABLED) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xAA1E1E1E),
                        modifier = Modifier
                            .testTag("clipboardBadge")
                            .clickable {
                                viewModel.revokeClipboardConsent()
                                Toast.makeText(context, "Clipboard sharing stopped for this session", Toast.LENGTH_SHORT).show()
                            },
                    ) {
                        Text(
                            "Clipboard: ${clipboardMode.label} (tap to stop)",
                            color = Color(0xFFE0E0E0),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                val negotiated = securityState
                if (negotiated != null) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xAA1E1E1E),
                        modifier = Modifier.testTag("securityBadge"),
                    ) {
                        Text(
                            negotiated.label,
                            color = when (negotiated) {
                                VncSecurityState.NOT_ENCRYPTED -> Color(0xFFFFC107)
                                VncSecurityState.ENCRYPTED_NOT_VERIFIED -> Color(0xFF80D8FF)
                                VncSecurityState.ENCRYPTED_VERIFIED -> Color(0xFF69F0AE)
                            },
                            fontSize = 10.sp,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .testTag(
                                    if (negotiated == VncSecurityState.NOT_ENCRYPTED) "unencryptedNotice"
                                    else "securityStateText",
                                ),
                        )
                    }
                }
                if (profile.sshEnabled) {
                    Text(
                        "SSH tunnel active",
                        color = Color(0xFFB0BEC5),
                        fontSize = 10.sp,
                        modifier = Modifier.padding(top = 2.dp).testTag("sshTunnelNotice"),
                    )
                }
                if (ardSession) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xCC3E2723),
                        modifier = Modifier.padding(top = 4.dp, start = 12.dp, end = 12.dp).testTag("ardNotice"),
                    ) {
                        Text(
                            "macOS Screen Sharing (ARD) authentication is not encrypted for third-party VNC clients. " +
                                "Use an SSH tunnel to protect the session.",
                            color = Color(0xFFFFE0B2),
                            fontSize = 10.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        )
                    }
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
                pendingPrompt = pendingPrompt,
                passwordPromptId = passwordPromptId,
                secretNotice = secretNotice,
                status = status,
                permissionDenied = permissionDenied,
                showRationale = showRationale && !permissionGranted,
                connectionLost = connectionLost,
                closedInBackground = closedInBackground,
                onRequestPermission = {
                    permissionLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
                },
                onOpenSettings = { openAppSettings(context) },
                onSubmitPassword = { id, password, save -> viewModel.submitPassword(id, password, save) },
                onCancelPassword = { id -> viewModel.cancelPasswordPrompt(id) },
                onTrustCertificate = { id -> viewModel.trustCertificate(id) },
                onRejectCertificate = { id -> viewModel.rejectCertificate(id) },
                onAllowTransport = { id -> viewModel.approveTransportConsent(id) },
                onDenyTransport = { id -> viewModel.denyTransportConsent(id) },
                onSshPasswordSubmit = { id, password, save -> viewModel.submitSshPassword(id, password, save) },
                onSshPassphraseSubmit = { id, passphrase, save -> viewModel.submitSshPassphrase(id, passphrase, save) },
                onUnlockSecrets = { id ->
                    launchBiometricUnlock(
                        context = context,
                        onSuccess = { viewModel.approveSecretUnlock(id) },
                        onFallback = { viewModel.denySecretUnlock(id) },
                    )
                },
                onSkipUnlock = { id -> viewModel.denySecretUnlock(id) },
                onCancelPrompt = { id -> viewModel.cancelPrompt(id) },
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
    onSendClipboard: () -> Unit,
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
                ToolbarButton("Send clipboard", "sendClipboardButton", onSendClipboard)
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
            ToolbarButton("←", "scrollLeft", onLeft)
            ToolbarButton("↑", "scrollUp", onUp)
            ToolbarButton("↓", "scrollDown", onDown)
            ToolbarButton("→", "scrollRight", onRight)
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
    pendingPrompt: PendingPrompt?,
    passwordPromptId: PromptId?,
    secretNotice: String?,
    status: String?,
    permissionDenied: Boolean,
    showRationale: Boolean,
    connectionLost: Boolean,
    closedInBackground: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onSubmitPassword: (PromptId, CharArray, Boolean) -> Unit,
    onCancelPassword: (PromptId) -> Unit,
    onTrustCertificate: (PromptId) -> Unit,
    onRejectCertificate: (PromptId) -> Unit,
    onAllowTransport: (PromptId) -> Unit,
    onDenyTransport: (PromptId) -> Unit,
    onSshPasswordSubmit: (PromptId, CharArray, Boolean) -> Unit,
    onSshPassphraseSubmit: (PromptId, CharArray, Boolean) -> Unit,
    onUnlockSecrets: (PromptId) -> Unit,
    onSkipUnlock: (PromptId) -> Unit,
    onCancelPrompt: (PromptId) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    val pending = pendingPrompt
    val prompt = pending?.prompt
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
                pending != null && prompt is SessionPrompt.Certificate -> {
                    key(pending.id) {
                        CertificatePrompt(
                            prompt = prompt,
                            onTrust = { onTrustCertificate(pending.id) },
                            onReject = { onRejectCertificate(pending.id) },
                        )
                    }
                }
                pending != null && prompt is SessionPrompt.UnencryptedTransport -> {
                    key(pending.id) {
                        var answered by remember { mutableStateOf(false) }
                        Text(
                            SessionPrompt.UNENCRYPTED_TRANSPORT_TITLE,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("transportConsentPrompt"),
                        )
                        Text(
                            "${prompt.host}:${prompt.port}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            SessionPrompt.UNENCRYPTED_TRANSPORT_MESSAGE,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Row {
                            TextButton(
                                enabled = !answered,
                                onClick = {
                                    answered = true
                                    onDenyTransport(pending.id)
                                },
                                modifier = Modifier.testTag("transportConsentCancel"),
                            ) {
                                Text("Cancel")
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                enabled = !answered,
                                onClick = {
                                    answered = true
                                    onAllowTransport(pending.id)
                                },
                                modifier = Modifier.testTag("transportConsentContinue"),
                            ) {
                                Text("Continue unencrypted")
                            }
                        }
                    }
                }
                pending != null && prompt is SessionPrompt.SshPassword -> {
                    key(pending.id) {
                        SecretPrompt(
                            promptId = pending.id,
                            title = "SSH password required",
                            notice = prompt.notice,
                            saveLabel = "Save SSH password",
                            defaultSave = prompt.defaultSave,
                            fieldLabel = "SSH password",
                            fieldTag = "sshPasswordField",
                            saveTag = "sshPasswordSave",
                            submitTag = "sshPasswordSubmit",
                            cancelTag = "sshPasswordCancel",
                            onSubmit = onSshPasswordSubmit,
                            onCancel = onCancelPrompt,
                        )
                    }
                }
                pending != null && prompt is SessionPrompt.SshPassphrase -> {
                    key(pending.id) {
                        SecretPrompt(
                            promptId = pending.id,
                            title = "SSH key passphrase",
                            notice = prompt.notice,
                            saveLabel = "Save key passphrase",
                            defaultSave = prompt.defaultSave,
                            fieldLabel = "Key passphrase",
                            fieldTag = "sshPassphraseField",
                            saveTag = "sshPassphraseSave",
                            submitTag = "sshPassphraseSubmit",
                            cancelTag = "sshPassphraseCancel",
                            onSubmit = onSshPassphraseSubmit,
                            onCancel = onCancelPrompt,
                        )
                    }
                }
                pending != null && prompt is SessionPrompt.UnlockSecrets -> {
                    key(pending.id) {
                        var answered by remember { mutableStateOf(false) }
                        Text("Unlock saved secrets", style = MaterialTheme.typography.titleMedium)
                        Text(
                            secretNotice ?: "Authenticate to use the saved password, SSH password, key or passphrase for this profile.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Row {
                            Button(
                                enabled = !answered,
                                onClick = {
                                    answered = true
                                    onUnlockSecrets(pending.id)
                                },
                                modifier = Modifier.testTag("unlockSecretsButton"),
                            ) {
                                Text("Unlock")
                            }
                            Spacer(Modifier.width(8.dp))
                            TextButton(
                                enabled = !answered,
                                onClick = {
                                    answered = true
                                    onSkipUnlock(pending.id)
                                },
                                modifier = Modifier.testTag("unlockSecretsSkip"),
                            ) {
                                Text("Enter password manually")
                            }
                        }
                    }
                }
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
                    Text(status ?: "Connecting to ${profile.name}", style = MaterialTheme.typography.titleMedium)
                    Text("${profile.host}:${profile.port}", style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                    TextButton(onClick = onBack, modifier = Modifier.testTag("cancelConnect")) { Text("Cancel") }
                }
                state is SessionState.Authenticating -> {
                    PasswordPrompt(
                        profile = profile,
                        promptId = passwordPromptId,
                        secretNotice = secretNotice,
                        onSubmitPassword = onSubmitPassword,
                        onCancel = onCancelPassword,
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
private fun CertificatePrompt(
    prompt: SessionPrompt.Certificate,
    onTrust: () -> Unit,
    onReject: () -> Unit,
) {
    val cert = prompt.certificate
    val dateFormat = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    var answered by remember { mutableStateOf(false) }
    Text(
        if (prompt.changed) "Certificate changed - connection blocked" else "Trust this server certificate?",
        style = MaterialTheme.typography.titleMedium,
        color = if (prompt.changed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag("certificatePrompt"),
    )
    if (prompt.changed) {
        Text(
            "The certificate presented by this server does not match the fingerprint saved for this profile. " +
                "This can indicate a man-in-the-middle attack.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
        Text(
            "Known SHA-256: ${prompt.oldFingerprint}",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.testTag("certificateOldFingerprint"),
        )
    } else {
        Text(
            "This is the first connection to this server. Check the certificate details before trusting it.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
    Text("Subject: ${cert.subject}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("certificateSubject"))
    Text("Issuer: ${cert.issuer}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("certificateIssuer"))
    Text(
        "Valid: ${dateFormat.format(Date(cert.notBefore))} to ${dateFormat.format(Date(cert.notAfter))}",
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.testTag("certificateValidity"),
    )
    Text(
        "SHA-256: ${cert.sha256Fingerprint}",
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.testTag("certificateFingerprint"),
    )
    Row {
        Button(
            enabled = !answered,
            onClick = {
                answered = true
                onTrust()
            },
            modifier = Modifier.testTag(if (prompt.changed) "trustNewCertificate" else "trustCertificate"),
        ) {
            Text(if (prompt.changed) "Trust new certificate" else "Trust and connect")
        }
        Spacer(Modifier.width(8.dp))
        TextButton(
            enabled = !answered,
            onClick = {
                answered = true
                onReject()
            },
            modifier = Modifier.testTag("rejectCertificate"),
        ) { Text("Cancel") }
    }
}

@Composable
private fun SecretPrompt(
    promptId: PromptId,
    title: String,
    notice: String?,
    saveLabel: String,
    defaultSave: Boolean,
    fieldLabel: String,
    fieldTag: String,
    saveTag: String,
    submitTag: String,
    cancelTag: String,
    onSubmit: (PromptId, CharArray, Boolean) -> Unit,
    onCancel: (PromptId) -> Unit,
) {
    // Secret input is request-scoped and deliberately not saveable: rotation or
    // process-state restore must never bring plaintext credentials back.
    var value by remember(promptId) { mutableStateOf("") }
    var save by remember(promptId) { mutableStateOf(defaultSave) }
    var submitted by remember(promptId) { mutableStateOf(false) }
    DisposableEffect(promptId) {
        onDispose { value = "" }
    }
    Text(title, style = MaterialTheme.typography.titleMedium)
    notice?.let {
        Text(
            it,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("secretNotice"),
        )
    }
    OutlinedTextField(
        value = value,
        onValueChange = { value = it },
        label = { Text(fieldLabel) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth().testTag(fieldTag),
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clickable { save = !save },
    ) {
        Checkbox(checked = save, onCheckedChange = { save = it }, modifier = Modifier.testTag(saveTag))
        Text(saveLabel, style = MaterialTheme.typography.bodySmall)
    }
    Row {
        Button(
            enabled = !submitted,
            onClick = {
                if (!submitted) {
                    submitted = true
                    val chars = value.toCharArray()
                    onSubmit(promptId, chars, save)
                    // The receiver owns [chars]; this scratch copy is zeroed here.
                    chars.fill('\u0000')
                    value = ""
                }
            },
            modifier = Modifier.testTag(submitTag),
        ) { Text("Connect") }
        Spacer(Modifier.width(8.dp))
        TextButton(
            enabled = !submitted,
            onClick = {
                value = ""
                onCancel(promptId)
            },
            modifier = Modifier.testTag(cancelTag),
        ) { Text("Cancel") }
    }
}

@Composable
private fun PasswordPrompt(
    profile: ConnectionProfile,
    promptId: PromptId?,
    secretNotice: String?,
    onSubmitPassword: (PromptId, CharArray, Boolean) -> Unit,
    onCancel: (PromptId) -> Unit,
    onBack: () -> Unit,
) {
    // Request-scoped, non-saveable state; see SecretPrompt.
    var password by remember(promptId) { mutableStateOf("") }
    var save by remember(promptId) { mutableStateOf(profile.saveVncPassword) }
    var submitted by remember(promptId) { mutableStateOf(false) }
    DisposableEffect(promptId) {
        onDispose { password = "" }
    }
    Text("Password required", style = MaterialTheme.typography.titleMedium)
    Text("${profile.host}:${profile.port}", style = MaterialTheme.typography.bodyMedium)
    secretNotice?.let {
        Text(
            it,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("secretNotice"),
        )
    }
    OutlinedTextField(
        value = password,
        onValueChange = { password = it },
        label = { Text("Password") },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth().testTag("passwordField"),
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clickable { save = !save },
    ) {
        Checkbox(checked = save, onCheckedChange = { save = it }, modifier = Modifier.testTag("savePasswordCheckbox"))
        Text("Save password for this profile", style = MaterialTheme.typography.bodySmall)
    }
    Row {
        Button(
            enabled = promptId != null && !submitted,
            onClick = {
                val id = promptId
                if (id != null && !submitted) {
                    submitted = true
                    val chars = password.toCharArray()
                    onSubmitPassword(id, chars, save)
                    chars.fill('\u0000')
                    password = ""
                }
            },
            modifier = Modifier.testTag("passwordSubmit"),
        ) { Text("Connect") }
        Spacer(Modifier.width(8.dp))
        TextButton(
            onClick = {
                val id = promptId
                password = ""
                if (id != null) onCancel(id) else onBack()
            },
            modifier = Modifier.testTag("cancelPassword"),
        ) { Text("Cancel") }
    }
    Text(
        "Saved passwords are stored encrypted. Only send passwords to servers you trust.",
        style = MaterialTheme.typography.bodySmall,
    )
}

private fun errorTitle(kind: VncErrorKind?): String = when (kind) {
    VncErrorKind.AUTH_FAILED -> "Wrong password"
    VncErrorKind.CONNECTION_REFUSED -> "Connection refused"
    VncErrorKind.UNREACHABLE -> "Server not reachable"
    VncErrorKind.PROTOCOL -> "Not a compatible VNC server"
    VncErrorKind.ENCRYPTION_REQUIRED -> "Encryption required"
    VncErrorKind.TLS_FAILED -> "Secure connection failed"
    VncErrorKind.CERTIFICATE_REJECTED -> "Certificate not trusted"
    VncErrorKind.CERTIFICATE_CHANGED -> "Certificate changed"
    VncErrorKind.SSH_AUTH_FAILED -> "SSH authentication failed"
    VncErrorKind.SSH_HOST_KEY_CHANGED -> "SSH host key changed"
    VncErrorKind.SSH_FORWARD_REFUSED -> "SSH port forwarding refused"
    VncErrorKind.SSH_CONNECTION_FAILED -> "SSH connection failed"
    VncErrorKind.SSH_KEY_FAILED -> "SSH key problem"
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

private fun readPhoneClipboard(context: Context): String? {
    return try {
        val manager = context.getSystemService(ClipboardManager::class.java) ?: return null
        val clip = manager.primaryClip ?: return null
        if (clip.itemCount <= 0) return null
        clip.getItemAt(0).coerceToText(context)?.toString()
    } catch (_: Throwable) {
        null
    }
}

private fun setPhoneClipboard(context: Context, text: String) {
    try {
        val manager = context.getSystemService(ClipboardManager::class.java) ?: return
        manager.setPrimaryClip(ClipData.newPlainText("Drishti VNC", text))
    } catch (_: Throwable) {
    }
}

private fun findFragmentActivity(context: Context): FragmentActivity? {
    var current: Context? = context
    while (current != null) {
        if (current is FragmentActivity) return current
        current = (current as? ContextWrapper)?.baseContext
    }
    return null
}

private fun launchBiometricUnlock(
    context: Context,
    onSuccess: () -> Unit,
    onFallback: () -> Unit,
) {
    val activity = findFragmentActivity(context)
    if (activity == null) {
        onFallback()
        return
    }
    val allowed = if (Build.VERSION.SDK_INT >= 30) {
        BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
    } else {
        BiometricManager.Authenticators.BIOMETRIC_WEAK
    }
    if (BiometricManager.from(context).canAuthenticate(allowed) != BiometricManager.BIOMETRIC_SUCCESS) {
        onFallback()
        return
    }
    val prompt = BiometricPrompt(
        activity,
        ContextCompat.getMainExecutor(context),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                onFallback()
            }
        },
    )
    try {
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock saved secrets")
                .setSubtitle("Confirm it is you before using the saved credentials")
                .setAllowedAuthenticators(allowed)
                .build(),
        )
    } catch (_: Throwable) {
        onFallback()
    }
}

