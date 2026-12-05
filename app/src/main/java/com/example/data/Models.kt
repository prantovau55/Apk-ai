package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ProjectType(val label: String) {
    LINK("Link to APK"),
    PHP("PHP to APK"),
    HTML("HTML to APK"),
    PYTHON("Python to APK"),
    AI_GENERATED("AI APK Builder");

    companion object {
        fun fromRaw(raw: String): ProjectType =
            entries.firstOrNull { it.name == raw } ?: LINK
    }
}

enum class PythonFramework {
    KIVY, BEEWARE, NONE;

    companion object {
        fun fromRaw(raw: String): PythonFramework =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

enum class AppOrientation {
    PORTRAIT, LANDSCAPE, AUTO;

    companion object {
        fun fromRaw(raw: String): AppOrientation =
            entries.firstOrNull { it.name == raw } ?: PORTRAIT
    }
}

enum class SecurityStatus {
    NOT_SCANNED, PASSED, WARNINGS, BLOCKED;

    companion object {
        fun fromRaw(raw: String): SecurityStatus =
            entries.firstOrNull { it.name == raw } ?: NOT_SCANNED
    }
}

enum class BuildStatus {
    CONFIGURED, QUEUED, BUILDING, COMPLETED, FAILED;

    companion object {
        fun fromRaw(raw: String): BuildStatus =
            entries.firstOrNull { it.name == raw } ?: CONFIGURED
    }
}

enum class RiskLevel {
    LOW, MEDIUM, HIGH, CRITICAL;

    companion object {
        fun fromRaw(raw: String): RiskLevel =
            entries.firstOrNull { it.name == raw } ?: LOW
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val role: String = "USER",
    val accountStatus: String = "ACTIVE",
    val buildServerUrl: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ApkProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val appName: String = "",
    val packageName: String = "com.prantovau.app",
    val projectType: String = ProjectType.LINK.name,
    val sourceUrl: String = "",
    val phpServerUrl: String = "",
    val htmlEntryFile: String = "index.html",
    val pythonFramework: String = PythonFramework.NONE.name,
    val versionName: String = "1.0.0",
    val versionCode: Long = 1L,
    val themePrimaryHex: String = "#38BDF8",
    val themeAccentHex: String = "#8B5CF6",
    val splashEnabled: Boolean = true,
    val navigationBarEnabled: Boolean = true,
    val statusBarEnabled: Boolean = true,
    val orientation: String = AppOrientation.PORTRAIT.name,
    val permissions: List<String> = listOf("android.permission.INTERNET"),
    val description: String = "",
    val sourceFileCount: Long = 0L,
    val securityStatus: String = SecurityStatus.NOT_SCANNED.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BuildJob(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val appName: String = "",
    val packageName: String = "",
    val buildType: String = "WEBVIEW_LINK",
    val serverUrl: String = "",
    val remoteJobId: String = "",
    val status: String = BuildStatus.CONFIGURED.name,
    val progressPercent: Long = 0L,
    val apkDownloadUrl: String = "",
    val apkSha256: String = "",
    val logSummary: String = "",
    val errorMessage: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SecurityScan(
    @DocumentId val id: String = "",
    val userId: String = "",
    val targetName: String = "",
    val targetType: String = "ZIP",
    val riskLevel: String = RiskLevel.LOW.name,
    val findingsCount: Long = 0L,
    val findingsSummary: String = "",
    val passedZipSlipCheck: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLogEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val action: String = "",
    val actorEmail: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ServerSettings(
    @DocumentId val id: String = "",
    val defaultBuildServerUrl: String = "",
    val enforceHttpsOnly: Boolean = true,
    val maxUploadSizeMb: Long = 100L,
    val rateLimitPerMinute: Long = 20L,
    val maintenanceMode: Boolean = false,
    val minSupportedAppVersion: String = "1.0.0",
    val updatedByEmail: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)
