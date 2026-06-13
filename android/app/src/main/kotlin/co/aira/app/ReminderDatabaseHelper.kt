package co.aira.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class ReminderDatabaseHelper private constructor(private val ctx: Context) :
        SQLiteOpenHelper(ctx, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        private const val DATABASE_NAME = "aira.db"
        private const val DATABASE_VERSION = 13

        
        @Volatile
        private var instance: ReminderDatabaseHelper? = null

        fun getInstance(context: Context): ReminderDatabaseHelper {
            return instance ?: synchronized(this) {
                instance ?: ReminderDatabaseHelper(context.applicationContext).also { instance = it }
            }
        }
        private const val TABLE_REMINDERS = "reminders"
        private const val COL_ID = "id"
        private const val COL_CONTENT = "content"
        private const val COL_CREATED_AT = "created_at"
        private const val COL_REMINDER_TIME = "reminder_time"
        private const val COL_STATUS = "status"
        private const val COL_CONTENT_HASH = "content_hash"
        private const val COL_DELIVERY_MODE = "delivery_mode"
        private const val COL_SNOOZE_COUNT = "snooze_count"
        private const val COL_RECURRENCE_RULE = "recurrence_rule"
        private const val COL_COMPLETED_AT = "completed_at"
        private const val COL_IS_SHADOW = "is_shadow"
        private const val COL_PARENT_ID = "parent_id"
        private const val COL_SMART_DATA = "smart_data"
        private const val COL_SMART_TYPE = "smart_type"
        private const val COL_CLEANED_CONTENT = "cleaned_content"
        
        // v18.6 Radar Fields
        private const val COL_IS_RADAR = "is_radar"
        private const val COL_RADAR_TYPE = "radar_type"


        const val STATUS_PENDING = "pending"
        const val STATUS_DONE = "done"

        const val MODE_NOTIFICATION = "notification"
        const val MODE_ALARM = "alarm"

        const val PREF_NAME = "aira_settings"
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
                """
            CREATE TABLE $TABLE_REMINDERS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_CONTENT TEXT NOT NULL,
                $COL_CREATED_AT INTEGER NOT NULL,
                $COL_REMINDER_TIME INTEGER NOT NULL DEFAULT 0,
                $COL_STATUS TEXT NOT NULL DEFAULT '$STATUS_PENDING',
                $COL_CONTENT_HASH INTEGER NOT NULL DEFAULT 0,
                $COL_DELIVERY_MODE TEXT NOT NULL DEFAULT '$MODE_NOTIFICATION',
                $COL_SNOOZE_COUNT INTEGER NOT NULL DEFAULT 0,
                $COL_RECURRENCE_RULE TEXT,
                $COL_COMPLETED_AT INTEGER NOT NULL DEFAULT 0,
                $COL_IS_SHADOW INTEGER NOT NULL DEFAULT 0,
                $COL_PARENT_ID INTEGER NOT NULL DEFAULT -1,
                $COL_SMART_DATA TEXT,
                $COL_SMART_TYPE TEXT,
                $COL_CLEANED_CONTENT TEXT,
                $COL_IS_RADAR INTEGER NOT NULL DEFAULT 0,
                $COL_RADAR_TYPE TEXT
            )
            """.trimIndent()
        )
        // ── Performance Indexes ──────────────────────────────────────────
        db.execSQL("CREATE INDEX idx_reminder_status ON $TABLE_REMINDERS($COL_STATUS)")
        db.execSQL("CREATE INDEX idx_reminder_time ON $TABLE_REMINDERS($COL_REMINDER_TIME)")
        db.execSQL("CREATE INDEX idx_reminder_hash ON $TABLE_REMINDERS($COL_CONTENT_HASH)")
        db.execSQL("CREATE INDEX idx_reminder_shadow ON $TABLE_REMINDERS($COL_IS_SHADOW)")
        db.execSQL("CREATE INDEX idx_reminder_radar ON $TABLE_REMINDERS($COL_IS_RADAR)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE $TABLE_REMINDERS ADD COLUMN $COL_REMINDER_TIME INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE $TABLE_REMINDERS ADD COLUMN $COL_STATUS TEXT NOT NULL DEFAULT '$STATUS_PENDING'")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE $TABLE_REMINDERS ADD COLUMN $COL_CONTENT_HASH INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE $TABLE_REMINDERS ADD COLUMN $COL_DELIVERY_MODE TEXT NOT NULL DEFAULT '$MODE_NOTIFICATION'")
        }
        if (oldVersion < 6) {
            try { db.execSQL("ALTER TABLE $TABLE_REMINDERS ADD COLUMN $COL_SNOOZE_COUNT INTEGER NOT NULL DEFAULT 0") } catch (_: Exception) {}
        }
        if (oldVersion < 7) {
            try { db.execSQL("ALTER TABLE $TABLE_REMINDERS ADD COLUMN $COL_RECURRENCE_RULE TEXT") } catch (_: Exception) {}
        }
        if (oldVersion < 8) {
            try { db.execSQL("ALTER TABLE $TABLE_REMINDERS ADD COLUMN $COL_COMPLETED_AT INTEGER NOT NULL DEFAULT 0") } catch (_: Exception) {}
        }
        if (oldVersion < 9) {
            try { db.execSQL("ALTER TABLE $TABLE_REMINDERS ADD COLUMN $COL_IS_SHADOW INTEGER NOT NULL DEFAULT 0") } catch (_: Exception) {}
        }
        if (oldVersion < 12) {
            try { db.execSQL("ALTER TABLE $TABLE_REMINDERS ADD COLUMN $COL_CLEANED_CONTENT TEXT") } catch (_: Exception) {}
        }
        if (oldVersion < 11) {
             db.execSQL("CREATE INDEX IF NOT EXISTS idx_reminder_status ON $TABLE_REMINDERS($COL_STATUS)")
             db.execSQL("CREATE INDEX IF NOT EXISTS idx_reminder_time ON $TABLE_REMINDERS($COL_REMINDER_TIME)")
             db.execSQL("CREATE INDEX IF NOT EXISTS idx_reminder_hash ON $TABLE_REMINDERS($COL_CONTENT_HASH)")
             db.execSQL("CREATE INDEX IF NOT EXISTS idx_reminder_shadow ON $TABLE_REMINDERS($COL_IS_SHADOW)")
             try {
                 db.execSQL("ALTER TABLE $TABLE_REMINDERS ADD COLUMN $COL_SMART_DATA TEXT")
                 db.execSQL("ALTER TABLE $TABLE_REMINDERS ADD COLUMN $COL_SMART_TYPE TEXT")
             } catch (_: Exception) {}
        }
        if (oldVersion < 13) {
            try {
                db.execSQL("ALTER TABLE $TABLE_REMINDERS ADD COLUMN $COL_IS_RADAR INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE $TABLE_REMINDERS ADD COLUMN $COL_RADAR_TYPE TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_reminder_radar ON $TABLE_REMINDERS($COL_IS_RADAR)")
            } catch (_: Exception) {}
        }
    }

    fun insertReminder(
            content: String,
            reminderTime: Long = 0L,
            deliveryMode: String = MODE_NOTIFICATION,
            recurrenceRule: String? = null,
            isShadow: Boolean = false,
            parentId: Long = -1L,
            smartData: String? = null,
            smartType: String? = null,
            cleanedContent: String? = null,
            isRadar: Boolean = false,
            radarType: String? = null
    ): Long {
        val contentHash = content.hashCode()
        val db = writableDatabase

        // Duplicate protection: if identical content exists within 60 seconds
        val tolerance = 60_000L
        val query =
                if (reminderTime > 0) {
                    """SELECT $COL_ID, $COL_STATUS FROM $TABLE_REMINDERS 
               WHERE $COL_CONTENT_HASH = ? 
               AND ABS($COL_REMINDER_TIME - ?) < ? 
               LIMIT 1"""
                } else {
                    """SELECT $COL_ID, $COL_STATUS FROM $TABLE_REMINDERS 
               WHERE $COL_CONTENT_HASH = ? 
               AND $COL_STATUS = ? 
               LIMIT 1"""
                }

        val args =
                if (reminderTime > 0) {
                    arrayOf(contentHash.toString(), reminderTime.toString(), tolerance.toString())
                } else {
                    arrayOf(contentHash.toString(), STATUS_PENDING)
                }

        db.rawQuery(query, args).use { cursor ->
            if (cursor.moveToFirst()) {
                val existingId = cursor.getLong(0)
                val existingStatus = cursor.getString(1)
                
                // --- Phase 76 Intelligence: Respect User Triage ---
                // If it exists, return it. Status is managed by user actions (Mark Done/Ignore).
                if (isRadar) {
                    return existingId
                }

                if (existingStatus == STATUS_DONE && reminderTime > 0) {
                    return existingId
                }

                if (reminderTime > 0 && existingStatus == STATUS_PENDING) {
                    val values = ContentValues().apply { put(COL_REMINDER_TIME, reminderTime) }
                    db.update(TABLE_REMINDERS, values, "$COL_ID = ?", arrayOf(existingId.toString()))
                }
                return existingId
            }
        }

        val values =
                ContentValues().apply {
                    put(COL_CONTENT, content)
                    put(COL_CREATED_AT, System.currentTimeMillis())
                    put(COL_REMINDER_TIME, reminderTime)
                    put(COL_STATUS, STATUS_PENDING)
                    put(COL_CONTENT_HASH, contentHash)
                    put(COL_DELIVERY_MODE, deliveryMode)
                    put(COL_SNOOZE_COUNT, 0)
                    put(COL_RECURRENCE_RULE, recurrenceRule)
                    put(COL_COMPLETED_AT, 0L)
                    put(COL_IS_SHADOW, if (isShadow) 1 else 0)
                    put(COL_PARENT_ID, parentId)
                    put(COL_SMART_DATA, smartData)
                    put(COL_SMART_TYPE, smartType)
                    put(COL_CLEANED_CONTENT, cleanedContent)
                    put(COL_IS_RADAR, if (isRadar) 1 else 0)
                    put(COL_RADAR_TYPE, radarType)
                }
        val id = db.insert(TABLE_REMINDERS, null, values)
        if (id > 0) {
            AiraWidgetProvider.sendUpdateBroadcast(ctx)
        }
        return id
    }

    fun getReminderById(id: Long): Map<String, Any>? {
        val db = readableDatabase
        var result: Map<String, Any>? = null
        db.query(TABLE_REMINDERS, null, "$COL_ID = ?", arrayOf(id.toString()), null, null, null)
                .use { cursor ->
                    if (cursor.moveToFirst()) {
                        result = cursorToMap(cursor)
                    }
                }
        return result
    }

    fun getRadarSuggestions(): List<Map<String, Any>> {
        val db = readableDatabase
        val list = mutableListOf<Map<String, Any>>()
        db.query(
            TABLE_REMINDERS,
            null,
            "$COL_STATUS = ? AND $COL_IS_RADAR = 1",
            arrayOf(STATUS_PENDING),
            null,
            null,
            "$COL_REMINDER_TIME ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(cursorToMap(cursor))
            }
        }
        return list
    }

    fun promoteToReminder(id: Long) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put(COL_IS_RADAR, 0)
            put(COL_CREATED_AT, System.currentTimeMillis())
        }
        db.update(TABLE_REMINDERS, values, "$COL_ID = ?", arrayOf(id.toString()))
        AiraWidgetProvider.sendUpdateBroadcast(ctx)
    }

    fun updateDeliveryMode(id: Long, deliveryMode: String, reminderTime: Long) {
        val db = writableDatabase
        val values =
                ContentValues().apply {
                    put(COL_DELIVERY_MODE, deliveryMode)
                    put(COL_REMINDER_TIME, reminderTime)
                }
        db.update(TABLE_REMINDERS, values, "$COL_ID = ?", arrayOf(id.toString()))
    }

    fun updateReminderTime(id: Long, reminderTime: Long) {
        val db = writableDatabase
        val values = ContentValues().apply { put(COL_REMINDER_TIME, reminderTime) }
        db.update(TABLE_REMINDERS, values, "$COL_ID = ?", arrayOf(id.toString()))
    }

    fun updateReminderTimeAndRecurrence(id: Long, reminderTime: Long, recurrenceRule: String?, cleanedTask: String? = null) {
        val db = writableDatabase
        val values =
                ContentValues().apply {
                    put(COL_REMINDER_TIME, reminderTime)
                    put(COL_RECURRENCE_RULE, recurrenceRule)
                    if (cleanedTask != null) put(COL_CLEANED_CONTENT, cleanedTask)
                }
        db.update(TABLE_REMINDERS, values, "$COL_ID = ?", arrayOf(id.toString()))
    }

    fun updateReminderDetails(
        id: Long,
        content: String,
        reminderTime: Long,
        recurrenceRule: String?,
        smartData: String? = null,
        smartType: String? = null,
        cleanedContent: String? = null
    ) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put(COL_CONTENT, content)
            put(COL_REMINDER_TIME, reminderTime)
            put(COL_RECURRENCE_RULE, recurrenceRule)
            put(COL_SMART_DATA, smartData ?: "")
            put(COL_SMART_TYPE, smartType ?: "")
            put(COL_CLEANED_CONTENT, cleanedContent ?: "")
            put(COL_SNOOZE_COUNT, 0)
        }
        db.update(TABLE_REMINDERS, values, "$COL_ID = ?", arrayOf(id.toString()))
        AiraWidgetProvider.sendUpdateBroadcast(ctx)
    }

    fun updateCleanedContent(id: Long, cleanedText: String) {
        val db = writableDatabase
        val cv = ContentValues().apply { put(COL_CLEANED_CONTENT, cleanedText) }
        db.update(TABLE_REMINDERS, cv, "$COL_ID = ?", arrayOf(id.toString()))
    }

    fun updateSnoozeTime(id: Long, reminderTime: Long, snoozeCount: Int) {
        val db = writableDatabase
        val values =
                ContentValues().apply {
                    put(COL_REMINDER_TIME, reminderTime)
                    put(COL_SNOOZE_COUNT, snoozeCount)
                }
        db.update(TABLE_REMINDERS, values, "$COL_ID = ?", arrayOf(id.toString()))
        AiraWidgetProvider.sendUpdateBroadcast(ctx)
    }

    fun updateStatus(id: Long, status: String) {
        val db = writableDatabase
        val values =
                ContentValues().apply {
                    put(COL_STATUS, status)
                    if (status == STATUS_DONE) {
                        put(COL_COMPLETED_AT, System.currentTimeMillis())
                    }
                }
        db.update(TABLE_REMINDERS, values, "$COL_ID = ?", arrayOf(id.toString()))
        AiraWidgetProvider.sendUpdateBroadcast(ctx)
    }

    fun deleteReminder(id: Long) {
        val db = writableDatabase
        db.delete(TABLE_REMINDERS, "$COL_ID = ?", arrayOf(id.toString()))
        db.delete(TABLE_REMINDERS, "$COL_PARENT_ID = ?", arrayOf(id.toString()))
        AiraWidgetProvider.sendUpdateBroadcast(ctx)
    }

    fun getChildIds(parentId: Long): List<Long> {
        val db = readableDatabase
        val ids = mutableListOf<Long>()
        db.query(
            TABLE_REMINDERS,
            arrayOf(COL_ID),
            "$COL_PARENT_ID = ?",
            arrayOf(parentId.toString()),
            null,
            null,
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                ids.add(cursor.getLong(0))
            }
        }
        return ids
    }

    fun getPendingReminders(): List<Map<String, Any>> {
        val db = readableDatabase
        val list = mutableListOf<Map<String, Any>>()
        db.query(
                        TABLE_REMINDERS,
                        null,
                        "$COL_STATUS = ? AND $COL_IS_RADAR = 0",
                        arrayOf(STATUS_PENDING),
                        null,
                        null,
                        null
                )
                .use { cursor ->
                    while (cursor.moveToNext()) {
                        list.add(cursorToMap(cursor))
                    }
                }
        return list
    }

    fun getPendingCount(): Int {
        val db = readableDatabase
        var count = 0
        db.rawQuery(
                        "SELECT COUNT(*) FROM $TABLE_REMINDERS WHERE $COL_STATUS = ? AND $COL_IS_SHADOW = 0 AND $COL_IS_RADAR = 0",
                        arrayOf(STATUS_PENDING)
                )
                .use { cursor ->
                    if (cursor.moveToFirst()) {
                        count = cursor.getInt(0)
                    }
                }
        return count
    }

    fun getAllReminders(): List<Map<String, Any>> {
        val db = readableDatabase
        val reminders = mutableListOf<Map<String, Any>>()

        // Query 1: All PENDING reminders (Excluding shadows and radar suggestions)
        db.query(
                        TABLE_REMINDERS,
                        null,
                        "$COL_STATUS = ? AND $COL_IS_SHADOW = 0 AND $COL_IS_RADAR = 0",
                        arrayOf(STATUS_PENDING),
                        null,
                        null,
                        "$COL_CREATED_AT DESC"
                )
                .use { cursor ->
                    while (cursor.moveToNext()) {
                        reminders.add(cursorToMap(cursor))
                    }
                }

        // Query 2: Up to 100 recent DONE reminders
        db.query(
                        TABLE_REMINDERS,
                        null,
                        "$COL_STATUS = ? AND $COL_IS_SHADOW = 0 AND $COL_IS_RADAR = 0",
                        arrayOf(STATUS_DONE),
                        null,
                        null,
                        "$COL_CREATED_AT DESC",
                        "100"
                )
                .use { cursor ->
                    while (cursor.moveToNext()) {
                        reminders.add(cursorToMap(cursor))
                    }
                }

        return reminders.sortedByDescending { it["created_at"] as Long }
    }

    fun getReminderCount(): Long {
        val db = readableDatabase
        return android.database.DatabaseUtils.queryNumEntries(db, TABLE_REMINDERS)
    }

    fun clearCompleted(): Int {
        val db = writableDatabase
        return db.delete(TABLE_REMINDERS, "$COL_STATUS = ?", arrayOf(STATUS_DONE))
    }

    fun clearRadarSuggestions(): Int {
        val db = writableDatabase
        return db.delete(TABLE_REMINDERS, "$COL_IS_RADAR = 1 AND $COL_STATUS = ?", arrayOf(STATUS_PENDING))
    }

    fun runHistoryCleanup(context: Context) {
        val retentionDays = SettingsManager.getHistoryRetentionDays(context)
        if (retentionDays <= 0) return 

        val cutoffMillis = System.currentTimeMillis() - (retentionDays * 24L * 60L * 60L * 1000L)
        val db = writableDatabase
        try {
            db.delete(
                    TABLE_REMINDERS,
                    "$COL_STATUS = ? AND $COL_COMPLETED_AT > 0 AND $COL_COMPLETED_AT < ?",
                    arrayOf(STATUS_DONE, cutoffMillis.toString())
            )
        } catch (e: Exception) {
            android.util.Log.e("ReminderDB", "Cleanup error", e)
        }
    }

    private fun cursorToMap(cursor: android.database.Cursor): Map<String, Any> {
        val map = mutableMapOf<String, Any>()
        map["id"] = cursor.getLong(cursor.getColumnIndexOrThrow(COL_ID))
        map["content"] = cursor.getString(cursor.getColumnIndexOrThrow(COL_CONTENT)) ?: ""
        map["created_at"] = cursor.getLong(cursor.getColumnIndexOrThrow(COL_CREATED_AT))
        map["reminder_time"] = cursor.getLong(cursor.getColumnIndexOrThrow(COL_REMINDER_TIME))
        map["status"] = cursor.getString(cursor.getColumnIndexOrThrow(COL_STATUS)) ?: STATUS_PENDING
        map["delivery_mode"] = cursor.getString(cursor.getColumnIndexOrThrow(COL_DELIVERY_MODE)) ?: MODE_NOTIFICATION
        map["snooze_count"] = if (cursor.getColumnIndex(COL_SNOOZE_COUNT) != -1) cursor.getInt(cursor.getColumnIndexOrThrow(COL_SNOOZE_COUNT)) else 0
        map["recurrence_rule"] = if (cursor.getColumnIndex(COL_RECURRENCE_RULE) != -1) cursor.getString(cursor.getColumnIndexOrThrow(COL_RECURRENCE_RULE)) ?: "" else ""
        map["completed_at"] = if (cursor.getColumnIndex(COL_COMPLETED_AT) != -1) cursor.getLong(cursor.getColumnIndexOrThrow(COL_COMPLETED_AT)) else 0L
        map["is_shadow"] = if (cursor.getColumnIndex(COL_IS_SHADOW) != -1) cursor.getInt(cursor.getColumnIndexOrThrow(COL_IS_SHADOW)) else 0
        map["parent_id"] = if (cursor.getColumnIndex(COL_PARENT_ID) != -1) cursor.getLong(cursor.getColumnIndexOrThrow(COL_PARENT_ID)) else -1L
        map["smart_data"] = if (cursor.getColumnIndex(COL_SMART_DATA) != -1) cursor.getString(cursor.getColumnIndexOrThrow(COL_SMART_DATA)) ?: "" else ""
        map["smart_type"] = if (cursor.getColumnIndex(COL_SMART_TYPE) != -1) cursor.getString(cursor.getColumnIndexOrThrow(COL_SMART_TYPE)) ?: "" else ""
        map["cleaned_content"] = if (cursor.getColumnIndex(COL_CLEANED_CONTENT) != -1) cursor.getString(cursor.getColumnIndexOrThrow(COL_CLEANED_CONTENT)) ?: "" else ""
        map["is_radar"] = if (cursor.getColumnIndex(COL_IS_RADAR) != -1) cursor.getInt(cursor.getColumnIndexOrThrow(COL_IS_RADAR)) else 0
        map["radar_type"] = if (cursor.getColumnIndex(COL_RADAR_TYPE) != -1) cursor.getString(cursor.getColumnIndexOrThrow(COL_RADAR_TYPE)) ?: "" else ""
        return map
    }
}
