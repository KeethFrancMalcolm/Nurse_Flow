package com.example.ui.personal

import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.AtomicFile
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.personal.photoFile
import com.example.data.personal.readPhoto
import com.example.data.personal.storePhoto
import com.example.domain.personal.PersonalPreferences
import java.util.UUID

private val professionalFields = listOf(
    "Full name", "Nursing grade", "Employee number", "Professional registration number",
    "Hospital or workplace", "Ward or department", "Employment type", "Joining date",
    "Contact information", "Country", "Time zone", "Preferred language",
)

@Composable
internal fun PersonalAvatar(owner: String, version: String, size: Int = 58) {
    if (version.isBlank()) {
        IconTile(Icons.Rounded.Person, MaterialTheme.colorScheme.surfaceContainerHigh, size)
    } else {
        val context = LocalContext.current
        val request = remember(owner, version) {
            ImageRequest.Builder(context).data(photoFile(context, owner))
                .memoryCacheKey("profile-photo:$version").diskCachePolicy(coil.request.CachePolicy.DISABLED).build()
        }
        AsyncImage(request, "Local profile photograph", modifier = Modifier.size(size.dp).clip(scallop(0.45f)),
            contentScale = ContentScale.Crop)
    }
}

@Composable
internal fun ProfilePhotoActions(
    owner: String, prefs: PersonalPreferences, runAction: PersonalAction,
    setVersion: suspend (String) -> Unit,
) {
    val context = LocalContext.current
    var original by remember { mutableStateOf<Bitmap?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) runAction(null, {}, { original = readPhoto(context, uri) })
    }
    Row {
        TextButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
            Text(if (prefs.photoVersion.isBlank()) "Add photo" else "Replace photo")
        }
        if (prefs.photoVersion.isNotBlank()) TextButton(onClick = {
            runAction("Photo removed", {}, {
                setVersion("")
                AtomicFile(photoFile(context, owner)).delete()
            })
        }) { Text("Remove photo") }
    }
    original?.let { bitmap ->
        var angle by remember(bitmap) { mutableIntStateOf(0) }
        var horizontal by remember(bitmap) { mutableFloatStateOf(0.5f) }
        var vertical by remember(bitmap) { mutableFloatStateOf(0.5f) }
        var zoom by remember(bitmap) { mutableFloatStateOf(1f) }
        val rotated = remember(bitmap, angle) {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(angle.toFloat()) }, true)
        }
        val crop = remember(rotated, horizontal, vertical, zoom) {
            val size = (minOf(rotated.width, rotated.height) / zoom).toInt().coerceAtLeast(1)
            Bitmap.createBitmap(rotated, ((rotated.width - size) * horizontal).toInt(),
                ((rotated.height - size) * vertical).toInt(), size, size)
        }
        AlertDialog(
            onDismissRequest = { original = null },
            title = { Text("Crop profile photo") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Image(crop.asImageBitmap(), "Crop preview", Modifier.fillMaxWidth().height(175.dp), contentScale = ContentScale.Fit)
                    Text("Zoom"); Slider(zoom, { zoom = it }, valueRange = 1f..3f)
                    Text("Horizontal position"); Slider(horizontal, { horizontal = it })
                    Text("Vertical position"); Slider(vertical, { vertical = it })
                    TextButton(onClick = { angle = (angle + 90) % 360 }) { Text("Rotate") }
                }
            },
            confirmButton = { TextButton(onClick = {
                runAction("Photo saved on this device", { original = null }, {
                    storePhoto(context, owner, Bitmap.createScaledBitmap(crop, 512, 512, true))
                    setVersion(UUID.randomUUID().toString())
                })
            }) { Text("Use photo") } },
            dismissButton = { TextButton(onClick = { original = null }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfessionalEditor(prefs: PersonalPreferences, close: () -> Unit, onSave: (PersonalPreferences) -> Unit) {
    var name by rememberSaveable { mutableStateOf(prefs.name) }
    var designation by rememberSaveable { mutableStateOf(prefs.designation) }
    var details by rememberSaveable { mutableStateOf(prefs.details) }
    val fields = remember { mutableStateMapOf<String, String>().apply { putAll(prefs.professional) } }
    ModalBottomSheet(onDismissRequest = close) {
        Column(Modifier.padding(horizontal = 20.dp).heightIn(max = 665.dp)
            .verticalScroll(rememberScrollState()).imePadding(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("Professional profile", style = MaterialTheme.typography.headlineSmall)
            Text("Optional, self-entered details stored on this device.")
            Field(name, { name = it }, "Preferred name")
            Field(designation, { designation = it }, "Designation")
            professionalFields.forEach { field ->
                if (field == "Joining date") DateControl(field, fields[field].orEmpty()) { fields[field] = it }
                else Field(fields[field].orEmpty(), { fields[field] = it.take(150) }, field)
            }
            if (!fields["Joining date"].isNullOrBlank()) TextButton(onClick = { fields.remove("Joining date") }) { Text("Clear joining date") }
            Field(details, { details = it }, "Other details")
            Button(onClick = { onSave(prefs.copy(name = name.trim(), designation = designation.trim(), details = details.trim(),
                professional = fields.mapValues { it.value.trim() }.filterValues { it.isNotEmpty() })) }) { Text("Save profile") }
            Spacer(Modifier.height(16.dp))
        }
    }
}
