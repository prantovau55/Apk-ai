package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.AuditLogEntry
import com.example.data.ServerHealthResult
import com.example.data.ServerSettings
import com.example.data.UserProfile
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VividPurple
import com.example.ui.viewmodel.UiState

@Composable
fun AdminPanelScreen(
    userProfile: UserProfile?,
    adminUsersState: UiState<List<UserProfile>>,
    globalSettingsState: UiState<ServerSettings?>,
    auditLogs: List<AuditLogEntry>,
    serverHealth: ServerHealthResult?,
    onRefreshAdminUsers: () -> Unit,
    onToggleUserSuspension: (UserProfile) -> Unit,
    onSaveGlobalSettings: (ServerSettings) -> Unit,
    onPingBuildServer: (String) -> Unit
) {
    val isAdmin = userProfile?.role == "ADMIN"

    LaunchedEffect(isAdmin) {
        if (isAdmin) {
            onRefreshAdminUsers()
        }
    }

    val existingSettings = (globalSettingsState as? UiState.Success)?.data ?: ServerSettings()
    var defaultServerUrl by remember(existingSettings) { mutableStateOf(existingSettings.defaultBuildServerUrl) }
    var enforceHttps by remember(existingSettings) { mutableStateOf(existingSettings.enforceHttpsOnly) }
    var maxUploadMb by remember(existingSettings) { mutableStateOf(existingSettings.maxUploadSizeMb.toString()) }
    var rateLimit by remember(existingSettings) { mutableStateOf(existingSettings.rateLimitPerMinute.toString()) }
    var maintenanceMode by remember(existingSettings) { mutableStateOf(existingSettings.maintenanceMode) }
    var minAppVersion by remember(existingSettings) { mutableStateOf(existingSettings.minSupportedAppVersion) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Admin Control Panel",
                subtitle = "Zero-trust RBAC management, security policies & audit trails",
                icon = Icons.Rounded.AdminPanelSettings
            )
        }

        if (!isAdmin) {
            item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = AmberWarning)
                        Text("Admin Access Restricted (RBAC)", style = MaterialTheme.typography.titleMedium, color = AmberWarning)
                    }
                    Text(
                        "Your account (${userProfile?.email.orEmpty()}) has standard USER permissions. Firestore security rules reject administrative mutations from non-admin accounts.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        } else {
            // Global Security & Build Server Settings
            item {
                GlassCard {
                    Text("Security & Build Server Policy", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    OutlinedTextField(
                        value = defaultServerUrl,
                        onValueChange = { defaultServerUrl = it },
                        label = { Text("Default HTTPS Build Server URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = maxUploadMb,
                            onValueChange = { maxUploadMb = it.filter(Char::isDigit) },
                            label = { Text("Max Upload (MB)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = rateLimit,
                            onValueChange = { rateLimit = it.filter(Char::isDigit) },
                            label = { Text("Rate Limit / min") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = minAppVersion,
                        onValueChange = { minAppVersion = it },
                        label = { Text("Minimum Supported Client Version") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Enforce HTTPS Only", color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = enforceHttps, onCheckedChange = { enforceHttps = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Maintenance Mode", color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = maintenanceMode, onCheckedChange = { maintenanceMode = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                onSaveGlobalSettings(
                                    ServerSettings(
                                        defaultBuildServerUrl = defaultServerUrl,
                                        enforceHttpsOnly = enforceHttps,
                                        maxUploadSizeMb = maxUploadMb.toLongOrNull()?.coerceIn(1L, 500L) ?: 100L,
                                        rateLimitPerMinute = rateLimit.toLongOrNull()?.coerceIn(1L, 1000L) ?: 20L,
                                        maintenanceMode = maintenanceMode,
                                        minSupportedAppVersion = minAppVersion
                                    )
                                )
                            },
                            modifier = Modifier.weight(1f).testTag("admin_save_settings"),
                            colors = ButtonDefaults.buttonColors(containerColor = CobaltBlue)
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Save Policy")
                        }
                        OutlinedButton(
                            onClick = { onPingBuildServer(defaultServerUrl) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Monitor Server")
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

            // Registered Users Management
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Registered Accounts", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    OutlinedButton(onClick = onRefreshAdminUsers) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Reload")
                    }
                }
            }

            when (adminUsersState) {
                is UiState.Loading -> {
                    item { Text("Loading users...", color = TextSecondary) }
                }
                is UiState.Error -> {
                    item { Text(adminUsersState.message, color = CrimsonError) }
                }
                is UiState.Success -> {
                    items(adminUsersState.data, key = { it.userId }) { user ->
                        GlassCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(user.displayName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                    Text(user.email, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                }
                                StatusPill(user.role, VividPurple)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusPill(
                                    user.accountStatus,
                                    if (user.accountStatus == "ACTIVE") EmeraldSuccess else CrimsonError
                                )
                                if (user.userId != userProfile?.userId) {
                                    OutlinedButton(onClick = { onToggleUserSuspension(user) }) {
                                        Text(if (user.accountStatus == "ACTIVE") "Suspend Account" else "Reactivate")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Security Audit Logs (visible to owner for their workspace)
        item {
            SectionHeader(
                title = "Security & Activity Audit Logs",
                subtitle = "Immutable event log",
                icon = Icons.Rounded.History
            )
        }
        if (auditLogs.isEmpty()) {
            item {
                GlassCard {
                    Text("No audit events recorded yet.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
            }
        } else {
            items(auditLogs.take(20), key = { it.id }) { log ->
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(log.action, style = MaterialTheme.typography.labelMedium, color = ElectricBlue)
                        Text(log.actorEmail, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    Text(log.details, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                }
            }
        }
    }
}
