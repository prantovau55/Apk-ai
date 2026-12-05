package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private const val ADMIN_BOOTSTRAP_EMAIL = "sadhonlakra142@gmail.com"

class AppRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    suspend fun ensureUserProfile(): Result<UserProfile> {
        var docPath = "users/unknown"
        return try {
            val user = auth.currentUser
                ?: throw IllegalStateException("User must be signed in with Google.")
            val uid = user.uid
            val ref = db.collection("users").document(uid)
            docPath = ref.path
            val snapshot = ref.get().await()
            if (snapshot.exists()) {
                val existing = snapshot.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserProfile(userId = uid)
                Result.success(existing)
            } else {
                val email = user.email.orEmpty().ifBlank { "user@prantovau.app" }
                val isAdminUser = email.equals(ADMIN_BOOTSTRAP_EMAIL, ignoreCase = true) && user.isEmailVerified
                val role = if (isAdminUser) "ADMIN" else "USER"
                val displayName = user.displayName.orEmpty().ifBlank { email.substringBefore("@") }.take(100)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName,
                    "email" to email.take(150),
                    "role" to role,
                    "accountStatus" to "ACTIVE",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
                val created = ref.get().await().toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserProfile(
                    id = uid,
                    userId = uid,
                    displayName = displayName,
                    email = email,
                    role = role,
                    accountStatus = "ACTIVE"
                )
                Result.success(created)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun updateBuildServerUrl(serverUrl: String): Result<Unit> {
        var docPath = "users/unknown"
        return try {
            val uid = requireUserId()
            val cleaned = serverUrl.trim().take(300)
            val ref = db.collection("users").document(uid)
            docPath = ref.path
            ref.update(
                mapOf(
                    "buildServerUrl" to cleaned,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAuditEvent(
                action = "SERVER_URL_UPDATED",
                details = if (cleaned.isBlank()) "Cleared custom build server URL" else "Configured build server: $cleaned"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    fun observeProjects(userId: String): Flow<List<ApkProject>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "users/$uid/projects"
        emitAll(
            db.collection("users").document(uid).collection("projects")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ApkProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveProject(project: ApkProject): Result<String> {
        var docPath = "users/unknown/projects"
        return try {
            val uid = requireUserId()
            val colRef = db.collection("users").document(uid).collection("projects")
            val isNew = project.id.isBlank()
            val docRef = if (isNew) colRef.document() else colRef.document(project.id)
            docPath = docRef.path

            val safeAppName = project.appName.trim().ifBlank { "Pranto App" }.take(60)
            val safePackage = project.packageName.trim().ifBlank { "com.prantovau.app" }.take(120)
            val safeVersion = project.versionName.trim().ifBlank { "1.0.0" }.take(30)
            val safePermissions = project.permissions.take(15).ifEmpty { listOf("android.permission.INTERNET") }

            if (isNew) {
                val payload = mapOf(
                    "userId" to uid,
                    "appName" to safeAppName,
                    "packageName" to safePackage,
                    "projectType" to project.projectType,
                    "sourceUrl" to project.sourceUrl.trim().take(500),
                    "phpServerUrl" to project.phpServerUrl.trim().take(500),
                    "htmlEntryFile" to project.htmlEntryFile.trim().take(120),
                    "pythonFramework" to project.pythonFramework,
                    "versionName" to safeVersion,
                    "versionCode" to project.versionCode.coerceIn(1L, 999999L),
                    "themePrimaryHex" to project.themePrimaryHex.take(12),
                    "themeAccentHex" to project.themeAccentHex.take(12),
                    "splashEnabled" to project.splashEnabled,
                    "navigationBarEnabled" to project.navigationBarEnabled,
                    "statusBarEnabled" to project.statusBarEnabled,
                    "orientation" to project.orientation,
                    "permissions" to safePermissions,
                    "description" to project.description.trim().take(400),
                    "sourceFileCount" to project.sourceFileCount.coerceIn(0L, 10000L),
                    "securityStatus" to project.securityStatus,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                logAuditEvent("PROJECT_CREATED", "Created ${project.projectType} project '$safeAppName'")
            } else {
                val updatePayload = mapOf(
                    "appName" to safeAppName,
                    "packageName" to safePackage,
                    "projectType" to project.projectType,
                    "sourceUrl" to project.sourceUrl.trim().take(500),
                    "phpServerUrl" to project.phpServerUrl.trim().take(500),
                    "htmlEntryFile" to project.htmlEntryFile.trim().take(120),
                    "pythonFramework" to project.pythonFramework,
                    "versionName" to safeVersion,
                    "versionCode" to project.versionCode.coerceIn(1L, 999999L),
                    "themePrimaryHex" to project.themePrimaryHex.take(12),
                    "themeAccentHex" to project.themeAccentHex.take(12),
                    "splashEnabled" to project.splashEnabled,
                    "navigationBarEnabled" to project.navigationBarEnabled,
                    "statusBarEnabled" to project.statusBarEnabled,
                    "orientation" to project.orientation,
                    "permissions" to safePermissions,
                    "description" to project.description.trim().take(400),
                    "sourceFileCount" to project.sourceFileCount.coerceIn(0L, 10000L),
                    "securityStatus" to project.securityStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updatePayload).await()
                logAuditEvent("PROJECT_UPDATED", "Updated project '$safeAppName' ($safePackage)")
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        var docPath = "users/unknown/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank())
            val ref = db.collection("users").document(uid).collection("projects").document(projectId)
            docPath = ref.path
            ref.delete().await()
            logAuditEvent("PROJECT_DELETED", "Deleted project ID $projectId")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeBuilds(userId: String): Flow<List<BuildJob>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "users/$uid/builds"
        emitAll(
            db.collection("users").document(uid).collection("builds")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BuildJob::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun recordBuildJob(job: BuildJob): Result<String> {
        var docPath = "users/unknown/builds"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("builds").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "projectId" to job.projectId.ifBlank { "manual" }.take(128),
                "appName" to job.appName.ifBlank { "Pranto App" }.take(60),
                "packageName" to job.packageName.ifBlank { "com.prantovau.app" }.take(120),
                "buildType" to job.buildType,
                "serverUrl" to job.serverUrl.take(300),
                "remoteJobId" to job.remoteJobId.take(128),
                "status" to job.status,
                "progressPercent" to job.progressPercent.coerceIn(0L, 100L),
                "apkDownloadUrl" to job.apkDownloadUrl.take(500),
                "apkSha256" to job.apkSha256.take(128),
                "logSummary" to job.logSummary.take(2000),
                "errorMessage" to job.errorMessage.take(1000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            logAuditEvent("BUILD_RECORDED", "Build ${job.status} for ${job.appName}")
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateBuildJobStatus(
        buildId: String,
        status: String,
        progressPercent: Long,
        apkDownloadUrl: String = "",
        apkSha256: String = "",
        logSummary: String = "",
        errorMessage: String = ""
    ): Result<Unit> {
        var docPath = "users/unknown/builds/$buildId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("builds").document(buildId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "status" to status,
                    "progressPercent" to progressPercent.coerceIn(0L, 100L),
                    "apkDownloadUrl" to apkDownloadUrl.take(500),
                    "apkSha256" to apkSha256.take(128),
                    "logSummary" to logSummary.take(2000),
                    "errorMessage" to errorMessage.take(1000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    fun observeScans(userId: String): Flow<List<SecurityScan>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "users/$uid/scans"
        emitAll(
            db.collection("users").document(uid).collection("scans")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SecurityScan::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveSecurityScan(scan: SecurityScan): Result<String> {
        var docPath = "users/unknown/scans"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("scans").document()
            docPath = ref.path
            val payload = mapOf(
                "userId" to uid,
                "targetName" to scan.targetName.ifBlank { "unknown" }.take(160),
                "targetType" to scan.targetType,
                "riskLevel" to scan.riskLevel,
                "findingsCount" to scan.findingsCount.coerceIn(0L, 1000L),
                "findingsSummary" to scan.findingsSummary.take(2000),
                "passedZipSlipCheck" to scan.passedZipSlipCheck,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            logAuditEvent("SECURITY_SCAN", "Scanned ${scan.targetName}: ${scan.riskLevel} (${scan.findingsCount} findings)")
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    fun observeAuditLogs(userId: String): Flow<List<AuditLogEntry>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "users/$uid/audit_logs"
        emitAll(
            db.collection("users").document(uid).collection("audit_logs")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AuditLogEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun logAuditEvent(action: String, details: String): Result<Unit> {
        var docPath = "users/unknown/audit_logs"
        return try {
            val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
            val uid = user.uid
            val ref = db.collection("users").document(uid).collection("audit_logs").document()
            docPath = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "action" to action.take(100),
                    "actorEmail" to user.email.orEmpty().take(150),
                    "details" to details.take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    fun observeGlobalSettings(): Flow<ServerSettings?> = flow {
        requireUserId()
        val path = "server_settings/global"
        emitAll(
            db.collection("server_settings").document("global")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            ServerSettings::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser != null) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    // Admin-only actions (enforced by Firestore security rules)
    suspend fun fetchAllUsersForAdmin(): Result<List<UserProfile>> {
        val path = "users"
        return try {
            requireUserId()
            val snap = db.collection("users").get().await()
            val list = snap.toObjects(
                UserProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedByDescending { it.createdAt?.seconds ?: 0L }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun adminSetUserStatus(targetUid: String, newStatus: String): Result<Unit> {
        val path = "users/$targetUid"
        return try {
            requireUserId()
            db.collection("users").document(targetUid).update(
                mapOf(
                    "accountStatus" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAuditEvent("ADMIN_USER_STATUS", "Set $targetUid status to $newStatus")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminSaveGlobalSettings(settings: ServerSettings): Result<Unit> {
        val path = "server_settings/global"
        return try {
            val user = auth.currentUser ?: throw IllegalStateException("Not signed in")
            val ref = db.collection("server_settings").document("global")
            val payload = mapOf(
                "defaultBuildServerUrl" to settings.defaultBuildServerUrl.trim().take(300),
                "enforceHttpsOnly" to settings.enforceHttpsOnly,
                "maxUploadSizeMb" to settings.maxUploadSizeMb.coerceIn(1L, 500L),
                "rateLimitPerMinute" to settings.rateLimitPerMinute.coerceIn(1L, 1000L),
                "maintenanceMode" to settings.maintenanceMode,
                "minSupportedAppVersion" to settings.minSupportedAppVersion.ifBlank { "1.0.0" }.take(30),
                "updatedByEmail" to user.email.orEmpty().take(150),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            logAuditEvent("ADMIN_SETTINGS_SAVED", "Updated global server security settings")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
