package com.ringgitwise.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ringgitwise.app.data.FinanceRepository
import com.ringgitwise.app.ui.theme.LocalPackLook
import com.ringgitwise.app.ui.theme.PackCharacter
import com.ringgitwise.app.ui.theme.ThemePacks
import kotlinx.coroutines.launch

/** Turns the theme pack on, picks the main character and adds pictures from a folder. */
@Composable
fun ThemePackCard(repository: FinanceRepository) {
    val on by repository.themePackOn.collectAsState()
    val pack by repository.themePack.collectAsState()
    val leadId by repository.themePackLead.collectAsState()
    val pictureIds by repository.themePackPictures.collectAsState()
    val look = LocalPackLook.current
    val lead = ThemePacks.lead(pack, leadId)
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { folder ->
        if (folder == null) return@rememberLauncherForActivityResult
        busy = true
        message = null
        scope.launch {
            repository.importThemePack(folder)
                .onSuccess {
                    message = "Added ${it.pictures} of ${it.characters} pictures for ${it.name}"
                    repository.setThemePackOn(true)
                }
                .onFailure { message = it.message ?: "Couldn't add pictures from that folder" }
            busy = false
        }
    }

    AppCard {
        ToggleRow(
            "Theme pack", on, repository::setThemePackOn,
            subtitle = "${pack.name}: characters on your cards and their colours across the app"
        )
        Text("Main character", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = Space.sm, bottom = Space.sm))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(Space.sm)
        ) {
            pack.characters.forEach { character ->
                CharacterTile(character, look?.imageOf(character), selected = on && character == lead) {
                    repository.setThemePackLead(character.id)
                    repository.setThemePackOn(true)
                }
            }
        }
        Spacer(Modifier.height(Space.md))
        Text(
            if (pictureIds.isEmpty()) "No pictures yet, so each character has a drawn design"
            else "${pictureIds.size} of ${pack.characters.size} characters have pictures",
            style = MaterialTheme.typography.bodyMedium
        )
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { folderPicker.launch(null) }, enabled = !busy) {
                Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(IconSize.md))
                Spacer(Modifier.width(Space.sm))
                Text(if (busy) "Adding pictures" else if (pictureIds.isEmpty()) "Add pictures from a folder" else "Change folder")
            }
            if (pictureIds.isNotEmpty() && !busy) TextButton(onClick = { repository.removeThemePackPictures(); message = null }) { Text("Remove pictures") }
        }
        Text(
            "Name each picture after a character, like ${pack.characters.take(2).joinToString(" or ") { it.id + ".png" }}, put them in one folder and choose it. " +
                "The pictures are copied into the app and never leave your phone.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CharacterTile(character: PackCharacter, image: ImageBitmap?, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val time = rememberFestiveTime(moving = selected)
    Surface(
        shape = shape,
        color = character.deep,
        contentColor = character.ink,
        border = if (selected) BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier.width(108.dp).clip(shape).selectable(selected, role = Role.RadioButton, onClick = onClick)
    ) {
        Box(Modifier.characterCard(character, image, time, artScale = 0.62f, tile = true).heightIn(min = 148.dp).padding(Space.sm)) {
            if (selected) Icon(Icons.Default.CheckCircle, contentDescription = null, tint = character.accent, modifier = Modifier.size(IconSize.md))
            // Starts below the decoration, however large the text is
            Column(Modifier.align(Alignment.BottomStart).padding(top = 84.dp)) {
                Text(character.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (character.subtitle.isNotEmpty()) Text(character.subtitle, style = MaterialTheme.typography.labelSmall, color = character.accent, maxLines = 1)
            }
        }
    }
}
