package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ApkProject
import com.example.data.ProjectType
import com.example.data.PythonFramework
import com.example.data.SecurityStatus
import com.example.data.ServerHealthResult
import com.example.security.ScanReport
import com.example.security.SecurityScannerEngine
import com.example.ui.components.BuildServerSetupDialog
import com.example.ui.components.CodeBlockCard
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.WebViewPreviewDialog
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.DeepNavySurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VividPurple

@Composable
fun BuilderStudioScreen(
    initialType: ProjectType,
    currentUserId: String,
    configuredServerUrl: String,
    phpCheckResult: ServerHealthResult?,
    latestScanReport: ScanReport?,
    onTestPhpEndpoint: (String) -> Unit,
    onScanFileUri: (android.net.Uri) -> Unit,
    onSaveProject: (ApkProject) -> Unit,
    onExportBundle: (android.net.Uri, ApkProject, String?, String?) -> Unit,
    onSubmitCloudBuild: (ApkProject, String) -> Unit
) {
    val context = LocalContext.current
    val tabs = listOf(ProjectType.LINK, ProjectType.PHP, ProjectType.HTML, ProjectType.PYTHON)
    var selectedType by remember(initialType) {
        mutableStateOf(if (initialType in tabs) initialType else ProjectType.LINK)
    }

    var appName by remember { mutableStateOf("Pranto Web App") }
    var packageName by remember { mutableStateOf("com.prantovau.webapp") }
    var sourceUrl by remember { mutableStateOf("https://example.com") }
    var phpServerUrl by remember { mutableStateOf("https://api.example.com") }
    var htmlCode by remember {
        mutableStateOf(
            "<!DOCTYPE html>\n<html>\n<head><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">\n<style>body{background:#090d1f;color:#f1f5f9;font-family:sans-serif;padding:24px;}h1{color:#38bdf8;}</style>\n</head>\n<body>\n<h1>PRANTO VAU HTML App</h1>\n<p>Edit this HTML or upload a ZIP project.</p>\n</body>\n</html>"
        )
    }
    var pythonCode by remember {
        mutableStateOf(
            "from kivy.app import App\nfrom kivy.uix.boxlayout import BoxLayout\nfrom kivy.uix.label import Label\n\nclass MainApp(App):\n    def build(self):\n        layout = BoxLayout(orientation='vertical')\n        layout.add_widget(Label(text='PRANTO VAU Kivy App'))\n        return layout\n\nMainApp().run()"
        )
    }
    var pythonFramework by remember { mutableStateOf(PythonFramework.KIVY) }
    var splashEnabled by remember { mutableStateOf(true) }
    var navBarEnabled by remember { mutableStateOf(true) }
    var uploadedFileLabel by remember { mutableStateOf<String?>(null) }

    var showWebPreview by remember { mutableStateOf(false) }
    var showServerGuide by remember { mutableStateOf(false) }

    val openSourcePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            uploadedFileLabel = SecurityScannerEngine.resolveDisplayName(context, uri)
            onScanFileUri(uri)
        }
    }

    val currentProject = remember(
        selectedType, appName, packageName, sourceUrl, phpServerUrl,
        pythonFramework, splashEnabled, navBarEnabled, latestScanReport
    ) {
        ApkProject(
            userId = currentUserId,
            appName = appName.ifBlank { "Pranto App" },
            packageName = packageName.ifBlank { "com.prantovau.app" },
            projectType = selectedType.name,
            sourceUrl = sourceUrl,
            phpServerUrl = phpServerUrl,
            htmlEntryFile = "index.html",
            pythonFramework = if (selectedType == ProjectType.PYTHON) pythonFramework.name else PythonFramework.NONE.name,
            splashEnabled = splashEnabled,
            navigationBarEnabled = navBarEnabled,
            sourceFileCount = (latestScanReport?.filesScanned ?: 1).toLong(),
            securityStatus = when (latestScanReport?.riskLevel?.name) {
                "CRITICAL" -> SecurityStatus.BLOCKED.name
                "HIGH", "MEDIUM" -> SecurityStatus.WARNINGS.name
                "LOW" -> SecurityStatus.PASSED.name
                else -> SecurityStatus.NOT_SCANNED.name
            }
        )
    }

    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            onExportBundle(
                uri,
                currentProject,
                latestScanReport?.previewHtmlContent ?: htmlCode,
                pythonCode
            )
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ScrollableTabRow(
            selectedTabIndex = tabs.indexOf(selectedType),
            containerColor = DeepNavySurface,
            contentColor = ElectricBlue,
            edgePadding = 12.dp
        ) {
            tabs.forEach { type ->
                Tab(
                    selected = selectedType == type,
                    onClick = { selectedType = type },
                    text = { Text(type.label) },
                    modifier = Modifier.testTag("builder_tab_${type.name.lowercase()}")
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                SectionHeader(
                    title = selectedType.label,
                    subtitle = when (selectedType) {
                        ProjectType.LINK -> "Convert HTTPS websites into Android WebView projects"
                        ProjectType.PHP -> "Connect Android client APKs to secure HTTPS PHP APIs"
                        ProjectType.HTML -> "Package HTML/CSS/JS or ZIP projects with live preview"
                        ProjectType.PYTHON -> "Configure Kivy/Buildozer or BeeWare Android builds"
                        else -> ""
                    },
                    icon = Icons.Rounded.Code
                )
            }

            item {
                GlassCard {
                    OutlinedTextField(
                        value = appName,
                        onValueChange = { appName = it },
                        label = { Text("App Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("builder_app_name")
                    )
                    OutlinedTextField(
                        value = packageName,
                        onValueChange = { packageName = it },
                        label = { Text("Package Name (e.g. com.prantovau.myapp)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("builder_package_name")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Custom Splash & Loading Screen", color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = splashEnabled, onCheckedChange = { splashEnabled = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Show App Navigation Bar", color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = navBarEnabled, onCheckedChange = { navBarEnabled = it })
                    }
                }
            }

            when (selectedType) {
                ProjectType.LINK -> {
                    item {
                        GlassCard {
                            OutlinedTextField(
                                value = sourceUrl,
                                onValueChange = { sourceUrl = it },
                                label = { Text("Target Website URL (HTTPS required)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("link_url_input")
                            )
                            Button(
                                onClick = { showWebPreview = true },
                                modifier = Modifier.fillMaxWidth().testTag("link_preview_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = VividPurple)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Live WebView Preview")
                            }
                        }
                    }
                }

                ProjectType.PHP -> {
                    item {
                        GlassCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Info, contentDescription = null, tint = AmberWarning)
                                Text(
                                    "Important: PHP executes on a PHP 8.x HTTPS server (Nginx/Apache + PHP-FPM + MySQL). Standard Android APKs connect to your PHP backend via HTTPS APIs or WebView.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AmberWarning
                                )
                            }
                            OutlinedTextField(
                                value = phpServerUrl,
                                onValueChange = { phpServerUrl = it },
                                label = { Text("Remote PHP HTTPS Server URL") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("php_server_url_input")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onTestPhpEndpoint(phpServerUrl) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Test HTTPS API")
                                }
                                OutlinedButton(
                                    onClick = { openSourcePicker.launch(arrayOf("application/zip", "text/*", "*/*")) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.UploadFile, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Validate PHP ZIP")
                                }
                            }
                            if (phpCheckResult != null) {
                                StatusPill(
                                    label = phpCheckResult.message,
                                    color = if (phpCheckResult.reachable) EmeraldSuccess else AmberWarning
                                )
                            }
                            CodeBlockCard(
                                title = "PHP Server Deployment Guide",
                                code = "1. Deploy PHP ZIP to isolated HTTPS server (Nginx + PHP 8.3 FPM)\n2. Store DB credentials in server env vars (PDO prepared statements)\n3. Enable CORS & CSRF tokens; Android client connects via HTTPS."
                            )
                        }
                    }
                }

                ProjectType.HTML -> {
                    item {
                        GlassCard {
                            OutlinedButton(
                                onClick = { openSourcePicker.launch(arrayOf("application/zip", "text/html", "text/*", "*/*")) },
                                modifier = Modifier.fillMaxWidth().testTag("html_upload_button")
                            ) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(uploadedFileLabel?.let { "Uploaded: $it" } ?: "Upload HTML / CSS / JS or ZIP Project")
                            }
                            OutlinedTextField(
                                value = htmlCode,
                                onValueChange = { htmlCode = it },
                                label = { Text("Inline HTML Entry (index.html)") },
                                minLines = 5,
                                maxLines = 10,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = { showWebPreview = true },
                                modifier = Modifier.fillMaxWidth().testTag("html_preview_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = VividPurple)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Live HTML WebView Preview")
                            }
                        }
                    }
                }

                ProjectType.PYTHON -> {
                    item {
                        GlassCard {
                            Text("Select Python Android Framework", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                FilterChip(
                                    selected = pythonFramework == PythonFramework.KIVY,
                                    onClick = { pythonFramework = PythonFramework.KIVY },
                                    label = { Text("Kivy / Buildozer") }
                                )
                                FilterChip(
                                    selected = pythonFramework == PythonFramework.BEEWARE,
                                    onClick = { pythonFramework = PythonFramework.BEEWARE },
                                    label = { Text("BeeWare Briefcase") }
                                )
                            }
                            OutlinedButton(
                                onClick = { openSourcePicker.launch(arrayOf("application/zip", "text/x-python", "text/*", "*/*")) },
                                modifier = Modifier.fillMaxWidth().testTag("python_upload_button")
                            ) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(uploadedFileLabel?.let { "Scanned: $it" } ?: "Upload Python .py / .zip Source")
                            }
                            OutlinedTextField(
                                value = pythonCode,
                                onValueChange = { pythonCode = it },
                                label = { Text("main.py Source Preview") },
                                minLines = 5,
                                maxLines = 9,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (latestScanReport != null && latestScanReport.detectedDependencies.isNotEmpty()) {
                                CodeBlockCard(
                                    title = "Detected Python Dependencies",
                                    code = latestScanReport.detectedDependencies.joinToString(", ")
                                )
                            }
                        }
                    }
                }

                else -> {}
            }

            if (latestScanReport != null) {
                item {
                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = ElectricBlue)
                                Text("Pre-Build Security Scan", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            }
                            StatusPill(
                                label = "${latestScanReport.riskLevel.name} (${latestScanReport.findings.size})",
                                color = if (latestScanReport.findings.isEmpty()) EmeraldSuccess else AmberWarning
                            )
                        }
                        Text(latestScanReport.summaryText, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                }
            }

            // Pipeline Action Buttons (Real save, Real ZIP export, Real Cloud Build Server submit or setup dialog)
            item {
                GlassCard {
                    Text("Real Build & Export Pipeline", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSaveProject(currentProject) },
                            modifier = Modifier.weight(1f).testTag("builder_save_project")
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Save Cloud")
                        }
                        Button(
                            onClick = {
                                val slug = appName.lowercase().replace(Regex("[^a-z0-9]+"), "_").ifBlank { "pranto_app" }
                                exportZipLauncher.launch("${slug}_bundle.zip")
                            },
                            modifier = Modifier.weight(1f).testTag("builder_export_zip"),
                            colors = ButtonDefaults.buttonColors(containerColor = CobaltBlue)
                        ) {
                            Icon(Icons.Rounded.Archive, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Export ZIP")
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Button(
                        onClick = {
                            if (configuredServerUrl.isBlank()) {
                                showServerGuide = true
                            } else {
                                onSubmitCloudBuild(currentProject, configuredServerUrl)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("builder_cloud_compile"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (configuredServerUrl.isBlank()) DeepNavySurface else EmeraldSuccess
                        )
                    ) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (configuredServerUrl.isBlank()) "Configure Isolated Build Server for APK Compile"
                            else "Submit to Build Server (${configuredServerUrl.removePrefix("https://")})"
                        )
                    }
                }
            }
        }
    }

    if (showWebPreview) {
        val previewHtml = if (selectedType == ProjectType.HTML) {
            latestScanReport?.previewHtmlContent ?: htmlCode
        } else null
        val previewUrl = if (selectedType == ProjectType.LINK) sourceUrl else null
        WebViewPreviewDialog(
            title = appName.ifBlank { "Live Preview" },
            url = previewUrl,
            htmlContent = previewHtml,
            onDismiss = { showWebPreview = false }
        )
    }

    if (showServerGuide) {
        BuildServerSetupDialog(onDismiss = { showServerGuide = false })
    }
}
