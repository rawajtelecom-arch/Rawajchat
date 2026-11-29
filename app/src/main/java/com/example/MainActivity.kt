package com.example

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.firebase.RawjChatRepository
import com.example.data.firebase.RealtimePresenceRepository
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.signOut
import com.example.data.model.UiState
import com.example.data.preferences.ChatBackgroundPreferences
import com.example.data.preferences.SecurityPreferences
import coil.Coil
import com.example.notifications.ChatNotificationHelper
import com.example.ui.components.RawjCoilLoader
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BiometricLockOverlay
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.MainHomeShell
import com.example.ui.screens.TwoFactorGateScreen
import com.example.ui.screens.UsernameSetupScreen
import com.example.ui.theme.RawjChatTheme
import com.example.ui.viewmodel.ChatRoomViewModel
import com.example.ui.viewmodel.RawjSessionViewModel
import com.example.ui.viewmodel.RoomsViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

const val ROUTE_HOME = "home"
const val ROUTE_CHAT = "chat/{roomId}"

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Coil.setImageLoader { RawjCoilLoader.get(applicationContext) }
        ChatNotificationHelper.ensureChannel(this)
        setContent {
            RawjChatTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    RawjChatRoot()
                }
            }
        }
    }
}

@Composable
fun RawjChatRoot() {
    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = { /* authStateFlow updates automatically */ })
    } else {
        key(user.uid) {
            val isAdmin = com.example.data.model.AppOwnerConfig.isVerifiedAdmin(
                user.email,
                user.isEmailVerified
            )
            AuthenticatedRawjApp(
                currentUserId = user.uid,
                defaultDisplayName = user.displayName.orEmpty(),
                isAdmin = isAdmin
            )
        }
    }
}

@Composable
private fun AuthenticatedRawjApp(
    currentUserId: String,
    defaultDisplayName: String,
    isAdmin: Boolean
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val presenceRepository = remember(context) {
        RealtimePresenceRepository.getInstance(context.applicationContext)
    }

    DisposableEffect(lifecycleOwner, currentUserId, presenceRepository) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> presenceRepository.startTracking(currentUserId)
                Lifecycle.Event.ON_STOP -> presenceRepository.markOffline(currentUserId)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            presenceRepository.startTracking(currentUserId)
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            presenceRepository.stopTracking(currentUserId, markOffline = true)
        }
    }

    val sessionViewModel: RawjSessionViewModel = viewModel(
        key = "session_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dbId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                RawjSessionViewModel(
                    repository = RawjChatRepository(db),
                    securityPreferences = SecurityPreferences(app),
                    currentUserId = currentUserId,
                    backgroundPreferences = ChatBackgroundPreferences(app.applicationContext)
                )
            }
        }
    )

    val roomsViewModel: RoomsViewModel = viewModel(
        key = "rooms_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dbId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                RoomsViewModel(
                    repository = RawjChatRepository(db),
                    currentUserId = currentUserId,
                    presenceRepository = presenceRepository
                )
            }
        }
    )

    val accountState by sessionViewModel.userAccountState.collectAsStateWithLifecycle()
    val hasLocalPin by sessionViewModel.hasLocalPin.collectAsStateWithLifecycle()
    val isTwoFactorUnlocked by sessionViewModel.isTwoFactorUnlocked.collectAsStateWithLifecycle()
    val isBiometricLockEnabled by sessionViewModel.isBiometricLockEnabled.collectAsStateWithLifecycle()
    val isBiometricUnlocked by sessionViewModel.isBiometricUnlocked.collectAsStateWithLifecycle()
    var lastBackgroundedElapsedMs by remember { mutableLongStateOf(0L) }

    DisposableEffect(lifecycleOwner, isBiometricLockEnabled, isBiometricUnlocked) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    val hostActivity = com.example.security.BiometricAuthHelper.findFragmentActivity(context)
                    if (isBiometricLockEnabled && isBiometricUnlocked && hostActivity?.isChangingConfigurations != true) {
                        lastBackgroundedElapsedMs = SystemClock.elapsedRealtime()
                    }
                }
                Lifecycle.Event.ON_START -> {
                    if (isBiometricLockEnabled && isBiometricUnlocked && lastBackgroundedElapsedMs > 0L) {
                        val backgroundDuration = SystemClock.elapsedRealtime() - lastBackgroundedElapsedMs
                        if (backgroundDuration >= 15_000L) {
                            sessionViewModel.lockBiometricSession()
                        }
                    }
                    lastBackgroundedElapsedMs = 0L
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val performSignOut: () -> Unit = {
        scope.launch {
            presenceRepository.stopTrackingAndAwaitOffline(currentUserId)
            signOut(credentialManager = credentialManager, scope = scope)
        }
    }

    when (val state = accountState) {
        is UiState.Loading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = state.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = performSignOut) {
                        Text("تسجيل الخروج وإعادة المحاولة")
                    }
                }
            }
        }

        is UiState.Success -> {
            val account = state.data
            if (account == null) {
                UsernameSetupScreen(
                    defaultDisplayName = defaultDisplayName,
                    isAdminUser = isAdmin,
                    sessionViewModel = sessionViewModel,
                    onSignOut = performSignOut
                )
            } else if (account.twoFactorEnabled && hasLocalPin && !isTwoFactorUnlocked) {
                TwoFactorGateScreen(
                    account = account,
                    sessionViewModel = sessionViewModel,
                    onSignOut = performSignOut
                )
            } else {
                Box(modifier = Modifier.fillMaxSize()) {
                    val navController = rememberNavController()
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_HOME
                    ) {
                        composable(ROUTE_HOME) {
                            MainHomeShell(
                                currentUserId = currentUserId,
                                account = account,
                                isAdmin = isAdmin,
                                sessionViewModel = sessionViewModel,
                                roomsViewModel = roomsViewModel,
                                onOpenRoom = { roomId ->
                                    navController.navigate("chat/$roomId")
                                },
                                onSignOut = performSignOut
                            )
                        }

                        composable(
                            route = ROUTE_CHAT,
                            arguments = listOf(navArgument("roomId") { type = NavType.StringType })
                        ) { backStackEntry ->
                            val roomId = backStackEntry.arguments?.getString("roomId").orEmpty()
                            val chatViewModel: ChatRoomViewModel = viewModel(
                                key = "chat_${currentUserId}_$roomId",
                                factory = viewModelFactory {
                                    initializer {
                                        val app = checkNotNull(this[APPLICATION_KEY])
                                        val dbId = app.getString(R.string.firestore_database_id)
                                        val db = FirebaseFirestore.getInstance(dbId)
                                        ChatRoomViewModel(
                                            repository = RawjChatRepository(db),
                                            roomId = roomId,
                                            currentUserId = currentUserId,
                                            presenceRepository = presenceRepository,
                                            backgroundPreferences = ChatBackgroundPreferences(app.applicationContext)
                                        )
                                    }
                                }
                            )
                            ChatScreen(
                                currentUserId = currentUserId,
                                currentAccount = account,
                                isAdmin = isAdmin,
                                viewModel = chatViewModel,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }
                    }

                    if (isBiometricLockEnabled && !isBiometricUnlocked) {
                        BiometricLockOverlay(
                            account = account,
                            sessionViewModel = sessionViewModel,
                            onSignOut = performSignOut
                        )
                    }
                }
            }
        }
    }
}
