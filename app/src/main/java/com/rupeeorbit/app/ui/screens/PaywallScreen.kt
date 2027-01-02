package com.rupeeorbit.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rupeeorbit.app.billing.SubscriptionAccessState
import com.rupeeorbit.app.billing.SubscriptionPlanOption
import com.rupeeorbit.app.billing.SubscriptionUiState
import com.rupeeorbit.app.ui.components.OrbitBrandMark
import com.rupeeorbit.app.ui.components.SoftCard
import com.rupeeorbit.app.ui.theme.LocalOrbitTokens

@Composable
fun PaywallScreen(
    uiState: SubscriptionUiState,
    googleEmail: String,
    isLocked: Boolean,
    snackbarHostState: SnackbarHostState,
    onSubscribe: (SubscriptionPlanOption) -> Unit,
    onRestorePurchases: () -> Unit,
    onSwitchGoogleAccount: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    val tokens = LocalOrbitTokens.current
    var selectedPlan by remember { mutableStateOf(SubscriptionPlanOption.YEARLY) }

    if (onBack != null) {
        BackHandler { onBack() }
    }

    val access = uiState.access
    val isAlreadyUnlockedForever = access is SubscriptionAccessState.LifetimeFree || access is SubscriptionAccessState.ActiveSubscription

    val selectedPrice = when (selectedPlan) {
        SubscriptionPlanOption.MONTHLY -> uiState.monthlyPrice
        SubscriptionPlanOption.YEARLY -> uiState.yearlyPrice
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(tokens.bgBrush)
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Top Bar (always allows returning to Read-Only Mode when onBack is provided)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    } else {
                        Spacer(Modifier.size(40.dp))
                    }

                    // Active Access Status Pill
                    val (pillText, pillColor) = when (access) {
                        is SubscriptionAccessState.LifetimeFree -> "LIFETIME FREE" to tokens.statusSuccess
                        is SubscriptionAccessState.ActiveSubscription -> "PRO ACTIVE" to tokens.statusSuccess
                        is SubscriptionAccessState.TrialActive -> "${access.daysLeft}D FREE TRIAL LEFT" to tokens.goldAccent
                        is SubscriptionAccessState.LockedTrialExpired -> "READ-ONLY MODE • TRIAL ENDED" to tokens.statusWarning
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = pillColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, pillColor.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = pillText,
                            style = MaterialTheme.typography.labelSmall,
                            letterSpacing = 1.sp,
                            color = pillColor,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }

                // Brand Masthead
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(68.dp),
                        shape = RoundedCornerShape(20.dp),
                        color = tokens.cardBg,
                        border = BorderStroke(1.2.dp, tokens.goldAccent.copy(alpha = 0.5f))
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize().background(tokens.heroBrush),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isLocked) {
                                Icon(
                                    Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = tokens.goldAccent,
                                    modifier = Modifier.size(30.dp)
                                )
                            } else {
                                OrbitBrandMark(size = 38.dp)
                            }
                        }
                    }

                    Text(
                        text = "RUPEEORBIT PRO",
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 2.2.sp,
                        color = tokens.goldAccent
                    )
                    Text(
                        text = when (access) {
                            is SubscriptionAccessState.LifetimeFree -> "Lifetime Free Access"
                            is SubscriptionAccessState.ActiveSubscription -> "You're on RupeeOrbit Pro"
                            is SubscriptionAccessState.TrialActive -> "Unlock Full Private Wealth Control"
                            is SubscriptionAccessState.LockedTrialExpired -> "Your 7-Day Free Trial Ended"
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = when (access) {
                            is SubscriptionAccessState.LifetimeFree ->
                                "$googleEmail has permanent complimentary access to every RupeeOrbit feature."
                            is SubscriptionAccessState.ActiveSubscription ->
                                "Thank you for supporting private, on-device finance tracking. Manage your renewal anytime in Google Play."
                            is SubscriptionAccessState.TrialActive ->
                                "You have ${access.daysLeft} day${if (access.daysLeft == 1) "" else "s"} left in your free trial. Choose a plan to keep uninterrupted access."
                            is SubscriptionAccessState.LockedTrialExpired ->
                                "Your ledger is in Read-Only Mode: you can still browse Insights, Accounts, History & Restore Google Drive backups. Subscribe to unlock adding transactions, SMS/RCS auto-sync, and UPI screenshot scanning."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        lineHeight = 19.sp,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }

                // Highlights Card
                SoftCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PaywallFeatureRow(
                            icon = Icons.Rounded.Sms,
                            tint = tokens.accentColor,
                            title = "Auto Bank SMS & UPI Screenshot OCR",
                            subtitle = "Instant offline logging across Indian banks, PhonePe, GPay, BHIM & Paytm."
                        )
                        HorizontalDivider(color = tokens.subtleDivider)
                        PaywallFeatureRow(
                            icon = Icons.Rounded.BarChart,
                            tint = tokens.incomeColor,
                            title = "Deep Insights, Budgets & Credit Cycles",
                            subtitle = "Monthly pace rings, merchant drill-downs, loan EMIs & bill reminders."
                        )
                        HorizontalDivider(color = tokens.subtleDivider)
                        PaywallFeatureRow(
                            icon = Icons.Rounded.CloudDone,
                            tint = tokens.goldAccent,
                            title = "100% Private Local & Google Drive Backup",
                            subtitle = "Zero third-party servers — your ledger stays solely on your phone and Drive."
                        )
                    }
                }

                if (!isAlreadyUnlockedForever) {
                    // 2-Plan Selector: Yearly (₹299/yr) & Monthly (₹89/mo)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SubscriptionPlanOption.entries.forEach { option ->
                            val isSelected = selectedPlan == option
                            val price = if (option == SubscriptionPlanOption.MONTHLY) uiState.monthlyPrice else uiState.yearlyPrice
                            PlanOptionCard(
                                option = option,
                                priceText = price,
                                selected = isSelected,
                                onClick = { selectedPlan = option }
                            )
                        }
                    }

                    // Primary Subscribe CTA
                    Button(
                        onClick = { onSubscribe(selectedPlan) },
                        enabled = !uiState.isPurchaseInProgress,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.pillActiveBg,
                            contentColor = tokens.pillActiveText
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        if (uiState.isPurchaseInProgress) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = tokens.pillActiveText
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Opening Google Play...", fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Rounded.VerifiedUser, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Subscribe • $selectedPrice ${selectedPlan.periodLabel}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }

                    Text(
                        text = "Billed securely via Google Play (UPI AutoPay, Cards, Play Balance). Cancel anytime in Play Store → Subscriptions.",
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 0.2.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (isLocked && onBack != null) {
                    OutlinedButton(
                        onClick = onBack,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, tokens.cardBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text(
                            text = "Continue in Read-Only Mode",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Footer Actions: Restore Purchases + Switch Account
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onRestorePurchases) {
                        Text(
                            text = "Restore Purchases",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.accentColor
                        )
                    }
                    Text("•", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = onSwitchGoogleAccount) {
                        Text(
                            text = "Switch Account",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (googleEmail.isNotBlank()) {
                    Text(
                        text = "Signed in as $googleEmail",
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 0.2.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PlanOptionCard(
    option: SubscriptionPlanOption,
    priceText: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val tokens = LocalOrbitTokens.current
    val borderColor = if (selected) tokens.accentColor else tokens.cardBorder
    val bgColor = if (selected) tokens.accentColor.copy(alpha = if (tokens.isDark) 0.14f else 0.08f) else tokens.cardBg

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        border = BorderStroke(if (selected) 1.8.dp else 1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .border(2.dp, if (selected) tokens.accentColor else tokens.cardBorder, CircleShape)
                        .background(if (selected) tokens.accentColor else Color.Transparent),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = null,
                            tint = tokens.pillActiveText,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = option.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (option.badge != null) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = tokens.goldAccent.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = option.badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 8.5.sp,
                                    letterSpacing = 0.5.sp,
                                    color = tokens.goldAccent,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = option.caption,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = priceText,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = option.periodLabel,
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 0.2.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PaywallFeatureRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String
) {
    val tokens = LocalOrbitTokens.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tint.copy(alpha = if (tokens.isDark) 0.16f else 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
