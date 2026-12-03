package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.model.SupportConfig
import com.example.model.SupportFeedbackCategory
import com.example.ui.components.NurseFlowBrandMark

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HelpAndSupportSection(
    supportConfig: SupportConfig,
    isAdmin: Boolean,
    onSubmitFeedback: (SupportFeedbackCategory, String, String, String) -> Unit,
    onShowMessage: (String) -> Unit,
    onOpenAdminSupportConfig: () -> Unit
) {
    val context = LocalContext.current
    var category by remember { mutableStateOf(SupportFeedbackCategory.FEATURE_REQUEST) }
    var message by remember { mutableStateOf("") }
    var screenshotHint by remember { mutableStateOf("") }

    val screenshotPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            screenshotHint = uri.lastPathSegment ?: uri.toString()
        }
    }

    val deviceContextSummary = remember {
        "App v${BuildConfig.VERSION_NAME} | Android ${Build.VERSION.RELEASE} (${Build.MANUFACTURER} ${Build.MODEL})"
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Suggest a Feature / Report a Problem Card
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.BugReport, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Suggest a Feature / Report a Problem", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    text = "Share ideas or flag issues directly with NurseFlow support. No fake placeholders — WhatsApp and Email use administrator-configured support contacts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SupportFeedbackCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text("Describe your suggestion or issue") },
                    placeholder = { Text("Tell us what screen, shift action, or workflow you'd like improved…") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("support_feedback_message_input")
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            screenshotPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.testTag("support_attach_screenshot_btn")
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (screenshotHint.isBlank()) "Attach Screenshot" else "Attached: ${screenshotHint.take(18)}")
                    }
                    Text(
                        text = deviceContextSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }

                Button(
                    onClick = {
                        onSubmitFeedback(category, message.trim(), screenshotHint, "IN_APP")
                        message = ""
                        screenshotHint = ""
                    },
                    enabled = message.trim().length >= 3,
                    modifier = Modifier.fillMaxWidth().testTag("support_submit_inapp_btn")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Submit In-App Feedback")
                }

                val hasWhatsApp = supportConfig.supportWhatsAppNumber.isNotBlank()
                val hasEmail = supportConfig.supportEmail.isNotBlank()

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(
                        onClick = {
                            val digits = supportConfig.supportWhatsAppNumber.filter { it.isDigit() }
                            if (digits.isBlank()) {
                                onShowMessage("Support WhatsApp number has not been configured by an administrator yet.")
                                return@FilledTonalButton
                            }
                            val body = "[${category.label}] ${message.trim().ifBlank { "NurseFlow feedback" }}\n$deviceContextSummary"
                            if (message.trim().length >= 3) {
                                onSubmitFeedback(category, message.trim(), screenshotHint, "WHATSAPP")
                            }
                            val uri = Uri.parse("https://wa.me/$digits?text=${Uri.encode(body)}")
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                            }.onFailure {
                                onShowMessage("No compatible browser or WhatsApp client found.")
                            }
                        },
                        modifier = Modifier.weight(1f).testTag("support_whatsapp_btn")
                    ) {
                        Icon(Icons.Rounded.SupportAgent, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (hasWhatsApp) "WhatsApp" else "WhatsApp (Unset)")
                    }

                    OutlinedButton(
                        onClick = {
                            if (supportConfig.supportEmail.isBlank()) {
                                onShowMessage("Support email has not been configured by an administrator yet.")
                                return@OutlinedButton
                            }
                            val body = "${message.trim().ifBlank { "NurseFlow inquiry" }}\n\n$deviceContextSummary"
                            if (message.trim().length >= 3) {
                                onSubmitFeedback(category, message.trim(), screenshotHint, "EMAIL")
                            }
                            val intent = Intent(Intent.ACTION_SENDTO).apply {
                                data = Uri.parse("mailto:")
                                putExtra(Intent.EXTRA_EMAIL, arrayOf(supportConfig.supportEmail))
                                putExtra(Intent.EXTRA_SUBJECT, "NurseFlow [${category.label}]")
                                putExtra(Intent.EXTRA_TEXT, body)
                            }
                            runCatching {
                                context.startActivity(intent)
                            }.onFailure {
                                onShowMessage("No email app available on this device.")
                            }
                        },
                        modifier = Modifier.weight(1f).testTag("support_email_btn")
                    ) {
                        Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (hasEmail) "Email Support" else "Email (Unset)")
                    }
                }

                if (!hasWhatsApp && !hasEmail) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = if (isAdmin) {
                                "Administrator: Tap 'Configure Support Contacts' below to add your hospital or platform WhatsApp number, support email, and legal URLs."
                            } else {
                                "External WhatsApp / Email support contacts are not configured yet. In-App Feedback above saves directly for your administrators."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (isAdmin) {
                    OutlinedButton(
                        onClick = onOpenAdminSupportConfig,
                        modifier = Modifier.fillMaxWidth().testTag("configure_support_contacts_btn")
                    ) {
                        Text("Configure Support Contacts & Links")
                    }
                }
            }
        }

        // 2. Support the Developer / Buy Me a Coffee (only active if configured)
        if (supportConfig.buyMeACoffeeUrl.isNotBlank()) {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Support Developer", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Appreciate NurseFlow? Support ongoing nursing tools development.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    FilledTonalButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(supportConfig.buyMeACoffeeUrl)))
                            }.onFailure {
                                onShowMessage("Unable to open Buy Me a Coffee link.")
                            }
                        },
                        modifier = Modifier.testTag("buy_me_a_coffee_btn")
                    ) {
                        Icon(Icons.Rounded.Coffee, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Coffee")
                    }
                }
            }
        }
    }
}

@Composable
fun AboutNurseFlowCard(
    supportConfig: SupportConfig,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                NurseFlowBrandMark(
                    badgeSize = 40.dp,
                    showWordmark = true,
                    subtitle = "Version ${BuildConfig.VERSION_NAME} • NurseFlow"
                )
                Icon(Icons.Rounded.Info, contentDescription = "About NurseFlow", tint = MaterialTheme.colorScheme.primary)
            }
            Text(
                text = "NurseFlow supports Standalone Personal Mode (full calendar, quick Paint Mode editing, AI roster scanner, and local shift reminders) plus Connected Hospital Mode (verified staff records, department rules, approvals, and audit trails).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Made with ❤️ by Keeth Franc Malcolm",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = {
                        if (supportConfig.privacyPolicyUrl.isBlank()) {
                            onShowMessage("Privacy Policy link not yet configured; personal data stays scoped to your authenticated Firebase account.")
                        } else {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(supportConfig.privacyPolicyUrl))) }
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Privacy Policy") }
                OutlinedButton(
                    onClick = {
                        if (supportConfig.termsUrl.isBlank()) {
                            onShowMessage("Original roster records remain immutable; actual changes maintain full audit history.")
                        } else {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(supportConfig.termsUrl))) }
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Terms") }
            }
        }
    }
}
