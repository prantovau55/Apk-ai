package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AiRepository
import com.example.data.AppRepository
import com.example.data.BuildServerClient
import com.example.data.ProjectType
import com.example.security.configureAppCheck
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.authStateFlow
import com.example.ui.auth.signOutUser
import com.example.ui.components.PrantoBrandChip
import com.example.ui.screens.AdminPanelScreen
import com.example.ui.screens.AiBuilderScreen
import com.example.ui.screens.BuilderStudioScreen
import com.example.ui.screens.CustomizationScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ProjectsAndDownloadsScreen
import com.example.ui.screens.SecurityAndInspectorScreen
import com.example.ui.theme.DeepNavySurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PrantoVauTheme
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.PrantoViewModel
import com.example.ui.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

sealed class AppRoute(val title: String) {
    data object Dashboard : AppRoute("Dashboard")
    data class Builder(val initialType: ProjectType = ProjectType.LINK) : AppRoute("Builder")
    data object AiStudio : AppRoute("AI Studio")
    data class Security(val initialTab: Int = 0) : AppRoute("Security")
    data class Projects(val initialTab: Int = 0) : AppRoute("Projects")
    data object Customize : AppRoute("Customize APK")
    data object Admin : AppRoute("Admin Panel")
}

private data class NavTab(
    val label: String,
    val icon: ImageVector,
    val route: AppRoute
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch Intent before any UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            PrantoVauTheme {
                AppContent()
            }
        }
    }
}

@Composable
fun AppContent() {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            val viewModel: PrantoViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        PrantoViewModel(
                            repository = AppRepository(db),
                            aiRepository = AiRepository(),
                            buildServerClient = BuildServerClient(),
                            currentUserId = user.uid,
                            currentUserEmail = user.email.orEmpty()
                        )
                    }
                }
            )
            PrantoVauShell(viewModel = viewModel)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PrantoVauShell(viewModel: PrantoViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val profileState by viewModel.userProfile.collectAsStateWithLifecycle()
    val projectsState by viewModel.projects.collectAsStateWithLifecycle()
    val buildsState by viewModel.builds.collectAsStateWithLifecycle()
    val scansState by viewModel.scans.collectAsStateWithLifecycle()
    val auditLogsState by viewModel.auditLogs.collectAsStateWithLifecycle()
    val globalSettingsState by viewModel.globalSettings.collectAsStateWithLifecycle()

    val selectedProject by viewModel.selectedProject.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    val serverHealth by viewModel.serverHealth.collectAsStateWithLifecycle()
    val phpCheckResult by viewModel.phpCheckResult.collectAsStateWithLifecycle()
    val scanReport by viewModel.scanReport.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val aiSecurityAdvice by viewModel.aiSecurityAdvice.collectAsStateWithLifecycle()
    val apkMetadata by viewModel.apkMetadata.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val aiStreamState by viewModel.aiStreamState.collectAsStateWithLifecycle()
    val blueprintState by viewModel.blueprintState.collectAsStateWithLifecycle()
    val adminUsersState by viewModel.adminUsers.collectAsStateWithLifecycle()

    val userProfile = (profileState as? UiState.Success)?.data
    val projects = (projectsState as? UiState.Success)?.data.orEmpty()
    val builds = (buildsState as? UiState.Success)?.data.orEmpty()
    val scans = (scansState as? UiState.Success)?.data.orEmpty()
    val auditLogs = (auditLogsState as? UiState.Success)?.data.orEmpty()
    val globalSettings = (globalSettingsState as? UiState.Success)?.data

    val effectiveServerUrl = userProfile?.buildServerUrl?.takeIf { it.isNotBlank() }
        ?: globalSettings?.defaultBuildServerUrl.orEmpty()

    var currentRoute by remember { mutableStateOf<AppRoute>(AppRoute.Dashboard) }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    if (currentRoute !is AppRoute.Dashboard) {
        BackHandler {
            currentRoute = AppRoute.Dashboard
        }
    }

    val navTabs = listOf(
        NavTab("Home", Icons.Rounded.Dashboard, AppRoute.Dashboard),
        NavTab("Builder", Icons.Rounded.Build, AppRoute.Builder(ProjectType.LINK)),
        NavTab("AI", Icons.Rounded.AutoAwesome, AppRoute.AiStudio),
        NavTab("Security", Icons.Rounded.Security, AppRoute.Security(0)),
        NavTab("Projects", Icons.Rounded.FolderCopy, AppRoute.Projects(0))
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(ObsidianBg, DeepNavySurface)))
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = DeepNavySurface,
                        titleContentColor = TextPrimary
                    ),
                    navigationIcon = {
                        if (currentRoute !is AppRoute.Dashboard) {
                            IconButton(onClick = { currentRoute = AppRoute.Dashboard }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back to Dashboard",
                                    tint = ElectricBlue
                                )
                            }
                        }
                    },
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PrantoBrandChip()
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { signOutUser(credentialManager, scope) },
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = "Sign out",
                                tint = TextSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = DeepNavySurface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        navTabs.forEach { tab ->
                            val selected = isRouteSelected(currentRoute, tab.route)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentRoute = tab.route },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_${tab.label.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = DeepNavySurface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        navTabs.forEach { tab ->
                            val selected = isRouteSelected(currentRoute, tab.route)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentRoute = tab.route },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 840.dp)
                    ) {
                        when (val route = currentRoute) {
                            is AppRoute.Dashboard -> DashboardScreen(
                                userProfile = userProfile,
                                projects = projects,
                                builds = builds,
                                scans = scans,
                                onOpenBuilder = { type -> currentRoute = AppRoute.Builder(type) },
                                onOpenCustomization = { currentRoute = AppRoute.Customize },
                                onOpenAiBuilder = { currentRoute = AppRoute.AiStudio },
                                onOpenScanner = { currentRoute = AppRoute.Security(0) },
                                onOpenInspector = { currentRoute = AppRoute.Security(1) },
                                onOpenProjects = { currentRoute = AppRoute.Projects(0) },
                                onOpenDownloads = { currentRoute = AppRoute.Projects(1) },
                                onOpenAdmin = { currentRoute = AppRoute.Admin }
                            )

                            is AppRoute.Builder -> BuilderStudioScreen(
                                initialType = route.initialType,
                                currentUserId = viewModel.currentUserId,
                                configuredServerUrl = effectiveServerUrl,
                                phpCheckResult = phpCheckResult,
                                latestScanReport = scanReport,
                                onTestPhpEndpoint = viewModel::checkPhpEndpoint,
                                onScanFileUri = { uri -> viewModel.runSecurityScanOnUri(context, uri) },
                                onSaveProject = { proj -> viewModel.saveProject(proj) },
                                onExportBundle = { uri, proj, html, py ->
                                    viewModel.exportProjectZip(context, uri, proj, html, py)
                                },
                                onSubmitCloudBuild = viewModel::submitCloudBuild
                            )

                            is AppRoute.Customize -> CustomizationScreen(
                                selectedProject = selectedProject,
                                currentUserId = viewModel.currentUserId,
                                onSaveCustomizedProject = { proj ->
                                    viewModel.saveProject(proj) {
                                        currentRoute = AppRoute.Projects(0)
                                    }
                                }
                            )

                            is AppRoute.AiStudio -> AiBuilderScreen(
                                currentUserId = viewModel.currentUserId,
                                blueprintState = blueprintState,
                                chatMessages = chatMessages,
                                aiStreamState = aiStreamState,
                                onGenerateBlueprint = viewModel::generateAiAppBlueprint,
                                onSaveBlueprintAsProject = { proj -> viewModel.saveProject(proj) },
                                onSendChatMessage = viewModel::sendAssistantMessage
                            )

                            is AppRoute.Security -> SecurityAndInspectorScreen(
                                initialTab = route.initialTab,
                                scanReport = scanReport,
                                isScanning = isScanning,
                                aiSecurityAdvice = aiSecurityAdvice,
                                scanHistory = scans,
                                apkMetadataState = apkMetadata,
                                onScanFileUri = { uri -> viewModel.runSecurityScanOnUri(context, uri) },
                                onScanSnippet = { name, ext, text -> viewModel.runSecurityScanOnText(name, ext, text) },
                                onRequestAiSecurityReview = viewModel::requestAiSecurityReview,
                                onInspectApkUri = { uri -> viewModel.inspectApkFile(context, uri) }
                            )

                            is AppRoute.Projects -> ProjectsAndDownloadsScreen(
                                initialTab = route.initialTab,
                                projects = projects,
                                builds = builds,
                                configuredServerUrl = effectiveServerUrl,
                                serverHealth = serverHealth,
                                onSaveServerUrl = viewModel::updateUserBuildServerUrl,
                                onCheckServerHealth = viewModel::checkBuildServerHealth,
                                onEditProject = { proj ->
                                    viewModel.selectProjectForEdit(proj)
                                    currentRoute = AppRoute.Customize
                                },
                                onDeleteProject = viewModel::deleteProject,
                                onExportProjectZip = { uri, proj ->
                                    viewModel.exportProjectZip(context, uri, proj)
                                },
                                onSubmitBuild = viewModel::submitCloudBuild,
                                onRefreshBuild = viewModel::refreshBuildJob,
                                onDownloadBuiltApk = { job, uri ->
                                    viewModel.downloadBuiltApk(context, job, uri)
                                }
                            )

                            is AppRoute.Admin -> AdminPanelScreen(
                                userProfile = userProfile,
                                adminUsersState = adminUsersState,
                                globalSettingsState = globalSettingsState,
                                auditLogs = auditLogs,
                                serverHealth = serverHealth,
                                onRefreshAdminUsers = viewModel::loadAdminUsers,
                                onToggleUserSuspension = viewModel::toggleUserSuspension,
                                onSaveGlobalSettings = viewModel::saveAdminGlobalSettings,
                                onPingBuildServer = viewModel::checkBuildServerHealth
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun isRouteSelected(current: AppRoute, tab: AppRoute): Boolean = when {
    current is AppRoute.Dashboard && tab is AppRoute.Dashboard -> true
    current is AppRoute.Builder && tab is AppRoute.Builder -> true
    current is AppRoute.AiStudio && tab is AppRoute.AiStudio -> true
    current is AppRoute.Security && tab is AppRoute.Security -> true
    current is AppRoute.Projects && tab is AppRoute.Projects -> true
    else -> false
}
