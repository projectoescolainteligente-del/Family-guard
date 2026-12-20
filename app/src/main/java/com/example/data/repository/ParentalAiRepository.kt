package com.example.data.repository

import android.util.Log
import com.example.data.model.AiReportType
import com.example.data.model.AppUsageRecord
import com.example.data.model.ChildProfile
import com.example.data.model.SharedNotification
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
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
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "ParentalAiRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

data class GeneratedParentalAnalysis(
    val summary: String,
    val riskLevel: String,
    val cyberbullyingNote: String,
    val recommendations: List<String>
)

class ParentalAiRepository {

    private val analysisSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "Resumo claro em português europeu dos hábitos digitais e segurança."),
            "riskLevel" to Schema.enumeration(
                values = listOf("LOW", "MODERATE", "HIGH"),
                description = "Nível de atenção recomendado para os pais."
            ),
            "cyberbullyingNote" to Schema.string(
                description = "Análise prudente sobre possíveis sinais de cyberbullying nos resumos voluntariamente partilhados (sem acusar nem inventar)."
            ),
            "recommendations" to Schema.array(
                items = Schema.string(),
                description = "Lista de 3 a 5 recomendações práticas e saudáveis em português."
            )
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = analysisSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val systemPrompt = content {
        text(
            "És um assistente parental inteligente do aplicativo Family Guard. " +
                "Responde sempre em português claro, empático e construtivo. " +
                "Analisa apenas os dados agregados e resumos não sensíveis fornecidos pelos pais com consentimento. " +
                "Nunca incentives vigilância oculta nem julgues a criança. Sugere limites equilibrados, diálogo familiar " +
                "e alerta com cautela apenas se houver sinais concretos nos textos voluntariamente partilhados."
        )
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary AI model timed out; trying fallback", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary AI model transient error; trying fallback", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun generateParentalReport(
        reportType: AiReportType,
        child: ChildProfile,
        apps: List<AppUsageRecord>,
        notifications: List<SharedNotification>,
        optionalSharedNote: String
    ): Result<GeneratedParentalAnalysis> {
        val topAppsText = if (apps.isEmpty()) {
            "Sem aplicações registadas ainda."
        } else {
            apps.take(8).joinToString("; ") {
                "${it.appName} (${it.category}): ${it.minutesToday} min hoje, limite ${it.dailyLimitMinutes} min"
            }
        }
        val safeNotifSummary = if (notifications.isEmpty()) {
            "Nenhuma notificação partilhada."
        } else {
            notifications.take(10).joinToString(" | ") {
                "${it.appName} [${it.category}]: ${it.contentPreview}"
            }
        }
        val prompt = """
            Tipo de análise: ${reportType.labelPt}
            Perfil: ${child.name} (${child.age?.let { "$it anos" } ?: "idade não definida"})
            Tempo de ecrã hoje: ${child.dailyScreenTimeMinutes} min (${if (child.dailyLimitMinutes > 0) "limite diário: ${child.dailyLimitMinutes} min" else "sem limite diário"})
            Horário de estudo: ${child.studySchedule}
            Horário de descanso: ${child.bedtimeSchedule}
            Bateria actual: ${child.batteryPercent}%
            Aplicações: $topAppsText
            Notificações não sensíveis autorizadas: $safeNotifSummary
            Nota voluntária do encarregado: ${optionalSharedNote.ifBlank { "Nenhuma nota adicional." }}

            Gera a análise estruturada em JSON com summary, riskLevel (LOW, MODERATE ou HIGH), cyberbullyingNote e recommendations (3 a 5 sugestões práticas).
        """.trimIndent()

        return try {
            val rawJson = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString()
            }
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("O assistente devolveu uma resposta vazia."))
            }
            val json = JSONObject(rawJson)
            val summary = json.optString("summary", "Análise concluída.")
            val riskLevel = json.optString("riskLevel", "LOW").let {
                if (it in setOf("LOW", "MODERATE", "HIGH")) it else "LOW"
            }
            val note = json.optString("cyberbullyingNote", "Sem sinais de risco identificados nos dados partilhados.")
            val recArray = json.optJSONArray("recommendations")
            val recs = if (recArray != null) {
                (0 until recArray.length()).mapNotNull { idx ->
                    recArray.optString(idx).takeIf { it.isNotBlank() }
                }
            } else {
                emptyList()
            }
            Result.success(
                GeneratedParentalAnalysis(
                    summary = summary,
                    riskLevel = riskLevel,
                    cyberbullyingNote = note,
                    recommendations = recs
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI analysis timed out", e)
            Result.failure(Exception("A análise demorou demasiado tempo. Tente novamente."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI analysis failed", e)
            Result.failure(e)
        }
    }
}
