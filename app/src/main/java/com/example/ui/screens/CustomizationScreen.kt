package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ApkProject
import com.example.data.AppOrientation
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomizationScreen(
    selectedProject: ApkProject?,
    currentUserId: String,
    onSaveCustomizedProject: (ApkProject) -> Unit
) {
    val base = selectedProject ?: ApkProject(userId = currentUserId, appName = "Custom PRANTO App")

    var appName by remember(base) { mutableStateOf(base.appName) }
    var packageName by remember(base) { mutableStateOf(base.packageName) }
    var versionName by remember(base) { mutableStateOf(base.versionName) }
    var versionCodeStr by remember(base) { mutableStateOf(base.versionCode.toString()) }
    var primaryHex by remember(base) { mutableStateOf(base.themePrimaryHex) }
    var accentHex by remember(base) { mutableStateOf(base.themeAccentHex) }
    var description by remember(base) { mutableStateOf(base.description) }
    var splashEnabled by remember(base) { mutableStateOf(base.splashEnabled) }
    var navBarEnabled by remember(base) { mutableStateOf(base.navigationBarEnabled) }
    var statusBarEnabled by remember(base) { mutableStateOf(base.statusBarEnabled) }
    var orientation by remember(base) { mutableStateOf(AppOrientation.fromRaw(base.orientation)) }
    var ownershipConfirmed by remember { mutableStateOf(false) }

    val availablePermissions = listOf(
        "android.permission.INTERNET" to "Internet",
        "android.permission.ACCESS_NETWORK_STATE" to "Network State",
        "android.permission.CAMERA" to "Camera",
        "android.permission.ACCESS_COARSE_LOCATION" to "Coarse Location",
        "android.permission.POST_NOTIFICATIONS" to "Notifications",
        "android.permission.VIBRATE" to "Vibrate"
    )
    val selectedPerms = remember(base) {
        mutableStateListOf<String>().apply { addAll(base.permissions) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "APK Customization",
                subtitle = if (selectedProject != null) "Editing ${selectedProject.appName}" else "Configure identity, UI bars, orientation & manifest",
                icon = Icons.Rounded.Tune
            )
        }

        item {
            GlassCard {
                Text("App Identity & Versioning", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                OutlinedTextField(
                    value = appName,
                    onValueChange = { appName = it },
                    label = { Text("App Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("custom_app_name")
                )
                OutlinedTextField(
                    value = packageName,
                    onValueChange = { packageName = it },
                    label = { Text("Package Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = versionName,
                        onValueChange = { versionName = it },
                        label = { Text("Version Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = versionCodeStr,
                        onValueChange = { versionCodeStr = it.filter(Char::isDigit) },
                        label = { Text("Version Code") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("App Description") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        item {
            GlassCard {
                Text("Theme, Bars & Orientation", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = primaryHex,
                        onValueChange = { primaryHex = it },
                        label = { Text("Primary Hex") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = accentHex,
                        onValueChange = { accentHex = it },
                        label = { Text("Accent Hex") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("Screen Orientation", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppOrientation.entries.forEach { item ->
                        FilterChip(
                            selected = orientation == item,
                            onClick = { orientation = item },
                            label = { Text(item.name) }
                        )
                    }
                }
                ToggleRow("Splash Screen", splashEnabled) { splashEnabled = it }
                ToggleRow("Navigation Bar", navBarEnabled) { navBarEnabled = it }
                ToggleRow("Status Bar", statusBarEnabled) { statusBarEnabled = it }
            }
        }

        item {
            GlassCard {
                Text("Least-Privilege Manifest Permissions", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    availablePermissions.forEach { (perm, label) ->
                        val active = perm in selectedPerms
                        FilterChip(
                            selected = active,
                            onClick = {
                                if (active && selectedPerms.size > 1) selectedPerms.remove(perm)
                                else if (!active) selectedPerms.add(perm)
                            },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }

        item {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = AmberWarning)
                    Text("APK Signing & Ownership Policy", style = MaterialTheme.typography.titleMedium, color = AmberWarning)
                }
                Text(
                    "Only customize or rebuild APKs you own or are authorized to modify. Rebuilding an APK without the original keystore requires signing with a new key (v2/v3), which alters the signature certificate.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = ownershipConfirmed, onCheckedChange = { ownershipConfirmed = it })
                    Text(
                        "I confirm authorization for this package and signing setup.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                }
                Button(
                    onClick = {
                        onSaveCustomizedProject(
                            base.copy(
                                userId = currentUserId,
                                appName = appName,
                                packageName = packageName,
                                versionName = versionName,
                                versionCode = versionCodeStr.toLongOrNull()?.coerceAtLeast(1L) ?: 1L,
                                themePrimaryHex = primaryHex,
                                themeAccentHex = accentHex,
                                description = description,
                                splashEnabled = splashEnabled,
                                navigationBarEnabled = navBarEnabled,
                                statusBarEnabled = statusBarEnabled,
                                orientation = orientation.name,
                                permissions = selectedPerms.toList()
                            )
                        )
                    },
                    enabled = ownershipConfirmed,
                    modifier = Modifier.fillMaxWidth().testTag("save_customized_apk"),
                    colors = ButtonDefaults.buttonColors(containerColor = CobaltBlue)
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Save Customization to Project")
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
