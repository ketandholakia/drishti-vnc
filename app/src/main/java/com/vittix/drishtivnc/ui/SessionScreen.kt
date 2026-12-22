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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
                    immersive = immersive,
                    onKeyboard = { keyboardVisible = !keyboardVisible },
                    onExtraKeys = { extraKeysVisible = !extraKeysVisible },
                    onScroll = { scrollVisible = !scrollVisible },
                    onZoom = { surfaceView?.toggleFit() },
                    onImmersive = { immersive = immersiveController?.toggle() == true },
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
    immersive: Boolean,
    onKeyboard: () -> Unit,
    onExtraKeys: () -> Unit,
    onScroll: () -> Unit,
    onZoom: () -> Unit,
    onImmersive: () -> Unit,
    onCtrlAltDel: () -> Unit,
    onSendClipboard: () -> Unit,
    onDisconnect: () -> Unit,
) {
    val colors = LocalDrishtiSessionColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(colors.toolbarSurface),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp).testTag("sessionToolbar"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                SessionControl(
                    onClick = onKeyboard,
                    label = stringResource(
                        if (keyboardVisible) R.string.session_toolbar_hide_keys else R.string.session_toolbar_keys,
                    ),
                    selected = keyboardVisible,
                    stateDescription = stringResource(
                        if (keyboardVisible) R.string.session_keyboard_visible else R.string.session_keyboard_hidden,
                    ),
                    testTag = "keyboardButton",
                )
                SessionControl(
                    onClick = onExtraKeys,
                    label = stringResource(R.string.session_toolbar_extra),
                    selected = extraKeysVisible,
                    stateDescription = stringResource(
                        if (extraKeysVisible) R.string.session_extra_keys_visible else R.string.session_extra_keys_hidden,
                    ),
                    testTag = "extraKeysButton",
                )
                SessionControl(
                    onClick = onScroll,
                    label = stringResource(R.string.session_toolbar_scroll),
                    selected = scrollVisible,
                    stateDescription = stringResource(
                        if (scrollVisible) R.string.session_scroll_controls_visible else R.string.session_scroll_controls_hidden,
                    ),
                    testTag = "scrollButton",
                )
                SessionControl(
                    onClick = onZoom,
                    label = stringResource(
                        if (fitMode) R.string.session_toolbar_zoom_100_label else R.string.session_toolbar_zoom_fit_label,
                    ),
                    contentDescription = stringResource(
                        if (fitMode) R.string.session_toolbar_zoom_100_description else R.string.session_toolbar_fit_screen_description,
                    ),
                    testTag = "zoomButton",
                )
                SessionControl(
                    onClick = onImmersive,
                    label = stringResource(
                        if (immersive) {
                            R.string.session_toolbar_exit_fullscreen_label
                        } else {
                            R.string.session_toolbar_fullscreen_label
                        },
                    ),
                    contentDescription = stringResource(
                        if (immersive) {
                            R.string.session_toolbar_exit_fullscreen_description
                        } else {
                            R.string.session_toolbar_enter_fullscreen_description
                        },
                    ),
                    selected = immersive,
                    stateDescription = stringResource(
                        if (immersive) R.string.session_fullscreen_active else R.string.session_fullscreen_inactive,
                    ),
                    testTag = "immersiveButton",
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                SessionControl(
                    onClick = onCtrlAltDel,
                    label = stringResource(R.string.session_toolbar_ctrl_alt_del_label),
                    contentDescription = stringResource(R.string.session_toolbar_ctrl_alt_del_description),
                    testTag = "cadButton",
                )
                SessionControl(
                    onClick = onSendClipboard,
                    label = stringResource(R.string.session_toolbar_send_clipboard_label),
                    contentDescription = stringResource(R.string.session_toolbar_send_clipboard_description),
                    testTag = "sendClipboardButton",
                )
                SessionControl(
                    onClick = onDisconnect,
                    label = stringResource(R.string.session_toolbar_disconnect_label),
                    contentDescription = stringResource(R.string.session_toolbar_disconnect_description),
                    destructive = true,
                    testTag = "disconnectButton",
                )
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
    val colors = LocalDrishtiSessionColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(colors.toolbarSurface),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp, vertical = 2.dp)
                .testTag("scrollStrip"),
        ) {
            SessionControl(
                onClick = onLeft,
                label = stringResource(R.string.session_scroll_left_symbol),
                contentDescription = stringResource(R.string.session_scroll_left_description),
                testTag = "scrollLeft",
            )
            SessionControl(
                onClick = onUp,
                label = stringResource(R.string.session_scroll_up_symbol),
                contentDescription = stringResource(R.string.session_scroll_up_description),
                testTag = "scrollUp",
            )
            SessionControl(
                onClick = onDown,
                label = stringResource(R.string.session_scroll_down_symbol),
                contentDescription = stringResource(R.string.session_scroll_down_description),
                testTag = "scrollDown",
            )
            SessionControl(
                onClick = onRight,
                label = stringResource(R.string.session_scroll_right_symbol),
                contentDescription = stringResource(R.string.session_scroll_right_description),
                testTag = "scrollRight",
            )
        }
    }
}

private data class ExtraKey(
    @StringRes val labelRes: Int,
    val keysym: Int,
    @StringRes val descriptionRes: Int? = null,
)

private val FUNCTION_KEY_LABEL_RES: List<Int> = listOf(
    R.string.session_key_f1, R.string.session_key_f2, R.string.session_key_f3,
    R.string.session_key_f4, R.string.session_key_f5, R.string.session_key_f6,
    R.string.session_key_f7, R.string.session_key_f8, R.string.session_key_f9,
    R.string.session_key_f10, R.string.session_key_f11, R.string.session_key_f12,
)

private val EXTRA_KEYS: List<ExtraKey> = listOf(
    ExtraKey(R.string.session_key_esc, KeySyms.ESCAPE),
    ExtraKey(R.string.session_key_tab, KeySyms.TAB),
    ExtraKey(R.string.session_key_left, KeySyms.LEFT, R.string.session_scroll_left_description),
    ExtraKey(R.string.session_key_up, KeySyms.UP, R.string.session_scroll_up_description),
    ExtraKey(R.string.session_key_down, KeySyms.DOWN, R.string.session_scroll_down_description),
    ExtraKey(R.string.session_key_right, KeySyms.RIGHT, R.string.session_scroll_right_description),
    ExtraKey(R.string.session_key_home, KeySyms.HOME),
    ExtraKey(R.string.session_key_end, KeySyms.END),
    ExtraKey(R.string.session_key_pgup, KeySyms.PAGE_UP),
    ExtraKey(R.string.session_key_pgdn, KeySyms.PAGE_DOWN),
    ExtraKey(R.string.session_key_del, KeySyms.DELETE),
) + KeySyms.F_KEYS.mapIndexed { index, keysym ->
    ExtraKey(FUNCTION_KEY_LABEL_RES[index], keysym)
}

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
    val colors = LocalDrishtiSessionColors.current
    Surface(color = Color(colors.toolbarSurface), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .testTag("extraKeysRow"),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StickyKey(
                labelRes = R.string.session_key_ctrl,
                held = ctrlHeld,
                tag = "extraKey-Ctrl",
                pressedDescription = R.string.session_modifier_ctrl_pressed,
                releasedDescription = R.string.session_modifier_ctrl_released,
                onClick = onCtrl,
            )
            StickyKey(
                labelRes = R.string.session_key_alt,
                held = altHeld,
                tag = "extraKey-Alt",
                pressedDescription = R.string.session_modifier_alt_pressed,
                releasedDescription = R.string.session_modifier_alt_released,
                onClick = onAlt,
            )
            StickyKey(
                labelRes = R.string.session_key_super,
                held = superHeld,
                tag = "extraKey-Super",
                pressedDescription = R.string.session_modifier_super_pressed,
                releasedDescription = R.string.session_modifier_super_released,
                onClick = onSuper,
            )
            EXTRA_KEYS.forEach { key ->
                val label = stringResource(key.labelRes)
                SessionControl(
                    onClick = { onKey(key.keysym) },
                    label = label,
                    contentDescription = key.descriptionRes?.let { stringResource(it) },
                    testTag = "extraKey-$label",
                )
            }
        }
    }
}

@Composable
private fun StickyKey(
    @StringRes labelRes: Int,
    held: Boolean,
    tag: String,
    @StringRes pressedDescription: Int,
    @StringRes releasedDescription: Int,
    onClick: () -> Unit,
) {
    SessionControl(
        onClick = onClick,
        label = stringResource(labelRes),
        selected = held,
        stateDescription = stringResource(if (held) pressedDescription else releasedDescription),
        testTag = tag,
    )
}

@Composable
private fun ImeInputField(value: String, onValueChange: (String) -> Unit) {
    val colors = LocalDrishtiSessionColors.current
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val inputDescription = stringResource(R.string.session_keyboard_input_description)
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboard?.show()
    }
    Surface(color = Color(colors.toolbarSurface), modifier = Modifier.fillMaxWidth()) {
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
        modifier = modifier.fillMaxWidth().padding(12.dp),
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .testTag("connectingSheet"),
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
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                enabled = !answered,
                                onClick = {
                                    answered = true
                                    onDenyTransport(pending.id)
                                },
                                modifier = Modifier.testTag("transportConsentCancel"),
                            ) {
                                Text(stringResource(R.string.session_action_cancel))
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
                                Text(stringResource(R.string.session_transport_consent_continue))
                            }
                        }
                    }
                }
                pending != null && prompt is SessionPrompt.SshPassword -> {
                    key(pending.id) {
                        SecretPrompt(
                            promptId = pending.id,
                            title = stringResource(R.string.session_ssh_password_title),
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

@Composable
private fun CertificatePrompt(
    prompt: SessionPrompt.Certificate,
    onTrust: () -> Unit,
    onReject: () -> Unit,
) {
    val cert = prompt.certificate
    val dateFormat = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    var answered by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(prompt) {
        focusRequester.requestFocus()
    }
    Text(
        text = stringResource(
            if (prompt.changed) {
                R.string.session_certificate_changed_title
            } else {
                R.string.session_certificate_trust_title
            },
        ),
        style = MaterialTheme.typography.titleLarge,
        color = if (prompt.changed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .focusRequester(focusRequester)
            .focusable()
            .semantics {
                heading()
                liveRegion = LiveRegionMode.Assertive
            }
            .testTag("certificatePrompt"),
    )
    if (prompt.changed) {
        Text(
            text = stringResource(R.string.session_certificate_changed_message),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        Text(
            text = stringResource(R.string.session_certificate_known_sha256, prompt.oldFingerprint.orEmpty()),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.testTag("certificateOldFingerprint"),
        )
    } else {
        Text(
            text = stringResource(R.string.session_certificate_first_connection_message),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    Text(
        text = stringResource(R.string.session_certificate_subject, cert.subject),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.testTag("certificateSubject"),
    )
    Text(
        text = stringResource(R.string.session_certificate_issuer, cert.issuer),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.testTag("certificateIssuer"),
    )
    Text(
        text = stringResource(
            R.string.session_certificate_validity,
            dateFormat.format(Date(cert.notBefore)),
            dateFormat.format(Date(cert.notAfter)),
        ),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.testTag("certificateValidity"),
    )
    Text(
        text = stringResource(R.string.session_certificate_sha256, cert.sha256Fingerprint),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.testTag("certificateFingerprint"),
    )
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(
            enabled = !answered,
            onClick = {
                answered = true
                onTrust()
            },
            modifier = Modifier.testTag(if (prompt.changed) "trustNewCertificate" else "trustCertificate"),
        ) {
            Text(
                stringResource(
                    if (prompt.changed) {
                        R.string.session_certificate_trust_new
                    } else {
                        R.string.session_certificate_trust_and_connect
                    },
                ),
            )
        }
        Spacer(Modifier.width(8.dp))
        TextButton(
            enabled = !answered,
            onClick = {
                answered = true
                onReject()
            },
            modifier = Modifier.testTag("rejectCertificate"),
        ) { Text(stringResource(R.string.session_action_cancel)) }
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
    val focusRequester = remember(promptId) { FocusRequester() }
    DisposableEffect(promptId) {
        onDispose { value = "" }
    }
    LaunchedEffect(promptId) {
        focusRequester.requestFocus()
    }
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.semantics { heading() },
    )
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
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .testTag(fieldTag),
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 48.dp)
            .toggleable(
                value = save,
                enabled = !submitted,
                role = Role.Checkbox,
                onValueChange = { save = it },
            )
            .testTag(saveTag),
    ) {
        Checkbox(
            checked = save,
            onCheckedChange = null,
            enabled = !submitted,
            modifier = Modifier.clearAndSetSemantics {},
        )
        Text(saveLabel, style = MaterialTheme.typography.bodyMedium)
    }
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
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
        ) { Text(stringResource(R.string.session_action_connect)) }
        Spacer(Modifier.width(8.dp))
        TextButton(
            enabled = !submitted,
            onClick = {
                value = ""
                onCancel(promptId)
            },
            modifier = Modifier.testTag(cancelTag),
        ) { Text(stringResource(R.string.session_action_cancel)) }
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
    val focusRequester = remember(promptId) { FocusRequester() }
    DisposableEffect(promptId) {
        onDispose { password = "" }
    }
    LaunchedEffect(promptId) {
        focusRequester.requestFocus()
    }
    Text(
        text = stringResource(R.string.session_password_required),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.semantics { heading() },
    )
    Text(
        text = stringResource(R.string.session_address, profile.host, profile.port),
        style = MaterialTheme.typography.bodyMedium,
    )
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
        label = { Text(stringResource(R.string.session_password_label)) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .testTag("passwordField"),
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 48.dp)
            .toggleable(
                value = save,
                enabled = promptId != null && !submitted,
                role = Role.Checkbox,
                onValueChange = { save = it },
            )
            .testTag("savePasswordCheckbox"),
    ) {
        Checkbox(
            checked = save,
            onCheckedChange = null,
            enabled = promptId != null && !submitted,
            modifier = Modifier.clearAndSetSemantics {},
        )
        Text(
            text = stringResource(R.string.session_save_password_label),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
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
        ) { Text(stringResource(R.string.session_action_connect)) }
        Spacer(Modifier.width(8.dp))
        TextButton(
            onClick = {
                val id = promptId
                password = ""
                if (id != null) onCancel(id) else onBack()
            },
            modifier = Modifier.testTag("cancelPassword"),
        ) { Text(stringResource(R.string.session_action_cancel)) }
    }
    Text(
        text = stringResource(R.string.session_password_storage_notice),
        style = MaterialTheme.typography.bodySmall,
    )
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
                .setTitle(context.getString(R.string.session_unlock_secrets_title))
                .setSubtitle(context.getString(R.string.session_biometric_subtitle))
                .setAllowedAuthenticators(allowed)
                .build(),
        )
    } catch (_: Throwable) {
        onFallback()
    }
}

