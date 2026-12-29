package com.example.data.vault

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.data.db.CineSilkDao
import com.example.data.db.VaultItemEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID

/**
 * Manages the app-private hidden vault folder with `.nomedia` isolation so hidden files
 * stay completely invisible to Android Gallery and media scanners.
 */
class VaultManager(
    private val context: Context,
    private val dao: CineSilkDao
) {
    private val vaultDir: File
        get() = File(context.filesDir, "vault").apply {
            if (!exists()) mkdirs()
            val nomedia = File(this, ".nomedia")
            if (!nomedia.exists()) {
                try {
                    nomedia.createNewFile()
                } catch (_: Throwable) {
                }
            }
        }

    fun observeVaultItems(): Flow<List<VaultItemEntity>> = dao.observeVaultItems()

    suspend fun importIntoVault(
        sourceUri: Uri,
        fallbackTitle: String = "Hidden Media",
        durationMs: Long = 0L,
        isVideoHint: Boolean? = null
    ): Result<VaultItemEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(sourceUri) ?: if (isVideoHint == false) "audio/mpeg" else "video/mp4"
            val isVideo = isVideoHint ?: mimeType.startsWith("video/")
            val displayName = queryDisplayName(sourceUri) ?: fallbackTitle
            val id = UUID.randomUUID().toString()
            val safeExt = displayName.substringAfterLast('.', if (isVideo) "mp4" else "mp3")
                .take(8)
                .filter { it.isLetterOrDigit() }
                .ifBlank { if (isVideo) "mp4" else "mp3" }
            val destFile = File(vaultDir, "$id.$safeExt")

            resolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: error("Cannot read selected file.")

            val entity = VaultItemEntity(
                id = id,
                displayName = displayName.substringBeforeLast('.').ifBlank { displayName },
                filePath = destFile.absolutePath,
                mimeType = mimeType,
                isVideo = isVideo,
                sizeBytes = destFile.length(),
                durationMs = durationMs,
                originalUri = sourceUri.toString()
            )
            dao.upsertVaultItem(entity)
            entity
        }
    }

    suspend fun restoreFromVault(item: VaultItemEntity): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val srcFile = File(item.filePath)
            if (!srcFile.exists()) error("Vault file no longer exists.")

            val ext = srcFile.extension.ifBlank { if (item.isVideo) "mp4" else "mp3" }
            val targetName = "${item.displayName}.$ext"

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, targetName)
                put(MediaStore.MediaColumns.MIME_TYPE, item.mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val dir = if (item.isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_MUSIC
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "$dir/CineSilk Restored")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }

            val collection = if (item.isVideo) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                }
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                }
            }

            val destUri = context.contentResolver.insert(collection, values)
                ?: error("Unable to restore media to library.")

            context.contentResolver.openOutputStream(destUri)?.use { out ->
                FileInputStream(srcFile).use { input ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
            } ?: error("Unable to write restored file.")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                context.contentResolver.update(destUri, done, null, null)
            }

            srcFile.delete()
            dao.deleteVaultItem(item.id)
            destUri
        }
    }

    suspend fun deleteVaultItem(item: VaultItemEntity) = withContext(Dispatchers.IO) {
        try {
            File(item.filePath).delete()
        } catch (_: Throwable) {
        }
        dao.deleteVaultItem(item.id)
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Throwable) {
            null
        }
    }

    companion object {
        fun hashPin(pin: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val salted = "cinesilk_vault_v1::$pin"
            return digest.digest(salted.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
        }
    }
}
