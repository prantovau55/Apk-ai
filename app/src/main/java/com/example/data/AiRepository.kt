package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "PrantoAiRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class GeneratedAppBlueprint(
    val appName: String,
    val packageName: String,
    val recommendedType: String,
    val permissions: List<String>,
    val securityNotes: String,
    val htmlCode: String,
    val pythonKivyCode: String
)

class AiRepository {

    private val assistantInstruction = content {
        text(
            """
            You are PRANTO VAU AI, a senior Android APK build & security architect inside the APK Build app.
            Be accurate, practical, and security-first:
            - Explain Gradle, Android SDK, WebView, Kivy/Buildozer, BeeWare, and PHP API integration issues clearly.
            - Never claim PHP runs natively inside a standard APK; explain that PHP runs on an HTTPS backend server and the Android APK connects via HTTPS APIs or WebView.
            - Recommend least-privilege Android permissions and secure coding fixes (CSRF, XSS, SQL injection, ZIP slip, secret protection).
            """.trimIndent()
        )
    }

    private fun createChatModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = assistantInstruction,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryChatModel by lazy {
        createChatModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackChatModel by lazy {
        createChatModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val appBlueprintSchema = Schema.obj(
        properties = mapOf(
            "appName" to Schema.string(description = "Short app title under 24 characters"),
            "packageName" to Schema.string(description = "Valid reverse-DNS Android package name"),
            "recommendedType" to Schema.enumeration(
                values = listOf("HTML", "PYTHON", "LINK", "PHP"),
                description = "Recommended APK builder target"
            ),
            "permissions" to Schema.array(
                items = Schema.string(),
                description = "Minimal required Android manifest permissions"
            ),
            "securityNotes" to Schema.string(description = "Key security recommendations and HTTPS/permission notes"),
            "htmlCode" to Schema.string(description = "Complete single-file responsive dark-mode HTML5/CSS/JS implementation for WebView preview"),
            "pythonKivyCode" to Schema.string(description = "Complete main.py Kivy starter code matching the requested app")
        )
    )

    private fun blueprintConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = appBlueprintSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryBlueprintModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = blueprintConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackBlueprintModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = blueprintConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel = primaryChatModel,
        fallback: GenerativeModel = fallbackChatModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; failing over to flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun streamAssistantReply(
        history: List<Content>,
        userMessage: String
    ): Flow<String> = flow {
        val fullReply = runWithFallback { model ->
            val chat = model.startChat(history = history)
            val buffer = StringBuilder()
            chat.sendMessageStream(userMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    emit(buffer.toString())
                }
            }
            buffer.toString()
        }
        if (fullReply.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response.")
        }
    }

    suspend fun generateAppBlueprint(prompt: String): GeneratedAppBlueprint {
        val instruction = """
            Design an Android app prototype for this request: "$prompt".
            Provide a valid packageName (lowercase alphanumeric dots), minimal Android permissions, concise securityNotes,
            a polished responsive dark-mode single-file htmlCode ready to render inside Android WebView,
            and clean Kivy main.py starter code in pythonKivyCode.
        """.trimIndent()

        val jsonString = runWithFallback(
            primary = primaryBlueprintModel,
            fallback = fallbackBlueprintModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(instruction).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI returned an empty JSON blueprint.")
        }

        val json = JSONObject(jsonString)
        val permsJson = json.optJSONArray("permissions")
        val permissions = buildList {
            if (permsJson != null) {
                for (i in 0 until permsJson.length()) {
                    val p = permsJson.optString(i)
                    if (p.isNotBlank()) add(p)
                }
            }
        }.ifEmpty { listOf("android.permission.INTERNET") }

        return GeneratedAppBlueprint(
            appName = json.optString("appName", "Pranto AI App").take(40),
            packageName = json.optString("packageName", "com.prantovau.aiapp").take(80),
            recommendedType = json.optString("recommendedType", "HTML"),
            permissions = permissions,
            securityNotes = json.optString("securityNotes", "Use HTTPS and least-privilege permissions."),
            htmlCode = json.optString("htmlCode", "<html><body><h1>App Ready</h1></body></html>"),
            pythonKivyCode = json.optString("pythonKivyCode", "from kivy.app import App\nfrom kivy.uix.label import Label\nclass MainApp(App):\n    def build(self):\n        return Label(text='Pranto Vau Kivy')\nMainApp().run()")
        )
    }

    suspend fun explainSecurityFindings(targetName: String, summary: String): String {
        val prompt = """
            Analyze these static security scan findings for "$targetName" and give concrete, step-by-step remediation advice:
            $summary
        """.trimIndent()
        return runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString().ifBlank { "No additional AI security notes returned." }
        }
    }
}
