package com.rupeeorbit.app

import android.Manifest
import android.accounts.AccountManager
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.rupeeorbit.app.data.GoogleDriveApiClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rupeeorbit.app.model.Transaction
import com.rupeeorbit.app.model.TransactionType
import com.rupeeorbit.app.ui.RupeeOrbitViewModel
import com.rupeeorbit.app.ui.components.MainTab
import com.rupeeorbit.app.ui.components.RupeeOrbitBottomBar
import com.rupeeorbit.app.ui.screens.*
import com.rupeeorbit.app.ui.sheets.AddTransactionSheet
import com.rupeeorbit.app.ui.sheets.VoiceEntrySheet
import com.rupeeorbit.app.ui.theme.LocalOrbitTokens
import com.rupeeorbit.app.ui.theme.OrbitThemeStyle
import com.rupeeorbit.app.ui.theme.RupeeOrbitTheme
import com.rupeeorbit.app.voice.VoiceParsedTransaction
import com.rupeeorbit.app.voice.VoiceTransactionParser
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_LAUNCH_DRIVE_BACKUP = "com.rupeeorbit.app.LAUNCH_DRIVE_BACKUP"
    }

    private val pendingSharedImageUri = mutableStateOf<Uri?>(null)
    private val pendingLaunchDriveBackup = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        extractSharedImageUri(intent)?.let { pendingSharedImageUri.value = it }
        if (intent?.getBooleanExtra(EXTRA_LAUNCH_DRIVE_BACKUP, false) == true) {
            pendingLaunchDriveBackup.value = true
        }
        setContent {
            RupeeOrbitRoot(
                sharedImageUri = pendingSharedImageUri.value,
                onConsumeSharedImage = { pendingSharedImageUri.value = null },
                launchDriveBackupOnStart = pendingLaunchDriveBackup.value,
                onConsumeLaunchDriveBackup = { pendingLaunchDriveBackup.value = false }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractSharedImageUri(intent)?.let { pendingSharedImageUri.value = it }
        if (intent.getBooleanExtra(EXTRA_LAUNCH_DRIVE_BACKUP, false)) {
            pendingLaunchDriveBackup.value = true
        }
    }

    @Suppress("DEPRECATION")
    private fun extractSharedImageUri(intent: Intent?): Uri? {
        if (intent == null) return null
        val action = intent.action
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return null

        // Collect every candidate URI across EXTRA_STREAM (single/multiple), all ClipData items, and intent.data.
        // Many UPI apps (BHIM, Paytm, PhonePe, GPay) attach promotional text alongside the image URI,
        // placing text at ClipData[0] and the image URI at ClipData[1] or in EXTRA_STREAM with MIME "*/*".
        val candidates = mutableListOf<Uri>()
        if (action == Intent.ACTION_SEND) {
            val streamUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            if (streamUri != null) candidates.add(streamUri)
        } else {
            val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
            }
            if (list != null) candidates.addAll(list)
        }
        intent.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i)?.uri?.let { if (it !in candidates) candidates.add(it) }
            }
        }
        intent.data?.let { if (it !in candidates) candidates.add(it) }

        if (candidates.isEmpty()) return null

        // Pick the first candidate whose MIME type is image/* (or unknown/stream) rather than non-image files
        val chosen = candidates.firstOrNull { uri ->
            val mime = runCatching { contentResolver.getType(uri) }.getOrNull()
            mime == null || mime.startsWith("image/") || mime == "application/octet-stream"
        } ?: return null

        // Copy shared content URI into private cache immediately while the transient share grant is active!
        return cacheSharedImageCopy(chosen) ?: chosen
    }

    private fun cacheSharedImageCopy(uri: Uri): Uri? {
        if (uri.scheme == "file") return uri
        return runCatching {
            // Clean up any older cached share copies so cache never accumulates
            cacheDir.listFiles { f -> f.name.startsWith("shared_upi_") }?.forEach { it.delete() }
            val dest = java.io.File(cacheDir, "shared_upi_${System.currentTimeMillis()}.img")
            contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            if (dest.length() > 0L) Uri.fromFile(dest) else null
        }.onFailure { err ->
            android.util.Log.w("RupeeOrbitOCR", "Could not cache shared URI $uri: ${err.message}")
        }.getOrNull()
    }
}

@Composable
fun RupeeOrbitRoot(
    vm: RupeeOrbitViewModel = viewModel(),
    sharedImageUri: Uri? = null,
    onConsumeSharedImage: () -> Unit = {},
    launchDriveBackupOnStart: Boolean = false,
    onConsumeLaunchDriveBackup: () -> Unit = {}
) {
    val context = LocalContext.current
    val accounts by vm.accounts.collectAsState()
    val categories by vm.categories.collectAsState()
    val transactions by vm.transactions.collectAsState()
    val debts by vm.debts.collectAsState()
    val scheduled by vm.scheduled.collectAsState()
    val monthlyBudget by vm.monthlyBudget.collectAsState()
    val categoryBudgets by vm.categoryBudgets.collectAsState()
    val themeStyleName by vm.themeStyle.collectAsState()
    val googleEmail by vm.googleAccountEmail.collectAsState()
    val lastBackupTime by vm.lastBackupTime.collectAsState()
    val backupFileUri by vm.backupFileUri.collectAsState()
    val autoBackupEnabled by vm.autoBackupEnabled.collectAsState()
    val amountsHidden by vm.amountsHidden.collectAsState()
    val hasSeenOnboarding by vm.hasSeenOnboarding.collectAsState()
    val potentialDuplicates by vm.potentialDuplicates.collectAsState()
    val statusBanner by vm.statusBanner.collectAsState()
    val busyMessage by vm.busyMessage.collectAsState()
    val isDriveBackupBusy by vm.isDriveBackupBusy.collectAsState()
    val lastBackupError by vm.lastBackupError.collectAsState()
    val subscriptionState by vm.subscriptionState.collectAsState()
    val isAppLocked = subscriptionState.access.isAppLocked
    var hasNotificationAccess by remember {
        mutableStateOf(com.rupeeorbit.app.sms.BankNotificationListenerService.isNotificationAccessEnabled(context))
    }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                vm.refreshSubscription()
                hasNotificationAccess = com.rupeeorbit.app.sms.BankNotificationListenerService.isNotificationAccessEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val googleAccountPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val email = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME).orEmpty()
            if (email.isNotBlank()) vm.setGoogleAccountEmail(email)
        }
    }

    val triggerGoogleSignIn: () -> Unit = {
        runCatching {
            val intent = AccountManager.newChooseAccountIntent(
                null,
                null,
                arrayOf("com.google"),
                null,
                null,
                null,
                null
            )
            googleAccountPickerLauncher.launch(intent)
        }.onFailure {
            vm.showMessage("Add a Google account in Android Settings to connect Google Drive.")
        }
    }

    val currentTheme = remember(themeStyleName) {
        runCatching { OrbitThemeStyle.valueOf(themeStyleName) }.getOrDefault(OrbitThemeStyle.PURE_PEARL)
    }

    var selectedTab by remember { mutableStateOf(MainTab.HOME) }
    var moreSection by remember { mutableStateOf(MoreSection.MENU) }
    var analysisCustomStart by remember { mutableStateOf(false) }
    var showGuideManually by remember { mutableStateOf(false) }
    var showSpotlightTourManually by remember { mutableStateOf(false) }
    var showPaywallManually by remember { mutableStateOf(false) }
    val spotlightRegistry = remember { com.rupeeorbit.app.ui.components.SpotlightRegistry() }

    var showAddSheet by remember { mutableStateOf(false) }
    var showVoiceSheet by remember { mutableStateOf(false) }
    var editingTx by remember { mutableStateOf<Transaction?>(null) }
    var voicePrefill by remember { mutableStateOf<VoiceParsedTransaction?>(null) }
    var initialAddType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var initialToAccountId by remember { mutableStateOf<Long?>(null) }
    var initialAddTitle by remember { mutableStateOf("") }

    val handleSpokenPhrase: (String) -> Unit = { spoken ->
        val parsed = VoiceTransactionParser.parse(spoken, accounts, categories)
        editingTx = null
        voicePrefill = parsed
        initialAddType = parsed.type
        showVoiceSheet = false
        showAddSheet = true
        vm.showMessage("Parsed: \"$spoken\"")
    }

    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) handleSpokenPhrase(spoken)
        }
    }

    val startSpeechRecognizer: () -> Unit = {
        runCatching {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, "en-IN")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "e.g. Record 30 rupees for Food & Dining in Credit Card ICICI Coral")
            }
            voiceLauncher.launch(intent)
        }.onFailure {
            vm.showMessage("Speech recognition not available on this device.")
        }
    }

    val requireWriteAccess: (String, () -> Unit) -> Unit = { featureLabel, action ->
        if (isAppLocked) {
            vm.showMessage("Trial ended (Read-Only Mode). Subscribe to $featureLabel.")
            showPaywallManually = true
        } else {
            action()
        }
    }

    val launchVoiceEntry: () -> Unit = {
        requireWriteAccess("record voice transactions") {
            showVoiceSheet = true
        }
    }

    val handleScreenshotUri: (Uri) -> Unit = { uri ->
        requireWriteAccess("scan UPI screenshots") {
            vm.scanUpiScreenshot(uri) { parsed ->
                editingTx = null
                voicePrefill = parsed
                initialAddType = parsed.type
                initialToAccountId = parsed.toAccountId
                initialAddTitle = parsed.title
                showVoiceSheet = false
                showAddSheet = true
            }
        }
    }

    val screenshotPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri -> uri?.let { handleScreenshotUri(it) } }

    val triggerScreenshotScan: () -> Unit = {
        requireWriteAccess("scan UPI screenshots") {
            screenshotPickerLauncher.launch("image/*")
        }
    }

    // Automatically scan any payment screenshot shared from PhonePe, GPay, BHIM, Paytm, or Gallery (blocks with Paywall in Read-Only Mode!)
    LaunchedEffect(sharedImageUri, googleEmail, hasSeenOnboarding, isAppLocked) {
        if (sharedImageUri != null && googleEmail.isNotBlank() && hasSeenOnboarding) {
            val target = sharedImageUri
            onConsumeSharedImage()
            handleScreenshotUri(target)
        }
    }

    var hasSmsPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasSmsPermission = results[Manifest.permission.READ_SMS] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
        if (hasSmsPermission) {
            vm.scanSmsInbox()
        } else {
            vm.showMessage("SMS permission denied. You can still test SMS parser in More → SMS Auto-Read.")
        }
    }

    val requestSmsPermissions: () -> Unit = {
        val perms = mutableListOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    // CSV Export & Import launchers (Android SAF)
    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri -> uri?.let { vm.exportCsv(it) } }

    val importCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { vm.importCsv(it) } }

    // 1-Time Google Drive Link -> 100% SILENT future backups (ZERO OAuth, ZERO Upload button, ZERO local Downloads!)
    var showLinkDriveDialog by remember { mutableStateOf(false) }

    val linkDriveCreateLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri ->
                vm.backupToGoogleDrive(uri, persistPermission = true)
            }
        }
    }

    val linkDriveExistingLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri ->
                vm.backupToGoogleDrive(uri, persistPermission = true)
            }
        }
    }

    val restoreDriveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri -> vm.restoreFromGoogleDrive(uri) }
        }
    }

    val launchDriveCreateLink: () -> Unit = {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, GoogleDriveApiClient.BACKUP_FILE_NAME)
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
        }
        linkDriveCreateLauncher.launch(intent)
    }

    val launchDriveOpenLink: () -> Unit = {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "*/*"))
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
        }
        linkDriveExistingLauncher.launch(intent)
    }

    val launchSilentDriveBackup: () -> Unit = {
        val existingUri = backupFileUri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
        if (existingUri != null && GoogleDriveApiClient.isGoogleDriveDocumentUri(existingUri)) {
            // Already linked to personal Google Drive -> 100% SILENT overwrite, ZERO Upload screen!
            vm.backupToGoogleDrive(
                uri = existingUri,
                persistPermission = false,
                onNeedPicker = { showLinkDriveDialog = true }
            )
        } else {
            // First time only: guide user to link RupeeOrbit_Backup.json inside Google Drive once
            showLinkDriveDialog = true
        }
    }

    val openGoogleDriveRestorePicker: () -> Unit = {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "*/*"))
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
        }
        vm.showMessage("Open ☰ → Drive → ${GoogleDriveApiClient.BACKUP_FOLDER_NAME} → ${GoogleDriveApiClient.BACKUP_FILE_NAME}")
        restoreDriveLauncher.launch(intent)
    }

    val launchGoogleDriveAutoRestore: () -> Unit = {
        val autoUri = vm.findAutoRestoreDriveUri()
        if (autoUri != null) {
            // Automatically restore directly from linked RupeeOrbit_Backup.json in Google Drive (zero picker!)
            vm.restoreFromGoogleDrive(autoUri, onNeedPicker = openGoogleDriveRestorePicker)
        } else {
            openGoogleDriveRestorePicker()
        }
    }

    val triggerExportCsv = {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        exportCsvLauncher.launch("RupeeOrbit_Transactions_$stamp.csv")
    }
    val triggerImportCsv = { importCsvLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "*/*")) }
    val triggerDriveBackup = {
        if (googleEmail.isBlank()) {
            vm.showMessage("Please sign in with Google first to enable Google Drive backup")
            triggerGoogleSignIn()
        } else {
            launchSilentDriveBackup()
        }
    }
    val triggerDriveRestore = {
        if (googleEmail.isBlank()) {
            vm.showMessage("Please sign in with Google first to restore from Google Drive")
            triggerGoogleSignIn()
        } else {
            launchGoogleDriveAutoRestore()
        }
    }

    LaunchedEffect(launchDriveBackupOnStart, googleEmail, hasSeenOnboarding, isAppLocked) {
        if (launchDriveBackupOnStart && googleEmail.isNotBlank() && hasSeenOnboarding && !isAppLocked) {
            onConsumeLaunchDriveBackup()
            launchSilentDriveBackup()
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        statusBanner?.let {
            snackbarHostState.showSnackbar(it)
            vm.clearStatusBanner()
        }
    }
    LaunchedEffect(subscriptionState.statusMessage) {
        subscriptionState.statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            vm.clearSubscriptionStatus()
        }
    }

    RupeeOrbitTheme(style = currentTheme) {
        CompositionLocalProvider(
            com.rupeeorbit.app.ui.components.LocalAmountsHidden provides amountsHidden,
            com.rupeeorbit.app.ui.components.LocalSpotlightRegistry provides spotlightRegistry
        ) {
        if (googleEmail.isBlank()) {
            GoogleSignInGateScreen(
                snackbarHostState = snackbarHostState,
                monthlyPrice = subscriptionState.monthlyPrice,
                yearlyPrice = subscriptionState.yearlyPrice,
                onSignInWithGoogle = triggerGoogleSignIn
            )
            return@CompositionLocalProvider
        }
        // Paywall modal (post-trial is Read-Only Mode so users can dismiss back to Insights & Drive Restore!)
        if (showPaywallManually) {
            PaywallScreen(
                uiState = subscriptionState,
                googleEmail = googleEmail,
                isLocked = isAppLocked,
                snackbarHostState = snackbarHostState,
                onSubscribe = { plan ->
                    val act = context as? Activity
                    if (act != null) vm.launchSubscription(act, plan)
                },
                onRestorePurchases = { vm.restoreSubscriptionPurchases() },
                onSwitchGoogleAccount = triggerGoogleSignIn,
                onBack = { showPaywallManually = false }
            )
            return@CompositionLocalProvider
        }
        if (showGuideManually) {
            OnboardingGuideScreen(
                isFirstRun = false,
                onFinish = {
                    showGuideManually = false
                }
            )
            return@CompositionLocalProvider
        }
        val tokens = LocalOrbitTokens.current
        var lastBackPressAt by remember { mutableLongStateOf(0L) }

        // Root-level system Back navigation (inner screens like MoreScreen, AccountsScreen, HomeScreen,
        // OnboardingGuideScreen, and SpotlightTourOverlay register higher-priority BackHandlers that fire first!)
        BackHandler(enabled = true) {
            when {
                selectedTab == MainTab.ANALYSIS && analysisCustomStart -> {
                    analysisCustomStart = false
                    selectedTab = MainTab.MORE
                }
                selectedTab != MainTab.HOME -> {
                    selectedTab = MainTab.HOME
                }
                else -> {
                    val now = System.currentTimeMillis()
                    if (now - lastBackPressAt <= 2000L) {
                        (context as? Activity)?.finish()
                    } else {
                        lastBackPressAt = now
                        vm.showMessage("Press back again to exit RupeeOrbit")
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(tokens.bgBrush)
        ) {
            Scaffold(
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onBackground,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    RupeeOrbitBottomBar(
                        selectedTab = selectedTab,
                        onSelectTab = { next ->
                            selectedTab = next
                            if (next == MainTab.MORE) moreSection = MoreSection.MENU
                            if (next != MainTab.ANALYSIS) analysisCustomStart = false
                        },
                        onAddClick = {
                            requireWriteAccess("add transactions") {
                                editingTx = null
                                voicePrefill = null
                                initialAddType = TransactionType.EXPENSE
                                initialToAccountId = null
                                initialAddTitle = ""
                                showAddSheet = true
                            }
                        }
                    )
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding())
                ) {
                    if (isAppLocked) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = tokens.statusWarning.copy(alpha = if (tokens.isDark) 0.18f else 0.12f),
                            border = BorderStroke(1.dp, tokens.statusWarning.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Read-Only Mode • Trial Ended",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "View Insights & Restore Drive backups freely. Subscribe to add or sync.",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = { showPaywallManually = true },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = tokens.pillActiveBg,
                                        contentColor = tokens.pillActiveText
                                    ),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Text("Upgrade", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (selectedTab) {
                        MainTab.HOME -> HomeScreen(
                            accounts = accounts,
                            categories = categories,
                            transactions = transactions,
                            debts = debts,
                            monthlyBudget = monthlyBudget,
                            duplicateCount = potentialDuplicates.size,
                            amountsHidden = amountsHidden,
                            onToggleAmountsHidden = { vm.toggleAmountsHidden() },
                            onCycleTheme = {
                                val entries = OrbitThemeStyle.entries
                                val next = entries[(entries.indexOf(currentTheme) + 1) % entries.size]
                                vm.setThemeStyle(next.name)
                                vm.showMessage("Theme: ${next.label}")
                            },
                            onVoiceAddClick = launchVoiceEntry,
                            onScanSmsClick = {
                                requireWriteAccess("sync bank SMS & RCS") {
                                    if (hasSmsPermission) vm.scanSmsInbox() else requestSmsPermissions()
                                }
                            },
                            onScanScreenshotClick = triggerScreenshotScan,
                            onOpenAccounts = { selectedTab = MainTab.ACCOUNTS },
                            onOpenAnalysis = { analysisCustomStart = false; selectedTab = MainTab.ANALYSIS },
                            onOpenDuplicatesInMore = { selectedTab = MainTab.MORE; moreSection = MoreSection.DUPLICATES },
                            onOpenDebtsInMore = { selectedTab = MainTab.MORE; moreSection = MoreSection.DEBTS },
                            onOpenScheduledInMore = { selectedTab = MainTab.MORE; moreSection = MoreSection.SCHEDULED },
                            onEditTransaction = { tx ->
                                requireWriteAccess("edit transactions") {
                                    editingTx = tx
                                    showAddSheet = true
                                }
                            }
                        )

                        MainTab.ANALYSIS -> AnalysisScreen(
                            accounts = accounts,
                            categories = categories,
                            transactions = transactions,
                            categoryBudgets = categoryBudgets,
                            initialCustomMode = analysisCustomStart,
                            amountsHidden = amountsHidden,
                            onToggleAmountsHidden = { vm.toggleAmountsHidden() },
                            onExportCsvClick = triggerExportCsv,
                            onEditTransaction = { tx ->
                                requireWriteAccess("edit transactions") {
                                    editingTx = tx
                                    showAddSheet = true
                                }
                            }
                        )

                        MainTab.ACCOUNTS -> AccountsScreen(
                            accounts = accounts,
                            categories = categories,
                            transactions = transactions,
                            amountsHidden = amountsHidden,
                            onToggleAmountsHidden = { vm.toggleAmountsHidden() },
                            onSaveAccount = { acc -> requireWriteAccess("add or edit accounts") { vm.saveAccount(acc) } },
                            onDeleteAccount = { accId -> requireWriteAccess("delete accounts") { vm.deleteAccount(accId) } },
                            onEditTransaction = { tx ->
                                requireWriteAccess("edit transactions") {
                                    editingTx = tx
                                    showAddSheet = true
                                }
                            },
                            onTransferClick = {
                                requireWriteAccess("record transfers") {
                                    editingTx = null
                                    voicePrefill = null
                                    initialAddType = TransactionType.TRANSFER
                                    initialToAccountId = null
                                    initialAddTitle = ""
                                    showAddSheet = true
                                }
                            },
                            onPayLoanEmiClick = { targetAcc ->
                                requireWriteAccess("record EMI or bill payments") {
                                    editingTx = null
                                    voicePrefill = null
                                    initialAddType = TransactionType.TRANSFER
                                    initialToAccountId = targetAcc.id
                                    initialAddTitle = if (targetAcc.type == com.rupeeorbit.app.model.AccountType.LOAN) "${targetAcc.name} EMI" else "${targetAcc.name} Bill Payment"
                                    showAddSheet = true
                                }
                            }
                        )

                        MainTab.MORE -> MoreScreen(
                            section = moreSection,
                            onSelectSection = { moreSection = it },
                            accounts = accounts,
                            categories = categories,
                            transactions = transactions,
                            debts = debts,
                            scheduled = scheduled,
                            potentialDuplicates = potentialDuplicates,
                            monthlyBudget = monthlyBudget,
                            categoryBudgets = categoryBudgets,
                            currentTheme = currentTheme,
                            googleEmail = googleEmail,
                            lastBackupTime = lastBackupTime,
                            isDriveBackupLinked = backupFileUri.isNotBlank(),
                            isDriveBackupBusy = isDriveBackupBusy,
                            lastBackupError = lastBackupError,
                            autoBackupEnabled = autoBackupEnabled,
                            onToggleAutoBackup = { vm.setAutoBackupEnabled(it) },
                            hasSmsPermission = hasSmsPermission,
                            hasNotificationAccess = hasNotificationAccess,
                            onOpenNotificationAccess = {
                                requireWriteAccess("enable RCS auto-sync") {
                                    com.rupeeorbit.app.sms.BankNotificationListenerService.openNotificationAccessSettings(context)
                                }
                            },
                            onSignInGoogle = triggerGoogleSignIn,
                            onSignOutGoogle = { vm.setGoogleAccountEmail("") },
                            onSelectTheme = { vm.setThemeStyle(it.name); vm.showMessage("Theme: ${it.label}") },
                            onUpdateBudget = { limit -> requireWriteAccess("update budgets") { vm.setMonthlyBudget(limit) } },
                            onUpdateCategoryBudget = { cat, limit -> requireWriteAccess("update category budgets") { vm.setCategoryBudget(cat, limit) } },
                            onEditTransaction = { tx ->
                                requireWriteAccess("edit transactions") {
                                    editingTx = tx
                                    showAddSheet = true
                                }
                            },
                            onMergeDuplicate = { cand -> requireWriteAccess("merge duplicates") { vm.mergeDuplicate(cand) } },
                            onDismissDuplicate = { cand -> requireWriteAccess("manage duplicates") { vm.dismissDuplicate(cand) } },
                            onClearAllTransactions = { resetBal -> requireWriteAccess("modify transactions") { vm.clearAllTransactions(resetBal) } },
                            onSaveCategory = { cat -> requireWriteAccess("manage categories") { vm.saveCategory(cat) } },
                            onSetDefaultCategory = { cat -> requireWriteAccess("manage categories") { vm.setDefaultCategory(cat) } },
                            onDeleteCategory = { cat -> requireWriteAccess("manage categories") { vm.deleteCategory(cat) } },
                            onSaveDebt = { d -> requireWriteAccess("record debts") { vm.saveDebt(d) } },
                            onSettleDebt = { d -> requireWriteAccess("settle debts") { vm.settleDebt(d) } },
                            onDeleteDebt = { d -> requireWriteAccess("delete debts") { vm.deleteDebt(d) } },
                            onSaveScheduled = { s -> requireWriteAccess("manage scheduled payments") { vm.saveScheduled(s) } },
                            onDeleteScheduled = { s -> requireWriteAccess("manage scheduled payments") { vm.deleteScheduled(s) } },
                            onRunScheduledNow = { s -> requireWriteAccess("record scheduled transactions") { vm.runScheduledNow(s) } },
                            onProcessDueScheduled = { requireWriteAccess("record scheduled transactions") { vm.processDueScheduled() } },
                            onRequestSmsPermission = { requireWriteAccess("enable SMS auto-read") { requestSmsPermissions() } },
                            onScanSmsInbox = {
                                requireWriteAccess("sync bank SMS & RCS") {
                                    if (hasSmsPermission) vm.scanSmsInbox() else requestSmsPermissions()
                                }
                            },
                            onSimulateBankSms = { sender, body ->
                                requireWriteAccess("sync bank SMS & RCS") {
                                    vm.simulateBankSms(sender, body)
                                }
                            },
                            onExportCsv = triggerExportCsv,
                            onImportCsv = { requireWriteAccess("import CSV transactions") { triggerImportCsv() } },
                            onScanScreenshot = triggerScreenshotScan,
                            onBackupGoogleDrive = triggerDriveBackup,
                            onRestoreGoogleDrive = triggerDriveRestore,
                            onOpenSpotlightTour = {
                                moreSection = MoreSection.MENU
                                selectedTab = MainTab.HOME
                                showSpotlightTourManually = true
                            },
                            onOpenFeatureGuide = { showGuideManually = true },
                            onOpenSubscription = { showPaywallManually = true },
                            subscriptionAccess = subscriptionState.access,
                            onOpenCustomAnalysis = {
                                analysisCustomStart = true
                                selectedTab = MainTab.ANALYSIS
                            }
                        )
                    }
                    }
                }
            }

            if (showVoiceSheet) {
                VoiceEntrySheet(
                    onDismiss = { showVoiceSheet = false },
                    onStartListening = {
                        showVoiceSheet = false
                        startSpeechRecognizer()
                    },
                    onTrySamplePhrase = { sample ->
                        handleSpokenPhrase(sample)
                    }
                )
            }

            if (showAddSheet) {
                AddTransactionSheet(
                    accounts = accounts,
                    categories = categories,
                    existing = editingTx,
                    voicePrefill = voicePrefill,
                    initialType = initialAddType,
                    initialToAccountId = initialToAccountId,
                    initialTitle = initialAddTitle,
                    lookupMerchantCategory = { merchantTitle, type -> vm.lookupLearnedCategory(merchantTitle, type) },
                    onVoiceRecordClick = {
                        showAddSheet = false
                        showVoiceSheet = true
                    },
                    onScanScreenshotClick = {
                        showAddSheet = false
                        triggerScreenshotScan()
                    },
                    onDismiss = { showAddSheet = false; editingTx = null; voicePrefill = null; initialToAccountId = null; initialAddTitle = "" },
                    onSave = { tx ->
                        val old = editingTx
                        if (old != null) vm.updateTransaction(old, tx) else vm.addTransaction(tx)
                        showAddSheet = false
                        editingTx = null
                        voicePrefill = null
                        initialToAccountId = null
                        initialAddTitle = ""
                    },
                    onDelete = { tx ->
                        vm.deleteTransaction(tx)
                        showAddSheet = false
                        editingTx = null
                        voicePrefill = null
                        initialToAccountId = null
                        initialAddTitle = ""
                    }
                )
            }

            if (showLinkDriveDialog) {
                AlertDialog(
                    onDismissRequest = { showLinkDriveDialog = false },
                    title = {
                        Text(
                            text = "Link Google Drive Once",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Link ${GoogleDriveApiClient.BACKUP_FILE_NAME} inside your Google Drive once — no OAuth needed! After linking once, every future BACKUP NOW and 8:00 AM daily backup syncs silently with zero Upload button.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, LocalOrbitTokens.current.cardBorder)
                            ) {
                                Text(
                                    text = "In the next screen:\n" +
                                        "1. Tap ☰ (top-left menu)\n" +
                                        "2. Choose Drive ($googleEmail)\n" +
                                        "3. Open My Drive → ${GoogleDriveApiClient.BACKUP_FOLDER_NAME}\n" +
                                        "4. Tap Save (or tap your existing RupeeOrbit_Backup.json)\n\n" +
                                        "Note: Local Downloads is strictly blocked.",
                                    style = MaterialTheme.typography.bodySmall,
                                    lineHeight = 19.sp,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                showLinkDriveDialog = false
                                launchDriveOpenLink()
                            }
                        ) { Text("Link Existing File") }
                    },
                    dismissButton = {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            OutlinedButton(
                                onClick = {
                                    showLinkDriveDialog = false
                                    launchDriveCreateLink()
                                }
                            ) { Text("Create New in Drive") }
                            TextButton(onClick = { showLinkDriveDialog = false }) { Text("Cancel") }
                        }
                    }
                )
            }

            if (!hasSeenOnboarding || showSpotlightTourManually) {
                com.rupeeorbit.app.ui.components.SpotlightTourOverlay(
                    onSwitchTab = { tab ->
                        selectedTab = tab
                        if (tab == MainTab.MORE) moreSection = MoreSection.MENU
                        if (tab != MainTab.ANALYSIS) analysisCustomStart = false
                    },
                    onFinish = {
                        if (!hasSeenOnboarding) vm.markOnboardingSeen()
                        showSpotlightTourManually = false
                    }
                )
            }

            if (busyMessage != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.24f)),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 10.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp,
                                color = LocalOrbitTokens.current.accentColor
                            )
                            Text(
                                text = busyMessage.orEmpty(),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
        }
    }
}
