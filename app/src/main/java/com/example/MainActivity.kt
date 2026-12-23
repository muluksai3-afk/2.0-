package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.AiExecutionEngine
import com.example.ai.ProviderKeysStore
import com.example.auth.AuthScreen
import com.example.data.SwarmRepository
import com.example.data.configureAppCheck
import com.example.ui.AppShell
import com.example.ui.theme.AgentSwarmTheme
import com.example.viewmodel.SwarmViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before UI, ViewModels, or Firebase ops
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            var darkTheme by rememberSaveable { mutableStateOf(true) }
            AgentSwarmTheme(darkTheme = darkTheme) {
                AgentSwarmRoot(
                    darkTheme = darkTheme,
                    onToggleTheme = { darkTheme = !darkTheme }
                )
            }
        }
    }
}

@Composable
private fun AgentSwarmRoot(
    darkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = user.uid
        val context = LocalContext.current.applicationContext
        key(uid) {
            val db = remember(context) {
                FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
            }
            val repository = remember(db) { SwarmRepository(db) }
            val keysStore = remember { ProviderKeysStore() }
            val aiEngine = remember(keysStore) { AiExecutionEngine(keysStore) }
            val swarmViewModel: SwarmViewModel = viewModel(
                key = uid,
                factory = SwarmViewModel.provideFactory(
                    userId = uid,
                    repository = repository,
                    keysStore = keysStore,
                    aiEngine = aiEngine
                )
            )
            AppShell(
                viewModel = swarmViewModel,
                userEmail = user.email,
                darkTheme = darkTheme,
                onToggleTheme = onToggleTheme
            )
        }
    }
}
