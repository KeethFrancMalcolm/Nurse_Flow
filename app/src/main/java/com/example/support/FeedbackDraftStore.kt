package com.example.support

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.model.SupportFeedbackCategory
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

enum class BugFrequency(val label: String) {
    ALWAYS("Always"),
    OFTEN("Often"),
    SOMETIMES("Sometimes"),
    ONCE("Once")
}

data class FeedbackDraft(
    val category: SupportFeedbackCategory,
    val title: String = "",
    val description: String = "",
    val stepsToReproduce: String = "",
    val expectedBehavior: String = "",
    val actualBehavior: String = "",
    val frequency: BugFrequency = BugFrequency.SOMETIMES,
    val includeDiagnostics: Boolean = false,
    val stagedAttachmentFileName: String? = null,
    val updatedAtMillis: Long = 0L
) {
    fun hasContent(): Boolean =
        title.isNotBlank() ||
            description.isNotBlank() ||
            stepsToReproduce.isNotBlank() ||
            expectedBehavior.isNotBlank() ||
            actualBehavior.isNotBlank() ||
            !stagedAttachmentFileName.isNullOrBlank()
}

/**
 * Local-only feedback draft and temporary redacted screenshot manager.
 *
 * Security & privacy invariants:
 * 1. Drafts and staged screenshot files are strictly partitioned per authenticated user UID hash.
 * 2. One authenticated account can never read another account's drafts or attachments.
 * 3. Drafts are never uploaded automatically to Firebase or any external service.
 * 4. Temporary screenshot cache files are purged after 24 hours, on explicit removal,
 *    and immediately for the active account upon sign-out.
 */
object FeedbackDraftStore {

    private const val ATTACHMENTS_ROOT_DIR = "support_attachments"
    const val DEFAULT_ATTACHMENT_TTL_MILLIS = 24L * 60L * 60L * 1000L

    fun userScopeKey(uid: String): String {
        val clean = uid.trim()
        if (clean.isEmpty()) return "unauthenticated"
        val digest = MessageDigest.getInstance("SHA-256").digest(clean.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    fun prefsNameForUser(uid: String): String = "nurseflow_feedback_drafts_${userScopeKey(uid)}"

    fun attachmentSubdirRelativePath(uid: String): String =
        "$ATTACHMENTS_ROOT_DIR/${userScopeKey(uid)}"

    private fun userAttachmentDir(context: Context, uid: String): File =
        File(File(context.cacheDir, ATTACHMENTS_ROOT_DIR), userScopeKey(uid))

    fun loadDraft(context: Context, uid: String, category: SupportFeedbackCategory): FeedbackDraft {
        if (uid.isBlank()) return FeedbackDraft(category = category)
        val prefs = context.getSharedPreferences(prefsNameForUser(uid), Context.MODE_PRIVATE)
        val raw = prefs.getString("draft_${category.name}", null) ?: return FeedbackDraft(category = category)
        return runCatching {
            val obj = JSONObject(raw)
            val freqRaw = obj.optString("frequency", BugFrequency.SOMETIMES.name)
            val freq = BugFrequency.entries.firstOrNull { it.name == freqRaw } ?: BugFrequency.SOMETIMES
            val fileName = obj.optString("stagedAttachmentFileName", "").takeIf { it.isNotBlank() }
            // Verify staged file still exists inside this user's isolated directory
            val validFileName = fileName?.takeIf { safeName ->
                val f = resolveSafeUserFile(context, uid, safeName)
                f != null && f.exists()
            }
            FeedbackDraft(
                category = category,
                title = obj.optString("title", ""),
                description = obj.optString("description", ""),
                stepsToReproduce = obj.optString("stepsToReproduce", ""),
                expectedBehavior = obj.optString("expectedBehavior", ""),
                actualBehavior = obj.optString("actualBehavior", ""),
                frequency = freq,
                includeDiagnostics = obj.optBoolean("includeDiagnostics", false),
                stagedAttachmentFileName = validFileName,
                updatedAtMillis = obj.optLong("updatedAtMillis", 0L)
            )
        }.getOrElse {
            FeedbackDraft(category = category)
        }
    }

    fun saveDraft(context: Context, uid: String, draft: FeedbackDraft) {
        if (uid.isBlank()) return
        val prefs = context.getSharedPreferences(prefsNameForUser(uid), Context.MODE_PRIVATE)
        val obj = JSONObject().apply {
            put("title", draft.title)
            put("description", draft.description)
            put("stepsToReproduce", draft.stepsToReproduce)
            put("expectedBehavior", draft.expectedBehavior)
            put("actualBehavior", draft.actualBehavior)
            put("frequency", draft.frequency.name)
            put("includeDiagnostics", draft.includeDiagnostics)
            put("stagedAttachmentFileName", draft.stagedAttachmentFileName.orEmpty())
            put("updatedAtMillis", System.currentTimeMillis())
        }
        prefs.edit().putString("draft_${draft.category.name}", obj.toString()).apply()
    }

    fun clearDraft(context: Context, uid: String, category: SupportFeedbackCategory) {
        if (uid.isBlank()) return
        val existing = loadDraft(context, uid, category)
        existing.stagedAttachmentFileName?.let { deleteStagedAttachment(context, uid, it) }
        val prefs = context.getSharedPreferences(prefsNameForUser(uid), Context.MODE_PRIVATE)
        prefs.edit().remove("draft_${category.name}").apply()
    }

    /**
     * Writes a freshly flattened (cropped + redacted) bitmap into the current user's
     * isolated cache directory with zero original EXIF metadata.
     */
    fun saveFlattenedRedactedAttachment(
        context: Context,
        uid: String,
        category: SupportFeedbackCategory,
        bitmap: Bitmap
    ): String {
        require(uid.isNotBlank()) { "Authenticated user required to stage screenshot." }
        val dir = userAttachmentDir(context, uid).apply { mkdirs() }
        val fileName = "redacted_${category.name.lowercase()}_${System.currentTimeMillis()}.png"
        val outFile = File(dir, fileName)
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
            fos.flush()
        }
        return fileName
    }

    fun resolveSafeUserFile(context: Context, uid: String, fileName: String?): File? {
        if (uid.isBlank() || fileName.isNullOrBlank()) return null
        val sanitizedName = File(fileName).name
        if (sanitizedName != fileName || sanitizedName.contains("..")) return null
        val dir = userAttachmentDir(context, uid)
        val candidate = File(dir, sanitizedName)
        return if (candidate.canonicalPath.startsWith(dir.canonicalPath)) candidate else null
    }

    fun getAttachmentContentUri(context: Context, uid: String, fileName: String?): Uri? {
        val file = resolveSafeUserFile(context, uid, fileName) ?: return null
        if (!file.exists()) return null
        return runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()
    }

    fun deleteStagedAttachment(context: Context, uid: String, fileName: String?) {
        val file = resolveSafeUserFile(context, uid, fileName) ?: return
        runCatching { if (file.exists()) file.delete() }
    }

    /**
     * Purges expired temporary screenshot attachments across all cached user folders.
     */
    fun cleanupExpiredAttachments(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
        maxAgeMillis: Long = DEFAULT_ATTACHMENT_TTL_MILLIS
    ): Int {
        val root = File(context.cacheDir, ATTACHMENTS_ROOT_DIR)
        if (!root.exists()) return 0
        var removed = 0
        root.walkBottomUp().forEach { file ->
            if (file.isFile && (nowMillis - file.lastModified()) > maxAgeMillis) {
                if (file.delete()) removed++
            } else if (file.isDirectory && file != root && file.listFiles().isNullOrEmpty()) {
                file.delete()
            }
        }
        return removed
    }

    /**
     * Called on sign-out to clear temporary screenshot files and clear attachment pointers
     * for the signing-out user so no cached screenshots remain on a shared device.
     */
    fun cleanupOnSignOut(context: Context, uid: String?) {
        if (uid.isNullOrBlank()) return
        val dir = userAttachmentDir(context, uid)
        if (dir.exists()) {
            runCatching { dir.deleteRecursively() }
        }
        val prefs = context.getSharedPreferences(prefsNameForUser(uid), Context.MODE_PRIVATE)
        prefs.edit().clear().apply()
    }
}
