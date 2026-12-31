package com.ggervzsss.gasta.app.groups

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.ledger.Group

internal val GroupIcon.art get() = when (this) {
    GroupIcon.Trip -> R.drawable.art_group_trip
    GroupIcon.Home -> R.drawable.art_group_home
    GroupIcon.Food -> R.drawable.art_group_food
    GroupIcon.Celebration -> R.drawable.art_group_celebration
    GroupIcon.People -> R.drawable.art_group_other
}

internal val GroupBook.owner get() = members.find { it.owner }?.id
internal fun GroupBook.name(id: String) = members.first { it.id == id }.name

@Composable
internal fun GroupEditor(
    id: String?, home: Dashboard, model: GastaModel, busy: Boolean, close: () -> Unit, saved: (String) -> Unit,
) {
    val book = home.position.groups[id]
    val group = book?.definition
    var label by rememberSaveable { mutableStateOf(group?.title.orEmpty()) }
    var icon by rememberSaveable { mutableStateOf(group?.icon ?: GroupIcon.Trip) }
    val people = rememberSaveable(saver = draftItems<Member>()) {
        (group?.members ?: listOf(Member("You", true), Member(""))).toMutableStateList()
    }
    val legacy = if (book?.purchases?.values?.any { it.parts.isEmpty() } == true)
        group?.originalMembers?.ifEmpty { group.members.map { it.id } }.orEmpty() else emptyList()
    val required = remember(book) {
        buildSet {
            addAll(legacy)
            book?.purchases?.values?.forEach { addAll(it.paidBy.keys); addAll(it.parts.keys) }
            book?.settlements?.values?.forEach { add(it.from); add(it.to) }
            book?.refunds?.values?.forEach { add(it.receiver) }
        }
    }
    val duplicate = people.filter { it.name.isNotBlank() }.groupBy { it.name.trim().lowercase() }.any { it.value.size > 1 }
    Panel(if (group == null) "New group" else "Edit group", close) {
        ProtectSheetChanges(label != group?.title.orEmpty() || icon != (group?.icon ?: GroupIcon.Trip) ||
            if (group == null) people.map { it.name to it.owner } != listOf("You" to true, "" to false)
            else people.toList() != group.members)
        Input("Group name", label, { label = it })
        Text("Group icon", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.SpaceBetween) {
            GroupIcon.entries.forEach { choice ->
                Surface({ icon = choice }, Modifier.size(48.dp).semantics { selected = choice == icon },
                    shape = MaterialTheme.shapes.medium,
                    color = if (choice == icon) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = if (choice == icon) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null) {
                    Box(contentAlignment = Alignment.Center) { Illustration(choice.art, size = 38.dp, description = choice.name) }
                }
            }
        }
        val owner = people.firstOrNull { it.owner }
        if (required.isEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Include me", Modifier.weight(1f))
                Checkbox(owner != null, {
                    if (it) people.add(0, Member("You", true)) else {
                        people.removeAll { m -> m.owner }
                        if (people.size < 2) people.add(Member(""))
                    }
                }, Modifier.semantics { contentDescription = "Include me" })
            }
        } else Text("Members in earlier entries stay in the group. New members only share new expenses.",
            style = MaterialTheme.typography.bodySmall)
        people.forEachIndexed { i, person ->
            key(person.id) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        Input(if (person.owner) "My name" else "Member ${i + 1}", person.name,
                            { people[i] = person.copy(name = it) })
                    }
                    if (!person.owner && person.id !in required && people.size > 2)
                        IconButton({ people.removeAt(i) }) {
                            Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_close), "Remove member ${i + 1}")
                        }
                }
            }
        }
        TextButton({ people.add(Member("")) }) { Text("+ Add member") }
        if (duplicate) Text("Use distinct names so each share is clear.", color = MaterialTheme.colorScheme.error)
        Primary(if (group == null) "Create group" else "Save group", !busy && label.isNotBlank() &&
            people.size > 1 && people.all { it.name.isNotBlank() } && !duplicate) {
            val revised = Group(label.trim(), people.map { it.copy(name = it.name.trim()) }, group?.archived ?: false,
                icon, legacy)
            if (id == null) {
                val entry = model.entry(revised)
                model.submit(home.command(add = listOf(entry))) { saved(entry.id) }
            } else model.changeGroup(home, id, revised) { saved(id) }
        }
    }
}

internal fun GastaModel.changeGroup(home: Dashboard, id: String, updated: Group, saved: () -> Unit) {
    launchChecked {
        val previous = requireNotNull(store.detail(id))
        val cmd = home.command(replace = listOf(previous.entry.copy(action = updated)), reason = "Update group")
        organize(cmd, previous, saved)
    }
}
