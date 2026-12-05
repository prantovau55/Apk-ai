package com.example.security

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipInputStream

data class ApkMetadataReport(
    val fileName: String,
    val appLabel: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int,
    val targetSdk: Int,
    val fileSizeBytes: Long,
    val apkSha256: String,
    val signingCertSha256: String,
    val requestedPermissions: List<String>,
    val dexCount: Int,
    val nativeAbis: List<String>,
    val totalArchiveEntries: Int
)

object ApkInspector {

    fun inspectApkUri(context: Context, uri: Uri): ApkMetadataReport {
        val fileName = SecurityScannerEngine.resolveDisplayName(context, uri)
        val tempFile = File(context.cacheDir, "inspect_${System.currentTimeMillis()}.apk")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var byteCount = 0L
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempFile.outputStream().use { output ->
                    val buf = ByteArray(8192)
                    var read: Int
                    while (input.read(buf).also { read = it } != -1) {
                        output.write(buf, 0, read)
                        digest.update(buf, 0, read)
                        byteCount += read
                    }
                }
            } ?: throw IllegalStateException("Unable to read selected APK stream.")

            val apkSha = digest.digest().joinToString("") { "%02x".format(it) }

            val pm = context.packageManager
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_PERMISSIONS or PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                @Suppress("DEPRECATION")
                PackageManager.GET_PERMISSIONS or PackageManager.GET_SIGNATURES
            }

            val pkgInfo: PackageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(tempFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(tempFile.absolutePath, flags)
            } ?: throw IllegalArgumentException("File is not a valid Android APK archive.")

            val appInfo = pkgInfo.applicationInfo
            appInfo?.sourceDir = tempFile.absolutePath
            appInfo?.publicSourceDir = tempFile.absolutePath

            val appLabel = appInfo?.loadLabel(pm)?.toString() ?: fileName
            val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.versionCode.toLong()
            }

            val signingCertSha = extractSigningSha256(pkgInfo)
            val permissions = pkgInfo.requestedPermissions?.toList() ?: emptyList()

            var dexCount = 0
            var entries = 0
            val abis = mutableSetOf<String>()
            tempFile.inputStream().use { fis ->
                ZipInputStream(fis).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        entries++
                        val name = entry.name
                        if (name.endsWith(".dex")) dexCount++
                        if (name.startsWith("lib/") && name.count { it == '/' } >= 2) {
                            abis += name.substringAfter("lib/").substringBefore("/")
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }

            return ApkMetadataReport(
                fileName = fileName,
                appLabel = appLabel,
                packageName = pkgInfo.packageName ?: "unknown",
                versionName = pkgInfo.versionName ?: "1.0",
                versionCode = versionCode,
                minSdk = appInfo?.minSdkVersion ?: 24,
                targetSdk = appInfo?.targetSdkVersion ?: 36,
                fileSizeBytes = byteCount,
                apkSha256 = apkSha,
                signingCertSha256 = signingCertSha,
                requestedPermissions = permissions,
                dexCount = dexCount,
                nativeAbis = abis.sorted(),
                totalArchiveEntries = entries
            )
        } finally {
            tempFile.delete()
        }
    }

    private fun extractSigningSha256(pkgInfo: PackageInfo): String {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.signatures
        }
        val firstSig = signatures?.firstOrNull() ?: return "Unsigned / Not Present"
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(firstSig.toByteArray()).joinToString(":") { "%02X".format(it) }
    }
}
