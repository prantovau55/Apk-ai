package com.example.data

import android.content.Context
import android.net.Uri
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ProjectBundleGenerator {

    fun exportProjectBundleToUri(
        context: Context,
        uri: Uri,
        project: ApkProject,
        customHtmlContent: String? = null,
        customPythonCode: String? = null
    ): Int {
        var filesWritten = 0
        context.contentResolver.openOutputStream(uri)?.use { os ->
            filesWritten = writeBundle(os, project, customHtmlContent, customPythonCode)
        } ?: throw IllegalStateException("Could not open destination output stream.")
        return filesWritten
    }

    private fun writeBundle(
        outputStream: OutputStream,
        project: ApkProject,
        customHtmlContent: String?,
        customPythonCode: String?
    ): Int {
        var count = 0
        ZipOutputStream(outputStream).use { zos ->
            fun addTextFile(path: String, content: String) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
                count++
            }

            if (project.projectType == ProjectType.PYTHON.name) {
                addTextFile("buildozer.spec", generateBuildozerSpec(project))
                addTextFile(
                    "main.py",
                    customPythonCode?.ifBlank { null } ?: defaultPythonMain(project)
                )
                addTextFile("requirements.txt", "kivy==2.3.0\nrequests\n")
                addTextFile("PRANTO_VAU_BUILD.md", buildInstructions(project))
            } else {
                val pkgPath = project.packageName.replace('.', '/')
                addTextFile("settings.gradle.kts", "rootProject.name = \"${project.appName}\"\ninclude(\":app\")\n")
                addTextFile("build.gradle.kts", rootGradleScript())
                addTextFile("app/build.gradle.kts", appGradleScript(project))
                addTextFile("app/src/main/AndroidManifest.xml", androidManifest(project))
                addTextFile("app/src/main/res/values/strings.xml", "<resources>\n    <string name=\"app_name\">${escapeXml(project.appName)}</string>\n</resources>\n")
                addTextFile("app/src/main/res/values/colors.xml", "<resources>\n    <color name=\"brand_primary\">${project.themePrimaryHex}</color>\n    <color name=\"brand_accent\">${project.themeAccentHex}</color>\n</resources>\n")
                addTextFile("app/src/main/java/$pkgPath/MainActivity.kt", webViewMainActivity(project))
                if (project.projectType == ProjectType.HTML.name || project.projectType == ProjectType.AI_GENERATED.name) {
                    val entryFile = project.htmlEntryFile.ifBlank { "index.html" }
                    val html = customHtmlContent?.ifBlank { null } ?: defaultHtmlPage(project)
                    addTextFile("app/src/main/assets/www/$entryFile", html)
                }
                addTextFile("PRANTO_VAU_BUILD.md", buildInstructions(project))
            }
        }
        return count
    }

    private fun rootGradleScript(): String = """
        plugins {
            id("com.android.application") version "8.7.2" apply false
            id("org.jetbrains.kotlin.android") version "2.0.21" apply false
        }
    """.trimIndent() + "\n"

    private fun appGradleScript(project: ApkProject): String = """
        plugins {
            id("com.android.application")
            id("org.jetbrains.kotlin.android")
        }
        android {
            namespace = "${project.packageName}"
            compileSdk = 35
            defaultConfig {
                applicationId = "${project.packageName}"
                minSdk = 24
                targetSdk = 35
                versionCode = ${project.versionCode}
                versionName = "${project.versionName}"
            }
            buildTypes {
                release { isMinifyEnabled = true }
            }
            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_17
                targetCompatibility = JavaVersion.VERSION_17
            }
            kotlinOptions { jvmTarget = "17" }
        }
        dependencies {
            implementation("androidx.core:core-ktx:1.15.0")
            implementation("androidx.appcompat:appcompat:1.7.0")
        }
    """.trimIndent() + "\n"

    private fun androidManifest(project: ApkProject): String {
        val perms = project.permissions.joinToString("\n") {
            "    <uses-permission android:name=\"$it\" />"
        }
        val orientationAttr = when (project.orientation) {
            AppOrientation.PORTRAIT.name -> "android:screenOrientation=\"portrait\""
            AppOrientation.LANDSCAPE.name -> "android:screenOrientation=\"landscape\""
            else -> ""
        }
        return """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">
            $perms
                <application
                    android:allowBackup="false"
                    android:label="@string/app_name"
                    android:usesCleartextTraffic="false"
                    android:theme="@style/Theme.AppCompat.DayNight.NoActionBar">
                    <activity
                        android:name=".MainActivity"
                        $orientationAttr
                        android:exported="true">
                        <intent-filter>
                            <action android:name="android.intent.action.MAIN" />
                            <category android:name="android.intent.category.LAUNCHER" />
                        </intent-filter>
                    </activity>
                </application>
            </manifest>
        """.trimIndent() + "\n"
    }

    private fun webViewMainActivity(project: ApkProject): String {
        val targetUrl = when (project.projectType) {
            ProjectType.PHP.name -> project.phpServerUrl.ifBlank { "https://api.example.com" }
            ProjectType.HTML.name, ProjectType.AI_GENERATED.name ->
                "file:///android_asset/www/${project.htmlEntryFile.ifBlank { "index.html" }}"
            else -> project.sourceUrl.ifBlank { "https://example.com" }
        }
        return """
            package ${project.packageName}

            import android.annotation.SuppressLint
            import android.os.Bundle
            import android.webkit.WebView
            import android.webkit.WebViewClient
            import androidx.appcompat.app.AppCompatActivity

            class MainActivity : AppCompatActivity() {
                private lateinit var webView: WebView

                @SuppressLint("SetJavaScriptEnabled")
                override fun onCreate(savedInstanceState: Bundle?) {
                    super.onCreate(savedInstanceState)
                    webView = WebView(this).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = ${project.projectType == ProjectType.HTML.name}
                        webViewClient = WebViewClient()
                        loadUrl("$targetUrl")
                    }
                    setContentView(webView)
                }
            }
        """.trimIndent() + "\n"
    }

    private fun generateBuildozerSpec(project: ApkProject): String = """
        [app]
        title = ${project.appName}
        package.name = ${project.packageName.substringAfterLast('.')}
        package.domain = ${project.packageName.substringBeforeLast('.', "com.prantovau")}
        source.dir = .
        version = ${project.versionName}
        requirements = python3,kivy
        orientation = ${project.orientation.lowercase()}
        android.permissions = ${project.permissions.joinToString(",") { it.substringAfterLast('.') }}
        android.api = 35
        android.minapi = 24
    """.trimIndent() + "\n"

    private fun defaultPythonMain(project: ApkProject): String = """
        from kivy.app import App
        from kivy.uix.label import Label

        class PrantoApp(App):
            def build(self):
                return Label(text="${project.appName}")

        if __name__ == "__main__":
            PrantoApp().run()
    """.trimIndent() + "\n"

    private fun defaultHtmlPage(project: ApkProject): String = """
        <!DOCTYPE html>
        <html lang="en">
        <head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        <title>${project.appName}</title></head>
        <body style="background:#070B19;color:#F1F5F9;font-family:sans-serif;padding:24px;">
        <h1>${project.appName}</h1>
        <p>${project.description.ifBlank { "Generated by PRANTO VAU APK Build." }}</p>
        </body></html>
    """.trimIndent()

    private fun buildInstructions(project: ApkProject): String = """
        # PRANTO VAU – APK Build Bundle
        App: ${project.appName} (${project.packageName})
        Type: ${project.projectType}
        Build locally or via your isolated Docker Cloud Build Server:
        - Gradle Android WebView: `./gradlew assembleRelease`
        - Python Kivy Buildozer: `buildozer -v android release`
        - PHP Backend Notice: Host PHP files on an HTTPS PHP 8.x server; this APK connects via HTTPS.
    """.trimIndent() + "\n"

    private fun escapeXml(input: String): String =
        input.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
