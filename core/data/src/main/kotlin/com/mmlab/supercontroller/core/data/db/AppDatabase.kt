package com.mmlab.supercontroller.core.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** الأتمتة: النموذج كاملًا بصيغة JSON (بلا أسرار)، مع أعمدة للفرز والحذف الناعم والمزامنة. */
@Entity(tableName = "automations", indices = [Index("deletedAt")])
data class AutomationEntity(
    @PrimaryKey val id: String,
    val json: String,
    val updatedAt: Long,
    val createdAt: Long,
    /** حذف ناعم (للتراجع وللمزامنة)؛ يُنظَّف بعد 30 يومًا. */
    val deletedAt: Long? = null,
)

/** سجل التشغيل (30 يومًا). */
@Entity(tableName = "run_history", indices = [Index("automationId"), Index("at")])
data class RunEntity(
    @PrimaryKey val id: String,
    val automationId: String,
    val at: Long,
    val outcome: String,
    val reason: String,
)

/** إحصاءات الأوامر اليومية (على الهاتف فقط). */
@Entity(tableName = "command_stats", primaryKeys = ["day", "app", "method"])
data class StatEntity(val day: String, val app: String, val method: String, val count: Int)

@Dao
interface AutomationDao {
    @Query("SELECT * FROM automations WHERE deletedAt IS NULL ORDER BY createdAt")
    fun observe(): Flow<List<AutomationEntity>>

    @Query("SELECT * FROM automations WHERE deletedAt IS NULL ORDER BY createdAt")
    suspend fun all(): List<AutomationEntity>

    @Query("SELECT * FROM automations WHERE id = :id")
    suspend fun get(id: String): AutomationEntity?

    @Upsert
    suspend fun upsert(e: AutomationEntity)

    @Query("UPDATE automations SET deletedAt = :at, updatedAt = :at WHERE id = :id")
    suspend fun softDelete(id: String, at: Long)

    @Query("UPDATE automations SET deletedAt = NULL, updatedAt = :at WHERE id = :id")
    suspend fun restore(id: String, at: Long)

    @Query("DELETE FROM automations WHERE deletedAt IS NOT NULL AND deletedAt < :before")
    suspend fun purgeDeleted(before: Long)

    @Query("DELETE FROM automations")
    suspend fun clear()
}

@Dao
interface RunDao {
    @Query("SELECT * FROM run_history WHERE (:automationId IS NULL OR automationId = :automationId) ORDER BY at DESC")
    fun observe(automationId: String?): Flow<List<RunEntity>>

    @Upsert
    suspend fun insert(e: RunEntity)

    @Query("SELECT MAX(at) FROM run_history WHERE automationId = :automationId AND outcome = 'SUCCESS'")
    suspend fun lastSuccess(automationId: String): Long?

    @Query("DELETE FROM run_history WHERE at < :before")
    suspend fun purge(before: Long)

    @Query("DELETE FROM run_history")
    suspend fun clear()
}

@Dao
interface StatDao {
    @Query("INSERT INTO command_stats(day, app, method, count) VALUES(:day, :app, :method, 1) ON CONFLICT(day, app, method) DO UPDATE SET count = count + 1")
    suspend fun increment(day: String, app: String, method: String)

    @Query("SELECT * FROM command_stats WHERE day >= :fromDay ORDER BY day DESC")
    fun since(fromDay: String): Flow<List<StatEntity>>

    @Query("DELETE FROM command_stats")
    suspend fun clear()
}

@Database(entities = [AutomationEntity::class, RunEntity::class, StatEntity::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun automations(): AutomationDao
    abstract fun runs(): RunDao
    abstract fun stats(): StatDao

    companion object {
        const val NAME = "supercontroller.db"
    }
}
