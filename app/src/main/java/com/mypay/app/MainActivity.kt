package com.mypay.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.camera.core.CameraSelector
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Wallet
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.mypay.app.data.PaymentTransaction
import com.mypay.app.data.Recipient
import com.mypay.app.data.UserAccount
import com.mypay.app.payments.BankLinkCoordinator
import com.mypay.app.payments.PaymentCoordinator
import com.mypay.app.security.CredentialManagerService
import com.mypay.app.ui.MyPayTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.GeneralSecurityException
import java.util.concurrent.Executors

private enum class Screen {
    LOGIN, REGISTER, HOME, QR, SCAN, PAYMENT, HISTORY, PROFILE
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MyPayTheme {
                MyPayRoot(this)
            }
        }
    }

    fun authenticateBiometrics(onResult: (String?) -> Unit) {
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val manager = BiometricManager.from(this)
        if (manager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            onResult("This device does not have an available biometric or screen-lock credential.")
            return
        }
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onResult(null)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onResult(errString.toString())
                }
            }
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Verify it's you")
                .setSubtitle("Authenticate with your device to continue")
                .setAllowedAuthenticators(authenticators)
                .build()
        )
    }
}

@Composable
private fun MyPayRoot(activity: MainActivity) {
    val app = activity.application as MyPayApplication
    val scope = rememberCoroutineScope()
    var currentUser by remember { mutableStateOf<UserAccount?>(null) }
    var screen by remember { mutableStateOf(Screen.LOGIN) }
    var selectedRecipient by remember { mutableStateOf<Recipient?>(null) }
    var loading by remember { mutableStateOf(true) }
    var banner by remember { mutableStateOf<String?>(null) }
    val credentialManager = remember { CredentialManagerService(activity) }
    val paymentCoordinator = remember { PaymentCoordinator(provider = null) }
    val bankLinkCoordinator = remember { BankLinkCoordinator(provider = null) }

    LaunchedEffect(Unit) {
        try {
            val email = withContext(Dispatchers.IO) { app.sessionStore.load() }
            currentUser = email?.let { app.database.userDao().findByEmail(it) }
            screen = if (currentUser != null) Screen.HOME else Screen.LOGIN
        } catch (exception: GeneralSecurityException) {
            banner = "The saved session could not be unlocked. Please sign in again."
        } catch (exception: IllegalArgumentException) {
            banner = "The saved session is invalid. Please sign in again."
        } catch (exception: android.database.SQLException) {
            banner = "The local account database could not be read."
        } finally {
            loading = false
        }
    }

    suspend fun signIn(user: UserAccount) {
        withContext(Dispatchers.IO) { app.sessionStore.save(user.email) }
        currentUser = user
        banner = null
        screen = Screen.HOME
    }

    Surface(color = MaterialTheme.colorScheme.background) {
        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Surface
        }
        if (currentUser == null) {
            when (screen) {
                Screen.REGISTER -> RegistrationScreen(
                    onBack = { screen = Screen.LOGIN },
                    onRegister = { name, email, password ->
                        scope.launch {
                            try {
                                val account = app.authRepository.register(name, email, password.toCharArray())
                                var credentialWarning: String? = null
                                try {
                                    credentialManager.savePassword(activity, account.email, password)
                                } catch (exception: androidx.credentials.exceptions.CreateCredentialException) {
                                    credentialWarning = "Account created. Credential Manager could not save this password; you can still sign in manually."
                                }
                                signIn(account)
                                banner = credentialWarning
                            } catch (exception: IllegalArgumentException) {
                                banner = exception.message
                            } catch (exception: IllegalStateException) {
                                banner = exception.message
                            } catch (exception: android.database.SQLException) {
                                banner = "Account storage is unavailable. Please try again."
                            } catch (exception: GeneralSecurityException) {
                                banner = "The secure sign-in session could not be created."
                            }
                        }
                    },
                    error = banner
                )
                else -> LoginScreen(
                    error = banner,
                    onRegister = { banner = null; screen = Screen.REGISTER },
                    onLogin = { email, password ->
                        scope.launch {
                            try {
                                val account = app.authRepository.authenticate(email, password.toCharArray())
                                if (account == null) banner = "Email or password is incorrect."
                                else signIn(account)
                            } catch (exception: android.database.SQLException) {
                                banner = "Account storage is unavailable. Please try again."
                            } catch (exception: GeneralSecurityException) {
                                banner = "The secure sign-in session could not be created."
                            } catch (exception: IllegalStateException) {
                                banner = "Sign-in failed: ${exception.message ?: "Please try again."}"
                            } catch (exception: IllegalArgumentException) {
                                banner = "Sign-in failed because the saved account data is invalid."
                            }
                        }
                    },
                    onSavedPassword = {
                        scope.launch {
                            try {
                                val credential = credentialManager.requestPassword(activity)
                                val account = app.authRepository.authenticate(
                                    credential.id,
                                    credential.password.toCharArray()
                                )
                                if (account == null) banner = "The saved credential did not match a MyPay account."
                                else signIn(account)
                            } catch (exception: androidx.credentials.exceptions.GetCredentialException) {
                                banner = "No saved MyPay credential was selected. You can sign in with your password."
                            } catch (exception: android.database.SQLException) {
                                banner = "Account storage is unavailable. Please try again."
                            } catch (exception: GeneralSecurityException) {
                                banner = "The secure sign-in session could not be created."
                            } catch (exception: IllegalStateException) {
                                banner = "Sign-in failed: ${exception.message ?: "Please try again."}"
                            } catch (exception: IllegalArgumentException) {
                                banner = "Sign-in failed: ${exception.message ?: "Please try again."}"
                            }
                        }
                    }
                )
            }
        } else {
            when (screen) {
                Screen.HOME -> DashboardScreen(
                    user = currentUser!!,
                    banner = banner,
                    onDismissBanner = { banner = null },
                    onShowQr = { screen = Screen.QR },
                    onScan = { screen = Screen.SCAN },
                    onPay = { screen = Screen.PAYMENT },
                    onHistory = { screen = Screen.HISTORY },
                    onProfile = { screen = Screen.PROFILE }
                )
                Screen.QR -> Page(title = "My payment QR", onBack = { screen = Screen.HOME }) {
                    PersonalQrScreen(currentUser!!)
                }
                Screen.SCAN -> ScanPage(
                    onBack = { screen = Screen.HOME },
                    onCode = { raw ->
                        scope.launch {
                            val recipientId = raw.removePrefix("mypay://recipient/").substringBefore('?')
                            val recipient = if (raw.startsWith("mypay://recipient/")) {
                                app.authRepository.findRecipient(recipientId)
                            } else null
                            if (recipient == null) {
                                banner = "This QR code is not a recognized MyPay recipient."
                                screen = Screen.HOME
                            } else {
                                selectedRecipient = recipient
                                screen = Screen.PAYMENT
                            }
                        }
                    }
                )
                Screen.PAYMENT -> Page(title = "Review payment", onBack = { screen = Screen.HOME }) {
                    PaymentReviewScreen(
                        recipient = selectedRecipient,
                        paymentCoordinator = paymentCoordinator,
                        onScan = { screen = Screen.SCAN }
                    )
                }
                Screen.HISTORY -> Page(title = "Transactions", onBack = { screen = Screen.HOME }) {
                    TransactionHistoryScreen(app.database.transactionDao(), currentUser!!.id)
                }
                Screen.PROFILE -> Page(title = "Profile & settings", onBack = { screen = Screen.HOME }) {
                    ProfileScreen(
                        user = currentUser!!,
                        banner = banner,
                        bankLinkingAvailable = bankLinkCoordinator.linkingAvailable,
                        onBiometric = {
                            activity.authenticateBiometrics { error ->
                                banner = error ?: "Device authentication successful."
                            }
                        },
                        onSignOut = {
                            scope.launch {
                                try {
                                    withContext(Dispatchers.IO) { app.sessionStore.clear() }
                                    currentUser = null
                                    banner = null
                                    screen = Screen.LOGIN
                                } catch (exception: IllegalStateException) {
                                    banner = exception.message
                                }
                            }
                        }
                    )
                }
                else -> DashboardScreen(
                    user = currentUser!!,
                    banner = null,
                    onDismissBanner = {},
                    onShowQr = { screen = Screen.QR },
                    onScan = { screen = Screen.SCAN },
                    onPay = { screen = Screen.PAYMENT },
                    onHistory = { screen = Screen.HISTORY },
                    onProfile = { screen = Screen.PROFILE }
                )
            }
        }
    }
}

@Composable
private fun LoginScreen(
    error: String?,
    onRegister: () -> Unit,
    onLogin: (String, String) -> Unit,
    onSavedPassword: () -> Unit
) {
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    AuthLayout(title = "Welcome back", subtitle = "Sign in to your MyPay account", error = error) {
        OutlinedTextField(email, { email = it }, label = { Text("Email address") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            password,
            { password = it },
            label = { Text("Password") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            visualTransformation = PasswordVisualTransformation()
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = { onLogin(email, password) },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            enabled = email.isNotBlank() && password.isNotEmpty()
        ) { Text("Sign in") }
        TextButton(onClick = onSavedPassword, modifier = Modifier.fillMaxWidth()) {
            Text("Use a saved password")
        }
        TextButton(onClick = onRegister, modifier = Modifier.fillMaxWidth()) {
            Text("New to MyPay? Create an account")
        }
    }
}

@Composable
private fun RegistrationScreen(
    onBack: () -> Unit,
    onRegister: (String, String, String) -> Unit,
    error: String?
) {
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    AuthLayout(title = "Create your account", subtitle = "Your MyPay identity, all in one place", error = error) {
        OutlinedTextField(name, { name = it }, label = { Text("Full name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(email, { email = it }, label = { Text("Email address") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            password,
            { password = it },
            label = { Text("Password (10+ characters)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            visualTransformation = PasswordVisualTransformation()
        )
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = { onRegister(name, email, password) },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            enabled = name.isNotBlank() && email.isNotBlank() && password.length >= 10
        ) { Text("Create account") }
        TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Already have an account? Sign in") }
        Text(
            "Password credentials are hashed locally for this sample app. Production authentication requires a trusted backend.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
        )
    }
}

@Composable
private fun AuthLayout(title: String, subtitle: String, error: String?, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 24.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.Center
    ) {
        BrandMark()
        Spacer(Modifier.height(32.dp))
        Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(subtitle, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
        Spacer(Modifier.height(24.dp))
        if (error != null) ErrorMessage(error)
        content()
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun DashboardScreen(
    user: UserAccount,
    banner: String?,
    onDismissBanner: () -> Unit,
    onShowQr: () -> Unit,
    onScan: () -> Unit,
    onPay: () -> Unit,
    onHistory: () -> Unit,
    onProfile: () -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { BrandMark(compact = true) },
                actions = {
                    IconButton(onClick = onProfile) {
                        Icon(Icons.Default.AccountCircle, contentDescription = "Profile")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text("Good day,", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                Text(user.displayName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
            if (banner != null) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFEAF4FF))) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(banner, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            TextButton(onClick = onDismissBanner) { Text("Dismiss") }
                        }
                    }
                }
            }
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Column(Modifier.padding(22.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Wallet, contentDescription = null, tint = Color.White.copy(alpha = 0.8f))
                            Spacer(Modifier.width(8.dp))
                            Text("Available balance", color = Color.White.copy(alpha = 0.8f))
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("₹ —", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = Color.White)
                        Spacer(Modifier.height(8.dp))
                        Text("Balance unavailable until a bank provider is connected.", color = Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                Text("Quick actions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ActionTile("Pay", Icons.Default.Send, onPay, Modifier.weight(1f))
                    ActionTile("Scan", Icons.Default.QrCodeScanner, onScan, Modifier.weight(1f))
                    ActionTile("My QR", Icons.Default.QrCode, onShowQr, Modifier.weight(1f))
                }
            }
            item {
                Card(onClick = onHistory, colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Recent activity", fontWeight = FontWeight.SemiBold)
                            Text("View your transaction history", style = MaterialTheme.typography.bodySmall)
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null)
                    }
                }
            }
            item {
                Text(
                    "Payments are disabled. No money will be sent from this app.",
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun ActionTile(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit, modifier: Modifier) {
    Card(
        onClick = onClick,
        modifier = modifier.height(98.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            Modifier.fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(25.dp))
            Spacer(Modifier.height(7.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun PersonalQrScreen(user: UserAccount) {
    val value = "mypay://recipient/${user.recipientId}"
    val bitmap = remember(value) {
        val matrix = QRCodeWriter().encode(value, BarcodeFormat.QR_CODE, 720, 720)
        android.graphics.Bitmap.createBitmap(720, 720, android.graphics.Bitmap.Config.ARGB_8888).also { image ->
            for (x in 0 until 720) for (y in 0 until 720) {
                image.setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
            }
        }
    }
    Column(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Your personal MyPay QR", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("Recipient lookup is local in this development build.", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f))
        Spacer(Modifier.height(20.dp))
        Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Image(bitmap.asImageBitmap(), contentDescription = "MyPay recipient QR code", modifier = Modifier.padding(18.dp).size(260.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text(user.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(user.email, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
        Spacer(Modifier.height(16.dp))
        Text("This is a MyPay identity QR, not a UPI payment QR.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f))
    }
}

@Composable
private fun ScanPage(onBack: () -> Unit, onCode: (String) -> Unit) {
    val context = LocalContext.current
    var permissionGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionGranted = granted
    }
    Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Scan a MyPay QR", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Text("Point your camera at a recipient's MyPay identity code.", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(18.dp))
        if (permissionGranted) {
            CameraQrPreview(onCode = onCode, modifier = Modifier.fillMaxWidth().weight(1f))
        } else {
            Spacer(Modifier.weight(1f))
            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(12.dp))
            Text("Camera access is needed to scan a QR code.")
            Spacer(Modifier.height(12.dp))
            Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) { Text("Allow camera") }
            Spacer(Modifier.weight(1f))
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
    }
}

@Composable
private fun CameraQrPreview(onCode: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scanner: BarcodeScanner = remember { BarcodeScanning.getClient() }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val codeHandled = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    val controller = remember(context) {
        LifecycleCameraController(context).apply {
            cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            setEnabledUseCases(CameraController.PREVIEW or CameraController.IMAGE_ANALYSIS)
            setImageAnalysisAnalyzer(
                executor,
                MlKitAnalyzer(
                    listOf(scanner),
                    CameraController.COORDINATE_SYSTEM_VIEW_REFERENCED,
                    ContextCompat.getMainExecutor(context)
                ) { result ->
                    result.getValue(scanner)?.firstOrNull { it.format == Barcode.FORMAT_QR_CODE }
                        ?.rawValue?.takeIf { codeHandled.compareAndSet(false, true) }?.let(onCode)
                }
            )
        }
    }
    AndroidView(
        factory = { viewContext ->
            PreviewView(viewContext).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                this.controller = controller
                controller.bindToLifecycle(lifecycleOwner)
            }
        },
        modifier = modifier,
        update = { it.controller = controller }
    )
    DisposableEffect(controller, scanner) {
        onDispose {
            controller.clearImageAnalysisAnalyzer()
            controller.unbind()
            scanner.close()
            executor.shutdown()
        }
    }
}

@Composable
private fun PaymentReviewScreen(
    recipient: Recipient?,
    paymentCoordinator: PaymentCoordinator,
    onScan: () -> Unit
) {
    var amount by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text("Recipient", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                Spacer(Modifier.height(5.dp))
                if (recipient == null) {
                    Text("No recipient selected", fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = onScan) { Text("Scan a recipient QR") }
                } else {
                    Text(recipient.displayName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(recipient.email, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        OutlinedTextField(
            value = amount,
            onValueChange = { amount = it.filter { character -> character.isDigit() || character == '.' }.take(10) },
            label = { Text("Amount (INR)") },
            leadingIcon = { Text("₹", modifier = Modifier.padding(start = 12.dp), fontSize = 18.sp) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
            enabled = recipient != null,
            singleLine = true
        )
        Spacer(Modifier.height(16.dp))
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF4E5))) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFF8A4B00))
                Spacer(Modifier.width(10.dp))
                Text(
                    if (paymentCoordinator.paymentsAvailable) {
                        "Payment activation requires a production integration and provider approval."
                    } else {
                        "Payments are disabled until MyPay completes onboarding with an authorized UPI provider."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = {},
            modifier = Modifier.fillMaxWidth().height(52.dp),
            enabled = false
        ) { Text("Confirm payment — unavailable") }
        Text(
            "Never enter a UPI PIN or OTP in MyPay. Any future payment authorization must happen in the authorized provider's flow.",
            modifier = Modifier.padding(top = 12.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
        )
    }
}

@Composable
private fun TransactionHistoryScreen(transactionDao: com.mypay.app.data.TransactionDao, userId: String) {
    var transactions by remember { mutableStateOf<List<PaymentTransaction>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(userId) {
        try {
            transactions = transactionDao.listForUser(userId)
        } catch (exception: android.database.SQLException) {
            error = "Transaction history could not be loaded. Please try again."
        }
    }
    if (error != null) {
        ErrorMessage(error!!)
    } else if (transactions == null) {
        Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    } else if (transactions!!.isEmpty()) {
        EmptyState(Icons.Default.History, "No transactions yet", "Transactions confirmed by an approved provider will appear here.")
    } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(transactions!!) { transaction ->
                Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(transaction.recipientName, fontWeight = FontWeight.SemiBold)
                            Text(transaction.status, style = MaterialTheme.typography.bodySmall)
                        }
                        Text("₹%.2f".format(transaction.amountPaise / 100.0), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileScreen(
    user: UserAccount,
    banner: String?,
    bankLinkingAvailable: Boolean,
    onBiometric: () -> Unit,
    onSignOut: () -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (banner != null) {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFEAF4FF))) {
                Text(banner, modifier = Modifier.fillMaxWidth().padding(12.dp), style = MaterialTheme.typography.bodySmall)
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AccountCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(user.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(user.email, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        SettingRow(Icons.Default.QrCode, "Personal recipient ID", user.recipientId.take(13) + "…")
        Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Smartphone, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Bank account", fontWeight = FontWeight.SemiBold)
                        Text(
                            if (bankLinkingAvailable) "Provider approved; app linking flow is not active."
                            else "Unavailable until authorized provider onboarding.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.64f)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {},
                    enabled = false,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Link bank account — unavailable") }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Device authentication", fontWeight = FontWeight.SemiBold)
                        Text("Verify with biometrics or device lock", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = onBiometric, modifier = Modifier.fillMaxWidth()) { Text("Authenticate on this device") }
            }
        }
        Text(
            "Your password is stored as a salted PBKDF2 hash on this device. Production deployments should use a backend for authentication and never treat local credentials as a financial identity.",
            modifier = Modifier.padding(horizontal = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.64f)
        )
        Spacer(Modifier.height(4.dp))
        OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) { Text("Sign out") }
    }
}

@Composable
private fun SettingRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, value: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.64f))
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun Page(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(title, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") }
                }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp)) {
            content()
        }
    }
}

@Composable
private fun EmptyState(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(42.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(12.dp))
        Text(title, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.64f))
    }
}

@Composable
private fun ErrorMessage(message: String) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEDEA))
    ) {
        Text(message, modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun BrandMark(compact: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(if (compact) 32.dp else 48.dp)
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text("M", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = if (compact) 19.sp else 28.sp)
        }
        Spacer(Modifier.width(10.dp))
        Text(
            "MyPay",
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.ExtraBold,
            fontSize = if (compact) 21.sp else 26.sp
        )
    }
}
