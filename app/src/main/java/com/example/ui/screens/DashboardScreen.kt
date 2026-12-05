package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Html
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ApkProject
import com.example.data.BuildJob
import com.example.data.ProjectType
import com.example.data.SecurityScan
import com.example.data.UserProfile
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VividPurple

data class DashboardTool(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val onClick: () -> Unit
)

@Composable
fun DashboardScreen(
    userProfile: UserProfile?,
    projects: List<ApkProject>,
    builds: List<BuildJob>,
    scans: List<SecurityScan>,
    onOpenBuilder: (ProjectType) -> Unit,
    onOpenCustomization: () -> Unit,
    onOpenAiBuilder: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenInspector: () -> Unit,
    onOpenProjects: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenAdmin: () -> Unit
) {
    val tools = listOf(
        DashboardTool("link", "Link to APK", "Website URL to WebView", Icons.Rounded.Language, ElectricBlue) {
            onOpenBuilder(ProjectType.LINK)
        },
        DashboardTool("php", "PHP to APK", "PHP backend HTTPS client", Icons.Rounded.Storage, VividPurple) {
            onOpenBuilder(ProjectType.PHP)
        },
        DashboardTool("html", "HTML to APK", "Web ZIP + Live Preview", Icons.Rounded.Html, CyanGlow) {
            onOpenBuilder(ProjectType.HTML)
        },
        DashboardTool("python", "Python to APK", "Kivy / BeeWare Spec", Icons.Rounded.Code, EmeraldSuccess) {
            onOpenBuilder(ProjectType.PYTHON)
        },
        DashboardTool("custom", "APK Customize", "Icons, colors & manifest", Icons.Rounded.Tune, AmberWarning) {
            onOpenCustomization()
        },
        DashboardTool("scanner", "Security Scan", "ZIP slip & code audit", Icons.Rounded.Security, ElectricBlue) {
            onOpenScanner()
        },
        DashboardTool("ai", "AI APK Builder", "Gemini code & fixes", Icons.Rounded.AutoAwesome, VividPurple) {
            onOpenAiBuilder()
        },
        DashboardTool("info", "APK Info Viewer", "Certs, SDK & manifest", Icons.Rounded.Info, CyanGlow) {
            onOpenInspector()
        },
        DashboardTool("projects", "My Projects", "Manage cloud workspaces", Icons.Rounded.FolderCopy, CobaltBlue) {
            onOpenProjects()
        },
        DashboardTool("downloads", "Build & Downloads", "Build history & APKs", Icons.Rounded.CloudDownload, EmeraldSuccess) {
            onOpenDownloads()
        }
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .border(1.dp, OutlineSubtle, RoundedCornerShape(22.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_pranto_hero),
                    contentDescription = stringResource(R.string.cd_hero_banner),
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    ObsidianBg.copy(alpha = 0.94f),
                                    ObsidianBg.copy(alpha = 0.60f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            label = if (userProfile?.role == "ADMIN") "ADMIN WORKSPACE" else "PRANTO VAU STUDIO",
                            color = ElectricBlue
                        )
                        val serverConfigured = !userProfile?.buildServerUrl.isNullOrBlank()
                        StatusPill(
                            label = if (serverConfigured) "SERVER LINKED" else "LOCAL BUNDLE MODE",
                            color = if (serverConfigured) EmeraldSuccess else AmberWarning
                        )
                    }
                    Column {
                        Text(
                            text = "Welcome to PRANTO VAU",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Signed in as ${userProfile?.displayName?.ifBlank { "Developer" } ?: "Developer"} • Ready to build & audit APKs",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Live metrics row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricTile(
                    label = "Projects",
                    value = projects.size.toString(),
                    accent = ElectricBlue,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Builds",
                    value = builds.size.toString(),
                    accent = VividPurple,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Scans",
                    value = scans.size.toString(),
                    accent = EmeraldSuccess,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            SectionHeader(
                title = "APK Builder Suite",
                subtitle = "Select a functional builder, analyzer, or AI workspace"
            )
        }

        // 2-column tool grid inside LazyColumn
        items(tools.chunked(2).size) { rowIndex ->
            val pair = tools.chunked(2)[rowIndex]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                pair.forEach { tool ->
                    ToolCard(
                        tool = tool,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        // Admin Panel Quick Access Card
        item {
            GlassCard(
                modifier = Modifier.testTag("dashboard_admin_card"),
                onClick = onOpenAdmin
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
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
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(VividPurple.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = VividPurple)
                        }
                        Column {
                            Text("Admin Control Center", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(
                                "Users, build server monitor, security policies & audit logs",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                    StatusPill(
                        label = if (userProfile?.role == "ADMIN") "OPEN" else "RBAC",
                        color = if (userProfile?.role == "ADMIN") EmeraldSuccess else AmberWarning
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(CardSurface)
            .border(1.dp, OutlineSubtle, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(value, style = MaterialTheme.typography.headlineMedium, color = accent, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
    }
}

@Composable
private fun ToolCard(
    tool: DashboardTool,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(CardSurface, CardSurface.copy(alpha = 0.78f))
                )
            )
            .border(1.dp, OutlineSubtle, RoundedCornerShape(18.dp))
            .clickable(onClick = tool.onClick)
            .padding(14.dp)
            .testTag("tool_${tool.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(tool.accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = tool.icon,
                contentDescription = tool.title,
                tint = tool.accent,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = tool.title,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = tool.subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
