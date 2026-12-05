package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiRepository
import com.example.data.ApkProject
import com.example.data.AppRepository
import com.example.data.BuildJob
import com.example.data.BuildServerClient
import com.example.data.BuildStatus
import com.example.data.GeneratedAppBlueprint
import com.example.data.ProjectBundleGenerator
import com.example.data.ProjectType
import com.example.data.RiskLevel
import com.example.data.SecurityScan
import com.example.data.SecurityStatus
import com.example.data.ServerHealthResult
import com.example.data.ServerSettings
import com.example.data.UserProfile
import com.example.security.ApkInspector
import com.example.security.ApkMetadataReport
import com.example.security.ScanReport
import com.example.security.SecurityScannerEngine
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AiStreamState {
    data object Idle : AiStreamState
    data object Loading : AiStreamState
    data class Streaming(val partialText: String) : AiStreamState
    data class Error(val message: String) : AiStreamState
}

data class ChatTurn(
    val isUser: Boolean,
    val text: String
)

class PrantoViewModel(
    private val repository: AppRepository,
    private val aiRepository: AiRepository,
    private val buildServerClient: BuildServerClient,
    val currentUserId: String,
    val currentUserEmail: String
) : ViewModel() {

    private companion object {
        const val TAG = "PrantoViewModel"
        const val STOP_TIMEOUT_MS = 5_000L
    }

    init {
        viewModelScope.launch {
            repository.ensureUserProfile()
        }
    }

    private fun <T> unwrapFirestoreErrors(source: kotlinx.coroutines.flow.Flow<T>, label: String): StateFlow<UiState<T>> =
        source
            .map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val userProfile: StateFlow<UiState<UserProfile?>> =
        unwrapFirestoreErrors(repository.observeUserProfile(currentUserId), "user profile")

    val projects: StateFlow<UiState<List<ApkProject>>> =
        unwrapFirestoreErrors(repository.observeProjects(currentUserId), "projects")

    val builds: StateFlow<UiState<List<BuildJob>>> =
        unwrapFirestoreErrors(repository.observeBuilds(currentUserId), "builds")

    val scans: StateFlow<UiState<List<SecurityScan>>> =
        unwrapFirestoreErrors(repository.observeScans(currentUserId), "security scans")

    val auditLogs: StateFlow<UiState<List<com.example.data.AuditLogEntry>>> =
        unwrapFirestoreErrors(repository.observeAuditLogs(currentUserId), "audit logs")

    val globalSettings: StateFlow<UiState<ServerSettings?>> =
        unwrapFirestoreErrors(repository.observeGlobalSettings(), "server settings")

    // Active project being customized or edited
    private val _selectedProject = MutableStateFlow<ApkProject?>(null)
    val selectedProject: StateFlow<ApkProject?> = _selectedProject.asStateFlow()

    fun selectProjectForEdit(project: ApkProject?) {
        _selectedProject.value = project
    }

    // Banner / toast notification state
    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun showBanner(msg: String) {
        _statusBanner.value = msg
    }

    // Save or update project
    fun saveProject(project: ApkProject, onSaved: (String) -> Unit = {}) {
        viewModelScope.launch {
            val result = repository.saveProject(project)
            result.onSuccess { id ->
                _statusBanner.value = "Saved '${project.appName}' to your PRANTO VAU cloud projects."
                onSaved(id)
            }.onFailure { err ->
                _statusBanner.value = "Save failed: ${err.localizedMessage ?: "Permission or validation error"}"
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId).onSuccess {
                _statusBanner.value = "Project deleted."
            }.onFailure { err ->
                _statusBanner.value = "Delete failed: ${err.localizedMessage}"
            }
        }
    }

    fun updateUserBuildServerUrl(url: String) {
        viewModelScope.launch {
            val trimmed = url.trim()
            if (trimmed.isNotBlank()) {
                val err = buildServerClient.validateHttpsUrl(trimmed)
                if (err != null) {
                    _statusBanner.value = err
                    return@launch
                }
            }
            repository.updateBuildServerUrl(trimmed).onSuccess {
                _statusBanner.value = if (trimmed.isBlank()) "Build server URL cleared." else "Build server URL saved."
            }.onFailure { err ->
                _statusBanner.value = "Failed to save server URL: ${err.localizedMessage}"
            }
        }
    }

    // Export real Gradle / Buildozer ZIP bundle
    fun exportProjectZip(
        context: Context,
        destinationUri: Uri,
        project: ApkProject,
        customHtml: String? = null,
        customPython: String? = null
    ) {
        viewModelScope.launch {
            try {
                val count = withContext(Dispatchers.IO) {
                    ProjectBundleGenerator.exportProjectBundleToUri(
                        context = context,
                        uri = destinationUri,
                        project = project,
                        customHtmlContent = customHtml,
                        customPythonCode = customPython
                    )
                }
                repository.recordBuildJob(
                    BuildJob(
                        userId = currentUserId,
                        projectId = project.id.ifBlank { "local_export" },
                        appName = project.appName,
                        packageName = project.packageName,
                        buildType = mapProjectTypeToBuildType(project.projectType),
                        serverUrl = "",
                        remoteJobId = "local-bundle",
                        status = BuildStatus.CONFIGURED.name,
                        progressPercent = 100L,
                        logSummary = "Exported $count real source/config files to ZIP bundle."
                    )
                )
                _statusBanner.value = "Exported $count project files to ZIP successfully."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusBanner.value = "Export failed: ${e.localizedMessage ?: "IO error"}"
            }
        }
    }

    // Submit real build to user's configured HTTPS Cloud Build Server
    private val _serverHealth = MutableStateFlow<ServerHealthResult?>(null)
    val serverHealth: StateFlow<ServerHealthResult?> = _serverHealth.asStateFlow()

    private val _phpCheckResult = MutableStateFlow<ServerHealthResult?>(null)
    val phpCheckResult: StateFlow<ServerHealthResult?> = _phpCheckResult.asStateFlow()

    fun checkBuildServerHealth(url: String) {
        viewModelScope.launch {
            _serverHealth.value = ServerHealthResult(false, 0, 0L, "Checking $url ...")
            _serverHealth.value = buildServerClient.pingHealth(url)
        }
    }

    fun checkPhpEndpoint(url: String) {
        viewModelScope.launch {
            _phpCheckResult.value = ServerHealthResult(false, 0, 0L, "Testing PHP HTTPS endpoint...")
            _phpCheckResult.value = buildServerClient.verifyPhpServerUrl(url)
        }
    }

    fun submitCloudBuild(project: ApkProject, serverUrl: String) {
        viewModelScope.launch {
            val validationError = buildServerClient.validateHttpsUrl(serverUrl)
            if (validationError != null) {
                _statusBanner.value = validationError
                return@launch
            }
            val result = buildServerClient.submitBuild(serverUrl, project)
            result.onSuccess { remote ->
                repository.recordBuildJob(
                    BuildJob(
                        userId = currentUserId,
                        projectId = project.id.ifBlank { "remote" },
                        appName = project.appName,
                        packageName = project.packageName,
                        buildType = mapProjectTypeToBuildType(project.projectType),
                        serverUrl = serverUrl.trim(),
                        remoteJobId = remote.remoteJobId,
                        status = remote.status,
                        progressPercent = remote.progressPercent,
                        apkDownloadUrl = remote.apkDownloadUrl,
                        apkSha256 = remote.apkSha256,
                        logSummary = remote.logs
                    )
                )
                _statusBanner.value = "Remote build job ${remote.remoteJobId} submitted."
            }.onFailure { err ->
                repository.recordBuildJob(
                    BuildJob(
                        userId = currentUserId,
                        projectId = project.id.ifBlank { "remote" },
                        appName = project.appName,
                        packageName = project.packageName,
                        buildType = mapProjectTypeToBuildType(project.projectType),
                        serverUrl = serverUrl.trim(),
                        remoteJobId = "",
                        status = BuildStatus.FAILED.name,
                        progressPercent = 0L,
                        errorMessage = err.localizedMessage ?: "Build server unreachable"
                    )
                )
                _statusBanner.value = "Build server error: ${err.localizedMessage}"
            }
        }
    }

    fun refreshBuildJob(job: BuildJob) {
        if (job.serverUrl.isBlank() || job.remoteJobId.isBlank() || job.remoteJobId == "local-bundle") return
        viewModelScope.launch {
            buildServerClient.pollBuildStatus(job.serverUrl, job.remoteJobId)
                .onSuccess { remote ->
                    repository.updateBuildJobStatus(
                        buildId = job.id,
                        status = remote.status,
                        progressPercent = remote.progressPercent,
                        apkDownloadUrl = remote.apkDownloadUrl,
                        apkSha256 = remote.apkSha256,
                        logSummary = remote.logs
                    )
                }
                .onFailure { err ->
                    _statusBanner.value = "Poll failed: ${err.localizedMessage}"
                }
        }
    }

    fun downloadBuiltApk(context: Context, job: BuildJob, destinationUri: Uri) {
        viewModelScope.launch {
            buildServerClient.downloadApkToUri(
                context = context,
                downloadUrl = job.apkDownloadUrl,
                destinationUri = destinationUri,
                expectedSha256 = job.apkSha256
            ).onSuccess { sha ->
                _statusBanner.value = "APK downloaded & SHA-256 verified ($sha)."
            }.onFailure { err ->
                _statusBanner.value = "APK download failed: ${err.localizedMessage}"
            }
        }
    }

    // Security Scanner & APK Inspector
    private val _scanReport = MutableStateFlow<ScanReport?>(null)
    val scanReport: StateFlow<ScanReport?> = _scanReport.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _aiSecurityAdvice = MutableStateFlow<UiState<String>>(UiState.Success(""))
    val aiSecurityAdvice: StateFlow<UiState<String>> = _aiSecurityAdvice.asStateFlow()

    fun runSecurityScanOnUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _isScanning.value = true
            _aiSecurityAdvice.value = UiState.Success("")
            try {
                val report = withContext(Dispatchers.IO) {
                    SecurityScannerEngine.scanUri(context, uri)
                }
                _scanReport.value = report
                repository.saveSecurityScan(
                    SecurityScan(
                        userId = currentUserId,
                        targetName = report.targetName,
                        targetType = report.targetType,
                        riskLevel = report.riskLevel.name,
                        findingsCount = report.findings.size.toLong(),
                        findingsSummary = report.summaryText,
                        passedZipSlipCheck = report.passedZipSlipCheck
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _statusBanner.value = "Scan failed: ${e.localizedMessage}"
            } finally {
                _isScanning.value = false
            }
        }
    }

    fun runSecurityScanOnText(name: String, ext: String, text: String): ScanReport {
        val report = SecurityScannerEngine.scanRawText(name, ext, text)
        _scanReport.value = report
        viewModelScope.launch {
            repository.saveSecurityScan(
                SecurityScan(
                    userId = currentUserId,
                    targetName = report.targetName,
                    targetType = report.targetType,
                    riskLevel = report.riskLevel.name,
                    findingsCount = report.findings.size.toLong(),
                    findingsSummary = report.summaryText,
                    passedZipSlipCheck = report.passedZipSlipCheck
                )
            )
        }
        return report
    }

    fun requestAiSecurityReview() {
        val report = _scanReport.value ?: return
        viewModelScope.launch {
            _aiSecurityAdvice.value = UiState.Loading
            try {
                val advice = aiRepository.explainSecurityFindings(report.targetName, report.summaryText)
                _aiSecurityAdvice.value = UiState.Success(advice)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI security review failed", e)
                _aiSecurityAdvice.value = UiState.Error(e.localizedMessage ?: "AI review failed.")
            }
        }
    }

    private val _apkMetadata = MutableStateFlow<UiState<ApkMetadataReport?>>(UiState.Success(null))
    val apkMetadata: StateFlow<UiState<ApkMetadataReport?>> = _apkMetadata.asStateFlow()

    fun inspectApkFile(context: Context, uri: Uri) {
        viewModelScope.launch {
            _apkMetadata.value = UiState.Loading
            try {
                val report = withContext(Dispatchers.IO) {
                    ApkInspector.inspectApkUri(context, uri)
                }
                _apkMetadata.value = UiState.Success(report)
                repository.logAuditEvent("APK_INSPECTED", "Inspected ${report.packageName} v${report.versionName}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _apkMetadata.value = UiState.Error(e.localizedMessage ?: "Failed to parse APK.")
            }
        }
    }

    // AI APK Builder & Assistant
    private val chatHistory = mutableListOf<Content>()
    private val _chatMessages = MutableStateFlow<List<ChatTurn>>(
        listOf(
            ChatTurn(
                isUser = false,
                text = "Welcome to PRANTO VAU AI Assistant. Paste any Gradle/Buildozer error, HTML/PHP/Python snippet, or ask about Android permissions and APK security."
            )
        )
    )
    val chatMessages: StateFlow<List<ChatTurn>> = _chatMessages.asStateFlow()

    private val _aiStreamState = MutableStateFlow<AiStreamState>(AiStreamState.Idle)
    val aiStreamState: StateFlow<AiStreamState> = _aiStreamState.asStateFlow()

    fun sendAssistantMessage(prompt: String) {
        val trimmed = prompt.trim()
        if (trimmed.isBlank()) return
        _chatMessages.value = _chatMessages.value + ChatTurn(isUser = true, text = trimmed)
        viewModelScope.launch {
            _aiStreamState.value = AiStreamState.Loading
            try {
                var finalReply = ""
                aiRepository.streamAssistantReply(chatHistory.toList(), trimmed).collect { partial ->
                    finalReply = partial
                    _aiStreamState.value = AiStreamState.Streaming(partial)
                }
                if (finalReply.isNotBlank()) {
                    chatHistory.add(content("user") { text(trimmed) })
                    chatHistory.add(content("model") { text(finalReply) })
                    _chatMessages.value = _chatMessages.value + ChatTurn(isUser = false, text = finalReply)
                    _aiStreamState.value = AiStreamState.Idle
                } else {
                    _aiStreamState.value = AiStreamState.Error("Gemini returned an empty response.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Assistant stream failed", e)
                _aiStreamState.value = AiStreamState.Error(e.localizedMessage ?: "AI Assistant error.")
            }
        }
    }

    private val _blueprintState = MutableStateFlow<UiState<GeneratedAppBlueprint?>>(UiState.Success(null))
    val blueprintState: StateFlow<UiState<GeneratedAppBlueprint?>> = _blueprintState.asStateFlow()

    fun generateAiAppBlueprint(ideaPrompt: String) {
        if (ideaPrompt.isBlank()) return
        viewModelScope.launch {
            _blueprintState.value = UiState.Loading
            try {
                val bp = aiRepository.generateAppBlueprint(ideaPrompt.trim())
                _blueprintState.value = UiState.Success(bp)
                repository.logAuditEvent("AI_BLUEPRINT_GENERATED", "Generated AI app '${bp.appName}'")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Blueprint generation failed", e)
                _blueprintState.value = UiState.Error(e.localizedMessage ?: "AI generation failed.")
            }
        }
    }

    // Admin actions
    private val _adminUsers = MutableStateFlow<UiState<List<UserProfile>>>(UiState.Success(emptyList()))
    val adminUsers: StateFlow<UiState<List<UserProfile>>> = _adminUsers.asStateFlow()

    fun loadAdminUsers() {
        viewModelScope.launch {
            _adminUsers.value = UiState.Loading
            repository.fetchAllUsersForAdmin()
                .onSuccess { _adminUsers.value = UiState.Success(it) }
                .onFailure { _adminUsers.value = UiState.Error(it.localizedMessage ?: "Admin access denied") }
        }
    }

    fun toggleUserSuspension(user: UserProfile) {
        val next = if (user.accountStatus == "ACTIVE") "SUSPENDED" else "ACTIVE"
        viewModelScope.launch {
            repository.adminSetUserStatus(user.userId, next)
                .onSuccess {
                    _statusBanner.value = "Updated ${user.email} status to $next."
                    loadAdminUsers()
                }
                .onFailure { _statusBanner.value = "Admin update failed: ${it.localizedMessage}" }
        }
    }

    fun saveAdminGlobalSettings(settings: ServerSettings) {
        viewModelScope.launch {
            repository.adminSaveGlobalSettings(settings)
                .onSuccess { _statusBanner.value = "Global security & server settings saved." }
                .onFailure { _statusBanner.value = "Failed to save settings: ${it.localizedMessage}" }
        }
    }

    private fun mapProjectTypeToBuildType(type: String): String = when (type) {
        ProjectType.PHP.name -> "PHP_CLIENT"
        ProjectType.HTML.name, ProjectType.AI_GENERATED.name -> "HTML_WEBVIEW"
        ProjectType.PYTHON.name -> "PYTHON_APK"
        else -> "WEBVIEW_LINK"
    }
}
