package com.ringgitwise.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ringgitwise.app.data.MoneyInput
import com.ringgitwise.app.data.Split
import com.ringgitwise.app.data.SplitShare

/** A friend in a split that is being typed in. [amount] is only used when the split isn't even. */
data class SplitFriend(val name: String, val amount: String = "", val isSettled: Boolean = false)

/** A split as it is being typed in. [typing] is a name not added to the list yet. */
data class SplitDraft(val friends: List<SplitFriend> = emptyList(), val even: Boolean = true, val typing: String = "") {

    fun add(name: String): SplitDraft {
        val clean = name.tidy()
        return if (clean.isEmpty() || has(clean)) this else copy(friends = friends + SplitFriend(clean))
    }

    fun has(name: String) = friends.any { it.name.equals(name.tidy(), true) }
    fun remove(name: String) = copy(friends = friends.filter { !it.name.equals(name.tidy(), true) }, typing = if (typing.tidy().equals(name.tidy(), true)) "" else typing)

    /** A name left in the field counts too, so pressing Save right after typing it doesn't lose a friend. */
    fun finished() = add(typing).copy(typing = "")

    /** Keeps the amounts on screen when switching, so there is something to adjust. */
    fun inAmounts(total: Double): SplitDraft =
        if (!even) this else copy(even = false, friends = friends.map { it.copy(amount = if (total > 0) MoneyInput.format(Split.even(total, friends.size)) else "") })

    fun shares(total: Double): List<SplitShare> = friends.map {
        SplitShare(it.name, if (even) Split.even(total, friends.size) else MoneyInput.parse(it.amount) ?: 0.0, it.isSettled)
    }

    /** Why this can't be saved yet, in words for the user. */
    fun problem(total: Double): String? {
        val shares = shares(total)
        return when {
            shares.isEmpty() -> "Add at least one friend to split with"
            even && shares.any { it.amount <= 0 } -> "That's too little to split between ${shares.size + 1} people"
            shares.any { it.amount <= 0 } -> "Enter how much ${shares.first { it.amount <= 0 }.name} owes"
            Split.yours(total, shares) < 0 -> "The shares are ${formatRMExact(-Split.yours(total, shares))} more than the total"
            else -> null
        }
    }

    companion object {
        fun of(total: Double, shares: List<SplitShare>) =
            SplitDraft(shares.map { SplitFriend(it.name, MoneyInput.format(it.amount), it.isSettled) }, even = Split.isEven(total, shares))

        val Saver = listSaver<SplitDraft, Any>(
            save = { d -> listOf(d.even, d.typing) + d.friends.flatMap { listOf(it.name, it.amount, it.isSettled) } },
            restore = { s ->
                SplitDraft(s.drop(2).chunked(3).map { SplitFriend(it[0] as String, it[1] as String, it[2] as Boolean) }, s[0] as Boolean, s[1] as String)
            }
        )
    }
}

/** Who shares a payment, and how much each of them owes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SplitEditor(draft: SplitDraft, total: Double, recentFriends: List<String>, onChange: (SplitDraft) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        OutlinedTextField(
            value = draft.typing, onValueChange = { onChange(draft.copy(typing = it)) },
            label = { Text("Add a friend") }, singleLine = true,
            trailingIcon = {
                IconButton(onClick = { onChange(draft.finished()) }, enabled = draft.typing.isNotBlank()) { Icon(Icons.Default.Add, contentDescription = "Add friend") }
            },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            // The keyboard stays open for the next name
            keyboardActions = KeyboardActions(onDone = { if (draft.typing.isBlank()) defaultKeyboardAction(ImeAction.Done) else onChange(draft.finished()) }),
            shape = RoundedCornerShape(Radius.button), modifier = Modifier.fillMaxWidth()
        )
        val suggestions = recentFriends.filter { !draft.has(it) }.take(8)
        if (suggestions.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                suggestions.forEach { name ->
                    AssistChip(
                        onClick = { onChange(draft.add(name)) }, label = { Text(name) }, shape = CircleShape,
                        leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    )
                }
            }
        }
        // An even split already counts the name being typed, as saving would
        val shown = if (draft.even) draft.finished() else draft
        if (shown.friends.isEmpty()) return@Column

        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(selected = draft.even, onClick = { onChange(draft.copy(even = true)) }, shape = SegmentedButtonDefaults.itemShape(0, 2), icon = {}) { Text("Evenly") }
            SegmentedButton(selected = !draft.even, onClick = { onChange(draft.finished().inAmounts(total)) }, shape = SegmentedButtonDefaults.itemShape(1, 2), icon = {}) { Text("By amount") }
        }

        val shares = shown.shares(total)
        val yours = Split.yours(total, shares)
        Column {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(end = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Your share", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(
                    if (yours < 0) "Too much" else formatRMExact(yours), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    color = if (yours < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }
            shown.friends.forEachIndexed { i, friend ->
                key(i) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(friend.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (friend.isSettled) Text("Paid you back", style = MaterialTheme.typography.bodySmall, color = adaptiveSuccessColor())
                        }
                        Spacer(Modifier.width(Space.sm))
                        if (draft.even) {
                            Text(formatRMExact(shares[i].amount), style = MaterialTheme.typography.titleSmall)
                        } else {
                            OutlinedTextField(
                                value = friend.amount,
                                onValueChange = { text -> onChange(draft.copy(friends = draft.friends.map { if (it.name == friend.name) it.copy(amount = MoneyInput.sanitize(text)) else it })) },
                                prefix = { Text("RM ") }, singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                shape = RoundedCornerShape(Radius.chip),
                                modifier = Modifier.width(140.dp).padding(vertical = Space.xs).semantics { contentDescription = "What ${friend.name} owes in ringgit" }
                            )
                        }
                        IconButton(onClick = { onChange(draft.remove(friend.name)) }) {
                            Icon(Icons.Default.Close, contentDescription = "Remove ${friend.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
