package com.rupeeorbit.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rupeeorbit.app.ui.components.SoftCard
import com.rupeeorbit.app.ui.theme.LocalOrbitTokens
import kotlinx.coroutines.launch

private data class GuideHighlight(
    val icon: ImageVector,
    val title: String,
    val description: String
)

private data class GuidePage(
    val badge: String,
    val title: String,
    val subtitle: String,
    val heroIcon: ImageVector,
    val gradient: List<Color>,
    val highlights: List<GuideHighlight>
)

private val guidePages = listOf(
    GuidePage(
        badge = "WELCOME TO RUPEEORBIT",
        title = "100% Private Finance Tracker",
        subtitle = "Your financial data never touches any third-party server — everything stays strictly on your phone or your own Google Drive.",
        heroIcon = Icons.Rounded.VerifiedUser,
        gradient = listOf(Color(0xFF0F172A), Color(0xFF1E3A8A)),
        highlights = listOf(
            GuideHighlight(
                Icons.Rounded.Lock,
                "On-Device Storage",
                "All accounts, transactions, debts, and budgets live privately inside your phone."
            ),
            GuideHighlight(
                Icons.Rounded.VisibilityOff,
                "1-Tap Privacy Eye",
                "Tap the Eye icon on Home, Accounts, or Analysis anytime to hide or unhide all amounts globally."
            ),
            GuideHighlight(
                Icons.Rounded.Palette,
                "3 Flagship Themes",
                "Switch instantly between Pure Pearl, Obsidian Pro, and Royal Slate from Home or Settings."
            )
        )
    ),
    GuidePage(
        badge = "EFFORTLESS TRACKING",
        title = "Auto Bank SMS & Voice Entry",
        subtitle = "Log transactions automatically from Bank/UPI SMS or simply speak them hands-free.",
        heroIcon = Icons.Rounded.Sms,
        gradient = listOf(Color(0xFF4C1D95), Color(0xFF7C3AED)),
        highlights = listOf(
            GuideHighlight(
                Icons.Rounded.AutoAwesome,
                "Smart Bank SMS Reader",
                "Tap Sync SMS on Home to auto-log Bank, UPI, Credit Card, and Loan EMI alerts while blocking promo/offer spam."
            ),
            GuideHighlight(
                Icons.Rounded.Mic,
                "Voice-to-Transaction",
                "Tap the Mic icon and say e.g. \"Record 30 rupees for Food & Dining in Credit Card\" to pre-fill instantly."
            ),
            GuideHighlight(
                Icons.Rounded.CheckCircleOutline,
                "Duplicate Merge Review",
                "Imported a CSV and synced SMS? Review & merge matching UPI Ref or same-time entries safely with confirmation."
            )
        )
    ),
    GuidePage(
        badge = "COMPLETE MONEY MAP",
        title = "Banks, Cards, Loans & Wallets",
        subtitle = "Track every rupee across all 5 account categories with live balances and billing cycles.",
        heroIcon = Icons.Rounded.AccountBalance,
        gradient = listOf(Color(0xFF064E3B), Color(0xFF059669)),
        highlights = listOf(
            GuideHighlight(
                Icons.Rounded.CreditCard,
                "Credit Card Cycles & Reminders",
                "Set Statement & Payment Due dates — RupeeOrbit alerts you daily starting 3 days before due date (auto-skips if paid)."
            ),
            GuideHighlight(
                Icons.Rounded.RequestQuote,
                "Loan Accounts & EMI Transfers",
                "Track remaining loan principal and log monthly EMIs cleanly as Bank → Loan transfers."
            ),
            GuideHighlight(
                Icons.Rounded.SwapHoriz,
                "Account Detail & Filters",
                "Tap any account to filter by Cycle, Week, Month, Year, Custom dates, Expense, Income, or Transfers."
            )
        )
    ),
    GuidePage(
        badge = "SMART INSIGHTS & BUDGETS",
        title = "Analysis, Merchants & Budgets",
        subtitle = "Understand where every rupee goes with interactive charts, drill-downs, and spending limits.",
        heroIcon = Icons.Rounded.BarChart,
        gradient = listOf(Color(0xFF7C2D12), Color(0xFFEA580C)),
        highlights = listOf(
            GuideHighlight(
                Icons.Rounded.PieChart,
                "Categories & Merchants Drill-Down",
                "Tap any Category or Merchant in Analysis to view and edit every transaction behind that number."
            ),
            GuideHighlight(
                Icons.AutoMirrored.Rounded.ShowChart,
                "Interactive Curve & Bar Trends",
                "Switch between Curve and Bars and slide your finger across the chart to inspect exact daily totals."
            ),
            GuideHighlight(
                Icons.Rounded.AccountBalanceWallet,
                "Overall & Category Budgets",
                "Set limits per category in More → Budgets with live alerts if category totals exceed your monthly budget."
            )
        )
    ),
    GuidePage(
        badge = "SAFE & PORTABLE",
        title = "Google Drive Backup & CSV",
        subtitle = "Never lose your history when switching phones — plus import statements or track Debts & EMIs.",
        heroIcon = Icons.Rounded.CloudDone,
        gradient = listOf(Color(0xFF1E1B4B), Color(0xFF2563EB)),
        highlights = listOf(
            GuideHighlight(
                Icons.Rounded.CloudUpload,
                "Daily 8:00 AM Drive Auto-Backup",
                "Sign in with Google and tap Backup now — RupeeOrbit creates 'Rupee Orbit Wallet Backup' in your personal Google Drive and syncs daily."
            ),
            GuideHighlight(
                Icons.Rounded.TableChart,
                "CSV Import & Export",
                "Export all transactions to CSV anytime or import reconciled bank/card statement CSVs in 1 tap."
            ),
            GuideHighlight(
                Icons.Rounded.Handshake,
                "Debts, Scheduled EMIs & Calendar",
                "Track money lent/borrowed with reminders, auto-record monthly EMIs, and check daily Green/Red Calendar tiles in More."
            )
        )
    )
)

@Composable
fun OnboardingGuideScreen(
    isFirstRun: Boolean,
    onFinish: () -> Unit
) {
    val tokens = LocalOrbitTokens.current
    val pagerState = rememberPagerState(pageCount = { guidePages.size })
    val scope = rememberCoroutineScope()
    val isLastPage = pagerState.currentPage == guidePages.lastIndex

    BackHandler(enabled = true) {
        if (pagerState.currentPage > 0) {
            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
        } else {
            onFinish()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color.Transparent
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(tokens.bgBrush)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Bar: Step counter + Skip / Close
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = tokens.pillTrackBg
                ) {
                    Text(
                        text = "${pagerState.currentPage + 1} of ${guidePages.size}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = tokens.navActiveTint,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                TextButton(onClick = onFinish) {
                    Text(
                        text = if (isFirstRun) "Skip" else "Close",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Swipeable Pages
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            ) { pageIndex ->
                val page = guidePages[pageIndex]
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Hero Gradient Card
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(Brush.linearGradient(page.gradient))
                            .padding(22.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color.White.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = page.heroIcon,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            Text(
                                text = page.badge,
                                style = MaterialTheme.typography.labelSmall,
                                letterSpacing = 1.4.sp,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                            Text(
                                text = page.title,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Black,
                                color = Color.White,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = page.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.88f),
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    // Feature Highlight Cards
                    page.highlights.forEach { item ->
                        SoftCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(page.gradient.last().copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = null,
                                        tint = page.gradient.last(),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = item.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Navigation: Dots + Back / Next / Get Started
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(guidePages.size) { i ->
                        val active = i == pagerState.currentPage
                        Box(
                            modifier = Modifier
                                .height(7.dp)
                                .width(if (active) 24.dp else 7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary
                                    else tokens.cardBorder
                                )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (pagerState.currentPage > 0) {
                        OutlinedButton(
                            onClick = {
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, tokens.cardBorder),
                            modifier = Modifier.height(50.dp)
                        ) {
                            Text("Back", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Button(
                        onClick = {
                            if (isLastPage) {
                                onFinish()
                            } else {
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Text(
                            text = if (isLastPage) {
                                if (isFirstRun) "Get Started" else "Done"
                            } else "Next",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        if (!isLastPage) {
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
