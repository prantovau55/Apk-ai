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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ApkProject
import com.example.data.BuildJob
import com.example.data.BuildStatus
import com.example.data.ServerHealthResult
import com.example.ui.components.BuildServerSetupDialog
import com.example.ui.components.CodeBlockCard
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.DeepNavySurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VividPurple

@Composable
fun ProjectsAndDownloadsScreen(
    initialTab: Int = 0,
    projects: List<ApkProject>,
    builds: List<BuildJob>,
    configuredServerUrl: String,
    serverHealth: ServerHealthResult?,
    onSaveServerUrl: (String) -> Unit,
    onCheckServerHealth: (String) -> Unit,
    onEditProject: (ApkProject) -> Unit,
    onDeleteProject: (String) -> Unit,
    onExportProjectZip: (Uri, ApkProject) -> Unit,
    onSubmitBuild: (ApkProject, String) -> Unit,
    onRefreshBuild: (BuildJob) -> Unit,
    onDownloadBuiltApk: (BuildJob, Uri) -> Unit
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var serverUrlInput by remember(configuredServerUrl) { mutableStateOf(configuredServerUrl) }
    var pendingExportProject by remember { mutableStateOf<ApkProject?>(null) }
    var pendingDownloadBuild by remember { mutableStateOf<BuildJob?>(null) }
    var showSetupDialog by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val target = pendingExportProject
        if (uri != null && target != null) {
            onExportProjectZip(uri, target)
        }
        pendingExportProject = null
    }

    val downloadApkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
    ) { uri ->
        val target = pendingDownloadBuild
        if (uri != null && target != null) {
            onDownloadBuiltApk(target, uri)
        }
        pendingDownloadBuild = null
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = DeepNavySurface,
            contentColor = ElectricBlue
        ) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("My Projects (${projects.size})") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Build & Downloads (${builds.size})") })
        }

        if (selectedTab == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    SectionHeader(
                        title = "APK Project Manager",
                        subtitle = "Edit, export Gradle/Buildozer ZIPs, or submit builds",
                        icon = Icons.Rounded.FolderCopy
                    )
                }

                if (projects.isEmpty()) {
                    item {
                        GlassCard {
                            Text("No saved projects yet", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(
                                "Use Link to APK, PHP, HTML, Python, or AI APK Builder to create and save your first project.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                } else {
                    items(projects, key = { it.id }) { project ->
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(project.appName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                    Text("${project.packageName} • v${project.versionName}", style = MaterialTheme.typography.labelMedium, color = ElectricBlue)
                                }
                                StatusPill(project.projectType, VividPurple)
                            }
                            if (project.description.isNotBlank()) {
                                Text(project.description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { onEditProject(project) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Customize")
                                }
                                Button(
                                    onClick = {
                                        pendingExportProject = project
                                        val slug = project.appName.lowercase().replace(Regex("[^a-z0-9]+"), "_").ifBlank { "app" }
                                        exportLauncher.launch("${slug}_bundle.zip")
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = CobaltBlue)
                                ) {
                                    Icon(Icons.Rounded.Archive, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("ZIP")
                                }
                                IconButton(onClick = { onDeleteProject(project.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete project", tint = CrimsonError)
                                }
                            }
                            if (configuredServerUrl.isNotBlank()) {
                                OutlinedButton(
                                    onClick = { onSubmitBuild(project, configuredServerUrl) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Compile APK on Build Server")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    SectionHeader(
                        title = "Build History & APK Downloads",
                        subtitle = "Real cloud build server status, logs & SHA-256 verified APK downloads",
                        icon = Icons.Rounded.CloudDownload
                    )
                }

                item {
                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Isolated Cloud Build Server", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            IconButton(onClick = { showSetupDialog = true }) {
                                Icon(Icons.Rounded.HelpOutline, contentDescription = "Build server setup instructions", tint = ElectricBlue)
                            }
                        }
                        OutlinedTextField(
                            value = serverUrlInput,
                            onValueChange = { serverUrlInput = it },
                            label = { Text("HTTPS Build Server URL (e.g. https://build.yourdomain.com)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("downloads_server_url_input")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onSaveServerUrl(serverUrlInput) },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = CobaltBlue)
                            ) {
                                Text("Save Server URL")
                            }
                            OutlinedButton(
                                onClick = { onCheckServerHealth(serverUrlInput) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Ping Health")
                            }
                        }
                        if (serverHealth != null) {
                            StatusPill(
                                label = serverHealth.message,
                                color = if (serverHealth.reachable) EmeraldSuccess else AmberWarning
                            )
                        }
                    }
                }

                if (builds.isEmpty()) {
                    item {
                        GlassCard {
                            Text("No build records yet", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(
                                "Export a real project ZIP bundle or connect an HTTPS Docker build server to compile and download signed APKs.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                } else {
                    items(builds, key = { it.id }) { job ->
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(job.appName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                    Text("${job.packageName} • ${job.buildType}", style = MaterialTheme.typography.labelMedium, color = ElectricBlue)
                                }
                                val pillColor = when (job.status) {
                                    BuildStatus.COMPLETED.name, BuildStatus.CONFIGURED.name -> EmeraldSuccess
                                    BuildStatus.FAILED.name -> CrimsonError
                                    else -> AmberWarning
                                }
                                StatusPill(job.status, pillColor)
                            }

                            LinearProgressIndicator(
                                progress = { (job.progressPercent.coerceIn(0L, 100L) / 100f) },
                                modifier = Modifier.fillMaxWidth(),
                                color = ElectricBlue
                            )

                            if (job.logSummary.isNotBlank()) {
                                CodeBlockCard(title = "Build Logs", code = job.logSummary)
                            }
                            if (job.errorMessage.isNotBlank()) {
                                Text(job.errorMessage, style = MaterialTheme.typography.bodyMedium, color = CrimsonError)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (job.remoteJobId.isNotBlank() && job.remoteJobId != "local-bundle" &&
                                    job.status !in setOf(BuildStatus.COMPLETED.name, BuildStatus.FAILED.name)
                                ) {
                                    OutlinedButton(
                                        onClick = { onRefreshBuild(job) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Refresh Status")
                                    }
                                }
                                if (job.status == BuildStatus.COMPLETED.name && job.apkDownloadUrl.startsWith("https://")) {
                                    Button(
                                        onClick = {
                                            pendingDownloadBuild = job
                                            val slug = job.appName.lowercase().replace(Regex("[^a-z0-9]+"), "_").ifBlank { "app" }
                                            downloadApkLauncher.launch("${slug}.apk")
                                        },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess)
                                    ) {
                                        Icon(Icons.Rounded.CloudDownload, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Download Verified APK")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSetupDialog) {
        BuildServerSetupDialog(onDismiss = { showSetupDialog = false })
    }
}
