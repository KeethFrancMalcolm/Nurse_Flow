package com.example.ui.personal

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.scan.PersonalGeminiKey
import com.example.data.scan.availableGeminiModels
import com.example.domain.personal.*
import kotlinx.coroutines.CancellationException

internal const val SMARTSCAN_SETTINGS = "SmartScan settings"
internal fun settingsDestination(title: String): String = if (title == "Smart scanner") SMARTSCAN_SETTINGS else title

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SmartScanSettings(
    prefs: PersonalPreferences, records: List<PersonalRecord>,
    update: ((PersonalPreferences) -> PersonalPreferences) -> Unit, runAction: PersonalAction,
    persist: suspend ((PersonalPreferences) -> PersonalPreferences) -> Unit,
) {
    val context = LocalContext.current
    val credential = remember(context) { PersonalGeminiKey(context.applicationContext) }
    var hasKey by remember { mutableStateOf(credential.exists()) }
    var secret by remember { mutableStateOf("") }
    var models by remember { mutableStateOf(emptyList<String>()) }
    var model by remember { mutableStateOf(prefs.geminiModel) }
    var message by remember { mutableStateOf("") }
    var alias by remember { mutableStateOf("") }
    var mapping by remember { mutableStateOf("") }
    var reset by remember { mutableStateOf(false) }
    val shifts = records.shiftDefinitions()
    val categories = records.leaveCategories()
    val parser = ShiftInterpreter(shifts, categories)

    ToneCard {
        Text("Recognition", style = MaterialTheme.typography.titleMedium)
        ExpressiveChoices(listOf("Offline", "Manual row", "Cloud-assisted"), prefs.scanMethod,
            { method -> update { it.copy(scanMethod = method) } }, motion = prefs.motion)
        Text("Cloud-assisted prepares a cropped row for consent. Offline and manual entry are always available.")
        ToggleRow("Enhance ink contrast", prefs.scanContrast) { value -> update { it.copy(scanContrast = value) } }
        ToggleRow("Start review with unresolved dates", prefs.scanUnresolvedOnly) { value -> update { it.copy(scanUnresolvedOnly = value) } }
        ExpressiveChoices(listOf("Dates across", "Dates down"), if (prefs.scanOrientation == "VERTICAL") "Dates down" else "Dates across",
            { value -> update { it.copy(scanOrientation = if (value == "Dates down") "VERTICAL" else "HORIZONTAL") } }, motion = prefs.motion)
        Text("Default roster period")
        ExpressiveChoices(listOf("Use calendar setting", "Calendar month", "21st to 20th"),
            when (prefs.scanStartDay) { 1 -> "Calendar month"; 21 -> "21st to 20th"; else -> "Use calendar setting" }, { value ->
                update { it.copy(scanStartDay = when (value) { "Calendar month" -> 1; "21st to 20th" -> 21; else -> null }) }
            }, motion = prefs.motion)
    }
    ToneCard {
        Text("Saved layouts and employee rows", style = MaterialTheme.typography.titleMedium)
        if (prefs.rosterTemplates.isEmpty()) Text("Save a layout after reviewing a roster.")
        else {
            ExpressiveChoices(listOf("Choose each time") + prefs.rosterTemplates.map { it.name },
                prefs.scanPreferredLayout.ifBlank { "Choose each time" }, { value ->
                    update { it.copy(scanPreferredLayout = value.takeUnless { v -> v == "Choose each time" }.orEmpty()) }
                }, motion = prefs.motion)
            prefs.rosterTemplates.firstOrNull { it.name == prefs.scanPreferredLayout }?.let {
                Text("Preferred row · ${it.employee}")
            }
        }
    }
    ToneCard {
        Text("Confirmed shift aliases", style = MaterialTheme.typography.titleMedium)
        Text("Map a roster code such as 7/4 or L only after checking the legend.")
        prefs.scanAliases.forEach { (input, value) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("$input → $value", Modifier.weight(1f))
                TextButton(onClick = { update { it.copy(scanAliases = it.scanAliases - input) } }) { Text("Remove $input") }
            }
        }
        Field(alias, { alias = it.take(30) }, "Code on the roster")
        Field(mapping, { mapping = it.take(60) }, "Mapped duty or leave")
        ExpressiveChoices(listOf("M", "E", "N", "FD", "M+N", "E+N", "FD+N", "OFF") +
            categories.map { "LEAVE:${it.name}" } + shifts.map { it.code }.filterNot { it in setOf("M", "E", "N") },
            mapping, { mapping = it }, motion = prefs.motion)
        Button(enabled = normalizedShiftCode(alias).isNotBlank() &&
            parser.resolve(mapping) != null && (prefs.scanAliases.size < 50 || normalizedShiftCode(alias) in prefs.scanAliases),
            onClick = {
                val entry = normalizedShiftCode(alias) to normalizedShiftCode(mapping)
                update { it.copy(scanAliases = it.scanAliases + entry) }
                alias = ""
                mapping = ""
            }) { Text("Save alias") }
    }
    ToneCard {
        Text("Advanced AI assistance", style = MaterialTheme.typography.titleMedium)
        ToggleRow("Enable Gemini assistance", prefs.geminiEnabled) { value -> update { it.copy(geminiEnabled = value) } }
        Text("Optional Google service. Your project’s quotas and charges apply. A client key can be exposed on a compromised device. A cropped row is sent only after you confirm. Keep names, identifiers and patient information outside the crop.")
        TextButton(onClick = {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))) }
        }) { Text("Get a key from Google AI Studio") }
        OutlinedTextField(secret, { secret = it.trim().take(256) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            label = { Text(if (hasKey) "Replace saved key" else "Google AI Studio API key") },
            visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = secret.length >= 20, onClick = {
                val value = secret
                runAction(null, { secret = ""; hasKey = true; message = "Key saved on this device." }) {
                    credential.save(value)
                }
            }) { Text("Save key") }
            TextButton(enabled = hasKey, onClick = {
                runAction(null, {}, {
                    message = try {
                        models = availableGeminiModels(credential.read())
                        if (models.isEmpty()) "No supported generation models were returned." else "Connected. Select a model for roster review."
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (error: IllegalStateException) { error.message.orEmpty() }
                    catch (_: Exception) { "Could not check the key." }
                })
            }) { Text("Test connection") }
            TextButton(enabled = hasKey, onClick = {
                runAction(null, {
                    hasKey = false; models = emptyList(); secret = ""; message = "Key removed."
                }) {
                    credential.remove()
                    persist { it.copy(geminiModel = "", geminiEnabled = false) }
                }
            }) { Text("Remove key") }
        }
        if (models.isNotEmpty()) ExpressiveChoices(models, model, { value ->
            model = value
            update { it.copy(geminiModel = value) }
        }, motion = prefs.motion)
        if (prefs.geminiModel.isNotBlank() && models.isEmpty()) Text("Selected model · ${prefs.geminiModel}")
        if (message.isNotBlank()) Text(message)
    }
    ToneCard {
        Text("Files and privacy", style = MaterialTheme.typography.titleMedium)
        Text("Camera, gallery, PDF, XLSX, CSV and TSV. Legacy XLS needs conversion. Image and scanned PDF recognition use bundled offline OCR by default. Saved layouts and aliases are private to this installation.")
        TextButton(onClick = { reset = true }) { Text("Reset scanner preferences") }
    }
    if (reset) AlertDialog(
        onDismissRequest = { reset = false }, title = { Text("Reset scanner preferences?") },
        text = { Text("Restore offline defaults and clear aliases. Saved layouts and the stored key remain available.") },
        confirmButton = { TextButton(onClick = {
            reset = false
            update { it.copy(scanMethod = "Offline", scanContrast = true, scanStartDay = null, scanUnresolvedOnly = false,
                scanAliases = emptyMap(), scanPreferredLayout = "", scanOrientation = "HORIZONTAL", geminiEnabled = false, geminiModel = "") }
        }) { Text("Reset") } },
        dismissButton = { TextButton(onClick = { reset = false }) { Text("Cancel") } },
    )
}
