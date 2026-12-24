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
import androidx.annotation.StringRes
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vittix.drishtivnc.R
import com.vittix.drishtivnc.core.KeySyms
import com.vittix.drishtivnc.core.VncErrorKind
import com.vittix.drishtivnc.core.VncSecurityState
import com.vittix.drishtivnc.core.VncSession
import com.vittix.drishtivnc.data.ClipboardPolicy
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.input.TouchStyle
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
    val colors = LocalDrishtiSessionColors.current

    // Connecting sheet, credential prompts and remote content share the session
    // window; protect it for the whole time this screen is displayed.
    SecureScreen()

    val immersiveController = remember(context) {
        findFragmentActivity(context)?.window?.let { ImmersiveModeController(it) }
    }
    var immersive by rememberSaveable { mutableStateOf(false) }
    DisposableEffect(immersiveController) {
        onDispose { immersiveController?.exit() }
    }
    // A recreated window (rotation, resize) starts with visible system bars.
    LaunchedEffect(immersiveController) { if (immersive) immersiveController?.enter() }
    val sessionRunning = state is SessionState.Running
    LaunchedEffect(sessionRunning) {
        if (!sessionRunning && immersive) {
            immersiveController?.exit()
            immersive = false
        }
    }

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
    var confirmDisconnect by rememberSaveable { mutableStateOf(false) }
    // Nothing is lost while connecting, so only a running session asks first.
    BackHandler { if (sessionRunning) confirmDisconnect = true else leave() }
    LaunchedEffect(sessionRunning) { if (!sessionRunning) confirmDisconnect = false }
    if (confirmDisconnect && sessionRunning) {
        DisconnectDialog(
            profileName = profile.name,
            onDisconnect = {
                confirmDisconnect = false
                leave()
            },
            onStay = { confirmDisconnect = false },
        )
    }

    var surfaceView by remember { mutableStateOf<RemoteSurfaceView?>(null) }
    var fitMode by remember { mutableStateOf(true) }
    var keyboardVisible by rememberSaveable { mutableStateOf(false) }
    var extraKeysVisible by rememberSaveable { mutableStateOf(false) }
    var scrollVisible by rememberSaveable { mutableStateOf(false) }
    var imeText by rememberSaveable { mutableStateOf("") }

    val modifierKeys = remember(viewModel) {
        ModifierKeys { keysym, down -> viewModel.activeSession.value?.sendKey(keysym, down) }
    }
    LaunchedEffect(activeSession) { modifierKeys.forget() }
    // The connection outlives this screen on rotation: leave no key held down.
    DisposableEffect(modifierKeys) { onDispose { modifierKeys.releaseAll() } }

    val touchStylePreference = remember(context) { TouchStylePreference(context) }
    var touchStyle by remember { mutableStateOf(touchStylePreference.style) }

    fun sendKeyTap(keysym: Int) {
        val s = viewModel.activeSession.value ?: return
        s.sendKey(keysym, true)
        s.sendKey(keysym, false)
    }
    fun sendNormalKey(keysym: Int) {
        if (keysym == 0) return
        sendKeyTap(modifierKeys.shifted(keysym))
        modifierKeys.releaseUnlocked()
    }
    fun sendCtrlAltDel() {
        val s = viewModel.activeSession.value ?: return
        modifierKeys.releaseAll()
        s.sendKey(KeySyms.CONTROL_L, true)
        s.sendKey(KeySyms.ALT_L, true)
        s.sendKey(KeySyms.DELETE, true)
        s.sendKey(KeySyms.DELETE, false)
        s.sendKey(KeySyms.ALT_L, false)
        s.sendKey(KeySyms.CONTROL_L, false)
    }
    val clipboardUploadBlockedText = stringResource(clipboardUploadBlockedMessageRes(clipboardMode.upload))
    val clipboardEmptyText = stringResource(R.string.session_clipboard_empty)
    val clipboardStoppedText = stringResource(R.string.session_clipboard_stopped)
    fun sendToolbarClipboard() {
        if (!viewModel.canUploadClipboard()) {
            Toast.makeText(context, clipboardUploadBlockedText, Toast.LENGTH_SHORT).show()
            return
        }
        val text = readPhoneClipboard(context)
        if (text == null) {
            Toast.makeText(context, clipboardEmptyText, Toast.LENGTH_SHORT).show()
            return
        }
        viewModel.sendClipboard(text)
    }

    Box(Modifier.fillMaxSize().background(Color(colors.sessionBackground)).imePadding()) {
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
                view.touchStyle = touchStyle
                surfaceView = view
            },
        )

        if (state is SessionState.Running) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    // Keep the badges clear of the exit-fullscreen button.
                    .padding(top = 6.dp, start = if (immersive) 60.dp else 0.dp, end = if (immersive) 60.dp else 0.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (clipboardMode != ClipboardPolicy.DISABLED) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(colors.overlayScrim),
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        SessionControl(
                            onClick = {
                                viewModel.revokeClipboardConsent()
                                Toast.makeText(
                                    context,
                                    clipboardStoppedText,
                                    Toast.LENGTH_SHORT,
                                ).show()
                            },
                            label = stringResource(
                                R.string.session_clipboard_badge,
                                stringResource(clipboardModeLabelRes(clipboardMode)),
                            ),
                            contentDescription = stringResource(R.string.session_clipboard_stop_description),
                            onOverlay = true,
                            testTag = "clipboardBadge",
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                val negotiated = securityState
                if (negotiated != null) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(colors.overlayScrim),
                        modifier = Modifier.testTag("securityBadge"),
                    ) {
                        Text(
                            text = stringResource(securityStateLabelRes(negotiated)),
                            color = Color(
                                when (negotiated) {
                                    VncSecurityState.NOT_ENCRYPTED -> colors.securityWarning
                                    VncSecurityState.ENCRYPTED_NOT_VERIFIED -> colors.securityPending
                                    VncSecurityState.ENCRYPTED_VERIFIED -> colors.securityIndicator
                                },
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag(
                                    if (negotiated == VncSecurityState.NOT_ENCRYPTED) "unencryptedNotice"
                                    else "securityStateText",
                                ),
                        )
                    }
                }
                if (profile.sshEnabled) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(colors.overlayScrim),
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.session_ssh_tunnel_active),
                            color = Color(colors.overlayContentMuted),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("sshTunnelNotice"),
                        )
                    }
                }
                if (ardSession) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(colors.overlayScrim),
                        modifier = Modifier.padding(top = 4.dp, start = 12.dp, end = 12.dp).testTag("ardNotice"),
                    ) {
                        Text(
                            text = stringResource(R.string.session_ard_notice),
                            color = Color(colors.overlayContent),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            if (immersive) {
                ExitFullscreenControl(
                    onClick = { immersive = immersiveController?.toggle() == true },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .displayCutoutPadding()
                        .padding(8.dp),
                )
            }

            // Shared bottom stack: everything is laid out in flow, so the
            // modifiers and key rows can never cover the toolbar.
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .displayCutoutPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val onImeText: (String) -> Unit = { new ->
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
                }
                val windowWidth = rememberWindowWidthDp()
                val typingBeside = AdaptiveLayout.typingFieldBesideToolbar(windowWidth, rememberWindowHeightDp())
                // The toolbar and typing field are measured first; the optional
                // rows get the height that is left and scroll when it is short.
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState(), reverseScrolling = true),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    KeyboardOrder {
                        if (scrollVisible) {
                            ScrollStrip(
                                onLeft = { surfaceView?.scrollNotches(-1, 0) },
                                onUp = { surfaceView?.scrollNotches(0, -1) },
                                onDown = { surfaceView?.scrollNotches(0, 1) },
                                onRight = { surfaceView?.scrollNotches(1, 0) },
                            )
                        }
                        if (extraKeysVisible) {
                            ExtraKeysRow(
                                modifiers = modifierKeys,
                                onKey = { ks -> sendNormalKey(ks) },
                                onKeyRepeat = { ks -> sendKeyTap(ks) },
                                onKeyRepeatEnd = { modifierKeys.releaseUnlocked() },
                            )
                        } else if (modifierKeys.held.isNotEmpty()) {
                            HeldModifiers(modifierKeys)
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .padding(horizontal = AdaptiveLayout.sessionGutterDp(windowWidth).dp)
                        .padding(bottom = if (keyboardVisible && !typingBeside) 0.dp else 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SessionToolbar(
                        fitMode = fitMode,
                        keyboardVisible = keyboardVisible,
                        extraKeysVisible = extraKeysVisible,
                        scrollVisible = scrollVisible,
                        immersive = immersive,
                        touchStyle = touchStyle,
                        onKeyboard = { keyboardVisible = !keyboardVisible },
                        onExtraKeys = { extraKeysVisible = !extraKeysVisible },
                        onScroll = { scrollVisible = !scrollVisible },
                        onZoom = { surfaceView?.toggleFit() },
                        onImmersive = { immersive = immersiveController?.toggle() == true },
                        onTouchStyle = { style ->
                            touchStyle = style
                            touchStylePreference.style = style
                            Toast.makeText(
                                context,
                                if (style == TouchStyle.TOUCH) {
                                    R.string.session_touch_style_touch_on
                                } else {
                                    R.string.session_touch_style_touchpad_on
                                },
                                Toast.LENGTH_LONG,
                            ).show()
                        },
                        onCtrlAltDel = { sendCtrlAltDel() },
                        onSendClipboard = { sendToolbarClipboard() },
                        onDisconnect = { confirmDisconnect = true },
                    )
                    if (keyboardVisible && typingBeside) {
                        ImeInputField(value = imeText, onValueChange = onImeText, modifier = Modifier.weight(1f))
                    }
                }
                if (keyboardVisible && !typingBeside) {
                    ImeInputField(value = imeText, onValueChange = onImeText)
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
private fun ImeInputField(value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalDrishtiSessionColors.current
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val inputDescription = stringResource(R.string.session_keyboard_input_description)
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboard?.show()
    }
    Surface(color = Color(colors.toolbarSurface), modifier = modifier.fillMaxWidth()) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color(colors.toolbarContent)),
            cursorBrush = SolidColor(Color(colors.primaryAction)),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .focusRequester(focusRequester)
                .semantics { contentDescription = inputDescription }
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
    val colors = LocalDrishtiSessionColors.current
    val progressDescription = stringResource(R.string.session_connection_progress)
    Surface(
        modifier = modifier
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .padding(DrishtiSpacing.md),
        shape = RoundedCornerShape(DrishtiRadius.prominent),
        tonalElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier
                // The certificate prompt scrolls inside, below fixed buttons.
                .then(
                    if (prompt is SessionPrompt.Certificate) Modifier else Modifier.verticalScroll(rememberScrollState()),
                )
                .padding(DrishtiSpacing.lg)
                .testTag("connectingSheet"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                pending != null && prompt is SessionPrompt.Certificate -> {
                    key(pending.id) {
                        CertificatePrompt(
                            prompt = prompt,
                            address = stringResource(R.string.session_address, profile.host, profile.port),
                            onTrust = { onTrustCertificate(pending.id) },
                            onReject = { onRejectCertificate(pending.id) },
                        )
                    }
                }
                pending != null && prompt is SessionPrompt.UnencryptedTransport -> {
                    key(pending.id) {
                        var answered by remember { mutableStateOf(false) }
                        Text(
                            text = stringResource(R.string.session_transport_consent_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = Color(colors.errorState),
                            modifier = Modifier
                                .semantics {
                                    heading()
                                    liveRegion = LiveRegionMode.Assertive
                                }
                                .testTag("transportConsentPrompt"),
                        )
                        Text(
                            text = stringResource(R.string.session_address, prompt.host, prompt.port),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = stringResource(R.string.session_transport_consent_message),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        PromptActions {
                            OutlinedButton(
                                enabled = !answered,
                                onClick = {
                                    answered = true
                                    onAllowTransport(pending.id)
                                },
                                shape = RoundedCornerShape(DrishtiRadius.standard),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error,
                                ),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("transportConsentContinue"),
                            ) {
                                Text(stringResource(R.string.session_transport_consent_continue))
                            }
                            DrishtiPrimaryButton(
                                text = stringResource(R.string.session_action_cancel),
                                enabled = !answered,
                                onClick = {
                                    answered = true
                                    onDenyTransport(pending.id)
                                },
                                testTag = "transportConsentCancel",
                            )
                        }
                    }
                }
                pending != null && prompt is SessionPrompt.SshPassword -> {
                    key(pending.id) {
                        SecretPrompt(
                            promptId = pending.id,
                            title = stringResource(R.string.session_ssh_password_title),
                            message = stringResource(
                                R.string.session_ssh_password_message,
                                profile.sshUsername,
                                profile.sshHost.ifBlank { profile.host },
                            ),
                            notice = prompt.notice,
                            saveLabel = stringResource(R.string.session_ssh_password_save_label),
                            defaultSave = prompt.defaultSave,
                            fieldLabel = stringResource(R.string.session_ssh_password_field),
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
                            title = stringResource(R.string.session_ssh_passphrase_title),
                            message = stringResource(
                                R.string.session_ssh_passphrase_message,
                                profile.sshUsername,
                                profile.sshHost.ifBlank { profile.host },
                            ),
                            notice = prompt.notice,
                            saveLabel = stringResource(R.string.session_ssh_passphrase_save_label),
                            defaultSave = prompt.defaultSave,
                            fieldLabel = stringResource(R.string.session_ssh_passphrase_field),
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
                        Text(
                            text = stringResource(R.string.session_unlock_secrets_title),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = secretNotice ?: stringResource(R.string.session_unlock_secrets_message),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(
                                enabled = !answered,
                                onClick = {
                                    answered = true
                                    onUnlockSecrets(pending.id)
                                },
                                modifier = Modifier.testTag("unlockSecretsButton"),
                            ) {
                                Text(stringResource(R.string.session_action_unlock))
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
                                Text(stringResource(R.string.session_enter_password_manually))
                            }
                        }
                    }
                }
                permissionDenied -> {
                    Text(
                        text = stringResource(R.string.session_permission_denied_title),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics {
                            heading()
                            liveRegion = LiveRegionMode.Assertive
                        },
                    )
                    Text(
                        text = stringResource(R.string.session_permission_denied_message),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag("permissionDeniedText"),
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(onClick = onOpenSettings, modifier = Modifier.testTag("openSettings")) {
                            Text(stringResource(R.string.session_action_open_settings))
                        }
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = onBack) { Text(stringResource(R.string.session_action_back)) }
                    }
                }
                showRationale -> {
                    Text(
                        text = stringResource(R.string.session_permission_rationale_title),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = stringResource(R.string.session_permission_rationale_message),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(onClick = onRequestPermission, modifier = Modifier.testTag("allowLocalNetwork")) {
                            Text(stringResource(R.string.session_action_continue))
                        }
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = onBack) { Text(stringResource(R.string.session_action_cancel)) }
                    }
                }
                state is SessionState.Connecting -> {
                    Text(
                        text = status ?: stringResource(R.string.session_connecting_to, profile.name),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier
                            .semantics {
                                heading()
                                liveRegion = LiveRegionMode.Polite
                            }
                            .testTag("connectingStatus"),
                    )
                    Text(
                        text = stringResource(R.string.session_address, profile.host, profile.port),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .semantics {
                                contentDescription = progressDescription
                            }
                            .testTag("connectionProgress"),
                    )
                    TextButton(onClick = onBack, modifier = Modifier.testTag("cancelConnect")) {
                        Text(stringResource(R.string.session_action_cancel))
                    }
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
                                text = stringResource(sessionErrorTitleRes(closed.errorKind)),
                                style = MaterialTheme.typography.titleLarge,
                                color = Color(colors.errorState),
                                modifier = Modifier
                                    .semantics {
                                        heading()
                                        liveRegion = LiveRegionMode.Assertive
                                    }
                                    .testTag("connectionError"),
                            )
                            Text(error, style = MaterialTheme.typography.bodyMedium)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(onClick = onRetry, modifier = Modifier.testTag("retryButton")) {
                                    Text(
                                        stringResource(
                                            if (closed.errorKind == VncErrorKind.AUTH_FAILED) {
                                                R.string.session_action_try_again
                                            } else {
                                                R.string.session_action_retry
                                            },
                                        ),
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                TextButton(onClick = onBack) { Text(stringResource(R.string.session_action_back)) }
                            }
                        }
                        closedInBackground -> {
                            Text(
                                text = stringResource(R.string.session_disconnected_background),
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier
                                    .semantics {
                                        heading()
                                        liveRegion = LiveRegionMode.Polite
                                    }
                                    .testTag("connectionClosedBackground"),
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(onClick = onRetry, modifier = Modifier.testTag("reconnectButton")) {
                                    Text(stringResource(R.string.session_action_reconnect))
                                }
                                Spacer(Modifier.width(8.dp))
                                TextButton(onClick = onBack) { Text(stringResource(R.string.session_action_back)) }
                            }
                        }
                        connectionLost -> {
                            Text(
                                text = stringResource(R.string.session_connection_lost),
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier
                                    .semantics {
                                        heading()
                                        liveRegion = LiveRegionMode.Assertive
                                    }
                                    .testTag("connectionLost"),
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(onClick = onRetry, modifier = Modifier.testTag("reconnectButton")) {
                                    Text(stringResource(R.string.session_action_reconnect))
                                }
                                Spacer(Modifier.width(8.dp))
                                TextButton(onClick = onBack) { Text(stringResource(R.string.session_action_back)) }
                            }
                        }
                        else -> {
                            Text(
                                text = stringResource(R.string.session_preparing, profile.name),
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier
                                    .semantics {
                                        heading()
                                        liveRegion = LiveRegionMode.Polite
                                    }
                                    .testTag("preparingStatus"),
                            )
                            Text(
                                text = stringResource(R.string.session_address, profile.host, profile.port),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp)
                                    .semantics {
                                        contentDescription = progressDescription
                                    }
                                    .testTag("connectionProgress"),
                            )
                            TextButton(onClick = onBack) {
                                Text(stringResource(R.string.session_action_cancel))
                            }
                        }
                    }
                }
            }
        }
    }
}
