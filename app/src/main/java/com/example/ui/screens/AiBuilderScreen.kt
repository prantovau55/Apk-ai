package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ApkProject
import com.example.data.GeneratedAppBlueprint
import com.example.data.ProjectType
import com.example.ui.components.CodeBlockCard
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.WebViewPreviewDialog
import com.example.ui.theme.CardSurface
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.DeepNavySurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VividPurple
import com.example.ui.viewmodel.AiStreamState
import com.example.ui.viewmodel.ChatTurn
import com.example.ui.viewmodel.UiState

@Composable
fun AiBuilderScreen(
    currentUserId: String,
    blueprintState: UiState<GeneratedAppBlueprint?>,
    chatMessages: List<ChatTurn>,
    aiStreamState: AiStreamState,
    onGenerateBlueprint: (String) -> Unit,
    onSaveBlueprintAsProject: (ApkProject) -> Unit,
    onSendChatMessage: (String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var ideaPrompt by remember { mutableStateOf("") }
    var chatInput by remember { mutableStateOf("") }
    var previewHtml by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = DeepNavySurface,
            contentColor = ElectricBlue
        ) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("AI App Builder") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("AI APK Assistant") })
        }

        if (selectedTab == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    SectionHeader(
                        title = "Gemini AI APK Generator",
                        subtitle = "Generate structured app specs, HTML5 UI, Python Kivy code & permissions",
                        icon = Icons.Rounded.AutoAwesome
                    )
                }

                item {
                    GlassCard {
                        OutlinedTextField(
                            value = ideaPrompt,
                            onValueChange = { ideaPrompt = it },
                            label = { Text("Describe the Android app you want to build...") },
                            minLines = 3,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth().testTag("ai_idea_input")
                        )
                        Button(
                            onClick = { onGenerateBlueprint(ideaPrompt) },
                            enabled = ideaPrompt.isNotBlank() && blueprintState !is UiState.Loading,
                            modifier = Modifier.fillMaxWidth().testTag("ai_generate_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = VividPurple)
                        ) {
                            if (blueprintState is UiState.Loading) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = TextPrimary, strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Generating with Gemini...")
                            } else {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Generate APK Blueprint & Code")
                            }
                        }
                    }
                }

                when (blueprintState) {
                    is UiState.Error -> {
                        item {
                            GlassCard {
                                Text("Gemini Error", style = MaterialTheme.typography.titleMedium, color = CrimsonError)
                                Text(blueprintState.message, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                        }
                    }
                    is UiState.Success -> {
                        val bp = blueprintState.data
                        if (bp != null) {
                            item {
                                GlassCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(bp.appName, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                                            Text(bp.packageName, style = MaterialTheme.typography.labelMedium, color = ElectricBlue)
                                        }
                                        StatusPill(bp.recommendedType, EmeraldSuccess)
                                    }
                                    Text("Permissions: ${bp.permissions.joinToString(", ")}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                    Text("Security Notes: ${bp.securityNotes}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Button(
                                            onClick = { previewHtml = bp.htmlCode },
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.buttonColors(containerColor = VividPurple)
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Preview UI")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                onSaveBlueprintAsProject(
                                                    ApkProject(
                                                        userId = currentUserId,
                                                        appName = bp.appName,
                                                        packageName = bp.packageName,
                                                        projectType = ProjectType.AI_GENERATED.name,
                                                        permissions = bp.permissions,
                                                        description = bp.securityNotes.take(380),
                                                        sourceFileCount = 1L
                                                    )
                                                )
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.Save, contentDescription = null)
                                            Spacer(Modifier.width(6.dp))
                                            Text("Save Project")
                                        }
                                    }
                                    CodeBlockCard(title = "Generated HTML5 WebView Starter", code = bp.htmlCode.take(1200))
                                    CodeBlockCard(title = "Generated Python Kivy Starter (main.py)", code = bp.pythonKivyCode.take(1200))
                                }
                            }
                        }
                    }
                    else -> {}
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(chatMessages) { turn ->
                        ChatBubble(turn = turn)
                    }
                    when (aiStreamState) {
                        is AiStreamState.Loading -> {
                            item {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Text("PRANTO VAU AI is thinking...", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                        is AiStreamState.Streaming -> {
                            item { ChatBubble(ChatTurn(isUser = false, text = aiStreamState.partialText)) }
                        }
                        is AiStreamState.Error -> {
                            item {
                                Text(
                                    text = "Error: ${aiStreamState.message}",
                                    color = CrimsonError,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                        AiStreamState.Idle -> {}
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DeepNavySurface)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = chatInput,
                        onValueChange = { chatInput = it },
                        placeholder = { Text("Ask about Gradle errors, PHP APIs, Kivy...") },
                        maxLines = 3,
                        modifier = Modifier.weight(1f).testTag("ai_chat_input")
                    )
                    IconButton(
                        onClick = {
                            val msg = chatInput
                            chatInput = ""
                            onSendChatMessage(msg)
                        },
                        enabled = chatInput.isNotBlank() && aiStreamState !is AiStreamState.Loading
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send to AI", tint = ElectricBlue)
                    }
                }
            }
        }
    }

    if (previewHtml != null) {
        WebViewPreviewDialog(
            title = "AI Generated App Preview",
            htmlContent = previewHtml,
            onDismiss = { previewHtml = null }
        )
    }
}

@Composable
private fun ChatBubble(turn: ChatTurn) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (turn.isUser) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .clip(RoundedCornerShape(16.dp))
                .background(if (turn.isUser) CobaltBlue.copy(alpha = 0.25f) else CardSurface)
                .border(
                    1.dp,
                    if (turn.isUser) ElectricBlue.copy(alpha = 0.5f) else OutlineSubtle,
                    RoundedCornerShape(16.dp)
                )
                .padding(12.dp)
        ) {
            Text(
                text = if (turn.isUser) "You" else "PRANTO VAU AI",
                style = MaterialTheme.typography.labelSmall,
                color = if (turn.isUser) ElectricBlue else VividPurple
            )
            Text(text = turn.text, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
        }
    }
}
