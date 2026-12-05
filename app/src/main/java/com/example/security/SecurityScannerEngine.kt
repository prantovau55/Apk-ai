package com.example.security

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.RiskLevel
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

data class SecurityFinding(
    val severity: String,
    val category: String,
    val fileOrEntry: String,
    val description: String
)

data class ScanReport(
    val targetName: String,
    val targetType: String,
    val riskLevel: RiskLevel,
    val passedZipSlipCheck: Boolean,
    val filesScanned: Int,
    val findings: List<SecurityFinding>,
    val detectedDependencies: List<String> = emptyList(),
    val previewHtmlContent: String? = null,
    val summaryText: String
)

object SecurityScannerEngine {

    private const val MAX_ENTRY_BYTES = 2 * 1024 * 1024 // 2 MB per text entry inspection cap
    private const val MAX_TOTAL_UNCOMPRESSED_BYTES = 50L * 1024L * 1024L // 50 MB ZIP bomb guard

    private val secretPatterns = listOf(
        "Private Key Material" to Regex("-----BEGIN (RSA|EC|DSA|OPENSSH|PRIVATE) KEY-----"),
        "Hardcoded Google API Key" to Regex("AIza[0-9A-Za-z\\-_]{35}"),
        "Hardcoded OpenAI/Secret Token" to Regex("sk-[A-Za-z0-9]{20,}"),
        "Hardcoded AWS Key" to Regex("AKIA[0-9A-Z]{16}"),
        "Hardcoded Password Literal" to Regex("(?i)(password|db_pass|secret_key)\\s*[:=]\\s*['\"][^'\"\\s]{4,}['\"]")
    )

    private val phpVulnerabilityPatterns = listOf(
        "PHP Code Execution (eval/exec)" to Regex("""(?i)\b(eval|shell_exec|passthru|system|proc_open)\s*\("""),
        "Potential SQL Injection" to Regex("""(?i)(SELECT|INSERT|UPDATE|DELETE).*\${'$'}_(GET|POST|REQUEST|COOKIE)"""),
        "Unescaped Output (XSS)" to Regex("""(?i)echo\s+\${'$'}_(GET|POST|REQUEST)""")
    )

    private val webVulnerabilityPatterns = listOf(
        "Unsafe JS eval()" to Regex("\\beval\\s*\\("),
        "Cleartext HTTP Resource" to Regex("http://(?!localhost|127\\.0\\.0\\.1)[a-zA-Z0-9.-]+"),
        "DOM innerHTML Sink" to Regex("\\.innerHTML\\s*=")
    )

    private val pythonVulnerabilityPatterns = listOf(
        "OS Command Execution" to Regex("(os\\.system|subprocess\\.(Popen|run|call).*shell\\s*=\\s*True)"),
        "Unsafe Pickle Deserialization" to Regex("pickle\\.loads?\\s*\\("),
        "Dynamic eval/exec" to Regex("\\b(eval|exec)\\s*\\(")
    )

    fun resolveDisplayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) {
                return cursor.getString(idx) ?: "selected_file"
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "selected_file"
    }

    fun scanUri(context: Context, uri: Uri): ScanReport {
        val fileName = resolveDisplayName(context, uri)
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val findings = mutableListOf<SecurityFinding>()
        val detectedDeps = mutableListOf<String>()
        var passedZipSlip = true
        var filesScanned = 0
        var previewHtml: String? = null

        if (ext == "zip" || ext == "apk") {
            var totalBytes = 0L
            context.contentResolver.openInputStream(uri)?.use { raw ->
                ZipInputStream(raw).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val name = entry.name
                        if (name.contains("..") || name.startsWith("/") || name.startsWith("\\")) {
                            passedZipSlip = false
                            findings += SecurityFinding(
                                severity = "CRITICAL",
                                category = "ZIP Slip Traversal",
                                fileOrEntry = name,
                                description = "Archive entry attempts directory traversal outside extraction sandbox."
                            )
                        }
                        if (!entry.isDirectory) {
                            filesScanned++
                            val buffer = ByteArray(8192)
                            val out = ByteArrayOutputStream()
                            var read: Int
                            var entryBytes = 0
                            while (zis.read(buffer).also { read = it } != -1) {
                                totalBytes += read
                                if (totalBytes > MAX_TOTAL_UNCOMPRESSED_BYTES) {
                                    findings += SecurityFinding(
                                        severity = "CRITICAL",
                                        category = "ZIP Bomb Protection",
                                        fileOrEntry = name,
                                        description = "Archive exceeds 50 MB safe inspection threshold; aborted."
                                    )
                                    break
                                }
                                if (entryBytes < MAX_ENTRY_BYTES) {
                                    out.write(buffer, 0, read)
                                    entryBytes += read
                                }
                            }
                            if (totalBytes > MAX_TOTAL_UNCOMPRESSED_BYTES) break

                            val entryExt = name.substringAfterLast('.', "").lowercase()
                            if (entryExt in setOf("html", "htm", "js", "css", "php", "py", "txt", "json", "xml", "spec", "toml")) {
                                val text = out.toString(Charsets.UTF_8.name())
                                if (previewHtml == null && (name.endsWith("index.html", true) || entryExt == "html")) {
                                    previewHtml = text
                                }
                                inspectTextContent(name, entryExt, text, findings, detectedDeps)
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }
        } else {
            filesScanned = 1
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                val chars = CharArray(512 * 1024)
                val count = it.read(chars)
                if (count > 0) String(chars, 0, count) else ""
            }.orEmpty()
            if (ext == "html" || ext == "htm") {
                previewHtml = text
            }
            inspectTextContent(fileName, ext, text, findings, detectedDeps)
        }

        val targetType = when (ext) {
            "apk" -> "APK"
            "zip" -> "ZIP"
            "php" -> "PHP"
            "py" -> "PYTHON"
            else -> "HTML"
        }

        val risk = when {
            findings.any { it.severity == "CRITICAL" } -> RiskLevel.CRITICAL
            findings.any { it.severity == "HIGH" } -> RiskLevel.HIGH
            findings.any { it.severity == "MEDIUM" } -> RiskLevel.MEDIUM
            else -> RiskLevel.LOW
        }

        val summary = if (findings.isEmpty()) {
            "Scanned $filesScanned file(s). ZIP Slip check passed. Zero static vulnerabilities detected."
        } else {
            findings.take(12).joinToString("\n") { "[${it.severity}] ${it.category} (${it.fileOrEntry}): ${it.description}" }
        }

        return ScanReport(
            targetName = fileName,
            targetType = targetType,
            riskLevel = risk,
            passedZipSlipCheck = passedZipSlip,
            filesScanned = filesScanned,
            findings = findings,
            detectedDependencies = detectedDeps.distinct(),
            previewHtmlContent = previewHtml,
            summaryText = summary
        )
    }

    fun scanRawText(name: String, ext: String, text: String): ScanReport {
        val findings = mutableListOf<SecurityFinding>()
        val deps = mutableListOf<String>()
        inspectTextContent(name, ext.lowercase(), text, findings, deps)
        val risk = when {
            findings.any { it.severity == "CRITICAL" } -> RiskLevel.CRITICAL
            findings.any { it.severity == "HIGH" } -> RiskLevel.HIGH
            findings.any { it.severity == "MEDIUM" } -> RiskLevel.MEDIUM
            else -> RiskLevel.LOW
        }
        val summary = if (findings.isEmpty()) {
            "Clean static analysis on $name. No high-risk patterns found."
        } else {
            findings.joinToString("\n") { "[${it.severity}] ${it.category}: ${it.description}" }
        }
        return ScanReport(
            targetName = name,
            targetType = ext.uppercase().ifBlank { "HTML" },
            riskLevel = risk,
            passedZipSlipCheck = true,
            filesScanned = 1,
            findings = findings,
            detectedDependencies = deps.distinct(),
            previewHtmlContent = if (ext.equals("html", true)) text else null,
            summaryText = summary
        )
    }

    private fun inspectTextContent(
        name: String,
        ext: String,
        text: String,
        findings: MutableList<SecurityFinding>,
        detectedDeps: MutableList<String>
    ) {
        for ((label, regex) in secretPatterns) {
            if (regex.containsMatchIn(text)) {
                findings += SecurityFinding("HIGH", label, name, "Potential embedded secret or credential detected.")
            }
        }
        when (ext) {
            "php" -> {
                for ((label, regex) in phpVulnerabilityPatterns) {
                    if (regex.containsMatchIn(text)) {
                        findings += SecurityFinding("HIGH", label, name, "Review server-side PHP sanitization and disable dangerous shell execution.")
                    }
                }
            }
            "html", "htm", "js" -> {
                for ((label, regex) in webVulnerabilityPatterns) {
                    if (regex.containsMatchIn(text)) {
                        findings += SecurityFinding("MEDIUM", label, name, "Harden client WebView code against XSS and cleartext traffic.")
                    }
                }
            }
            "py" -> {
                for ((label, regex) in pythonVulnerabilityPatterns) {
                    if (regex.containsMatchIn(text)) {
                        findings += SecurityFinding("HIGH", label, name, "Unsafe Python execution or deserialization pattern.")
                    }
                }
                Regex("^\\s*(?:import|from)\\s+([a-zA-Z0-9_]+)", RegexOption.MULTILINE)
                    .findAll(text)
                    .forEach { match ->
                        val pkg = match.groupValues[1]
                        if (pkg !in setOf("os", "sys", "json", "math", "time", "datetime", "re", "typing")) {
                            detectedDeps += pkg
                        }
                    }
            }
            "txt" -> {
                if (name.endsWith("requirements.txt", true)) {
                    text.lines().map { it.trim() }
                        .filter { it.isNotBlank() && !it.startsWith("#") }
                        .forEach { detectedDeps += it }
                }
            }
            "xml" -> {
                if (text.contains("android:debuggable=\"true\"")) {
                    findings += SecurityFinding("MEDIUM", "Debuggable Manifest", name, "Disable android:debuggable before release distribution.")
                }
                if (text.contains("android:usesCleartextTraffic=\"true\"")) {
                    findings += SecurityFinding("MEDIUM", "Cleartext Traffic Enabled", name, "Prefer HTTPS-only network security config.")
                }
            }
        }
    }
}
