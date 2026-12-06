package com.example.data.local

import android.util.AtomicFile
import com.example.domain.GuestSession
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class InstallationGuestSession(noBackupDirectory: File) : GuestSession {
    private val file = AtomicFile(File(noBackupDirectory, "guest-owner-id"))

    override suspend fun ownerId(): String = withContext(Dispatchers.IO) {
        synchronized(ownerLock) {
            // AtomicFile also recovers an interrupted write when opening the file.
            val existing = try {
                file.readFully().toString(Charsets.UTF_8)
            } catch (error: FileNotFoundException) {
                if (file.baseFile.exists()) throw error
                null
            }
            if (existing != null) {
                if (!OWNER_ID.matches(existing)) throw IOException("Invalid installation owner ID")
                existing
            } else {
                val ownerId = UUID.randomUUID().toString()
                val output = file.startWrite()
                try {
                    output.write(ownerId.toByteArray(Charsets.UTF_8))
                    file.finishWrite(output)
                } catch (error: IOException) {
                    file.failWrite(output)
                    throw error
                }
                // AtomicFile may log a failed rename instead of throwing.
                if (file.readFully().toString(Charsets.UTF_8) != ownerId) {
                    throw IOException("Installation owner ID was not saved")
                }
                ownerId
            }
        }
    }

    private companion object {
        val ownerLock = Any()
        val OWNER_ID = Regex("[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}")
    }
}
