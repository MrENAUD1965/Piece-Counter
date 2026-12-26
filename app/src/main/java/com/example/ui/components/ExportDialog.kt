package com.example.ui.components

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.CountRecord
import com.example.data.CountRepository
import com.example.data.PdfExporter
import com.example.ui.theme.AmberGold
import com.example.ui.theme.DarkBgCard
import com.example.ui.theme.DarkBgSurface
import com.example.ui.theme.DarkBorder
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VividCoral
import java.io.ByteArrayOutputStream

@Composable
fun ExportDialog(
    record: CountRecord,
    repository: CountRepository,
    onDismiss: () -> Unit,
    onRequestSaveFile: (content: String, mimeType: String, suggestedName: String) -> Unit,
    onRequestSavePdf: (pdfBytes: ByteArray, suggestedName: String) -> Unit
) {
    val context = LocalContext.current
    var selectedFormat by remember { mutableStateOf("PDF") }

    val csvContent = remember(record) { repository.exportSingleToCsv(record) }
    val jsonContent = remember(record) { repository.exportToJson(listOf(record)) }
    val shareText = remember(record) { repository.formatShareText(record) }

    val pdfBytes = remember(record) {
        val out = ByteArrayOutputStream()
        try {
            PdfExporter.generatePdfReport(record, out)
        } catch (_: Exception) {}
        out.toByteArray()
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .border(1.dp, DarkBorder, RoundedCornerShape(24.dp))
                .testTag("export_dialog"),
            color = DarkBgSurface,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FileDownload,
                            contentDescription = null,
                            tint = NeonCyan,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = "Export Report & Cloud Save",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Record Summary Card
                Surface(
                    color = DarkBgCard,
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, DarkBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        Text(
                            text = record.title,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "${record.totalCount} pieces",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = NeonCyan
                            )
                            Text(text = "•", color = TextSecondary)
                            Text(
                                text = record.categoryFilter,
                                fontSize = 13.sp,
                                color = TextSecondary
                            )
                            Text(text = "•", color = TextSecondary)
                            Text(
                                text = record.formattedShortDate,
                                fontSize = 13.sp,
                                color = TextSecondary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "SELECT EXPORT FORMAT",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                    color = TextSecondary
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Format Selector Cards (PDF, CSV, JSON)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExportFormatCard(
                        title = "PDF Report",
                        subtitle = "Drive / OneDrive",
                        icon = Icons.Default.PictureAsPdf,
                        accentColor = VividCoral,
                        isSelected = selectedFormat == "PDF",
                        onClick = { selectedFormat = "PDF" },
                        modifier = Modifier.weight(1f)
                    )
                    ExportFormatCard(
                        title = "CSV Spreadsheet",
                        subtitle = "Excel / Sheets",
                        icon = Icons.Default.Description,
                        accentColor = EmeraldGreen,
                        isSelected = selectedFormat == "CSV",
                        onClick = { selectedFormat = "CSV" },
                        modifier = Modifier.weight(1f)
                    )
                    ExportFormatCard(
                        title = "JSON File",
                        subtitle = "API / Dropbox",
                        icon = Icons.Default.Terminal,
                        accentColor = AmberGold,
                        isSelected = selectedFormat == "JSON",
                        onClick = { selectedFormat = "JSON" },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Preview Box
                Text(
                    text = "PREVIEW & CLOUD DESTINATION",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                    color = DarkBgCard,
                    shape = RoundedCornerShape(8.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, DarkBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val previewText = when (selectedFormat) {
                        "PDF" -> "Professional PDF Inspection Report\nIncludes summary stats, notes, and full item coordinates table.\nSupports saving directly to Downloads, Google Drive, Microsoft OneDrive, Dropbox & Files."
                        "CSV" -> csvContent.lines().take(3).joinToString("\n") + "\n..."
                        else -> jsonContent.lines().take(4).joinToString("\n") + "\n..."
                    }
                    Text(
                        text = previewText,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = TextSecondary,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Share Sheet (Google Drive, OneDrive, Dropbox, Gmail, WhatsApp etc.)
                    OutlinedButton(
                        onClick = {
                            shareTextIntent(context, shareText)
                            onDismiss()
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonCyan),
                        border = androidx.compose.foundation.BorderStroke(1.dp, NeonCyan.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("share_summary_button")
                    ) {
                        Icon(imageVector = Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cloud / Share")
                    }

                    // Save / Download to device or cloud drive via SAF
                    Button(
                        onClick = {
                            val sanitizedTitle = record.title.replace("\\s+".toRegex(), "_")
                            when (selectedFormat) {
                                "PDF" -> onRequestSavePdf(pdfBytes, "piece_report_${sanitizedTitle}.pdf")
                                "CSV" -> onRequestSaveFile(csvContent, "text/csv", "piece_count_${sanitizedTitle}.csv")
                                else -> onRequestSaveFile(jsonContent, "application/json", "piece_count_${sanitizedTitle}.json")
                            }
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NeonCyan),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("download_export_button")
                    ) {
                        Icon(imageVector = Icons.Default.Download, contentDescription = null, tint = DarkBgSurface, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save to Drive", color = DarkBgSurface, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ExportFormatCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: androidx.compose.ui.graphics.Color,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) accentColor.copy(alpha = 0.15f) else DarkBgCard,
        border = androidx.compose.foundation.BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) accentColor else DarkBorder
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) accentColor else TextSecondary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = title,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (isSelected) TextPrimary else TextSecondary
            )
            Text(
                text = subtitle,
                fontSize = 9.sp,
                color = TextSecondary
            )
        }
    }
}

private fun shareTextIntent(context: Context, text: String) {
    val sendIntent = Intent().apply {
        action = Intent.ACTION_SEND
        putExtra(Intent.EXTRA_TEXT, text)
        type = "text/plain"
    }
    val shareIntent = Intent.createChooser(sendIntent, "Save or Share to Drive / OneDrive / Dropbox")
    context.startActivity(shareIntent)
}
