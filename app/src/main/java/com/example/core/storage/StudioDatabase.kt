package com.example.core.storage

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "recordings")
data class RecordingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val uriString: String,
    val filePath: String? = null,
    val durationMs: Long = 0,
    val fileSizeBytes: Long = 0,
    val width: Int = 0,
    val height: Int = 0,
    val fps: Int = 30,
    val codec: String = "H.264",
    val audioSource: String = "Microphone",
    val bitrateBps: Int = 0,
    val createdAtMs: Long = System.currentTimeMillis(),
    val isEdited: Boolean = false,
    val mimeType: String = "video/mp4",
)

@Entity(tableName = "screenshots")
data class ScreenshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val uriString: String,
    val filePath: String? = null,
    val width: Int = 0,
    val height: Int = 0,
    val fileSizeBytes: Long = 0,
    val format: String = "PNG",
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "editor_projects")
data class EditorProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val sourceUriString: String,
    val sourceDurationMs: Long,
    val trimStartMs: Long = 0,
    val trimEndMs: Long = sourceDurationMs,
    val rotationDegrees: Int = 0,
    val speed: Float = 1.0f,
    val muted: Boolean = false,
    val volume: Float = 1.0f,
    val brightness: Float = 0.0f,
    val contrast: Float = 1.0f,
    val saturation: Float = 1.0f,
    val overlayText: String = "",
    val watermarkText: String = "",
    val updatedAtMs: Long = System.currentTimeMillis(),
)

@Dao
interface RecordingDao {
    @Query("SELECT * FROM recordings ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<RecordingEntity>>

    @Query("SELECT * FROM recordings ORDER BY createdAtMs DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<RecordingEntity>>

    @Query("SELECT * FROM recordings WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): RecordingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: RecordingEntity): Long

    @Update
    suspend fun update(entity: RecordingEntity)

    @Query("UPDATE recordings SET title = :newTitle WHERE id = :id")
    suspend fun rename(id: Long, newTitle: String)

    @Query("DELETE FROM recordings WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM recordings WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)
}

@Dao
interface ScreenshotDao {
    @Query("SELECT * FROM screenshots ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<ScreenshotEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ScreenshotEntity): Long

    @Query("UPDATE screenshots SET title = :newTitle WHERE id = :id")
    suspend fun rename(id: Long, newTitle: String)

    @Query("DELETE FROM screenshots WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface EditorProjectDao {
    @Query("SELECT * FROM editor_projects ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<EditorProjectEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(project: EditorProjectEntity): Long

    @Query("DELETE FROM editor_projects WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Database(
    entities = [RecordingEntity::class, ScreenshotEntity::class, EditorProjectEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class StudioDatabase : RoomDatabase() {
    abstract fun recordingDao(): RecordingDao
    abstract fun screenshotDao(): ScreenshotDao
    abstract fun editorProjectDao(): EditorProjectDao

    companion object {
        @Volatile
        private var INSTANCE: StudioDatabase? = null

        fun getInstance(context: Context): StudioDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StudioDatabase::class.java,
                    "codesun_studio.db",
                ).fallbackToDestructiveMigration(dropAllTables = true).build().also {
                    INSTANCE = it
                }
            }
    }
}
