package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.firebase.GoogleSignInButton
import com.example.data.firebase.attemptAutoSignIn
import com.example.data.model.UserAccount
import com.example.security.BiometricAuthHelper
import com.example.security.BiometricCapability
import com.example.ui.components.AVATAR_PALETTE
import com.example.ui.components.AvatarColorPickerRow
import com.example.ui.components.StatusPill
import com.example.ui.components.UserAvatarBadge
import com.example.ui.theme.ElectricTeal
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.OnlineEmerald
import com.example.ui.viewmodel.HandleCheckState
import com.example.ui.viewmodel.RawjSessionViewModel

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var checkingSilent by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                checkingSilent = false
                onAuthSuccess()
            },
            onUnauthenticated = {
                checkingSilent = false
            },
            scope = scope
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MidnightNavy,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .safeDrawingPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_auth_hero),
                            contentDescription = "رسم ترحيبي لتطبيق روج شات",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            MidnightNavy.copy(alpha = 0.85f)
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(20.dp)
                        ) {
                            StatusPill(
                                label = "مراسلة فورية • غرف عامة وخاصة",
                                containerColor = ElectricTeal.copy(alpha = 0.22f),
                                contentColor = Color.White,
                                icon = Icons.Default.VerifiedUser
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "روج شات",
                                style = MaterialTheme.typography.displaySmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Column(modifier = Modifier.padding(24.dp)) {
                        Text(
                            text = "غرف دردشة فورية بأسماء مستخدمين فريدة",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "انضم إلى غرف عامة أو أنشئ غرفاً خاصة برمز دعوة، وشارك الصور ومقاطع الفيديو مع ضغط تلقائي وإيصالات قراءة لحظية.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(Modifier.height(18.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FeatureMiniCard(
                                icon = Icons.Default.Forum,
                                title = "تزامن لحظي",
                                modifier = Modifier.weight(1f)
                            )
                            FeatureMiniCard(
                                icon = Icons.Default.PermMedia,
                                title = "صور وفيديو",
                                modifier = Modifier.weight(1f)
                            )
                            FeatureMiniCard(
                                icon = Icons.Default.Lock,
                                title = "تحقق ثنائي",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(Modifier.height(22.dp))

                        AnimatedVisibility(visible = errorMessage != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = errorMessage.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }

                        if (checkingSilent) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(10.dp))
                                Text("جاري التحقق من الحساب...", style = MaterialTheme.typography.bodyMedium)
                            }
                        }

                        GoogleSignInButton(
                            onAuthSuccess = {
                                errorMessage = null
                                onAuthSuccess()
                            },
                            onAuthError = { msg -> errorMessage = msg }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeatureMiniCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}

@Composable
fun UsernameSetupScreen(
    defaultDisplayName: String,
    isAdminUser: Boolean = false,
    sessionViewModel: RawjSessionViewModel,
    onSignOut: () -> Unit
) {
    var handle by remember { mutableStateOf(if (isAdminUser) com.example.data.model.AppOwnerConfig.ADMIN_HANDLE else "") }
    var displayName by remember {
        mutableStateOf(
            if (isAdminUser) com.example.data.model.AppOwnerConfig.OWNER_NAME
            else defaultDisplayName.ifBlank { "عضو روج شات" }
        )
    }
    var bio by remember {
        mutableStateOf(
            if (isAdminUser) "مالك ومدير تطبيق روج شات • ${com.example.data.model.AppOwnerConfig.GOVERNORATE}"
            else ""
        )
    }
    var selectedColor by remember { mutableStateOf(AVATAR_PALETTE.first()) }

    LaunchedEffect(isAdminUser) {
        if (isAdminUser) {
            sessionViewModel.checkHandle(com.example.data.model.AppOwnerConfig.ADMIN_HANDLE)
        }
    }

    val handleState by sessionViewModel.handleCheckState.collectAsStateWithLifecycle()
    val isSubmitting by sessionViewModel.isSubmitting.collectAsStateWithLifecycle()
    val actionMessage by sessionViewModel.actionMessage.collectAsStateWithLifecycle()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                UserAvatarBadge(
                    displayName = displayName,
                    colorHex = selectedColor,
                    size = 68.dp
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "اختر اسم المستخدم الفريد",
                    style = MaterialTheme.typography.headlineSmall
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "سيظهر معرّفك الفريد (مثل @saad_dev) للجميع في الغرف العامة والخاصة ولا يمكن تكراره.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(20.dp))

                OutlinedTextField(
                    value = handle,
                    onValueChange = { raw ->
                        val sanitized = raw.lowercase().filter { it.isLetterOrDigit() || it == '_' }.take(24)
                        handle = sanitized
                        sessionViewModel.checkHandle(sanitized)
                    },
                    label = { Text("اسم المستخدم الفريد (مثال: saad_dev)") },
                    leadingIcon = {
                        Icon(Icons.Default.AlternateEmail, contentDescription = null)
                    },
                    trailingIcon = {
                        when (handleState) {
                            HandleCheckState.Checking -> CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            HandleCheckState.Available -> Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = "متاح",
                                tint = OnlineEmerald
                            )
                            HandleCheckState.Taken, is HandleCheckState.Invalid -> Icon(
                                Icons.Default.ErrorOutline,
                                contentDescription = "غير متاح",
                                tint = MaterialTheme.colorScheme.error
                            )
                            HandleCheckState.Idle -> Unit
                        }
                    },
                    supportingText = {
                        when (val s = handleState) {
                            HandleCheckState.Available -> Text("متاح للحجز ✓", color = OnlineEmerald)
                            HandleCheckState.Taken -> Text("محجوز لمستخدم آخر", color = MaterialTheme.colorScheme.error)
                            is HandleCheckState.Invalid -> Text(s.reason, color = MaterialTheme.colorScheme.error)
                            else -> Text("3–24 حرفاً إنجليزياً صغيراً وأرقام و _")
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("username_input")
                )

                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it.take(50) },
                    label = { Text("الاسم الظاهر") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("display_name_input")
                )

                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it.take(200) },
                    label = { Text("نبذة تعريفية (اختياري)") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bio_input")
                )

                Spacer(Modifier.height(16.dp))

                Text(
                    text = "لون الهوية",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.align(Alignment.Start)
                )
                Spacer(Modifier.height(8.dp))
                AvatarColorPickerRow(
                    selectedHex = selectedColor,
                    onSelect = { selectedColor = it }
                )

                if (actionMessage != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = actionMessage.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Spacer(Modifier.height(22.dp))

                Button(
                    onClick = {
                        sessionViewModel.claimUsername(handle, displayName, bio, selectedColor)
                    },
                    enabled = !isSubmitting &&
                        handleState == HandleCheckState.Available &&
                        displayName.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("claim_username_button"),
                    shape = MaterialTheme.shapes.large
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text("إنشاء الحساب والمتابعة", style = MaterialTheme.typography.labelLarge)
                    }
                }

                Spacer(Modifier.height(10.dp))

                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("تبديل الحساب")
                }
            }
        }
    }
}

@Composable
fun TwoFactorGateScreen(
    account: UserAccount,
    sessionViewModel: RawjSessionViewModel,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val isBiometricEnabled by sessionViewModel.isBiometricLockEnabled.collectAsStateWithLifecycle()
    val biometricAvailable = remember(context) {
        BiometricAuthHelper.checkCapability(context) == BiometricCapability.AVAILABLE
    }
    val unlockTitle = stringResource(R.string.biometric_prompt_unlock_title)
    val unlockSubtitle = stringResource(R.string.biometric_prompt_unlock_subtitle)
    val cancelLabel = stringResource(R.string.biometric_prompt_negative_cancel)

    var pin by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .widthIn(max = 440.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                UserAvatarBadge(account.displayName, account.avatarColor, size = 64.dp)
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "التحقق الثنائي مفعّل",
                    style = MaterialTheme.typography.headlineSmall
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "مرحباً @${account.handle}، أدخل رمز الحماية المكون من 6 أرقام لفتح محادثاتك.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(18.dp))

                OutlinedTextField(
                    value = pin,
                    onValueChange = { input ->
                        if (input.length <= 6 && input.all { it.isDigit() }) {
                            pin = input
                            pinError = null
                        }
                    },
                    label = { Text("رمز الحماية (6 أرقام)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    isError = pinError != null,
                    supportingText = pinError?.let { msg -> { Text(msg) } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("verify_2fa_pin_input")
                )

                Spacer(Modifier.height(18.dp))

                Button(
                    onClick = {
                        sessionViewModel.verifyTwoFactorPin(pin) { ok ->
                            if (!ok) {
                                pinError = "رمز التحقق غير صحيح"
                            }
                        }
                    },
                    enabled = pin.length == 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("unlock_2fa_button")
                ) {
                    Text("فتح روج شات")
                }

                if (isBiometricEnabled && biometricAvailable) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            val activity = BiometricAuthHelper.findFragmentActivity(context)
                            if (activity != null) {
                                BiometricAuthHelper.authenticate(
                                    activity = activity,
                                    title = unlockTitle,
                                    subtitle = unlockSubtitle,
                                    negativeButtonText = cancelLabel,
                                    onSuccess = { sessionViewModel.onBiometricUnlockSucceeded() },
                                    onError = { msg -> pinError = msg }
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("2fa_biometric_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Fingerprint,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.biometric_unlock_button))
                    }
                }

                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("تسجيل الخروج")
                }
            }
        }
    }
}

@Composable
fun BiometricLockOverlay(
    account: UserAccount,
    sessionViewModel: RawjSessionViewModel,
    onSignOut: () -> Unit
) {
    BackHandler(enabled = true) { }

    val context = LocalContext.current
    val unlockTitle = stringResource(R.string.biometric_prompt_unlock_title)
    val unlockSubtitle = stringResource(R.string.biometric_prompt_unlock_subtitle)
    val cancelLabel = stringResource(R.string.biometric_prompt_negative_cancel)
    val unavailableError = stringResource(R.string.biometric_unavailable_error)
    var authError by remember { mutableStateOf<String?>(null) }

    val launchPrompt: () -> Unit = {
        val activity = BiometricAuthHelper.findFragmentActivity(context)
        val capability = BiometricAuthHelper.checkCapability(context)
        if (activity != null && capability == BiometricCapability.AVAILABLE) {
            authError = null
            BiometricAuthHelper.authenticate(
                activity = activity,
                title = unlockTitle,
                subtitle = unlockSubtitle,
                negativeButtonText = cancelLabel,
                onSuccess = {
                    authError = null
                    sessionViewModel.onBiometricUnlockSucceeded()
                },
                onCancelled = {
                    authError = null
                },
                onError = { msg ->
                    authError = msg
                }
            )
        } else {
            authError = unavailableError
        }
    }

    LaunchedEffect(account.userId) {
        launchPrompt()
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxSize()
            .testTag("biometric_lock_overlay")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier
                    .widthIn(max = 440.dp)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Fingerprint,
                            contentDescription = stringResource(R.string.biometric_lock_title),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    UserAvatarBadge(account.displayName, account.avatarColor, size = 56.dp)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.biometric_gate_title),
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "@${account.handle}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.biometric_gate_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    if (!authError.isNullOrBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = authError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = launchPrompt,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("unlock_biometric_button"),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Icon(
                            imageVector = Icons.Default.Fingerprint,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.biometric_unlock_button))
                    }

                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onSignOut,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("biometric_sign_out_button"),
                        shape = MaterialTheme.shapes.large
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.sign_out))
                    }
                }
            }
        }
    }
}
