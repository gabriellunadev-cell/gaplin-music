package com.gaplin.music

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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Favorito: um URI de áudio marcado com coração. */
@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val uri: String,
    val addedAt: Long = System.currentTimeMillis()
)

/** Playlist criada pelo usuário; os URIs das faixas vão como JSON. */
@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val trackUrisJson: String,
    /**
     * Metadados das faixas (JSON de [PlaylistTrack]: título, artista, tipo,
     * link de download, capa, duração). "" em playlists de antes da 1.4.45.
     */
    val trackSourcesJson: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Migração 1 -> 2 (1.4.45, bloco 2): adiciona a coluna dos metadados das
 * faixas. Playlists antigas ficam com "" e o app trata como "sem metadados".
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE playlists ADD COLUMN trackSourcesJson TEXT NOT NULL DEFAULT ''")
    }
}

@Dao
interface FavoriteDao {
    @Query("SELECT uri FROM favorites")
    suspend fun getAllUris(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE uri = :uri")
    suspend fun deleteByUri(uri: String)

    @Query("SELECT COUNT(*) FROM favorites WHERE uri = :uri")
    suspend fun exists(uri: String): Int
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY createdAt ASC")
    suspend fun getAll(): List<PlaylistEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<PlaylistEntity>)

    @Query("DELETE FROM playlists")
    suspend fun deleteAll()
}

@Database(entities = [FavoriteEntity::class, PlaylistEntity::class], version = 2, exportSchema = false)
abstract class LibraryDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteDao
    abstract fun playlistDao(): PlaylistDao

    companion object {
        @Volatile
        private var instance: LibraryDatabase? = null

        fun get(context: Context): LibraryDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    LibraryDatabase::class.java,
                    "gaplin_library.db"
                ).addMigrations(MIGRATION_1_2).build().also { instance = it }
            }
    }
}

