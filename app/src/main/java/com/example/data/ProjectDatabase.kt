package com.example.data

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
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "caption_projects")
data class CaptionProjectEntity(
    @PrimaryKey val id: String,
    val title: String,
    val videoUri: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val fileSizeBytes: Long,
    val language: String,
    val captionsJson: String,
    val styleJson: String,
    val updatedAtMs: Long
)

@Dao
interface CaptionProjectDao {
    @Query("SELECT * FROM caption_projects ORDER BY updatedAtMs DESC LIMIT 20")
    fun observeAll(): Flow<List<CaptionProjectEntity>>

    @Query("SELECT * FROM caption_projects WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CaptionProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(project: CaptionProjectEntity)

    @Query("DELETE FROM caption_projects WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Database(
    entities = [CaptionProjectEntity::class],
    version = 1,
    exportSchema = false
)
abstract class ProjectDatabase : RoomDatabase() {
    abstract fun projectDao(): CaptionProjectDao

    companion object {
        @Volatile
        private var INSTANCE: ProjectDatabase? = null

        fun getInstance(context: Context): ProjectDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ProjectDatabase::class.java,
                    "subspark_projects.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
