package com.agnoton.app.ui

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.agnoton.app.BuildConfig
import com.agnoton.app.FoundationViewModel
import com.agnoton.app.R
import com.agnoton.app.data.Appearance
import com.agnoton.app.data.BrainMode
import com.agnoton.app.data.DictationLanguage
import com.agnoton.app.data.FoundationState
import com.agnoton.app.data.Preferences
import com.agnoton.app.data.ResearchMode
import com.agnoton.app.data.TrustLevel
import com.agnoton.app.effectiveGateway
import com.agnoton.design.AgnotonSize
import com.agnoton.design.AgnotonSpacing

@Composable
@Suppress("LongMethod")
internal fun SettingsScreen(
    prefs: Preferences,
    model: FoundationViewModel,
    onDoctor: () -> Unit,
    onMemory: () -> Unit,
    onDevice: () -> Unit,
    onLab: () -> Unit,
    onGuide: () -> Unit,
) {
    var address by rememberSaveable(prefs.gatewayUrl) { mutableStateOf(prefs.gatewayUrl) }
    ReadingColumn {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)
        OutlinedButton(onClick = onDevice, modifier = Modifier.fillMaxWidth()) { Text("Device control") }
        OutlinedButton(onClick = onGuide, modifier = Modifier.fillMaxWidth()) { Text("Help & setup") }
        if (com.agnoton.app.BuildConfig.DEBUG || prefs.localBrain.showLab) {
            Button(onClick = onLab, modifier = Modifier.fillMaxWidth()) { Text("Model Lab") }
            SwitchRow("Use Local Brain for chat and Canvas", prefs.localBrain.enabled) { enabled ->
                model.updatePreferences { it.copy(localBrain = it.localBrain.copy(enabled = enabled)) }
            }
        }
        LocalBrainDeveloperSettings(prefs, model)
        SettingsSection("Appearance") {
            ChoiceRow(Appearance.entries, prefs.appearance, { it.name }) { theme ->
                model.updatePreferences { it.copy(appearance = theme) }
            }
            SwitchRow("Reduce motion", prefs.reduceMotion) { selected ->
                model.updatePreferences { it.copy(reduceMotion = selected) }
            }
        }
        SettingsSection("Brain Gateway") {
            Text(
                "Cloud chat sends recent messages to the gateway you choose.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ChoiceRow(BrainMode.entries, prefs.mode, { it.name }) { mode ->
                model.updatePreferences { it.copy(mode = mode) }
            }
            OutlinedTextField(
                value = address,
                onValueChange = { address = it.take(MAX_ADDRESS_CHARS) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Gateway address") },
                placeholder = { Text("https://brain.example.com") },
                singleLine = true,
            )
            OutlinedButton(onClick = { model.saveGateway(address) }, enabled = address != prefs.gatewayUrl) {
                Text("Save address")
            }
            SwitchRow(
                "Allow cloud chat",
                prefs.allowCloud,
                enabled = effectiveGateway(prefs).isNotEmpty(),
            ) { selected ->
                model.updatePreferences { it.copy(allowCloud = selected) }
            }
        }
        SettingsSection("Web research") {
            SwitchRow(
                "Allow public web lookup",
                prefs.allowWeb,
                enabled = prefs.mode != BrainMode.Private,
            ) { selected ->
                model.updatePreferences { it.copy(allowWeb = selected) }
            }
            Text("Search uses English Wikipedia. Private mode keeps research offline.")
            ChoiceRow(ResearchMode.entries, prefs.researchMode, { it.name }) { mode ->
                model.updatePreferences { it.copy(researchMode = mode) }
            }
        }
        SettingsSection("Trust and approvals") {
            ChoiceRow(TrustLevel.entries, prefs.trust, { it.name }) { level ->
                model.updatePreferences { it.copy(trust = level) }
            }
            Text("Cautious asks before each share. Other levels reuse allowed scopes. Deletion always asks.")
            OutlinedButton(onClick = model::clearShareGrants) { Text("Clear share approvals") }
            OutlinedButton(onClick = onMemory) { Text("Open Memory") }
        }
        SettingsSection("Offline") { OfflineSettings(prefs.dictationLanguage) }
        SettingsSection("Companion") {
            CompanionSetup(prefs, model)
        }
        SettingsSection("Voice") {
            Text("Dictation language", style = MaterialTheme.typography.titleSmall)
            ChoiceRow(DictationLanguage.entries, prefs.dictationLanguage, { it.label }) { language ->
                model.updatePreferences { it.copy(dictationLanguage = language) }
            }
            SwitchRow(
                "Use Android system speech service",
                prefs.systemDictation,
                enabled = prefs.mode != BrainMode.Private,
            ) { selected ->
                model.updatePreferences { it.copy(systemDictation = selected) }
            }
            Text(
                "The system speech service may process audio online. Agnoton uses on-device dictation by default.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedButton(onClick = onDoctor, modifier = Modifier.fillMaxWidth()) { Text("Open Doctor") }
        PowerUpdates()
    }
}

@Composable
internal fun DoctorScreen(
    state: FoundationState,
    model: FoundationViewModel,
    onBack: () -> Unit,
) {
    val doctor by model.doctor.collectAsStateWithLifecycle()
    ReadingColumn {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Text("Doctor", style = MaterialTheme.typography.headlineMedium)
        }
        SettingsSection("On this phone") {
            Text(Build.MANUFACTURER + " " + Build.MODEL + " · Android " + Build.VERSION.RELEASE)
            Text("Settings and chat history use Android Keystore encryption.")
            Text(stringResource(R.string.build_edition) + " · " + BuildConfig.VERSION_NAME)
        }
        SettingsSection("Cloud chat") {
            val status = if (state.preferences.allowCloud) "Cloud chat allowed" else "Cloud chat off"
            Text(status, style = MaterialTheme.typography.titleMedium)
            Text(
                doctor
                    ?: if (effectiveGateway(
                            state.preferences,
                        ).isEmpty()
                    ) {
                        "Set a gateway address in Settings."
                    } else {
                        "Ready to check the gateway."
                    },
            )
            Button(onClick = model::checkGateway) { Text("Check gateway") }
        }
    }
}

@Composable
internal fun ReadingColumn(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier =
                Modifier
                    .widthIn(max = AgnotonSize.readingWidth)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(AgnotonSpacing.medium),
            verticalArrangement = Arrangement.spacedBy(AgnotonSpacing.medium),
        ) { content() }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(AgnotonSpacing.inset),
            verticalArrangement = Arrangement.spacedBy(AgnotonSpacing.small),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceRow(
    values: List<T>,
    current: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
) {
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(AgnotonSpacing.small)) {
        for (value in values) {
            FilterChip(selected = value == current, onClick = { onSelect(value) }, label = { Text(label(value)) })
        }
    }
}

@Composable
internal fun SwitchRow(
    label: String,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = AgnotonSize.tap)
                .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AgnotonSpacing.small),
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

private const val MAX_ADDRESS_CHARS = 256

@Composable
private fun LocalBrainDeveloperSettings(
    prefs: Preferences,
    model: FoundationViewModel,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { expanded = !expanded }) { Text("Developer tools") }
    if (expanded) {
        SwitchRow("Show Model Lab", prefs.localBrain.showLab) { enabled ->
            model.updatePreferences { it.copy(localBrain = it.localBrain.copy(showLab = enabled)) }
        }
        SwitchRow("Show experimental model entries", prefs.localBrain.labModels) { enabled ->
            model.updatePreferences { it.copy(localBrain = it.localBrain.copy(labModels = enabled)) }
        }
        SwitchRow("Allow experimental NPU selection", prefs.localBrain.npu) { enabled ->
            model.updatePreferences { it.copy(localBrain = it.localBrain.copy(npu = enabled)) }
        }
    }
}
