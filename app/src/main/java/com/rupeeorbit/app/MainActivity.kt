package com.rupeeorbit.app

import android.Manifest
import android.accounts.AccountManager
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.gms.auth.api.identity.Identity
import com.rupeeorbit.app.data.GoogleDriveApiClient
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
    private val pendingSharedImageUri = mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        extractSharedImageUri(intent)?.let { pendingSharedImageUri.value = it }
        setContent {
            RupeeOrbitRoot(
                sharedImageUri = pendingSharedImageUri.value,
                onConsumeSharedImage = { pendingSharedImageUri.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractSharedImageUri(intent)?.let { pendingSharedImageUri.value = it }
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
    onConsumeSharedImage: () -> Unit = {}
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

    val launchVoiceEntry: () -> Unit = {
        showVoiceSheet = true
    }

    val handleScreenshotUri: (Uri) -> Unit = { uri ->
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

    val screenshotPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri -> uri?.let { handleScreenshotUri(it) } }

    val triggerScreenshotScan: () -> Unit = {
        screenshotPickerLauncher.launch("image/*")
    }

    // Automatically scan any payment screenshot shared from PhonePe, GPay, BHIM, Paytm, or Gallery!
    LaunchedEffect(sharedImageUri, googleEmail, hasSeenOnboarding) {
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

    // Google Drive JSON Backup & Restore (Primary: Direct Drive REST API v3 -> My Drive / RupeeOrbit_backup / RupeeOrbit_Backup.json; Fallback: Drive-hinted SAF picker)
    var pendingDriveAction by remember { mutableStateOf<String?>(null) }
    var driveAuthLaunchAt by remember { mutableLongStateOf(0L) }

    val backupDriveSafLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri -> vm.backupToGoogleDrive(uri, persistPermission = true) }
        }
    }

    val restoreDriveSafLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri -> vm.restoreFromGoogleDrive(uri) }
        }
    }

    val launchDriveSafCreate: () -> Unit = {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, GoogleDriveApiClient.BACKUP_FILE_NAME)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                // Pre-hint Android's file picker toward Google Drive instead of local Downloads!
                putExtra(DocumentsContract.EXTRA_INITIAL_URI, Uri.parse("content://com.google.android.apps.docs.storage/root"))
            }
        }
        backupDriveSafLauncher.launch(intent)
    }

    val launchDriveSafOpen: () -> Unit = {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "*/*"))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                putExtra(DocumentsContract.EXTRA_INITIAL_URI, Uri.parse("content://com.google.android.apps.docs.storage/root"))
            }
        }
        restoreDriveSafLauncher.launch(intent)
    }

    val fallbackToDriveSaf: (String) -> Unit = { action ->
        if (action == "RESTORE") {
            vm.showMessage("Pick your backup from Google Drive (☰ → Drive → RupeeOrbit_backup)")
            launchDriveSafOpen()
        } else {
            val existingUri = backupFileUri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
            if (existingUri != null && existingUri.authority?.contains("docs.storage") == true) {
                vm.backupToGoogleDrive(
                    uri = existingUri,
                    persistPermission = false,
                    onNeedPicker = launchDriveSafCreate
                )
            } else {
                vm.showMessage("Direct Drive API awaits GCP OAuth client — open ☰ → Google Drive to save RupeeOrbit_Backup.json")
                launchDriveSafCreate()
            }
        }
    }

    val driveAuthLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val action = pendingDriveAction ?: "BACKUP"
        val elapsedMs = System.currentTimeMillis() - driveAuthLaunchAt
        pendingDriveAction = null
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            runCatching {
                val authResult = Identity.getAuthorizationClient(context)
                    .getAuthorizationResultFromIntent(result.data)
                val token = authResult.accessToken
                if (!token.isNullOrBlank()) {
                    if (action == "RESTORE") {
                        vm.restoreFromGoogleDriveApi(token, onNotFoundFallback = launchDriveSafOpen)
                    } else {
                        vm.backupToGoogleDriveApi(token)
                    }
                } else {
                    fallbackToDriveSaf(action)
                }
            }.onFailure {
                android.util.Log.w("RupeeOrbitDrive", "Drive auth resolution failed: ${it.message}")
                fallbackToDriveSaf(action)
            }
        } else if (elapsedMs < 2000L) {
            // Play Services auto-rejected immediately (GCP Android OAuth client not registered yet for this SHA-1) -> seamless Drive picker fallback!
            android.util.Log.w("RupeeOrbitDrive", "Play Services AuthorizationActivity closed in ${elapsedMs}ms — falling back to Drive SAF")
            fallbackToDriveSaf(action)
        } else {
            vm.showMessage("Google Drive authorization cancelled.")
        }
    }

    val authorizeAndRunDrive: (String) -> Unit = { action ->
        val req = GoogleDriveApiClient.buildAuthorizationRequest(googleEmail)
        Identity.getAuthorizationClient(context).authorize(req)
            .addOnSuccessListener { authResult ->
                if (authResult.hasResolution()) {
                    val pi = authResult.pendingIntent
                    if (pi != null) {
                        pendingDriveAction = action
                        driveAuthLaunchAt = System.currentTimeMillis()
                        driveAuthLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                    } else {
                        fallbackToDriveSaf(action)
                    }
                } else {
                    val token = authResult.accessToken
                    if (!token.isNullOrBlank()) {
                        if (action == "RESTORE") {
                            vm.restoreFromGoogleDriveApi(token, onNotFoundFallback = launchDriveSafOpen)
                        } else {
                            vm.backupToGoogleDriveApi(token)
                        }
                    } else {
                        fallbackToDriveSaf(action)
                    }
                }
            }
            .addOnFailureListener { err ->
                android.util.Log.w("RupeeOrbitDrive", "Drive authorize failed: ${err.message}")
                fallbackToDriveSaf(action)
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
            authorizeAndRunDrive("BACKUP")
        }
    }
    val triggerDriveRestore = {
        if (googleEmail.isBlank()) {
            vm.showMessage("Please sign in with Google first to restore from Google Drive")
            triggerGoogleSignIn()
        } else {
            authorizeAndRunDrive("RESTORE")
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        statusBanner?.let {
            snackbarHostState.showSnackbar(it)
            vm.clearStatusBanner()
        }
    }

    RupeeOrbitTheme(style = currentTheme) {
        CompositionLocalProvider(com.rupeeorbit.app.ui.components.LocalAmountsHidden provides amountsHidden) {
        if (googleEmail.isBlank()) {
            GoogleSignInGateScreen(
                snackbarHostState = snackbarHostState,
                onSignInWithGoogle = triggerGoogleSignIn
            )
            return@CompositionLocalProvider
        }
        if (!hasSeenOnboarding || showGuideManually) {
            OnboardingGuideScreen(
                isFirstRun = !hasSeenOnboarding,
                onFinish = {
                    if (!hasSeenOnboarding) vm.markOnboardingSeen()
                    showGuideManually = false
                }
            )
            return@CompositionLocalProvider
        }
        val tokens = LocalOrbitTokens.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(tokens.bgBrush)
        ) {
            Scaffold(
                containerColor = Color.Transparent,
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
                            editingTx = null
                            voicePrefill = null
                            initialAddType = TransactionType.EXPENSE
                            initialToAccountId = null
                            initialAddTitle = ""
                            showAddSheet = true
                        }
                    )
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding())
                ) {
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
                                if (hasSmsPermission) vm.scanSmsInbox() else requestSmsPermissions()
                            },
                            onOpenAccounts = { selectedTab = MainTab.ACCOUNTS },
                            onOpenAnalysis = { analysisCustomStart = false; selectedTab = MainTab.ANALYSIS },
                            onOpenDuplicatesInMore = { selectedTab = MainTab.MORE; moreSection = MoreSection.DUPLICATES },
                            onOpenDebtsInMore = { selectedTab = MainTab.MORE; moreSection = MoreSection.DEBTS },
                            onOpenScheduledInMore = { selectedTab = MainTab.MORE; moreSection = MoreSection.SCHEDULED },
                            onEditTransaction = { tx -> editingTx = tx; showAddSheet = true }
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
                            onEditTransaction = { tx -> editingTx = tx; showAddSheet = true }
                        )

                        MainTab.ACCOUNTS -> AccountsScreen(
                            accounts = accounts,
                            categories = categories,
                            transactions = transactions,
                            amountsHidden = amountsHidden,
                            onToggleAmountsHidden = { vm.toggleAmountsHidden() },
                            onSaveAccount = { vm.saveAccount(it) },
                            onDeleteAccount = { vm.deleteAccount(it) },
                            onEditTransaction = { tx -> editingTx = tx; showAddSheet = true },
                            onTransferClick = {
                                editingTx = null
                                voicePrefill = null
                                initialAddType = TransactionType.TRANSFER
                                initialToAccountId = null
                                initialAddTitle = ""
                                showAddSheet = true
                            },
                            onPayLoanEmiClick = { targetAcc ->
                                editingTx = null
                                voicePrefill = null
                                initialAddType = TransactionType.TRANSFER
                                initialToAccountId = targetAcc.id
                                initialAddTitle = if (targetAcc.type == com.rupeeorbit.app.model.AccountType.LOAN) "${targetAcc.name} EMI" else "${targetAcc.name} Bill Payment"
                                showAddSheet = true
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
                            autoBackupEnabled = autoBackupEnabled,
                            onToggleAutoBackup = { vm.setAutoBackupEnabled(it) },
                            hasSmsPermission = hasSmsPermission,
                            onSignInGoogle = triggerGoogleSignIn,
                            onSignOutGoogle = { vm.setGoogleAccountEmail("") },
                            onSelectTheme = { vm.setThemeStyle(it.name); vm.showMessage("Theme: ${it.label}") },
                            onUpdateBudget = { vm.setMonthlyBudget(it) },
                            onUpdateCategoryBudget = { cat, limit -> vm.setCategoryBudget(cat, limit) },
                            onEditTransaction = { tx -> editingTx = tx; showAddSheet = true },
                            onMergeDuplicate = { vm.mergeDuplicate(it) },
                            onDismissDuplicate = { vm.dismissDuplicate(it) },
                            onClearAllTransactions = { resetBal -> vm.clearAllTransactions(resetBal) },
                            onSaveCategory = { vm.saveCategory(it) },
                            onSetDefaultCategory = { vm.setDefaultCategory(it) },
                            onDeleteCategory = { vm.deleteCategory(it) },
                            onSaveDebt = { vm.saveDebt(it) },
                            onSettleDebt = { vm.settleDebt(it) },
                            onDeleteDebt = { vm.deleteDebt(it) },
                            onSaveScheduled = { vm.saveScheduled(it) },
                            onDeleteScheduled = { vm.deleteScheduled(it) },
                            onRunScheduledNow = { vm.runScheduledNow(it) },
                            onProcessDueScheduled = { vm.processDueScheduled() },
                            onRequestSmsPermission = requestSmsPermissions,
                            onScanSmsInbox = {
                                if (hasSmsPermission) vm.scanSmsInbox() else requestSmsPermissions()
                            },
                            onSimulateBankSms = { sender, body -> vm.simulateBankSms(sender, body) },
                            onExportCsv = triggerExportCsv,
                            onImportCsv = triggerImportCsv,
                            onScanScreenshot = triggerScreenshotScan,
                            onBackupGoogleDrive = triggerDriveBackup,
                            onRestoreGoogleDrive = triggerDriveRestore,
                            onOpenFeatureGuide = { showGuideManually = true },
                            onOpenCustomAnalysis = {
                                analysisCustomStart = true
                                selectedTab = MainTab.ANALYSIS
                            }
                        )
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
