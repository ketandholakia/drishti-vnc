package com.vittix.drishtivnc

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.fillMaxSize
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vittix.drishtivnc.data.DrishtiDatabase
import com.vittix.drishtivnc.data.SecretsRepository
import com.vittix.drishtivnc.session.SessionViewModel
import com.vittix.drishtivnc.ui.AboutScreen
import com.vittix.drishtivnc.ui.ConnectionListScreen
import com.vittix.drishtivnc.ui.DrishtiTheme
import com.vittix.drishtivnc.ui.ProfileEditorScreen
import com.vittix.drishtivnc.ui.SessionScreen
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DrishtiTheme {
                val appContext = applicationContext
                val secrets = remember { SecretsRepository.create(appContext) }
                val repository = remember { DrishtiDatabase.repository(appContext, secrets) }
                val sessionViewModel: SessionViewModel = viewModel(
                    factory = SessionViewModel.Factory(repository, secrets),
                )
                val profileState by repository.observeAll()
                    .collectAsStateWithLifecycle(initialValue = null)
                val profiles = profileState.orEmpty()
                var screen by rememberSaveable { mutableStateOf("list") }
                var selectedId by rememberSaveable { mutableStateOf(-1L) }
                var editingId by rememberSaveable { mutableStateOf(-1L) }
                var editingExisting by rememberSaveable { mutableStateOf(false) }
                val scope = rememberCoroutineScope()

                // After rotation the saved screen is back before the profiles are.
                // Wait for them: a missing profile would close the session screen
                // and make the editor drop its restored changes.
                if (profileState == null && (screen == "session" || screen == "edit" && editingExisting)) {
                    ScreenSurface {}
                    return@DrishtiTheme
                }
                when (screen) {
                    "about" -> ScreenSurface { AboutScreen(onBack = { screen = "list" }) }
                    "edit" -> {
                        val existing = if (editingExisting) profiles.firstOrNull { it.id == editingId } else null
                        ScreenSurface {
                            ProfileEditorScreen(
                                initial = existing,
                                repository = repository,
                                onDone = { screen = "list" },
                                secrets = secrets,
                            )
                        }
                    }
                    "session" -> {
                        val profile = profiles.firstOrNull { it.id == selectedId }
                        if (profile == null) {
                            LaunchedEffect(selectedId) { screen = "list" }
                        } else {
                            SessionScreen(
                                viewModel = sessionViewModel,
                                profile = profile,
                                onBack = { screen = "list" },
                            )
                        }
                    }
                    else -> ConnectionListScreen(
                        profiles = profiles,
                        loading = profileState == null,
                        onConnect = {
                            selectedId = it.id
                            screen = "session"
                        },
                        onAdd = {
                            editingExisting = false
                            editingId = 0L
                            screen = "edit"
                        },
                        onEdit = {
                            editingExisting = true
                            editingId = it.id
                            screen = "edit"
                        },
                        onDelete = { scope.launch { repository.delete(it.id) } },
                        onAbout = { screen = "about" },
                    )
                }
            }
        }
    }
}

/** Colors the area behind the system bars, and icons and text that name no color. */
@Composable
private fun ScreenSurface(content: @Composable () -> Unit) =
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize(), content = content)
