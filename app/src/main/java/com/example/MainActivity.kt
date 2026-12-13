package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.ai.LoreAiRepository
import com.example.data.auth.signOutUser
import com.example.data.firebase.LoreFirestoreRepository
import com.example.data.firebase.configureAppCheck
import com.example.ui.LoreViewModel
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DocumentIntakeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.TaleReaderScreen
import com.example.ui.screens.WorldDetailScreen
import com.example.ui.theme.LoreweaverTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private const val ROUTE_LIBRARY = "library"
private const val ROUTE_INTAKE = "intake"
private const val ROUTE_WORLD = "world/{worldId}"
private const val ROUTE_TALE = "tale/{worldId}/{taleId}"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure App Check with launch intent before rendering UI or creating ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            LoreweaverTheme {
                AppContent()
            }
        }
    }
}

@Composable
fun AppContent() {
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
        AuthScreen(
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
            }
        )
    } else {
        key(user.uid) {
            LoreweaverNavGraph(
                currentUserId = user.uid,
                userEmail = user.email
            )
        }
    }
}

@Composable
private fun LoreweaverNavGraph(
    currentUserId: String,
    userEmail: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val loreViewModel: LoreViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                LoreViewModel(
                    firestoreRepository = LoreFirestoreRepository(db),
                    aiRepository = LoreAiRepository(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val navController = rememberNavController()
    val worldsState by loreViewModel.worldsState.collectAsStateWithLifecycle()
    val selectedWorld by loreViewModel.selectedWorld.collectAsStateWithLifecycle()
    val selectedWorldTales by loreViewModel.selectedWorldTales.collectAsStateWithLifecycle()
    val selectedDocument by loreViewModel.selectedDocumentPayload.collectAsStateWithLifecycle()
    val fileReadError by loreViewModel.fileReadError.collectAsStateWithLifecycle()
    val analyzeState by loreViewModel.analyzeState.collectAsStateWithLifecycle()
    val weaveState by loreViewModel.weaveState.collectAsStateWithLifecycle()
    val actionError by loreViewModel.actionError.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(actionError) {
        val message = actionError
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            loreViewModel.dismissActionError()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
        navController = navController,
        startDestination = ROUTE_LIBRARY
    ) {
        composable(ROUTE_LIBRARY) {
            LibraryScreen(
                worldsState = worldsState,
                userEmail = userEmail,
                onCreateWorldClick = {
                    loreViewModel.clearAnalyzeState()
                    loreViewModel.clearFileSelection()
                    navController.navigate(ROUTE_INTAKE)
                },
                onWorldClick = { world ->
                    loreViewModel.selectWorld(world.id)
                    loreViewModel.clearWeaveState()
                    navController.navigate("world/${world.id}")
                },
                onDeleteWorld = { world ->
                    loreViewModel.deleteWorld(world.id)
                },
                onSignOutClick = {
                    signOutUser(
                        credentialManager = credentialManager,
                        scope = scope
                    )
                }
            )
        }

        composable(ROUTE_INTAKE) {
            DocumentIntakeScreen(
                selectedDocument = selectedDocument,
                fileReadError = fileReadError,
                analyzeState = analyzeState,
                onPickDocument = { uri ->
                    loreViewModel.loadPickedDocument(context, uri)
                },
                onClearDocument = {
                    loreViewModel.clearFileSelection()
                },
                onAnalyzeClick = { pastedText, pastedTitle, tradition, focusNote ->
                    loreViewModel.analyzeAndForgeWorld(
                        pastedText = pastedText,
                        pastedTitle = pastedTitle,
                        tradition = tradition,
                        focusNote = focusNote
                    )
                },
                onWorldCreated = { worldId ->
                    loreViewModel.clearAnalyzeState()
                    loreViewModel.selectWorld(worldId)
                    navController.navigate("world/$worldId") {
                        popUpTo(ROUTE_LIBRARY)
                    }
                },
                onBackClick = {
                    loreViewModel.clearAnalyzeState()
                    navController.popBackStack()
                }
            )
        }

        composable(
            route = ROUTE_WORLD,
            arguments = listOf(navArgument("worldId") { type = NavType.StringType })
        ) { backStackEntry ->
            val worldId = backStackEntry.arguments?.getString("worldId").orEmpty()
            LaunchedEffect(worldId) {
                if (worldId.isNotBlank()) {
                    loreViewModel.selectWorld(worldId)
                }
            }

            WorldDetailScreen(
                world = selectedWorld,
                tales = selectedWorldTales,
                weaveState = weaveState,
                onWeaveTale = { world, chars, tradition, prompt ->
                    loreViewModel.weaveFolkTale(world, chars, tradition, prompt)
                },
                onTaleSavedNavigate = { wId, taleId ->
                    loreViewModel.clearWeaveState()
                    navController.navigate("tale/$wId/$taleId")
                },
                onOpenTale = { tale ->
                    navController.navigate("tale/$worldId/${tale.id}")
                },
                onDeleteTale = { tale ->
                    loreViewModel.deleteTale(worldId, tale.id, selectedWorld?.taleCount ?: 0L)
                },
                onBackClick = {
                    loreViewModel.clearWeaveState()
                    navController.popBackStack()
                }
            )
        }

        composable(
            route = ROUTE_TALE,
            arguments = listOf(
                navArgument("worldId") { type = NavType.StringType },
                navArgument("taleId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val worldId = backStackEntry.arguments?.getString("worldId").orEmpty()
            val taleId = backStackEntry.arguments?.getString("taleId").orEmpty()
            LaunchedEffect(worldId) {
                if (worldId.isNotBlank()) {
                    loreViewModel.selectWorld(worldId)
                }
            }

            val tale = selectedWorldTales.firstOrNull { it.id == taleId }
            TaleReaderScreen(
                world = selectedWorld,
                tale = tale,
                onSpinAnotherClick = {
                    navController.popBackStack()
                },
                onBackClick = {
                    navController.popBackStack()
                }
            )
        }
    }

    SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
    )
    }
}

