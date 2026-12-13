package com.example.data.ai

import android.util.Log
import com.example.data.document.DocumentPayload
import com.example.data.model.FolkloreTradition
import com.example.data.model.LiteraryWorld
import com.example.data.model.StoryCharacter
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "LoreAiRepository"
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

data class LiteraryWorldDraft(
    val title: String,
    val mainPlotBasis: String,
    val settingAndPlace: String,
    val timeAndEra: String,
    val themes: List<String>,
    val characters: List<StoryCharacter>
)

data class FolkTaleDraft(
    val title: String,
    val epigraph: String,
    val storyBody: String,
    val moralProverb: String
)

sealed interface TaleStreamEvent {
    data object Starting : TaleStreamEvent
    data class Streaming(val partialText: String, val parsedPreview: FolkTaleDraft) : TaleStreamEvent
    data class Completed(val draft: FolkTaleDraft) : TaleStreamEvent
}

class LoreAiRepository {

    private val worldAnalysisSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(
                description = "Evocative chronicle or world title capturing the essence of the source document."
            ),
            "mainPlotBasis" to Schema.string(
                description = "Literary analysis explaining the central plot and how its conflict forms the mythic foundation, stakes, and laws of this world."
            ),
            "settingAndPlace" to Schema.string(
                description = "Vivid description of the world's physical setting, landscapes, architecture, and sensory atmosphere drawn from the text."
            ),
            "timeAndEra" to Schema.string(
                description = "The historical, cultural, or mythic time period, era, and temporal mood of the story."
            ),
            "themes" to Schema.array(
                items = Schema.string(),
                description = "3 to 7 central literary themes, motifs, or symbols."
            ),
            "characters" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(description = "Character name from the work"),
                        "archetype" to Schema.string(description = "Folklore archetype such as Lantern-Keeper, Trickster, Oath-Breaker"),
                        "roleInMainPlot" to Schema.string(description = "Their function and stakes inside the main plot"),
                        "folkloreTrait" to Schema.string(description = "A distinctive habit, secret, or mythic quirk ideal for a side story"),
                        "originHook" to Schema.string(description = "A side-story seed or untold moment ripe for a folk tale")
                    )
                ),
                description = "3 to 8 compelling characters extracted from the text for side stories."
            )
        )
    )

    private val analysisSystemInstruction = content {
        text(
            """
            You are a literary scholar and master folklorist. Read the supplied document, PDF, or text excerpt carefully.
            Perform deep literary analysis:
            1. Distill the main plot into the mythic foundation of a living world (how the central conflict shapes daily life, rumors, and unwritten laws).
            2. Capture the setting, sensory landscape, and time period/era faithfully from the work.
            3. Extract the cast of characters (protagonists, side figures, antagonists, or notable witnesses) with rich folklore archetypes and untold side-story hooks so each character can star in traditional folk-tale side stories.
            Stay grounded in the actual contents of the supplied document.
            """.trimIndent()
        )
    }

    private val storytellerSystemInstruction = content {
        text(
            """
            You are an oral folklorist telling side stories around a warm hearth.
            Given a literary world (forged from a work's main plot, setting, and era) and chosen characters from that work:
            - Tell a complete, memorable SIDE STORY as an authentic folk tale in the requested tradition.
            - Ground the tale in the world's setting, era, and main-plot backdrop without simply summarizing the original plot—explore an untold evening, detour, origin, or quiet crossroads involving the chosen characters.
            - Use rhythmic, tactile, unforgettable folkloric prose.
            Format your response strictly with these exact section headers on their own lines:
            TITLE: <poetic folk tale title>
            EPIGRAPH: <one short traditional proverb or opening invocation>
            TALE:
            <multi-paragraph folk tale narrative prose>
            MORAL: <one resonant closing proverb or hearthside reflection>
            """.trimIndent()
        )
    }

    private fun analysisConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = worldAnalysisSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun storyConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = analysisConfig(ThinkingLevel.LOW),
            systemInstruction = analysisSystemInstruction
        )
    }

    private val fallbackAnalysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = analysisConfig(ThinkingLevel.MINIMAL),
            systemInstruction = analysisSystemInstruction
        )
    }

    private val primaryStoryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = storyConfig(ThinkingLevel.LOW),
            systemInstruction = storytellerSystemInstruction
        )
    }

    private val fallbackStoryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = storyConfig(ThinkingLevel.MINIMAL),
            systemInstruction = storytellerSystemInstruction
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
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun analyzeDocumentToWorld(
        payload: DocumentPayload,
        preferredTradition: FolkloreTradition,
        focusNote: String,
        onStageChanged: (String) -> Unit
    ): LiteraryWorldDraft {
        onStageChanged("Reading manuscript...")
        val promptNote = buildString {
            append("Analyze this work (${payload.displayName}) for literary world-building and folk-tale character extraction. ")
            append("Preferred storytelling lens: ${preferredTradition.label} (${preferredTradition.description}). ")
            if (focusNote.isNotBlank()) {
                append("Reader focus note: ${focusNote.trim()}. ")
            }
            append("Return structured JSON matching the schema.")
        }

        val inputContent = when (payload) {
            is DocumentPayload.PdfBytes -> content {
                inlineData(payload.bytes, "application/pdf")
                text(promptNote)
            }
            is DocumentPayload.TextContent -> content {
                text("$promptNote\n\n--- SOURCE TEXT ---\n${payload.text}")
            }
        }

        val jsonString = runWithFallback(
            primary = primaryAnalysisModel,
            fallback = fallbackAnalysisModel
        ) { model ->
            val buffer = StringBuilder()
            var stageUpdated = false
            model.generateContentStream(inputContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    if (!stageUpdated && buffer.length > 160) {
                        stageUpdated = true
                        onStageChanged("Mapping world, era & characters...")
                    }
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("The analyzer returned an empty response.")
        }

        val root = JSONObject(jsonString)
        val themesArray = root.optJSONArray("themes")
        val themes = buildList {
            if (themesArray != null) {
                for (i in 0 until themesArray.length()) {
                    val t = themesArray.optString(i).trim()
                    if (t.isNotEmpty()) add(t)
                }
            }
        }

        val charsArray = root.optJSONArray("characters")
        val characters = buildList {
            if (charsArray != null) {
                for (i in 0 until charsArray.length()) {
                    val obj = charsArray.optJSONObject(i) ?: continue
                    val name = obj.optString("name").trim()
                    if (name.isEmpty()) continue
                    add(
                        StoryCharacter(
                            name = name,
                            archetype = obj.optString("archetype").trim().ifBlank { "Wanderer" },
                            roleInMainPlot = obj.optString("roleInMainPlot").trim(),
                            folkloreTrait = obj.optString("folkloreTrait").trim(),
                            originHook = obj.optString("originHook").trim()
                        )
                    )
                }
            }
        }

        return LiteraryWorldDraft(
            title = root.optString("title").trim().ifBlank { payload.displayName },
            mainPlotBasis = root.optString("mainPlotBasis").trim(),
            settingAndPlace = root.optString("settingAndPlace").trim(),
            timeAndEra = root.optString("timeAndEra").trim(),
            themes = themes,
            characters = characters
        )
    }

    fun weaveFolkTaleStream(
        world: LiteraryWorld,
        selectedCharacters: List<StoryCharacter>,
        tradition: FolkloreTradition,
        sideQuestPrompt: String
    ): Flow<TaleStreamEvent> = flow {
        emit(TaleStreamEvent.Starting)

        val charBlock = if (selectedCharacters.isEmpty()) {
            world.characters.take(2)
        } else {
            selectedCharacters
        }.joinToString("\n") { c ->
            "- ${c.name} (${c.archetype}): Main plot role: ${c.roleInMainPlot}. Folklore trait: ${c.folkloreTrait}. Untold hook: ${c.originHook}"
        }

        val prompt = buildString {
            appendLine("WORLD TITLE: ${world.title}")
            appendLine("MAIN PLOT FOUNDATION: ${world.mainPlotBasis}")
            appendLine("SETTING & ATMOSPHERE: ${world.settingAndPlace}")
            appendLine("TIME & ERA: ${world.timeAndEra}")
            if (world.themes.isNotEmpty()) {
                appendLine("THEMES: ${world.themes.joinToString(", ")}")
            }
            appendLine()
            appendLine("FEATURED CHARACTERS FOR THIS SIDE STORY:")
            appendLine(charBlock.ifBlank { "Draw from the inhabitants of this world." })
            appendLine()
            appendLine("FOLKLORE TRADITION: ${tradition.label} — ${tradition.description}")
            if (sideQuestPrompt.isNotBlank()) {
                appendLine("USER SIDE-STORY PREMISE: ${sideQuestPrompt.trim()}")
            } else {
                appendLine("USER SIDE-STORY PREMISE: Tell an evocative folk-tale side story taking place in the margins of the main plot, spotlighting how these characters navigate the world's setting and era.")
            }
            appendLine()
            appendLine("Tell a rich 450 to 750 word folk tale now.")
        }

        val fullText = runWithFallback(
            primary = primaryStoryModel,
            fallback = fallbackStoryModel
        ) { model ->
            val accumulated = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    val current = accumulated.toString()
                    emit(TaleStreamEvent.Streaming(current, parseFolkTaleSections(current)))
                }
            }
            accumulated.toString()
        }

        if (fullText.isBlank()) {
            throw IllegalStateException("The storyteller returned an empty tale.")
        }
        emit(TaleStreamEvent.Completed(parseFolkTaleSections(fullText)))
    }

    private fun parseFolkTaleSections(raw: String): FolkTaleDraft {
        val lines = raw.lines()
        var title = ""
        var epigraph = ""
        val taleLines = mutableListOf<String>()
        var moral = ""

        var activeSection = "TALE"
        for (line in lines) {
            val trimmed = line.trim()
            when {
                trimmed.startsWith("TITLE:", ignoreCase = true) -> {
                    title = trimmed.substringAfter(":").trim()
                    activeSection = "TITLE"
                }
                trimmed.startsWith("EPIGRAPH:", ignoreCase = true) -> {
                    epigraph = trimmed.substringAfter(":").trim()
                    activeSection = "EPIGRAPH"
                }
                trimmed.startsWith("TALE:", ignoreCase = true) -> {
                    val after = trimmed.substringAfter(":").trim()
                    if (after.isNotEmpty()) taleLines.add(after)
                    activeSection = "TALE"
                }
                trimmed.startsWith("MORAL:", ignoreCase = true) -> {
                    moral = trimmed.substringAfter(":").trim()
                    activeSection = "MORAL"
                }
                else -> {
                    when (activeSection) {
                        "EPIGRAPH" -> if (trimmed.isNotEmpty()) {
                            epigraph = if (epigraph.isEmpty()) trimmed else "$epigraph $trimmed"
                        }
                        "MORAL" -> if (trimmed.isNotEmpty()) {
                            moral = if (moral.isEmpty()) trimmed else "$moral $trimmed"
                        }
                        "TALE" -> taleLines.add(line)
                    }
                }
            }
        }

        val cleanBody = taleLines.joinToString("\n").trim()
        return FolkTaleDraft(
            title = title.ifBlank { "A Tale from the Margins" },
            epigraph = epigraph.trim('"'),
            storyBody = cleanBody.ifBlank { raw.trim() },
            moralProverb = moral.trim('"')
        )
    }
}
