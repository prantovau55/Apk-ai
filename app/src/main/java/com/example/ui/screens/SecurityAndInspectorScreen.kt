package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.SecurityScan
import com.example.security.ApkMetadataReport
import com.example.security.ScanReport
import com.example.ui.components.CodeBlockCard
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.riskColor
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.DeepNavySurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VividPurple
import com.example.ui.viewmodel.UiState

@Composable
fun SecurityAndInspectorScreen(
    initialTab: Int = 0,
    scanReport: ScanReport?,
    isScanning: Boolean,
    aiSecurityAdvice: UiState<String>,
    scanHistory: List<SecurityScan>,
    apkMetadataState: UiState<ApkMetadataReport?>,
    onScanFileUri: (Uri) -> Unit,
    onScanSnippet: (String, String, String) -> Unit,
    onRequestAiSecurityReview: () -> Unit,
    onInspectApkUri: (Uri) -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var snippetText by remember { mutableStateOf("") }
    var snippetType by remember { mutableStateOf("php") }

    val scanPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onScanFileUri(uri)
    }

    val apkPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onInspectApkUri(uri)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = DeepNavySurface,
            contentColor = ElectricBlue
        ) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Security Scanner") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("APK Info Viewer") })
        }

        if (selectedTab == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    SectionHeader(
                        title = "APK & Source Security Scanner",
                        subtitle = "Checks ZIP Slip traversal, ZIP bombs, hardcoded secrets, PHP/JS/Python flaws",
                        icon = Icons.Rounded.Security
                    )
                }

                item {
                    GlassCard {
                        Button(
                            onClick = { scanPicker.launch(arrayOf("application/zip", "application/vnd.android.package-archive", "text/*", "*/*")) },
                            enabled = !isScanning,
                            modifier = Modifier.fillMaxWidth().testTag("scanner_pick_file"),
                            colors = ButtonDefaults.buttonColors(containerColor = CobaltBlue)
                        ) {
                            if (isScanning) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = TextPrimary, strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Scanning Archive...")
                            } else {
                                Icon(Icons.Rounded.FileOpen, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Scan APK / ZIP / PHP / HTML / Python File")
                            }
                        }
                        OutlinedTextField(
                            value = snippetText,
                            onValueChange = { snippetText = it },
                            label = { Text("Or paste PHP / HTML / Python code to audit") },
                            minLines = 3,
                            maxLines = 6,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("php", "html", "py").forEach { ext ->
                                OutlinedButton(
                                    onClick = {
                                        snippetType = ext
                                        if (snippetText.isNotBlank()) {
                                            onScanSnippet("snippet.$ext", ext, snippetText)
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Scan .$ext")
                                }
                            }
                        }
                    }
                }

                if (scanReport != null) {
                    item {
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(scanReport.targetName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                    Text(
                                        "Files: ${scanReport.filesScanned} • ZIP Slip Check: ${if (scanReport.passedZipSlipCheck) "PASSED" else "FAILED"}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                }
                                StatusPill(scanReport.riskLevel.name, riskColor(scanReport.riskLevel.name))
                            }
                            CodeBlockCard(title = "Findings Report", code = scanReport.summaryText)

                            Button(
                                onClick = onRequestAiSecurityReview,
                                enabled = aiSecurityAdvice !is UiState.Loading,
                                modifier = Modifier.fillMaxWidth().testTag("scanner_ai_review"),
                                colors = ButtonDefaults.buttonColors(containerColor = VividPurple)
                            ) {
                                if (aiSecurityAdvice is UiState.Loading) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = TextPrimary, strokeWidth = 2.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Running Gemini Security Audit...")
                                } else {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Deep AI Remediation Advice")
                                }
                            }

                            when (aiSecurityAdvice) {
                                is UiState.Success -> if (aiSecurityAdvice.data.isNotBlank()) {
                                    CodeBlockCard(title = "Gemini AI Security Recommendations", code = aiSecurityAdvice.data)
                                }
                                is UiState.Error -> {
                                    Text(aiSecurityAdvice.message, color = CrimsonError, style = MaterialTheme.typography.bodyMedium)
                                }
                                else -> {}
                            }
                        }
                    }
                }

                if (scanHistory.isNotEmpty()) {
                    item {
                        Text("Recent Cloud Scan History", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }
                    items(scanHistory, key = { it.id }) { scan ->
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(scan.targetName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                    Text("${scan.targetType} • ${scan.findingsCount} finding(s)", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                }
                                StatusPill(scan.riskLevel, riskColor(scan.riskLevel))
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    SectionHeader(
                        title = "APK Information Viewer",
                        subtitle = "Inspect manifest, SDK levels, permissions, DEX count, ABIs & signing SHA-256",
                        icon = Icons.Rounded.Info
                    )
                }

                item {
                    GlassCard {
                        Button(
                            onClick = { apkPicker.launch(arrayOf("application/vnd.android.package-archive", "*/*")) },
                            modifier = Modifier.fillMaxWidth().testTag("inspector_pick_apk"),
                            colors = ButtonDefaults.buttonColors(containerColor = CobaltBlue)
                        ) {
                            Icon(Icons.Rounded.FileOpen, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Select .APK File to Inspect")
                        }
                    }
                }

                when (apkMetadataState) {
                    is UiState.Loading -> {
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp))
                                Text("Parsing AndroidManifest.xml & APK signatures...", color = TextSecondary)
                            }
                        }
                    }
                    is UiState.Error -> {
                        item {
                            GlassCard {
                                Text("APK Inspection Error", color = CrimsonError, style = MaterialTheme.typography.titleMedium)
                                Text(apkMetadataState.message, color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    is UiState.Success -> {
                        val info = apkMetadataState.data
                        if (info == null) {
                            item {
                                GlassCard {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = ElectricBlue)
                                        Text(
                                            "Pick any real .apk archive from your device to view its package ID, minSdk/targetSdk, requested permissions, native ABIs, and cryptographic signing fingerprint.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextSecondary
                                        )
                                    }
                                }
                            }
                        } else {
                            item {
                                GlassCard {
                                    Text(info.appLabel, style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                                    Text(info.packageName, style = MaterialTheme.typography.labelMedium, color = ElectricBlue)
                                    Text(
                                        "Version: ${info.versionName} (${info.versionCode}) • minSdk ${info.minSdk} / targetSdk ${info.targetSdk}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                    Text(
                                        "Size: ${info.fileSizeBytes / 1024} KB • DEX files: ${info.dexCount} • Archive entries: ${info.totalArchiveEntries}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                    if (info.nativeAbis.isNotEmpty()) {
                                        StatusPill("Native ABIs: ${info.nativeAbis.joinToString(", ")}", EmeraldSuccess)
                                    }
                                    CodeBlockCard(title = "APK File SHA-256", code = info.apkSha256)
                                    CodeBlockCard(title = "Signing Certificate SHA-256", code = info.signingCertSha256)
                                    CodeBlockCard(
                                        title = "Requested Permissions (${info.requestedPermissions.size})",
                                        code = if (info.requestedPermissions.isEmpty()) "None" else info.requestedPermissions.joinToString("\n")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
