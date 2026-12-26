package com.ggervzsss.gasta.ledger

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
data class Category(
    val id: String,
    val name: String,
    val icon: String = "category",
    // Keep existing journal and backup payloads byte-compatible when active.
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val archived: Boolean = false,
)

@Serializable
data class Preset(
    val id: String,
    val name: String,
    val cents: Long,
    val category: String? = null,
    val note: String = "",
    val icon: String = "receipt",
)

@Serializable
data class Catalog(
    val categories: List<Category> = listOf(
        Category("food", "Food", "food"), Category("transport", "Transport", "transport"),
        Category("groceries", "Groceries", "shopping"), Category("bills", "Bills", "receipt"),
        Category("health", "Health", "health"), Category("shopping", "Shopping", "shopping"),
        Category("coffee", "Coffee", "coffee"), Category("education", "Education", "education"),
    ),
    val presets: List<Preset> = emptyList(),
    val pins: List<String?> = List(12) { null },
) {
    fun category(id: String?) = categories.firstOrNull { it.id == id }
    fun isArchived(id: String?) = category(id)?.archived == true

    fun setArchived(id: String, archived: Boolean): Catalog {
        val current = requireNotNull(category(id)) { "This category no longer exists." }
        return copy(categories = categories.map { if (it.id == id) current.copy(archived = archived) else it })
    }

    fun search(query: String) = presets.filter { preset ->
        listOf(preset.name, preset.note, category(preset.category)?.name.orEmpty())
            .any { it.contains(query.trim(), ignoreCase = true) }
    }

    fun validate() {
        val ids = presets.map { it.id }
        require(categories.all { it.id.isNotBlank() && it.name.isNotBlank() })
        require(categories.distinctBy { it.id }.size == categories.size)
        require(categories.distinctBy { it.name.trim().lowercase() }.size == categories.size) { "Category already exists." }
        require(ids.distinct().size == ids.size)
        require(presets.all { it.name.isNotBlank() && it.id.isNotBlank() && it.cents > 0 && (it.category == null || category(it.category) != null) })
        require(pins.size == 12 && pins.filterNotNull().all { it in ids } && pins.filterNotNull().distinct().size == pins.filterNotNull().size)
    }
}

@Serializable @SerialName("catalog")
data class ChangeCatalog(val catalog: Catalog) : Action
