package com.rupeeorbit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rupeeorbit.app.billing.SubscriptionConfig
import com.rupeeorbit.app.ui.components.NeoPopButton
import com.rupeeorbit.app.ui.components.OrbitBrandMark
import com.rupeeorbit.app.ui.components.SoftCard
import com.rupeeorbit.app.ui.theme.LocalOrbitTokens

@Composable
fun GoogleSignInGateScreen(
    snackbarHostState: SnackbarHostState,
    monthlyPrice: String = SubscriptionConfig.FALLBACK_MONTHLY_PRICE,
    yearlyPrice: String = SubscriptionConfig.FALLBACK_YEARLY_PRICE,
    onSignInWithGoogle: () -> Unit
) {
    val tokens = LocalOrbitTokens.current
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
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Spacer(Modifier.height(12.dp))

                // Brand Header
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(82.dp),
                        shape = RoundedCornerShape(22.dp),
                        color = tokens.cardBg,
                        border = BorderStroke(1.2.dp, tokens.accentColor.copy(alpha = 0.45f))
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize().background(tokens.heroBrush),
                            contentAlignment = Alignment.Center
                        ) {
                            OrbitBrandMark(size = 44.dp)
                        }
                    }

                    Text(
                        text = "PRIVATE WEALTH LEDGER",
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 2.4.sp,
                        color = tokens.goldAccent
                    )
                    Text(
                        text = "RupeeOrbit",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Sign in with Google to activate your private wealth vault and automatic daily Drive backups.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        lineHeight = 21.sp
                    )
                }

                Spacer(Modifier.height(24.dp))

                // Privacy & Security Highlights
                SoftCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        LoginBenefitRow(
                            icon = Icons.Rounded.Lock,
                            tint = Color(0xFF10B981),
                            title = "100% Private Local Storage",
                            subtitle = "Your transactions never leave your phone or your own Google Drive—zero third-party servers."
                        )
                        HorizontalDivider(color = tokens.cardBorder.copy(alpha = 0.45f))
                        LoginBenefitRow(
                            icon = Icons.Rounded.CloudDone,
                            tint = Color(0xFF0EA5E9),
                            title = "Dedicated Drive Backup Folder",
                            subtitle = "Automatically backs up inside Google Drive/Rupee Orbit Wallet Backup daily at 8:00 AM."
                        )
                        HorizontalDivider(color = tokens.cardBorder.copy(alpha = 0.45f))
                        LoginBenefitRow(
                            icon = Icons.Rounded.VerifiedUser,
                            tint = Color(0xFF8B5CF6),
                            title = "On-Device Bank SMS & Analytics",
                            subtitle = "Smart UPI/Card SMS parsing, budgets, and insights run completely on your device."
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Transparent 7-Day Free Trial & Pricing Disclosure Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = tokens.cardBg,
                    border = BorderStroke(1.2.dp, tokens.goldAccent.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = tokens.goldAccent.copy(alpha = 0.16f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = tokens.goldAccent,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "${SubscriptionConfig.TRIAL_DURATION_DAYS}-DAY FREE TRIAL",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 0.8.sp,
                                        color = tokens.goldAccent
                                    )
                                }
                            }
                            Text(
                                text = "Full access included",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                color = tokens.surfaceElevated,
                                border = BorderStroke(1.dp, tokens.cardBorder.copy(alpha = 0.6f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "MONTHLY",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "$monthlyPrice / mo",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Black,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                color = tokens.accentColor.copy(alpha = if (tokens.isDark) 0.16f else 0.10f),
                                border = BorderStroke(1.dp, tokens.accentColor.copy(alpha = 0.5f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "YEARLY • BEST VALUE",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.accentColor
                                    )
                                    Text(
                                        text = "$yearlyPrice / yr",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Black,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        Text(
                            text = "Try every feature free for ${SubscriptionConfig.TRIAL_DURATION_DAYS} days—no card needed to start. After the trial, view insights & restore Drive backups in Read-Only mode, or choose $monthlyPrice/month or $yearlyPrice/year in Google Play to keep adding & syncing.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 17.sp
                        )
                    }
                }

                Spacer(Modifier.height(22.dp))

                // Primary NeoPOP Google Sign-In CTA
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    NeoPopButton(
                        text = "CONTINUE WITH GOOGLE",
                        onClick = onSignInWithGoogle,
                        icon = Icons.Rounded.VerifiedUser,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "Starts your ${SubscriptionConfig.TRIAL_DURATION_DAYS}-day free trial & links your private Drive backup folder.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun LoginBenefitRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tint.copy(alpha = 0.13f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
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
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 17.sp
            )
        }
    }
}
