package com.ringgitwise.app.ui

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.ringgitwise.app.BuildConfig
import com.ringgitwise.app.data.*
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    repository: FinanceRepository,
    avatar: Bitmap?,
    onPickPhoto: (forAvatar: Boolean) -> Unit,
    onAdjustPhoto: (forAvatar: Boolean) -> Unit,
    onEditBudget: () -> Unit,
    onClearData: () -> Unit,
    onOpenUpdate: (AppUpdateInfo) -> Unit
) {
    val scope = rememberCoroutineScope()
    val budget by repository.monthlyBudget.collectAsState()
    val savedPayTo by repository.userDuitNowInfo.collectAsState()
    val themeMode by repository.themeMode.collectAsState()
    val season by repository.seasonalTheme.collectAsState()
    val packOn by repository.themePackOn.collectAsState()
    val today by repository.today.collectAsState()
    val hasWallpaper by repository.hasCustomBackground.collectAsState()
    val dim by repository.customBgDim.collectAsState()
    val cardAlpha by repository.cardAlpha.collectAsState()
    val autoCheck by repository.autoCheckUpdates.collectAsState()
    val available by repository.availableUpdate.collectAsState()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.lg).padding(top = Space.sm, bottom = Space.xxl).navigationBarsPadding().imePadding(),
        verticalArrangement = Arrangement.spacedBy(Space.md)
    ) {
        SectionHeader("You")
        AppCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
                Avatar(avatar, 64.dp)
                Column {
                    TextButton(onClick = { onPickPhoto(true) }) { Text(if (avatar == null) "Add a photo" else "Change photo") }
                    if (avatar != null) Row {
                        TextButton(onClick = { onAdjustPhoto(true) }) { Text("Adjust") }
                        TextButton(onClick = { repository.removeProfileImage() }) { Text("Remove") }
                    }
                }
            }
            Spacer(Modifier.height(Space.md))
            ListRow(Icons.Outlined.Tune, MaterialTheme.colorScheme.primary, "Monthly budget", formatRMExact(budget), onClick = onEditBudget)
            Spacer(Modifier.height(Space.sm))
            var payTo by rememberSaveable { mutableStateOf(savedPayTo) }
            SettingField(payTo, { payTo = it; repository.setDuitNowInfo(it) }, "Your DuitNow or bank account", "Added to messages asking friends to pay you back")
        }

        SectionHeader("Appearance")
        ThemeModeSelector(themeMode, repository::setThemeMode)
        ThemePackCard(repository)
        Text("Seasonal theme", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = Space.sm))
        if (packOn) Text("Paused while the theme pack is on", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SeasonSelector(season, today, repository::setSeasonalTheme)
        AppCard {
            Text("Wallpaper", style = MaterialTheme.typography.titleMedium)
            Row {
                TextButton(onClick = { onPickPhoto(false) }) { Text(if (hasWallpaper) "Change" else "Choose a picture") }
                if (hasWallpaper) {
                    TextButton(onClick = { onAdjustPhoto(false) }) { Text("Adjust") }
                    TextButton(onClick = { repository.removeBackgroundImage() }) { Text("Remove") }
                }
            }
            if (hasWallpaper) {
                Text("See-through cards", style = MaterialTheme.typography.bodyMedium)
                Slider(value = 1f - cardAlpha, onValueChange = { repository.setCardAlpha(1f - it) }, valueRange = 0.05f..0.6f)
                Text("Wallpaper dimming", style = MaterialTheme.typography.bodyMedium)
                Slider(value = dim, onValueChange = repository::setCustomBgDim, valueRange = 0.35f..0.92f)
            }
        }

        SectionHeader("Gemini")
        GeminiCard(repository)

        SectionHeader("Updates")
        AppCard {
            var checking by remember { mutableStateOf(false) }
            var result by remember { mutableStateOf<String?>(null) }
            Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
            result?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            ToggleRow("Check when the app opens", autoCheck, repository::setAutoCheckUpdates)
            val ready = available
            if (ready != null) {
                Button(onClick = { onOpenUpdate(ready) }, shape = RoundedCornerShape(Radius.button), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Update to ${ready.latestVersion}") }
            } else {
                OutlinedButton(
                    onClick = {
                        checking = true
                        scope.launch {
                            repository.checkForUpdates()
                                .onSuccess { if (it.hasUpdate) onOpenUpdate(it) else result = "You have the latest version" }
                                .onFailure { result = "Couldn't check for updates. ${it.message.orEmpty()}" }
                            checking = false
                        }
                    },
                    enabled = !checking, shape = RoundedCornerShape(Radius.button), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                ) { Text(if (checking) "Checking" else "Check for updates") }
            }
        }

        var advanced by rememberSaveable { mutableStateOf(false) }
        TextButton(onClick = { advanced = !advanced }) {
            Text("Advanced")
            Icon(if (advanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
        }
        if (advanced) {
            AppCard {
                val savedRepo by repository.githubRepoSlug.collectAsState()
                var slug by rememberSaveable { mutableStateOf(savedRepo) }
                SettingField(
                    slug, { slug = it; repository.setGithubRepoSlug(it) }, "Update source (owner/repository)",
                    if (slug.isBlank()) "Using ${UpdateManager.DEFAULT_REPO}" else "Only change this to a GitHub repository you trust"
                )
                Spacer(Modifier.height(Space.lg))
                OutlinedButton(
                    onClick = onClearData,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(Radius.button), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                ) { Text("Delete all entries") }
            }
        }
    }
}

@Composable
private fun GeminiCard(repository: FinanceRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val savedKey by repository.geminiApiKey.collectAsState()
    val savedModel by repository.geminiModel.collectAsState()
    var key by remember { mutableStateOf(savedKey) }
    var model by rememberSaveable { mutableStateOf(savedModel) }
    var other by rememberSaveable { mutableStateOf(GeminiModels.CHOICES.none { it.id == savedModel }) }
    var visible by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Result<String>?>(null) }

    AppCard {
        Text("Optional. Reads PDF statements and difficult photos, and answers questions about your spending.", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(Space.sm))
        Text(
            "Files and text you scan are sent to Google when a key is saved. If you ask a question or for a change, your monthly totals, who owes you and up to ${GeminiLedger.MAX_ENTRIES} latest entries are sent too. With a free key, Google may use what you send to improve its products. Without a key, scanning stays on your phone.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(Space.md))
        OutlinedTextField(
            value = key,
            onValueChange = { key = it; repository.setGeminiApiKey(it); result = null },
            label = { Text("API key") },
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { visible = !visible }) {
                    Icon(if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = if (visible) "Hide key" else "Show key")
                }
            },
            singleLine = true, shape = RoundedCornerShape(Radius.button), modifier = Modifier.fillMaxWidth()
        )
        if (key.isBlank()) {
            TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))) }) { Text("Get a key from Google") }
        } else {
            Spacer(Modifier.height(Space.md))
            Text("Model", style = MaterialTheme.typography.titleSmall)
            GeminiModels.CHOICES.forEach { choice ->
                ModelRow(choice.name, choice.about, !other && model == choice.id) {
                    other = false; model = choice.id; repository.setGeminiModel(choice.id); result = null
                }
            }
            ModelRow("Another model", "Type its name from Google's list", other) { other = true }
            if (other) SettingField(model, { model = it; repository.setGeminiModel(it); result = null }, "Model name", if (model.isBlank()) "Using ${GeminiModels.DEFAULT}" else null)
            Spacer(Modifier.height(Space.sm))
            OutlinedButton(
                onClick = {
                    testing = true
                    result = null
                    scope.launch { result = repository.testGeminiApiKey(key, model); testing = false }
                },
                enabled = !testing, shape = RoundedCornerShape(Radius.button), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            ) { Text(if (testing) "Testing" else "Test key") }
            result?.let { r ->
                Text(
                    r.getOrElse { it.message ?: "The test didn't work. Try again." },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (r.isSuccess) adaptiveSuccessColor() else MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = Space.sm)
                )
            }
        }
    }
}

@Composable
private fun ModelRow(name: String, about: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).selectable(selected, role = Role.RadioButton, onClick = onSelect).padding(vertical = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md)
    ) {
        RadioButton(selected = selected, onClick = null)
        Column {
            Text(name, style = MaterialTheme.typography.titleSmall)
            Text(about, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SettingField(value: String, onChange: (String) -> Unit, label: String, help: String?) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, supportingText = help?.let { { Text(it) } },
        singleLine = true, shape = RoundedCornerShape(Radius.button), modifier = Modifier.fillMaxWidth()
    )
}

/** A setting whose whole row can be tapped. */
@Composable
fun ToggleRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, subtitle: String? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = Space.md)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
