package com.rupeeorbit.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.MergeType
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rupeeorbit.app.billing.SubscriptionAccessState
import com.rupeeorbit.app.data.DuplicateCandidate
import com.rupeeorbit.app.data.GoogleDriveApiClient
import com.rupeeorbit.app.model.*
import com.rupeeorbit.app.ui.BackupSyncStatus
import com.rupeeorbit.app.ui.components.*
import com.rupeeorbit.app.ui.theme.LocalOrbitTokens
import com.rupeeorbit.app.ui.theme.OrbitThemeStyle
import com.rupeeorbit.app.util.Formatters
import java.util.Calendar

enum class MoreSection {
    MENU,
    TRANSACTIONS,
    SCHEDULED,
    BUDGETS,
    CATEGORIES,
    SMS_CENTER,
    DEBTS,
    DUPLICATES,
    DAY_VIEW,
    CALENDAR_VIEW,
    SETTINGS
}

@Composable
fun MoreScreen(
    section: MoreSection,
    onSelectSection: (MoreSection) -> Unit,
    accounts: List<Account>,
    categories: List<Category>,
    transactions: List<Transaction>,
    debts: List<Debt>,
    scheduled: List<ScheduledTransaction>,
    potentialDuplicates: List<DuplicateCandidate>,
    monthlyBudget: Double,
    categoryBudgets: Map<Long, Double>,
    currentTheme: OrbitThemeStyle,
    googleEmail: String,
    lastBackupTime: String,
    isDriveBackupLinked: Boolean,
    isDriveBackupBusy: Boolean = false,
    lastBackupError: String? = null,
    autoBackupEnabled: Boolean,
    onToggleAutoBackup: (Boolean) -> Unit,
    hasSmsPermission: Boolean,
    hasNotificationAccess: Boolean = false,
    onOpenNotificationAccess: () -> Unit = {},
    onSignInGoogle: () -> Unit,
    onSignOutGoogle: () -> Unit,
    onSelectTheme: (OrbitThemeStyle) -> Unit,
    onUpdateBudget: (Double) -> Unit,
    onUpdateCategoryBudget: (Category, Double) -> Unit,
    onEditTransaction: (Transaction) -> Unit,
    onMergeDuplicate: (DuplicateCandidate) -> Unit,
    onDismissDuplicate: (DuplicateCandidate) -> Unit,
    onClearAllTransactions: (Boolean) -> Unit,
    onSaveCategory: (Category) -> Unit,
    onSetDefaultCategory: (Category) -> Unit,
    onDeleteCategory: (Category) -> Unit,
    onSaveDebt: (Debt) -> Unit,
    onSettleDebt: (Debt) -> Unit,
    onDeleteDebt: (Debt) -> Unit,
    onSaveScheduled: (ScheduledTransaction) -> Unit,
    onDeleteScheduled: (ScheduledTransaction) -> Unit,
    onRunScheduledNow: (ScheduledTransaction) -> Unit,
    onProcessDueScheduled: () -> Unit,
    onRequestSmsPermission: () -> Unit,
    onScanSmsInbox: () -> Unit,
    onSimulateBankSms: (String, String) -> Unit,
    onExportCsv: () -> Unit,
    onImportCsv: () -> Unit,
    onScanScreenshot: () -> Unit = {},
    onBackupGoogleDrive: () -> Unit,
    onRestoreGoogleDrive: () -> Unit,
    onOpenSpotlightTour: () -> Unit = {},
    onOpenFeatureGuide: () -> Unit = {},
    onOpenSubscription: () -> Unit = {},
    subscriptionAccess: SubscriptionAccessState = SubscriptionAccessState.TrialActive(7, 168),
    onOpenCustomAnalysis: () -> Unit
) {
    BackHandler(enabled = section != MoreSection.MENU) {
        onSelectSection(MoreSection.MENU)
    }

    when (section) {
        MoreSection.MENU -> MoreMenuScreen(
            currentTheme = currentTheme,
            googleEmail = googleEmail,
            lastBackupTime = lastBackupTime,
            isDriveBackupLinked = isDriveBackupLinked,
            isDriveBackupBusy = isDriveBackupBusy,
            lastBackupError = lastBackupError,
            autoBackupEnabled = autoBackupEnabled,
            onToggleAutoBackup = onToggleAutoBackup,
            hasSmsPermission = hasSmsPermission,
            transactionsCount = transactions.size,
            categoriesCount = categories.size,
            debtsCount = debts.count { !it.isSettled },
            scheduledCount = scheduled.count { it.isActive },
            duplicatesCount = potentialDuplicates.size,
            onSelectSection = onSelectSection,
            onSignInGoogle = onSignInGoogle,
            onSignOutGoogle = onSignOutGoogle,
            onBackupGoogleDrive = onBackupGoogleDrive,
            onRestoreGoogleDrive = onRestoreGoogleDrive,
            onExportCsv = onExportCsv,
            onImportCsv = onImportCsv,
            onScanScreenshot = onScanScreenshot,
            onClearAllTransactions = onClearAllTransactions,
            onOpenSpotlightTour = onOpenSpotlightTour,
            onOpenFeatureGuide = onOpenFeatureGuide,
            onOpenSubscription = onOpenSubscription,
            subscriptionAccess = subscriptionAccess,
            onOpenCustomAnalysis = onOpenCustomAnalysis
        )
        MoreSection.CALENDAR_VIEW -> CalendarAndDayViewScreen(
            accounts = accounts,
            categories = categories,
            transactions = transactions,
            onBack = { onSelectSection(MoreSection.MENU) },
            onEditTransaction = onEditTransaction
        )
        MoreSection.DAY_VIEW -> DayViewOnlyScreen(
            accounts = accounts,
            categories = categories,
            transactions = transactions,
            onBack = { onSelectSection(MoreSection.MENU) },
            onEditTransaction = onEditTransaction
        )
        MoreSection.TRANSACTIONS -> AllTransactionsScreen(
            accounts = accounts,
            categories = categories,
            transactions = transactions,
            onBack = { onSelectSection(MoreSection.MENU) },
            onEditTransaction = onEditTransaction
        )
        MoreSection.BUDGETS -> BudgetsScreen(
            categories = categories,
            transactions = transactions,
            monthlyBudget = monthlyBudget,
            categoryBudgets = categoryBudgets,
            onUpdateBudget = onUpdateBudget,
            onUpdateCategoryBudget = onUpdateCategoryBudget,
            onBack = { onSelectSection(MoreSection.MENU) }
        )
        MoreSection.SETTINGS -> SettingsAndBackupScreen(
            currentTheme = currentTheme,
            monthlyBudget = monthlyBudget,
            onSelectTheme = onSelectTheme,
            onUpdateBudget = onUpdateBudget,
            onExportCsv = onExportCsv,
            onImportCsv = onImportCsv,
            onBackupGoogleDrive = onBackupGoogleDrive,
            onRestoreGoogleDrive = onRestoreGoogleDrive,
            onClearAllTransactions = onClearAllTransactions,
            onBack = { onSelectSection(MoreSection.MENU) }
        )
        MoreSection.DUPLICATES -> DuplicatesMergeScreen(
            candidates = potentialDuplicates,
            accounts = accounts,
            categories = categories,
            onConfirmMerge = onMergeDuplicate,
            onKeepBoth = onDismissDuplicate,
            onBack = { onSelectSection(MoreSection.MENU) }
        )
        MoreSection.CATEGORIES -> CategoriesManagerScreen(
            categories = categories,
            onSave = onSaveCategory,
            onSetDefault = onSetDefaultCategory,
            onDelete = onDeleteCategory,
            onBack = { onSelectSection(MoreSection.MENU) }
        )
        MoreSection.DEBTS -> DebtsManagerScreen(
            debts = debts,
            accounts = accounts,
            onSave = onSaveDebt,
            onSettle = onSettleDebt,
            onDelete = onDeleteDebt,
            onBack = { onSelectSection(MoreSection.MENU) }
        )
        MoreSection.SCHEDULED -> ScheduledTransactionsScreen(
            scheduled = scheduled,
            accounts = accounts,
            categories = categories,
            onSave = onSaveScheduled,
            onDelete = onDeleteScheduled,
            onRunNow = onRunScheduledNow,
            onProcessDue = onProcessDueScheduled,
            onBack = { onSelectSection(MoreSection.MENU) }
        )
        MoreSection.SMS_CENTER -> SmsAutoReaderScreen(
            hasPermission = hasSmsPermission,
            hasNotificationAccess = hasNotificationAccess,
            smsTransactions = transactions.filter { it.isFromSms },
            accounts = accounts,
            categories = categories,
            onRequestPermission = onRequestSmsPermission,
            onOpenNotificationAccess = onOpenNotificationAccess,
            onScanInbox = onScanSmsInbox,
            onSimulateSms = onSimulateBankSms,
            onEditTransaction = onEditTransaction,
            onBack = { onSelectSection(MoreSection.MENU) }
        )
    }
}

@Composable
private fun MoreMenuScreen(
    currentTheme: OrbitThemeStyle,
    googleEmail: String,
    lastBackupTime: String,
    isDriveBackupLinked: Boolean,
    isDriveBackupBusy: Boolean,
    lastBackupError: String?,
    autoBackupEnabled: Boolean,
    onToggleAutoBackup: (Boolean) -> Unit,
    hasSmsPermission: Boolean,
    transactionsCount: Int,
    categoriesCount: Int,
    debtsCount: Int,
    scheduledCount: Int,
    duplicatesCount: Int,
    onSelectSection: (MoreSection) -> Unit,
    onSignInGoogle: () -> Unit,
    onSignOutGoogle: () -> Unit,
    onBackupGoogleDrive: () -> Unit,
    onRestoreGoogleDrive: () -> Unit,
    onExportCsv: () -> Unit,
    onImportCsv: () -> Unit,
    onScanScreenshot: () -> Unit = {},
    onClearAllTransactions: (Boolean) -> Unit,
    onOpenSpotlightTour: () -> Unit,
    onOpenFeatureGuide: () -> Unit,
    onOpenSubscription: () -> Unit,
    subscriptionAccess: SubscriptionAccessState,
    onOpenCustomAnalysis: () -> Unit
) {
    val tokens = LocalOrbitTokens.current
    val isGoogleSignedIn = googleEmail.isNotBlank()
    val displayName = remember(googleEmail) {
        if (googleEmail.isBlank()) "Connect Google Account"
        else googleEmail.substringBefore("@")
            .split(".", "_", "-")
            .filter { it.isNotBlank() }
            .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }
            .ifBlank { googleEmail.substringBefore("@") }
    }
    val initialChar = if (isGoogleSignedIn) displayName.first().uppercaseChar().toString() else "R"
    var showEraseDialog by remember { mutableStateOf(false) }

    val backupStatus = remember(isGoogleSignedIn, isDriveBackupLinked, isDriveBackupBusy, lastBackupError, lastBackupTime) {
        when {
            isDriveBackupBusy -> BackupSyncStatus.IN_PROGRESS
            !lastBackupError.isNullOrBlank() -> BackupSyncStatus.FAILED
            !isGoogleSignedIn || (!isDriveBackupLinked && lastBackupTime.startsWith("Not backed up")) -> BackupSyncStatus.NOT_CONNECTED
            else -> BackupSyncStatus.SYNCED
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 132.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // A. Compact Masthead + Sleek Account Identity Bar
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "WORKSPACE",
                            style = MaterialTheme.typography.labelSmall,
                            letterSpacing = 1.8.sp,
                            color = tokens.accentColor
                        )
                        Text(
                            text = "More",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Tools, cloud backup & preferences",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        onClick = { onSelectSection(MoreSection.SETTINGS) },
                        shape = RoundedCornerShape(12.dp),
                        color = tokens.cardBg,
                        border = BorderStroke(tokens.cardBorderWidth, tokens.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.Palette, contentDescription = "Themes", tint = tokens.goldAccent, modifier = Modifier.size(15.dp))
                            Text(
                                text = currentTheme.label.removePrefix("Orbit ").uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                letterSpacing = 0.9.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Compact Single-Layer Account Identity Strip
                SoftCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 16.dp,
                    onClick = onSignInGoogle
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(tokens.accentColor.copy(alpha = 0.14f))
                                .border(1.5.dp, tokens.goldAccent.copy(alpha = 0.6f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = initialChar,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Black,
                                color = tokens.accentColor
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = displayName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isGoogleSignedIn) googleEmail else "Tap to connect your Google account",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = (if (isGoogleSignedIn) tokens.statusSuccess else tokens.statusWarning).copy(alpha = 0.12f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (isGoogleSignedIn) Icons.Rounded.VerifiedUser else Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = if (isGoogleSignedIn) tokens.statusSuccess else tokens.statusWarning,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (isGoogleSignedIn) "Private" else "Sign in",
                                    style = MaterialTheme.typography.labelSmall,
                                    letterSpacing = 0.3.sp,
                                    color = if (isGoogleSignedIn) tokens.statusSuccess else tokens.statusWarning
                                )
                            }
                        }
                    }
                }
            }
        }

        // B. Dedicated Google Drive Cloud Backup Card (Single-Layer, 4-State Status Telemetry)
        item {
            CloudBackupCard(
                isGoogleSignedIn = isGoogleSignedIn,
                isDriveBackupLinked = isDriveBackupLinked,
                backupStatus = backupStatus,
                lastBackupTime = lastBackupTime,
                lastBackupError = lastBackupError,
                autoBackupEnabled = autoBackupEnabled,
                onBackupNow = onBackupGoogleDrive,
                onToggleAutoBackup = onToggleAutoBackup,
                modifier = Modifier.spotlightTarget(SpotlightTarget.MORE_BACKUP)
            )
        }

        // C. Finance Management — Compact 3x2 Precision Grid (Immediate Reachability)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionOverline(text = "Finance Management")
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FinanceToolCard(
                        label = "Transactions",
                        icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
                        tint = tokens.accentColor,
                        badge = if (transactionsCount > 0) "$transactionsCount" else null,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectSection(MoreSection.TRANSACTIONS) }
                    )
                    FinanceToolCard(
                        label = "Scheduled",
                        icon = Icons.Rounded.EventRepeat,
                        tint = tokens.statusInfo,
                        badge = if (scheduledCount > 0) "$scheduledCount" else null,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectSection(MoreSection.SCHEDULED) }
                    )
                    FinanceToolCard(
                        label = "Budgets",
                        icon = Icons.Rounded.AccountBalanceWallet,
                        tint = tokens.goldAccent,
                        badge = null,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectSection(MoreSection.BUDGETS) }
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FinanceToolCard(
                        label = "Categories",
                        icon = Icons.Rounded.Category,
                        tint = tokens.incomeColor,
                        badge = if (categoriesCount > 0) "$categoriesCount" else null,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectSection(MoreSection.CATEGORIES) }
                    )
                    FinanceToolCard(
                        label = "SMS Reader",
                        icon = Icons.Rounded.Sms,
                        tint = tokens.secondaryAccent,
                        badge = if (hasSmsPermission) "ON" else null,
                        badgeTint = tokens.statusSuccess,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectSection(MoreSection.SMS_CENTER) }
                    )
                    FinanceToolCard(
                        label = "Debts",
                        icon = Icons.Rounded.Handshake,
                        tint = tokens.spendColor,
                        badge = if (debtsCount > 0) "$debtsCount" else null,
                        badgeTint = if (debtsCount > 0) tokens.spendColor else null,
                        modifier = Modifier.weight(1f),
                        onClick = { onSelectSection(MoreSection.DEBTS) }
                    )
                }
            }
        }

        // D. Calendar & Views — Compact 3-Segment Navigation Bar
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionOverline(text = "Calendar & Views")
                SoftCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 16.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CalendarViewSegment(
                            label = "Day",
                            icon = Icons.Rounded.Today,
                            tint = tokens.statusInfo,
                            modifier = Modifier.weight(1f),
                            onClick = { onSelectSection(MoreSection.DAY_VIEW) }
                        )
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .padding(vertical = 10.dp)
                                .background(tokens.subtleDivider)
                        )
                        CalendarViewSegment(
                            label = "Calendar",
                            icon = Icons.Rounded.CalendarMonth,
                            tint = tokens.incomeColor,
                            modifier = Modifier.weight(1f),
                            onClick = { onSelectSection(MoreSection.CALENDAR_VIEW) }
                        )
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .padding(vertical = 10.dp)
                                .background(tokens.subtleDivider)
                        )
                        CalendarViewSegment(
                            label = "Custom",
                            icon = Icons.Rounded.Tune,
                            tint = tokens.goldAccent,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenCustomAnalysis
                        )
                    }
                }
            }
        }

        // E1. Tools & Utilities — Data Management
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionOverline(text = "Data Management")
                SoftCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 16.dp) {
                    UtilityActionRow(
                        icon = Icons.Rounded.DocumentScanner,
                        iconTint = tokens.accentColor,
                        title = "Scan UPI Screenshot",
                        subtitle = "Import PhonePe, GPay or BHIM receipt via OCR",
                        onClick = onScanScreenshot
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = tokens.subtleDivider)
                    UtilityActionRow(
                        icon = Icons.AutoMirrored.Rounded.MergeType,
                        iconTint = if (duplicatesCount > 0) tokens.statusWarning else tokens.secondaryAccent,
                        title = "Review & Merge Duplicates",
                        subtitle = if (duplicatesCount > 0) "Resolve matching SMS & imported records" else "No duplicate transactions detected",
                        badgeText = if (duplicatesCount > 0) "$duplicatesCount found" else null,
                        badgeColor = tokens.statusWarning,
                        onClick = { onSelectSection(MoreSection.DUPLICATES) }
                    )
                }
            }
        }

        // E2. Tools & Utilities — Import & Export
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionOverline(text = "Import & Export")
                SoftCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 16.dp) {
                    UtilityActionRow(
                        icon = Icons.Rounded.FileDownload,
                        iconTint = tokens.incomeColor,
                        title = "Import Transactions from CSV",
                        subtitle = "Load reconciled bank or card statement CSVs",
                        onClick = onImportCsv
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = tokens.subtleDivider)
                    UtilityActionRow(
                        icon = Icons.Rounded.FileUpload,
                        iconTint = tokens.statusInfo,
                        title = "Export Transactions to CSV",
                        subtitle = "Save complete ledger history as spreadsheet",
                        onClick = onExportCsv
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = tokens.subtleDivider)
                    UtilityActionRow(
                        icon = Icons.Rounded.CloudDownload,
                        iconTint = tokens.accentColor,
                        title = "Restore Backup from Google Drive",
                        subtitle = "Auto-restore ${GoogleDriveApiClient.BACKUP_FILE_NAME}",
                        onClick = onRestoreGoogleDrive
                    )
                }
            }
        }

        // E3. Tools & Utilities — Application Preferences
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionOverline(text = "Application Preferences")
                SoftCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 16.dp) {
                    UtilityActionRow(
                        icon = Icons.Rounded.Palette,
                        iconTint = tokens.goldAccent,
                        title = "Settings & Themes",
                        subtitle = "${currentTheme.label} • Monthly budget & backup options",
                        onClick = { onSelectSection(MoreSection.SETTINGS) }
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = tokens.subtleDivider)
                    UtilityActionRow(
                        icon = Icons.Rounded.CenterFocusStrong,
                        iconTint = tokens.accentColor,
                        title = "Interactive Spotlight Tour",
                        subtitle = "Guided live focus walkthrough on app icons",
                        onClick = onOpenSpotlightTour
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = tokens.subtleDivider)
                    UtilityActionRow(
                        icon = Icons.Rounded.AutoStories,
                        iconTint = tokens.statusInfo,
                        title = "App Guide & Features Tour",
                        subtitle = "Full 5-page overview of SMS, OCR, budgets & backups",
                        onClick = onOpenFeatureGuide
                    )
                }
            }
        }

        // E4. Tools & Utilities — Account Management & Destructive Safeguard
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionOverline(text = "Account Management")
                SoftCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 16.dp) {
                    val (subSubtitle, subBadge, subBadgeColor) = when (subscriptionAccess) {
                        is SubscriptionAccessState.LifetimeFree ->
                            Triple("Complimentary permanent Pro access", "Lifetime Free", tokens.statusSuccess)
                        is SubscriptionAccessState.ActiveSubscription ->
                            Triple("Active Google Play subscription", "Pro Active", tokens.statusSuccess)
                        is SubscriptionAccessState.TrialActive ->
                            Triple("7-day free trial • ₹89/mo or ₹299/yr after", "${subscriptionAccess.daysLeft}d left", tokens.goldAccent)
                        is SubscriptionAccessState.LockedTrialExpired ->
                            Triple("Read-Only Mode • Subscribe to add or sync", "Read-Only", tokens.statusWarning)
                    }
                    UtilityActionRow(
                        icon = Icons.Rounded.WorkspacePremium,
                        iconTint = tokens.goldAccent,
                        title = "Subscription & Plan",
                        subtitle = subSubtitle,
                        badgeText = subBadge,
                        badgeColor = subBadgeColor,
                        onClick = onOpenSubscription
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = tokens.subtleDivider)
                    if (isGoogleSignedIn) {
                        UtilityActionRow(
                            icon = Icons.AutoMirrored.Rounded.Logout,
                            iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                            title = "Sign Out",
                            subtitle = "Disconnect $googleEmail from this device",
                            onClick = onSignOutGoogle
                        )
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp), color = tokens.subtleDivider)
                    }
                    UtilityActionRow(
                        icon = Icons.Rounded.DeleteForever,
                        iconTint = tokens.statusError,
                        title = "Erase All Transactions",
                        subtitle = "Permanently wipe ledger entries with confirmation",
                        isDestructive = true,
                        onClick = { showEraseDialog = true }
                    )
                }
            }
        }

        // Compact Brand Colophon Footer
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    OrbitBrandMark(size = 14.dp)
                    Text(
                        text = "RUPEEORBIT • v${com.rupeeorbit.app.BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 2.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "Private on-device personal finance ledger",
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 0.2.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                )
            }
        }
    }

    if (showEraseDialog) {
        EraseAllTransactionsDialog(
            onDismiss = { showEraseDialog = false },
            onConfirm = { resetBal ->
                onClearAllTransactions(resetBal)
                showEraseDialog = false
            }
        )
    }
}

@Composable
private fun CloudBackupCard(
    isGoogleSignedIn: Boolean,
    isDriveBackupLinked: Boolean,
    backupStatus: BackupSyncStatus,
    lastBackupTime: String,
    lastBackupError: String?,
    autoBackupEnabled: Boolean,
    onBackupNow: () -> Unit,
    onToggleAutoBackup: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalOrbitTokens.current
    val statusColorTarget = when (backupStatus) {
        BackupSyncStatus.SYNCED -> tokens.statusSuccess
        BackupSyncStatus.IN_PROGRESS -> tokens.statusInfo
        BackupSyncStatus.FAILED -> tokens.statusError
        BackupSyncStatus.NOT_CONNECTED -> tokens.statusWarning
    }
    val statusColor by animateColorAsState(targetValue = statusColorTarget, label = "backupStatusColor")
    val statusLabel = when (backupStatus) {
        BackupSyncStatus.SYNCED -> "Synced"
        BackupSyncStatus.IN_PROGRESS -> "Syncing…"
        BackupSyncStatus.FAILED -> "Backup failed"
        BackupSyncStatus.NOT_CONNECTED -> if (isGoogleSignedIn) "Not linked" else "Not connected"
    }
    val displayTimestamp = remember(lastBackupTime, isGoogleSignedIn, lastBackupError, backupStatus) {
        when {
            backupStatus == BackupSyncStatus.IN_PROGRESS -> "Uploading snapshot to Google Drive…"
            !lastBackupError.isNullOrBlank() -> lastBackupError
            !isGoogleSignedIn -> "Sign in with Google to enable Drive backup"
            else -> lastBackupTime.substringBefore(" • ").trim()
        }
    }

    SoftCard(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
        cornerRadius = 18.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top Zone: Status Telemetry + Location + Backup Now CTA
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(statusColor.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when (backupStatus) {
                                    BackupSyncStatus.SYNCED -> Icons.Rounded.CloudDone
                                    BackupSyncStatus.IN_PROGRESS -> Icons.Rounded.CloudSync
                                    BackupSyncStatus.FAILED -> Icons.Rounded.CloudOff
                                    BackupSyncStatus.NOT_CONNECTED -> Icons.Rounded.CloudUpload
                                },
                                contentDescription = null,
                                tint = statusColor,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Google Drive Backup",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "My Drive / ${GoogleDriveApiClient.BACKUP_FOLDER_NAME}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    // Live Status Badge Pill
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = statusColor.copy(alpha = 0.13f),
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.28f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (backupStatus == BackupSyncStatus.IN_PROGRESS) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(10.dp),
                                    strokeWidth = 1.6.dp,
                                    color = statusColor
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(statusColor)
                                )
                            }
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                letterSpacing = 0.2.sp,
                                color = statusColor
                            )
                        }
                    }
                }

                // Timestamp + Primary Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Text(
                            text = if (backupStatus == BackupSyncStatus.FAILED) "LAST ATTEMPT" else "LAST SYNC",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.sp,
                            letterSpacing = 1.2.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = displayTimestamp,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = if (backupStatus == BackupSyncStatus.FAILED) tokens.statusError else MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Button(
                        onClick = onBackupNow,
                        enabled = isGoogleSignedIn && backupStatus != BackupSyncStatus.IN_PROGRESS,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.pillActiveBg,
                            contentColor = tokens.pillActiveText,
                            disabledContainerColor = tokens.pillActiveBg.copy(alpha = 0.38f),
                            disabledContentColor = tokens.pillActiveText.copy(alpha = 0.65f)
                        ),
                        modifier = Modifier.heightIn(min = 40.dp)
                    ) {
                        Icon(
                            imageVector = if (backupStatus == BackupSyncStatus.FAILED) Icons.Rounded.Refresh else Icons.Rounded.Backup,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = when (backupStatus) {
                                BackupSyncStatus.IN_PROGRESS -> "Syncing"
                                BackupSyncStatus.FAILED -> "Retry"
                                else -> "Backup Now"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            HorizontalDivider(color = tokens.subtleDivider)

            // Bottom Utility Strip: Daily Auto-Backup Schedule
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tokens.surfaceElevated.copy(alpha = if (tokens.isDark) 0.5f else 0.7f))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = if (isGoogleSignedIn && autoBackupEnabled) tokens.accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "Daily automatic backup",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = when {
                                !isGoogleSignedIn -> "Sign in to schedule daily 8:00 AM sync"
                                autoBackupEnabled && isDriveBackupLinked -> "Scheduled daily at 8:00 AM • Silent sync"
                                autoBackupEnabled -> "Scheduled daily at 8:00 AM • Link Drive once"
                                else -> "Paused • Manual backup only"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = isGoogleSignedIn && autoBackupEnabled,
                    onCheckedChange = onToggleAutoBackup,
                    enabled = isGoogleSignedIn
                )
            }
        }
    }
}

@Composable
private fun FinanceToolCard(
    label: String,
    icon: ImageVector,
    tint: Color,
    badge: String?,
    modifier: Modifier = Modifier,
    badgeTint: Color? = null,
    onClick: () -> Unit
) {
    val tokens = LocalOrbitTokens.current
    val resolvedBadgeTint = badgeTint ?: tint
    SoftCard(
        modifier = modifier,
        cornerRadius = 16.dp,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 84.dp)
                .padding(horizontal = 9.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(tint.copy(alpha = if (tokens.isDark) 0.16f else 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
                }
                if (badge != null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = resolvedBadgeTint.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.sp,
                            letterSpacing = 0.2.sp,
                            color = resolvedBadgeTint,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            maxLines = 1
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontSize = 12.sp,
                letterSpacing = (-0.2).sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CalendarViewSegment(
    label: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(7.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

@Composable
private fun UtilityActionRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    badgeText: String? = null,
    badgeColor: Color = iconTint,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    val tokens = LocalOrbitTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconTint.copy(alpha = if (tokens.isDark) 0.16f else 0.11f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(19.dp))
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isDestructive) tokens.statusError else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (badgeText != null) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = badgeColor.copy(alpha = 0.14f)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 0.2.sp,
                    color = badgeColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = if (isDestructive) tokens.statusError.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun EraseAllTransactionsDialog(
    onDismiss: () -> Unit,
    onConfirm: (Boolean) -> Unit
) {
    var resetBalances by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Erase All Transactions?", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("This will permanently delete every recorded transaction and reset account balances to ₹0. Your accounts and categories will stay intact.")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = resetBalances, onCheckedChange = { resetBalances = it })
                    Text("Also clear all Accounts, Debts & Scheduled EMIs (full reset)", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(resetBalances) },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = Color.White)
            ) { Text("Erase All") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun SubScreenHeader(title: String, onBack: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        trailing?.invoke()
    }
}

// --- CALENDAR VIEW WITH GREEN INCOME TILES & RED EXPENSE TILES ON EVERY DATE ---
@Composable
private fun CalendarAndDayViewScreen(
    accounts: List<Account>,
    categories: List<Category>,
    transactions: List<Transaction>,
    onBack: () -> Unit,
    onEditTransaction: (Transaction) -> Unit
) {
    val tokens = LocalOrbitTokens.current
    val todayCal = remember { Calendar.getInstance() }
    var year by remember { mutableIntStateOf(todayCal.get(Calendar.YEAR)) }
    var month by remember { mutableIntStateOf(todayCal.get(Calendar.MONTH)) }
    var selectedDay by remember { mutableIntStateOf(todayCal.get(Calendar.DAY_OF_MONTH)) }

    val daysInMonth = remember(year, month) {
        Calendar.getInstance().apply { set(year, month, 1) }.getActualMaximum(Calendar.DAY_OF_MONTH)
    }
    val firstDayOffset = remember(year, month) {
        Calendar.getInstance().apply { set(year, month, 1) }.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY
    }

    val dailyTotals = remember(transactions, year, month) {
        val map = mutableMapOf<Int, Pair<Double, Double>>() // day -> (income, expense)
        transactions.forEach { tx ->
            val (y, m, d) = Formatters.dayKey(tx.timestamp)
            if (y == year && m == month) {
                val cur = map[d] ?: (0.0 to 0.0)
                when (tx.type) {
                    TransactionType.INCOME -> map[d] = (cur.first + tx.amount) to cur.second
                    TransactionType.EXPENSE -> map[d] = cur.first to (cur.second + tx.amount)
                    TransactionType.TRANSFER -> if (tx.categoryId != null) {
                        map[d] = cur.first to (cur.second + tx.amount)
                    }
                }
            }
        }
        map
    }

    val selectedDayTxns = remember(transactions, year, month, selectedDay) {
        transactions.filter { tx ->
            val (y, m, d) = Formatters.dayKey(tx.timestamp)
            y == year && m == month && d == selectedDay
        }
    }
    val categoriesMap = remember(categories) { categories.associateBy { it.id } }
    val accountsMap = remember(accounts) { accounts.associateBy { it.id } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SubScreenHeader("Calendar View", onBack = onBack) }

        // Month Navigator
        item {
            SoftCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp), cornerRadius = 22.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = {
                        if (month == 0) { month = 11; year-- } else month--
                        selectedDay = 1
                    }) { Icon(Icons.Rounded.ChevronLeft, null) }
                    Text(Formatters.monthYear(year, month), style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = {
                        if (month == 11) { month = 0; year++ } else month++
                        selectedDay = 1
                    }) { Icon(Icons.Rounded.ChevronRight, null) }
                }
            }
        }

        // Calendar Grid with tiny Green Income tile & Red Expense tile in each day!
        item {
            SoftCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp), cornerRadius = 24.dp) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("S", "M", "T", "W", "T", "F", "S").forEach { d ->
                            Text(d, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    val totalCells = firstDayOffset + daysInMonth
                    val rows = (totalCells + 6) / 7
                    for (r in 0 until rows) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (c in 0 until 7) {
                                val dayNum = r * 7 + c - firstDayOffset + 1
                                if (dayNum in 1..daysInMonth) {
                                    val (inc, exp) = dailyTotals[dayNum] ?: (0.0 to 0.0)
                                    val isSelected = dayNum == selectedDay
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(60.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isSelected) tokens.pillActiveBg.copy(alpha = 0.22f) else tokens.pillTrackBg.copy(alpha = 0.5f))
                                            .border(
                                                width = if (isSelected) 1.5.dp else 0.5.dp,
                                                color = if (isSelected) tokens.navActiveTint else tokens.cardBorder.copy(alpha = 0.45f),
                                                shape = RoundedCornerShape(12.dp)
                                            )
                                            .clickable { selectedDay = dayNum }
                                            .padding(horizontal = 2.dp, vertical = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "$dayNum",
                                            fontSize = 11.sp,
                                            fontWeight = if (isSelected) FontWeight.Black else FontWeight.Bold,
                                            color = if (isSelected) tokens.navActiveTint else MaterialTheme.colorScheme.onSurface
                                        )
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                            if (inc > 0.0) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(Color(0xFF16A34A).copy(alpha = 0.22f))
                                                        .padding(horizontal = 2.dp, vertical = 1.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = Formatters.compactRupee(inc),
                                                        fontSize = 8.sp,
                                                        fontWeight = FontWeight.Black,
                                                        color = Color(0xFF16A34A),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Clip
                                                    )
                                                }
                                            }
                                            if (exp > 0.0) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(Color(0xFFDC2626).copy(alpha = 0.22f))
                                                        .padding(horizontal = 2.dp, vertical = 1.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = Formatters.compactRupee(exp),
                                                        fontSize = 8.sp,
                                                        fontWeight = FontWeight.Black,
                                                        color = Color(0xFFDC2626),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Clip
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Spacer(Modifier.weight(1f).height(60.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Day View Breakdown for Selected Date
        item {
            val (dayInc, dayExp) = dailyTotals[selectedDay] ?: (0.0 to 0.0)
            SoftCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp), cornerRadius = 22.dp) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("$selectedDay ${Formatters.monthYear(year, month)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("+${Formatters.rupee(dayInc)}", style = MaterialTheme.typography.labelMedium, color = tokens.incomeColor)
                            Text("-${Formatters.rupee(dayExp)}", style = MaterialTheme.typography.labelMedium, color = tokens.spendColor)
                        }
                    }
                    if (selectedDayTxns.isEmpty()) {
                        Text("No transactions on this date.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
                    } else {
                        selectedDayTxns.forEach { tx ->
                            TransactionRowItem(
                                tx = tx,
                                category = tx.categoryId?.let { categoriesMap[it] },
                                account = accountsMap[tx.accountId],
                                toAccount = tx.toAccountId?.let { accountsMap[it] },
                                onClick = { onEditTransaction(tx) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayViewOnlyScreen(
    accounts: List<Account>,
    categories: List<Category>,
    transactions: List<Transaction>,
    onBack: () -> Unit,
    onEditTransaction: (Transaction) -> Unit
) {
    val tokens = LocalOrbitTokens.current
    var dayMillis by remember { mutableLongStateOf(Formatters.startOfDay(System.currentTimeMillis())) }
    val dayTxns = remember(transactions, dayMillis) {
        val target = Formatters.dayKey(dayMillis)
        transactions.filter { Formatters.dayKey(it.timestamp) == target }
    }
    val inc = dayTxns.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
    val exp = dayTxns.filter { it.countsAsExpense }.sumOf { it.amount }
    val categoriesMap = remember(categories) { categories.associateBy { it.id } }
    val accountsMap = remember(accounts) { accounts.associateBy { it.id } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { SubScreenHeader("Day View", onBack = onBack) }
        item {
            SoftCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp), cornerRadius = 22.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = { dayMillis = Formatters.advanceDate(dayMillis, days = -1) }) { Icon(Icons.Rounded.ChevronLeft, null) }
                    Text(Formatters.dateMedium(dayMillis), style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = { dayMillis = Formatters.advanceDate(dayMillis, days = 1) }) { Icon(Icons.Rounded.ChevronRight, null) }
                }
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SoftCard(modifier = Modifier.weight(1f), cornerRadius = 18.dp) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("RECEIVED", style = MaterialTheme.typography.labelSmall, color = tokens.incomeColor)
                        Text("+${Formatters.rupee(inc)}", style = MaterialTheme.typography.titleLarge, color = tokens.incomeColor)
                    }
                }
                SoftCard(modifier = Modifier.weight(1f), cornerRadius = 18.dp) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("SPENT", style = MaterialTheme.typography.labelSmall, color = tokens.spendColor)
                        Text("-${Formatters.rupee(exp)}", style = MaterialTheme.typography.titleLarge, color = tokens.spendColor)
                    }
                }
            }
        }
        item {
            SoftCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp), cornerRadius = 22.dp) {
                if (dayTxns.isEmpty()) {
                    Text("No entries for ${Formatters.dateMedium(dayMillis)}", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(20.dp))
                } else {
                    dayTxns.forEach { tx ->
                        TransactionRowItem(
                            tx = tx,
                            category = tx.categoryId?.let { categoriesMap[it] },
                            account = accountsMap[tx.accountId],
                            toAccount = tx.toAccountId?.let { accountsMap[it] },
                            onClick = { onEditTransaction(tx) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AllTransactionsScreen(
    accounts: List<Account>,
    categories: List<Category>,
    transactions: List<Transaction>,
    onBack: () -> Unit,
    onEditTransaction: (Transaction) -> Unit
) {
    val categoriesMap = remember(categories) { categories.associateBy { it.id } }
    val accountsMap = remember(accounts) { accounts.associateBy { it.id } }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { SubScreenHeader("All Transactions (${transactions.size})", onBack = onBack) }
        items(transactions, key = { it.id }) { tx ->
            SoftCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp), cornerRadius = 18.dp) {
                TransactionRowItem(
                    tx = tx,
                    category = tx.categoryId?.let { categoriesMap[it] },
                    account = accountsMap[tx.accountId],
                    toAccount = tx.toAccountId?.let { accountsMap[it] },
                    onClick = { onEditTransaction(tx) }
                )
            }
        }
    }
}

@Composable
private fun BudgetsScreen(
    categories: List<Category>,
    transactions: List<Transaction>,
    monthlyBudget: Double,
    categoryBudgets: Map<Long, Double>,
    onUpdateBudget: (Double) -> Unit,
    onUpdateCategoryBudget: (Category, Double) -> Unit,
    onBack: () -> Unit
) {
    val tokens = LocalOrbitTokens.current
    var budgetText by remember(monthlyBudget) { mutableStateOf(monthlyBudget.toLong().toString()) }
    var editingCatBudget by remember { mutableStateOf<Category?>(null) }

    val monthStart = Formatters.startOfMonth(System.currentTimeMillis())
    val monthExpenses = remember(transactions, monthStart) {
        transactions.filter { it.countsAsExpense && it.timestamp >= monthStart }
    }
    val spent = remember(monthExpenses) { monthExpenses.sumOf { it.amount } }
    val spentByCategory = remember(monthExpenses) {
        monthExpenses.groupBy { it.categoryId }.mapValues { (_, list) -> list.sumOf { it.amount } }
    }
    val pct = if (monthlyBudget > 0) ((spent / monthlyBudget) * 100).toInt() else 0
    val allocatedTotal = remember(categoryBudgets) { categoryBudgets.values.sum() }
    val allocatedCount = remember(categoryBudgets) { categoryBudgets.count { it.value > 0.0 } }

    val expenseCategories = remember(categories, categoryBudgets, spentByCategory) {
        categories
            .filter { it.type == CategoryType.EXPENSE }
            .sortedWith(
                compareByDescending<Category> { (categoryBudgets[it.id] ?: 0.0) > 0.0 }
                    .thenByDescending { cat ->
                        val lim = categoryBudgets[cat.id] ?: 0.0
                        if (lim > 0.0) (spentByCategory[cat.id] ?: 0.0) / lim else 0.0
                    }
                    .thenByDescending { spentByCategory[it.id] ?: 0.0 }
                    .thenBy { it.name }
            )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { SubScreenHeader("Monthly Budgets", onBack = onBack) }

        // Overall Monthly Budget Hero Card
        item {
            HeroBannerCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
                Text("THIS MONTH SPENT", style = MaterialTheme.typography.labelSmall, color = tokens.heroContentSecondary)
                Text(Formatters.rupee(spent), style = MaterialTheme.typography.headlineLarge, color = tokens.heroContentPrimary)
                Spacer(Modifier.height(6.dp))
                val overallColor = when {
                    pct >= 100 -> Color(0xFFFF3B30)
                    pct >= 80 -> Color(0xFFFBBF24)
                    else -> Color(0xFF22C55E)
                }
                LinearProgressIndicator(
                    progress = { if (monthlyBudget > 0) (spent / monthlyBudget).toFloat().coerceIn(0f, 1f) else 0f },
                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                    color = overallColor,
                    trackColor = Color.White.copy(alpha = 0.18f)
                )
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("$pct% of ${Formatters.rupee(monthlyBudget)} overall", style = MaterialTheme.typography.bodySmall, color = tokens.heroContentSecondary)
                    if (allocatedCount > 0) {
                        Text(
                            "$allocatedCount cat${if (allocatedCount == 1) "" else "s"}: ${Formatters.compactRupee(allocatedTotal)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.heroContentPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Overall Monthly Budget Editor + Category Allocation Indicator
        item {
            SoftCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp), cornerRadius = 22.dp) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = budgetText,
                            onValueChange = { budgetText = it.filter(Char::isDigit) },
                            label = { Text("Overall Monthly Limit (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = { budgetText.toDoubleOrNull()?.let { onUpdateBudget(it) } },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Save", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    if (allocatedCount > 0) {
                        val exceedsOverall = monthlyBudget > 0.0 && allocatedTotal > monthlyBudget
                        val diff = kotlin.math.abs(monthlyBudget - allocatedTotal)
                        val bannerColor = if (exceedsOverall) tokens.spendColor else tokens.incomeColor
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = bannerColor.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, bannerColor.copy(alpha = 0.35f))
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (exceedsOverall) Icons.Rounded.WarningAmber else Icons.Rounded.CheckCircleOutline,
                                        contentDescription = null,
                                        tint = bannerColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (exceedsOverall) {
                                            "Category total (${Formatters.rupee(allocatedTotal)}) exceeds overall limit by ${Formatters.rupee(diff)}"
                                        } else {
                                            "Within overall limit • ${Formatters.rupee(diff)} unallocated across remaining categories"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = bannerColor
                                    )
                                }
                                if (monthlyBudget > 0.0) {
                                    LinearProgressIndicator(
                                        progress = { (allocatedTotal / monthlyBudget).toFloat().coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                                        color = bannerColor,
                                        trackColor = bannerColor.copy(alpha = 0.2f)
                                    )
                                }
                                if (exceedsOverall) {
                                    TextButton(
                                        onClick = { onUpdateBudget(allocatedTotal) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            "Raise Overall Limit to ${Formatters.rupee(allocatedTotal)} →",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = bannerColor
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Category-wise Monthly Budgets Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Category Budgets", style = MaterialTheme.typography.titleLarge)
                    Text("Tap any category to set a monthly limit", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (allocatedCount > 0) {
                    Text(
                        Formatters.rupee(allocatedTotal),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.navActiveTint
                    )
                }
            }
        }

        items(expenseCategories, key = { it.id }) { cat ->
            val catSpent = spentByCategory[cat.id] ?: 0.0
            val catLimit = categoryBudgets[cat.id] ?: 0.0
            val hasLimit = catLimit > 0.0
            val ratio = if (hasLimit) (catSpent / catLimit).toFloat() else 0f
            val catPct = if (hasLimit) (ratio * 100f).toInt() else 0
            val statusColor = when {
                !hasLimit -> Color(cat.colorHex)
                catPct >= 100 -> tokens.spendColor
                catPct >= 80 -> Color(0xFFF59E0B)
                else -> tokens.incomeColor
            }

            SoftCard(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                cornerRadius = 18.dp,
                onClick = { editingCatBudget = cat }
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(Color(cat.colorHex).copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(categoryIcon(cat.iconKey), null, tint = Color(cat.colorHex), modifier = Modifier.size(18.dp))
                            }
                            Column {
                                Text(cat.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = if (hasLimit) {
                                        if (catSpent > catLimit) "Over by ${Formatters.rupee(catSpent - catLimit)}"
                                        else "${Formatters.rupee(catLimit - catSpent)} left of ${Formatters.rupee(catLimit)}"
                                    } else {
                                        if (catSpent > 0.0) "Spent ${Formatters.rupee(catSpent)} • No limit set" else "No limit set"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (hasLimit && catSpent > catLimit) tokens.spendColor else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (hasLimit) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(Formatters.rupee(catSpent), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = statusColor)
                                Text("$catPct%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = statusColor)
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = tokens.pillTrackBg
                            ) {
                                Text(
                                    text = "Set limit",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.navActiveTint,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                    if (hasLimit) {
                        LinearProgressIndicator(
                            progress = { ratio.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                            color = statusColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                }
            }
        }
    }

    editingCatBudget?.let { cat ->
        val existingLimit = categoryBudgets[cat.id] ?: 0.0
        var limitInput by remember(cat.id) { mutableStateOf(if (existingLimit > 0.0) existingLimit.toLong().toString() else "") }
        val presets = listOf(2000L, 5000L, 10000L, 15000L)

        AlertDialog(
            onDismissRequest = { editingCatBudget = null },
            title = { Text("${cat.name} Budget", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Spent this month: ${Formatters.rupee(spentByCategory[cat.id] ?: 0.0)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = limitInput,
                        onValueChange = { limitInput = it.filter(Char::isDigit) },
                        label = { Text("Monthly Limit (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        presets.forEach { preset ->
                            FilterChip(
                                selected = limitInput == preset.toString(),
                                onClick = { limitInput = preset.toString() },
                                label = { Text("₹${preset / 1000}k") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    val typedLimit = limitInput.toDoubleOrNull() ?: 0.0
                    val projectedTotal = (allocatedTotal - existingLimit + typedLimit).coerceAtLeast(0.0)
                    if (monthlyBudget > 0.0 && typedLimit > 0.0) {
                        val willExceed = projectedTotal > monthlyBudget
                        Text(
                            text = if (willExceed) {
                                "⚠ All categories total ${Formatters.rupee(projectedTotal)} — exceeds overall limit (${Formatters.rupee(monthlyBudget)}) by ${Formatters.rupee(projectedTotal - monthlyBudget)}"
                            } else {
                                "✓ All categories total ${Formatters.rupee(projectedTotal)} / ${Formatters.rupee(monthlyBudget)} (${Formatters.rupee(monthlyBudget - projectedTotal)} left)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (willExceed) tokens.spendColor else tokens.incomeColor
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val value = limitInput.toDoubleOrNull() ?: 0.0
                        onUpdateCategoryBudget(cat, value)
                        editingCatBudget = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (existingLimit > 0.0) {
                        TextButton(onClick = {
                            onUpdateCategoryBudget(cat, 0.0)
                            editingCatBudget = null
                        }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
                    }
                    TextButton(onClick = { editingCatBudget = null }) { Text("Cancel") }
                }
            }
        )
    }
}

@Composable
private fun SettingsAndBackupScreen(
    currentTheme: OrbitThemeStyle,
    monthlyBudget: Double,
    onSelectTheme: (OrbitThemeStyle) -> Unit,
    onUpdateBudget: (Double) -> Unit,
    onExportCsv: () -> Unit,
    onImportCsv: () -> Unit,
    onBackupGoogleDrive: () -> Unit,
    onRestoreGoogleDrive: () -> Unit,
    onClearAllTransactions: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val tokens = LocalOrbitTokens.current
    var budgetText by remember(monthlyBudget) { mutableStateOf(monthlyBudget.toLong().toString()) }
    var showEraseDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { SubScreenHeader("Settings & Themes", onBack = onBack) }

        // 3-Theme Switcher!
        item {
            Column(modifier = Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionOverline(text = "CHOOSE APP THEME")
                OrbitThemeStyle.entries.forEach { style ->
                    val selected = style == currentTheme
                    SoftCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 16.dp,
                        onClick = { onSelectTheme(style) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = style.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = style.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            RadioButton(selected = selected, onClick = { onSelectTheme(style) })
                        }
                    }
                }
            }
        }

        // Google Drive & CSV Portability
        item {
            Column(modifier = Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionOverline(text = "GOOGLE DRIVE & CSV DATA")
                SoftCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 16.dp) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Your data stays on your device or your own Google Drive — never on any private third-party server.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onBackupGoogleDrive,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)
                            ) { Text("Drive Backup", fontWeight = FontWeight.SemiBold, fontSize = 12.sp) }
                            OutlinedButton(
                                onClick = onRestoreGoogleDrive,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, tokens.cardBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
                            ) { Text("Drive Restore", fontSize = 12.sp) }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onExportCsv,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, tokens.cardBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
                            ) { Text("Export CSV", fontSize = 12.sp) }
                            OutlinedButton(
                                onClick = onImportCsv,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, tokens.cardBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
                            ) { Text("Import CSV", fontSize = 12.sp) }
                        }
                    }
                }
            }
        }

        // Budget Quick Update
        item {
            SoftCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp), cornerRadius = 22.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = budgetText,
                        onValueChange = { budgetText = it.filter(Char::isDigit) },
                        label = { Text("Monthly Budget (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { budgetText.toDoubleOrNull()?.let { onUpdateBudget(it) } },
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("Save") }
                }
            }
        }

        // Danger Zone: Erase All Transactions
        item {
            SoftCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp), cornerRadius = 22.dp) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Data Reset", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                    Text(
                        "Clear all transactions if you want to start fresh before importing a bank statement CSV.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { showEraseDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.DeleteForever, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Erase All Transactions")
                    }
                }
            }
        }
    }

    if (showEraseDialog) {
        EraseAllTransactionsDialog(
            onDismiss = { showEraseDialog = false },
            onConfirm = { resetBal ->
                onClearAllTransactions(resetBal)
                showEraseDialog = false
            }
        )
    }
}
