package com.rupeeorbit.app.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rupeeorbit.app.ui.theme.LocalOrbitTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceEntrySheet(
    onDismiss: () -> Unit,
    onStartListening: () -> Unit,
    onTrySamplePhrase: (String) -> Unit
) {
    val tokens = LocalOrbitTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val examples = listOf(
        "Record 30 rupees for Food & Dining in Credit Card ICICI Coral",
        "Spent 450 on Swiggy from HDFC Savings",
        "Received 50000 as salary in SBI Salary"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.cardBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Voice Transaction (English)",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            // Prominent Mic Button right at the top so it is NEVER hidden!
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(tokens.fabBrush)
                    .clickable(onClick = onStartListening),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = "Tap Mic to Speak",
                    tint = tokens.fabIconTint,
                    modifier = Modifier.size(34.dp)
                )
            }
            Text(
                text = "Tap mic to speak",
                style = MaterialTheme.typography.titleMedium,
                color = tokens.navActiveTint
            )
            Text(
                text = "Speak amount, category & account — RupeeOrbit fills everything automatically.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            // Compact Example Prompts (tappable to test too!)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = tokens.pillTrackBg,
                border = BorderStroke(0.8.dp, tokens.cardBorder)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "TRY SAYING (OR TAP AN EXAMPLE)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    examples.forEach { sample ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onTrySamplePhrase(sample) },
                            shape = RoundedCornerShape(10.dp),
                            color = tokens.cardBg,
                            border = BorderStroke(0.8.dp, tokens.cardBorder)
                        ) {
                            Text(
                                text = "\"$sample\"",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
