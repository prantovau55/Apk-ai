package com.example.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class ServerHealthResult(
    val reachable: Boolean,
    val statusCode: Int,
    val latencyMs: Long,
    val message: String
)

data class RemoteBuildResponse(
    val remoteJobId: String,
    val status: String,
    val progressPercent: Long,
    val apkDownloadUrl: String,
    val apkSha256: String,
    val logs: String
)

class BuildServerClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    fun validateHttpsUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return "Server URL cannot be empty."
        if (!trimmed.startsWith("https://", ignoreCase = true)) {
            return "HTTPS is required for security. URL must start with https://"
        }
        return null
    }

    suspend fun pingHealth(baseUrl: String): ServerHealthResult = withContext(Dispatchers.IO) {
        val err = validateHttpsUrl(baseUrl)
        if (err != null) {
            return@withContext ServerHealthResult(false, 0, 0L, err)
        }
        val cleanBase = baseUrl.trim().trimEnd('/')
        val started = System.currentTimeMillis()
        try {
            val req = Request.Builder().url("$cleanBase/api/v1/health").get().build()
            http.newCall(req).execute().use { resp ->
                val latency = System.currentTimeMillis() - started
                val body = resp.body?.string().orEmpty().take(300)
                ServerHealthResult(
                    reachable = resp.isSuccessful,
                    statusCode = resp.code,
                    latencyMs = latency,
                    message = if (resp.isSuccessful) "Online (${resp.code}) • ${latency}ms • $body"
                    else "HTTP ${resp.code}: ${resp.message}"
                )
            }
        } catch (e: Exception) {
            ServerHealthResult(false, 0, System.currentTimeMillis() - started, e.localizedMessage ?: "Connection failed")
        }
    }

    suspend fun verifyPhpServerUrl(phpUrl: String): ServerHealthResult = withContext(Dispatchers.IO) {
        val err = validateHttpsUrl(phpUrl)
        if (err != null) {
            return@withContext ServerHealthResult(false, 0, 0L, err)
        }
        val started = System.currentTimeMillis()
        try {
            val req = Request.Builder().url(phpUrl.trim()).get().build()
            http.newCall(req).execute().use { resp ->
                val latency = System.currentTimeMillis() - started
                val poweredBy = resp.header("X-Powered-By").orEmpty()
                ServerHealthResult(
                    reachable = resp.code in 200..399,
                    statusCode = resp.code,
                    latencyMs = latency,
                    message = "HTTP ${resp.code} (${latency}ms) ${if (poweredBy.isNotBlank()) "• $poweredBy" else ""}"
                )
            }
        } catch (e: Exception) {
            ServerHealthResult(false, 0, System.currentTimeMillis() - started, e.localizedMessage ?: "Unreachable")
        }
    }

    suspend fun submitBuild(baseUrl: String, project: ApkProject): Result<RemoteBuildResponse> =
        withContext(Dispatchers.IO) {
            val err = validateHttpsUrl(baseUrl)
            if (err != null) return@withContext Result.failure(IllegalArgumentException(err))
            val cleanBase = baseUrl.trim().trimEnd('/')
            try {
                val payload = JSONObject().apply {
                    put("appName", project.appName)
                    put("packageName", project.packageName)
                    put("projectType", project.projectType)
                    put("sourceUrl", project.sourceUrl)
                    put("phpServerUrl", project.phpServerUrl)
                    put("pythonFramework", project.pythonFramework)
                    put("versionName", project.versionName)
                    put("versionCode", project.versionCode)
                    put("orientation", project.orientation)
                    put("permissions", JSONArray(project.permissions))
                }.toString()
                val req = Request.Builder()
                    .url("$cleanBase/api/v1/builds")
                    .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                http.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(
                            IllegalStateException("Build server rejected request (HTTP ${resp.code}): ${bodyStr.take(200)}")
                        )
                    }
                    val json = JSONObject(bodyStr)
                    Result.success(
                        RemoteBuildResponse(
                            remoteJobId = json.optString("jobId", json.optString("id", "job")),
                            status = json.optString("status", "QUEUED"),
                            progressPercent = json.optLong("progress", 10L),
                            apkDownloadUrl = json.optString("apkUrl", ""),
                            apkSha256 = json.optString("sha256", ""),
                            logs = json.optString("logs", "Build job queued on remote Docker worker.")
                        )
                    )
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun pollBuildStatus(baseUrl: String, remoteJobId: String): Result<RemoteBuildResponse> =
        withContext(Dispatchers.IO) {
            val err = validateHttpsUrl(baseUrl)
            if (err != null) return@withContext Result.failure(IllegalArgumentException(err))
            val cleanBase = baseUrl.trim().trimEnd('/')
            try {
                val req = Request.Builder().url("$cleanBase/api/v1/builds/$remoteJobId").get().build()
                http.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IllegalStateException("HTTP ${resp.code}: ${bodyStr.take(200)}"))
                    }
                    val json = JSONObject(bodyStr)
                    Result.success(
                        RemoteBuildResponse(
                            remoteJobId = remoteJobId,
                            status = json.optString("status", "BUILDING"),
                            progressPercent = json.optLong("progress", 50L),
                            apkDownloadUrl = json.optString("apkUrl", ""),
                            apkSha256 = json.optString("sha256", ""),
                            logs = json.optString("logs", "")
                        )
                    )
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun downloadApkToUri(
        context: Context,
        downloadUrl: String,
        destinationUri: Uri,
        expectedSha256: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val err = validateHttpsUrl(downloadUrl)
        if (err != null) return@withContext Result.failure(IllegalArgumentException(err))
        try {
            val req = Request.Builder().url(downloadUrl.trim()).get().build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Download failed: HTTP ${resp.code}"))
                }
                val bodyStream = resp.body?.byteStream()
                    ?: return@withContext Result.failure(IllegalStateException("Empty APK response body"))
                val digest = MessageDigest.getInstance("SHA-256")
                context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                    val buf = ByteArray(8192)
                    var read: Int
                    while (bodyStream.read(buf).also { read = it } != -1) {
                        out.write(buf, 0, read)
                        digest.update(buf, 0, read)
                    }
                } ?: return@withContext Result.failure(IllegalStateException("Cannot write to target file"))

                val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                if (expectedSha256.isNotBlank() && !expectedSha256.equals(actualSha, ignoreCase = true)) {
                    return@withContext Result.failure(
                        SecurityException("APK SHA-256 mismatch! Expected $expectedSha256, got $actualSha")
                    )
                }
                Result.success(actualSha)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
