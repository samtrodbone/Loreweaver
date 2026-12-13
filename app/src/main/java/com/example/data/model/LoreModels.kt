package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class SourceType(val label: String) {
    PDF("PDF Manuscript"),
    DOCUMENT("Document File"),
    PASTED("Pasted Text");

    companion object {
        fun fromRaw(raw: String?): SourceType =
            entries.firstOrNull { it.name == raw } ?: PASTED
    }
}

enum class FolkloreTradition(val label: String, val description: String) {
    FIRESIDE_FAIRY_TALE(
        "Fireside Fairy Tale",
        "Intimate hearthside voice with enchanted trials, three-fold wonders, and luminous imagery."
    ),
    NORDIC_SAGA(
        "Mythic Saga",
        "Measured, fate-bound cadence echoing stone halls, winter journeys, and quiet courage."
    ),
    FABLE_ALLEGORY(
        "Fable & Allegory",
        "Crisp parabolic tale where small gestures reveal human folly or enduring wisdom."
    ),
    LANTERN_GOTHIC(
        "Lantern-Lit Folklore",
        "Misty twilight mystery steeped in whispered rumors, old promises, and uncanny charm."
    ),
    TRAVELING_BARD(
        "Wandering Chronicler",
        "Warm tavern ballad cadence rich with roadside encounters, humor, and lingering melody."
    )
}

@Keep
@IgnoreExtraProperties
data class StoryCharacter(
    val name: String = "",
    val archetype: String = "",
    val roleInMainPlot: String = "",
    val folkloreTrait: String = "",
    val originHook: String = ""
) {
    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "name" to name.take(100),
        "archetype" to archetype.take(100),
        "roleInMainPlot" to roleInMainPlot.take(400),
        "folkloreTrait" to folkloreTrait.take(200),
        "originHook" to originHook.take(400)
    )
}

@Keep
@IgnoreExtraProperties
data class LiteraryWorld(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val sourceName: String = "",
    val sourceType: String = SourceType.PASTED.name,
    val sourceExcerpt: String? = null,
    val mainPlotBasis: String = "",
    val settingAndPlace: String = "",
    val timeAndEra: String = "",
    val folkloreVoice: String = FolkloreTradition.FIRESIDE_FAIRY_TALE.label,
    val themes: List<String> = emptyList(),
    val characters: List<StoryCharacter> = emptyList(),
    val taleCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FolkTale(
    @DocumentId val id: String = "",
    val userId: String = "",
    val worldId: String = "",
    val title: String = "",
    val epigraph: String? = null,
    val storyBody: String = "",
    val moralProverb: String? = null,
    val traditionStyle: String = FolkloreTradition.FIRESIDE_FAIRY_TALE.label,
    val featuredCharacters: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
