@file:OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)

package com.ggervzsss.gasta.ledger

import java.time.LocalDate
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Portion(
    val person: String, val source: String, val cents: Long,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val mine: Boolean = false,
)

/** The wire name and omitted default fields preserve older sheet journals.
 * Notes have no account IDs or financial effects. */
@Serializable @SerialName("sheet")
data class OpenSheet(
    val title: String, val portions: List<Portion> = emptyList(), val date: String? = null,
    val category: String? = null, val archived: Boolean = false,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val amount: Long? = null,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val description: String = "",
    @EncodeDefault(EncodeDefault.Mode.NEVER) val pinned: Boolean = false,
) : Action {
    val assigned get() = portions.map { it.cents }.total()
    val cents get() = amount ?: assigned
    val mine get() = portions.filter { it.mine }.map { it.cents }.total()
}

internal fun Posting.saveNote(note: OpenSheet) {
    require(note.cents > 0) { "Enter a positive amount." }
    require(note.portions.all { it.person.isNotBlank() && it.cents > 0 }) { "Give each contribution a name and amount." }
    require(note.portions.isEmpty() || note.assigned == note.cents) { "Assign the full note amount or remove the breakdown." }
    note.date?.let { require(runCatching { LocalDate.parse(it).year in 1..9999 }.getOrDefault(false)) { "Enter a valid date." } }
    position = position.copy(sheets = position.sheets + (entry.id to note))
}
