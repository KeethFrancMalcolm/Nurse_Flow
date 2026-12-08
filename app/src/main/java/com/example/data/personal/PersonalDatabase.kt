package com.example.data.personal

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.withTransaction
import com.example.domain.personal.Duty
import com.example.domain.personal.DutyRevision
import com.example.domain.personal.DutyKind
import com.example.domain.personal.DutyTransfer
import com.example.domain.personal.PaintDraft
import com.example.domain.personal.PersonalPreferences
import com.example.domain.personal.PersonalRecord
import com.example.domain.personal.PersonalRepository
import com.example.domain.personal.validate
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

internal val personalJson = Json { encodeDefaults = true }

@Entity(tableName = "personal_records", primaryKeys = ["owner", "key"])
internal data class PersonalRow(val owner: String, val key: String, val payload: String)

@Dao
internal interface PersonalDao {
    @Query("SELECT * FROM personal_records WHERE owner = :owner ORDER BY `key`")
    fun observe(owner: String): Flow<List<PersonalRow>>

    @Query("SELECT * FROM personal_records WHERE owner = :owner AND `key` = :key")
    suspend fun find(owner: String, key: String): PersonalRow?

    @Upsert
    suspend fun save(row: PersonalRow)

    @Query("DELETE FROM personal_records WHERE owner = :owner AND `key` = :key")
    suspend fun delete(owner: String, key: String)
}

@Database(entities = [PersonalRow::class], version = 1)
internal abstract class PersonalDatabase : RoomDatabase() {
    abstract fun records(): PersonalDao

    companion object {
        @Volatile private var instance: PersonalDatabase? = null

        fun instance(context: Context): PersonalDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, PersonalDatabase::class.java,
                File(context.noBackupFilesDir, "personal.db").absolutePath,
            ).build().also { instance = it }
        }
    }
}

internal class RoomPersonalRepository(
    private val database: PersonalDatabase,
    private val owner: String,
) : PersonalRepository {
    private val dao = database.records()
    override val records = dao.observe(owner).map { rows -> rows.map { it.record() } }

    override suspend fun save(record: PersonalRecord) {
        database.withTransaction { write(record) }
    }

    override suspend fun remove(key: String) = dao.delete(owner, key)

    override suspend fun updateDraft(transform: (PaintDraft) -> PaintDraft) {
        database.withTransaction { write(transform(draft())) }
    }

    override suspend fun commitDraft() {
        database.withTransaction {
            draft().edits.forEach { (date, change) ->
                when {
                    change.erase -> {
                        dao.delete(owner, "duty:$date:")
                        dao.delete(owner, "leave:paint:$date")
                    }
                    change.duty != null -> {
                        write(change.duty)
                        dao.delete(owner, "leave:paint:$date")
                    }
                    change.leave != null -> {
                        write(change.leave)
                        dao.delete(owner, "duty:$date:")
                    }
                }
            }
            dao.delete(owner, PaintDraft.KEY)
        }
    }

    override suspend fun merge(records: List<PersonalRecord>): Int = database.withTransaction {
        var count = 0
        for (record in records) {
            if (record !is PaintDraft && dao.find(owner, record.key) == null) {
                write(record)
                count++
            }
        }
        count
    }

    override suspend fun transfer(change: DutyTransfer) {
        database.withTransaction {
            require(change.before.keys == change.after.keys)
            val painting = draft().edits.keys
            for ((date, expected) in change.before) {
                check(date !in painting) { "Save or clear the painter draft for these dates first." }
                check(dao.find(owner, "duty:$date:")?.record() == expected) { "A duty changed. Review the calendar again." }
            }
            for ((date, duty) in change.after) {
                if (duty == null) dao.delete(owner, "duty:$date:") else {
                    require(duty.date == date && duty.slot.isEmpty())
                    duty.validate()
                    savePayload(duty)
                }
            }
        }
    }

    override suspend fun importReviewed(additions: List<PersonalRecord>, replacements: List<Pair<Duty, Duty>>): Int =
        database.withTransaction {
            val painting = draft().edits.keys
            for ((previous, replacement) in replacements) {
                require(previous.key == replacement.key && previous.slot.isEmpty())
                check(previous.date !in painting && dao.find(owner, previous.key)?.record() == previous) {
                    "A duty changed or has a painter draft. Review the import again."
                }
                write(previous.copy(shifts = replacement.shifts,
                    kind = if (replacement.kind == DutyKind.OFF || previous.kind == DutyKind.OFF) replacement.kind else previous.kind))
            }
            replacements.size + merge(additions.filterNot { it is Duty && it.date in painting })
        }

    private suspend fun draft() = dao.find(owner, PaintDraft.KEY)?.record() as? PaintDraft ?: PaintDraft()

    private suspend fun write(record: PersonalRecord) {
        record.validate()
        val previous = if (record is Duty) dao.find(owner, record.key)?.record() as? Duty else null
        val value = if (record is Duty && previous != null) {
            if (previous.copy(history = emptyList()) == record.copy(history = emptyList())) return
            record.copy(history = previous.history + DutyRevision(
                previous.shifts, previous.kind, previous.note, System.currentTimeMillis(), previous.actualMinutes,
            ))
        } else record
        savePayload(value)
    }

    private suspend fun savePayload(value: PersonalRecord) {
        dao.save(PersonalRow(owner, value.key, personalJson.encodeToString<PersonalRecord>(value)))
    }

    private fun PersonalRow.record(): PersonalRecord = personalJson.decodeFromString(payload)
}

internal class PersonalSettings private constructor(context: Context) {
    private val store = PreferenceDataStoreFactory.create {
        File(context.noBackupFilesDir, "personal.preferences_pb")
    }

    fun observe(owner: String): Flow<PersonalPreferences> = store.data.map { preferences ->
        preferences[stringPreferencesKey(owner)]?.let { personalJson.decodeFromString(it) } ?: PersonalPreferences()
    }

    suspend fun update(owner: String, transform: (PersonalPreferences) -> PersonalPreferences) {
        store.edit { preferences ->
            val key = stringPreferencesKey(owner)
            val previous = preferences[key]?.let { personalJson.decodeFromString<PersonalPreferences>(it) }
                ?: PersonalPreferences()
            preferences[key] = personalJson.encodeToString(transform(previous))
        }
    }

    companion object {
        @Volatile private var instance: PersonalSettings? = null

        fun instance(context: Context): PersonalSettings = instance ?: synchronized(this) {
            instance ?: PersonalSettings(context.applicationContext).also { instance = it }
        }
    }
}
