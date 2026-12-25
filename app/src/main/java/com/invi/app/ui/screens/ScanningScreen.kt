package com.invi.app.ui.screens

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.invi.app.data.repository.ScanStage
import com.invi.app.ui.ScanUiState
import com.invi.app.ui.components.InfoBanner
import com.invi.app.ui.components.InviCard
import com.invi.app.ui.theme.InviEmerald
import com.invi.app.ui.theme.InviLavender
import com.invi.app.ui.theme.InviRose
import com.invi.app.ui.theme.InviRoseContainer
import com.invi.app.ui.theme.InviViolet

@Composable
fun ScanningScreen(
    scanState: ScanUiState,
    onRetry: () -> Unit,
    onPickAnother: () -> Unit,
    onCancel: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (scanState.errorMessage != null) "Scan Failed" else "Reading Invitation",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.SemiBold
            )
            IconButton(onClick = onCancel) {
                Icon(Icons.Rounded.Close, contentDescription = "Close")
            }
        }

        // Actual selected invitation image preview
        if (scanState.imageUri != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                AsyncImage(
                    model = scanState.imageUri,
                    contentDescription = "Selected invitation",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Real pipeline stage progress
        InviCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                ScanStage.entries.forEach { stage ->
                    val isDone = stage in scanState.completedStages
                    val isFailed = scanState.failedStage == stage
                    val isCurrent = scanState.isScanning && scanState.currentStage == stage

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                isDone -> Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = "Completed",
                                    tint = InviEmerald,
                                    modifier = Modifier.size(24.dp)
                                )
                                isFailed -> Icon(
                                    Icons.Rounded.ErrorOutline,
                                    contentDescription = "Failed",
                                    tint = InviRose,
                                    modifier = Modifier.size(24.dp)
                                )
                                isCurrent -> CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = InviLavender,
                                    strokeWidth = 2.5.dp
                                )
                                else -> Icon(
                                    Icons.Rounded.RadioButtonUnchecked,
                                    contentDescription = "Pending",
                                    tint = MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stage.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = when {
                                    isFailed -> InviRose
                                    isDone || isCurrent -> MaterialTheme.colorScheme.onSurface
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Text(
                                text = stage.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        if (scanState.queuedCount > 0) {
            Text(
                text = "${scanState.queuedCount} additional shared invitation(s) queued next.",
                style = MaterialTheme.typography.bodyMedium,
                color = InviLavender
            )
        }

        if (scanState.errorMessage != null) {
            InfoBanner(
                title = "Error during ${scanState.failedStage?.label ?: "scanning"}",
                message = scanState.errorMessage,
                icon = Icons.Rounded.ErrorOutline,
                tint = InviRose,
                containerColor = InviRoseContainer
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onRetry,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = InviViolet)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Retry")
                }
                OutlinedButton(
                    onClick = onPickAnother,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Choose Another")
                }
            }
        }
    }
}
