package com.example.ui.personal

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.config.DeveloperConfig
import com.example.data.personal.readPhoto
import com.example.model.SupportFeedbackCategory
import com.example.support.ExternalLaunchResult
import com.example.support.FeedbackDraftStore
import com.example.support.SupportIntentHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun HelpPage(owner: String, runAction: PersonalAction, close: () -> Unit) {
    val context = LocalContext.current
    var category by rememberSaveable { mutableStateOf<SupportFeedbackCategory?>(null) }
    var message by rememberSaveable { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    var showDiagnostics by rememberSaveable { mutableStateOf(false) }
    var screenshot by remember { mutableStateOf<Bitmap?>(null) }
    var marks by remember { mutableStateOf<List<Rect>>(emptyList()) }
    var pending by remember { mutableStateOf<Rect?>(null) }
    var reviewed by remember { mutableStateOf(false) }
    val diagnostic = "NurseFlow ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\nAndroid API ${android.os.Build.VERSION.SDK_INT}\nWorkspace: Self-managed"
    val attachment = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) runAction(null, {}, {
            screenshot = readPhoto(context, uri)
            marks = emptyList()
            reviewed = false
        })
    }
    val recordResult: (ExternalLaunchResult) -> Unit = { result ->
        notice = when (result) {
            is ExternalLaunchResult.OpenedForUserReview -> result.userNotice
            is ExternalLaunchResult.NoCompatibleApp -> result.fallbackMessage
        }
    }
    Page(title = "Help & support", back = close) {
        ToneCard {
            Text("Help centre", style = MaterialTheme.typography.titleLarge)
            listOf(
                "Do I need an account?" to "Self-managed opens offline. Connected teams use a separate account and authorization.",
                "How do I paint a duty?" to "Choose a brush and tap a day or drag. Use Combined shifts and selection for custom patterns. Save the roster to apply the draft.",
                "How do I scan a roster?" to "Open SmartScan, choose a document, confirm the period and employee, and review each result. Missing or unknown cells are excluded.",
                "How do I move my records?" to "Export a personal backup. In the new installation, preview the backup and merge the records. Keep the original until you check the result.",
            ).forEach { (question, answer) ->
                var expanded by rememberSaveable(question) { mutableStateOf(false) }
                TextButton(onClick = { expanded = !expanded }) { Text(question) }
                if (expanded) Text(answer)
            }
        }
        ToneCard {
            Text("Send feedback", style = MaterialTheme.typography.titleLarge)
            ExpressiveChoices(listOf("Report a bug", "Suggest a feature", "General feedback"),
                when (category) {
                    SupportFeedbackCategory.BUG_REPORT -> "Report a bug"
                    SupportFeedbackCategory.FEATURE_REQUEST -> "Suggest a feature"
                    SupportFeedbackCategory.GENERAL_FEEDBACK -> "General feedback"
                    else -> ""
                }, { selected ->
                    category = when (selected) {
                        "Report a bug" -> SupportFeedbackCategory.BUG_REPORT
                        "Suggest a feature" -> SupportFeedbackCategory.FEATURE_REQUEST
                        else -> SupportFeedbackCategory.GENERAL_FEEDBACK
                    }
                })
            category?.let { current ->
                OutlinedTextField(message, { message = it.take(2000) }, Modifier.fillMaxWidth(),
                    label = { Text("Describe what happened") }, minLines = 3)
                ToggleRow("Include app and Android versions", showDiagnostics) { showDiagnostics = it }
                if (showDiagnostics) Text(diagnostic)
                TextButton(onClick = { attachment.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                    Text(if (screenshot == null) "Preview a screenshot" else "Choose another screenshot")
                }
                screenshot?.let { original ->
                    Text("Drag over private information to cover it. Review the image before sharing.")
                    Box(Modifier.fillMaxWidth().aspectRatio((original.width.toFloat() / original.height).coerceIn(0.5f, 2f))) {
                        Image(original.asImageBitmap(), "Screenshot preview", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                        Canvas(Modifier.fillMaxSize().pointerInput(original) {
                            var start = Offset.Zero
                            detectDragGestures(onDragStart = {
                                start = Offset((it.x / size.width).coerceIn(0f, 1f), (it.y / size.height).coerceIn(0f, 1f))
                                reviewed = false
                            }, onDrag = { change, _ ->
                                change.consume()
                                val next = Offset((change.position.x / size.width).coerceIn(0f, 1f), (change.position.y / size.height).coerceIn(0f, 1f))
                                pending = Rect(minOf(start.x, next.x), minOf(start.y, next.y), maxOf(start.x, next.x), maxOf(start.y, next.y))
                            }, onDragEnd = {
                                pending?.let { marks = marks + it }
                                pending = null
                            }, onDragCancel = { pending = null })
                        }) {
                            (marks + listOfNotNull(pending)).forEach { area ->
                                drawRect(Color.Black, Offset(area.left * size.width, area.top * size.height),
                                    androidx.compose.ui.geometry.Size(area.width * size.width, area.height * size.height))
                            }
                        }
                    }
                    Row {
                        TextButton(enabled = marks.isNotEmpty(), onClick = { marks = marks.dropLast(1); reviewed = false }) { Text("Undo redaction") }
                        TextButton(onClick = { screenshot = null; marks = emptyList(); reviewed = false }) { Text("Remove image") }
                    }
                    ToggleRow("I reviewed the screenshot", reviewed) { reviewed = it }
                }
                Button(enabled = screenshot == null || reviewed, onClick = {
                    val body = message + if (showDiagnostics) "\n\n$diagnostic" else ""
                    val original = screenshot
                    if (original == null) recordResult(SupportIntentHelper.launchEmailTextOnly(context, DeveloperConfig.emailSubjectFor(current), body))
                    else runAction(null, {}, {
                        val uri = withContext(Dispatchers.IO) {
                            val flattened = original.copy(Bitmap.Config.ARGB_8888, true)
                            val canvas = android.graphics.Canvas(flattened)
                            val paint = android.graphics.Paint().apply { color = android.graphics.Color.BLACK }
                            marks.forEach {
                                canvas.drawRect(it.left * flattened.width, it.top * flattened.height,
                                    it.right * flattened.width, it.bottom * flattened.height, paint)
                            }
                            val name = FeedbackDraftStore.saveFlattenedRedactedAttachment(context, owner, current, flattened)
                            flattened.recycle()
                            requireNotNull(FeedbackDraftStore.getAttachmentContentUri(context, owner, name))
                        }
                        recordResult(SupportIntentHelper.launchEmailWithAttachment(context, DeveloperConfig.emailSubjectFor(current), body, uri))
                    })
                }) { Text("Open sharing options") }
            }
            if (notice.isNotBlank()) Text(notice)
        }
        ActionTile(DeveloperConfig.supportEmail, Icons.Rounded.Email, Modifier.fillMaxWidth(), "Email the developer") {
            recordResult(SupportIntentHelper.launchEmailTextOnly(context))
        }
        ActionTile("WhatsApp", Icons.Rounded.Message, Modifier.fillMaxWidth(), "+94 70 453 7747") {
            recordResult(SupportIntentHelper.launchWhatsApp(context))
        }
        ToneCard {
            Text("About NurseFlow ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleLarge)
            Text(DeveloperConfig.developerAttribution)
            if (BuildConfig.DEBUG && DeveloperConfig.enableKofiSupport) ActionTile(
                "Fuel the next shift", Icons.Rounded.LocalCafe, Modifier.fillMaxWidth(),
                "Optional support for an independent nursing app",
            ) {
                recordResult(SupportIntentHelper.launchExternalHttpsUrl(context, DeveloperConfig.kofiUrl, "Developer support"))
            }
        }
    }
}
