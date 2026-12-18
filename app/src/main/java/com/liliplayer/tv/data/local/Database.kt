package com.liliplayer.tv.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: String,
    val url: String,
    val username: String,
    val password: String,
    /** Boş değilse bu profil panelden gelir (sürüm 3). */
    val cloudId: String = "",
    val cloudRevision: Long = 0,
)

/** Favori ve izleme geçmişi; katalog yüklenmeden de gösterilebilsin diye içerik bilgisi de saklanır. */
@Entity(tableName = "library", primaryKeys = ["profileId", "itemId"])
data class LibraryEntity(
    val profileId: Long,
    val itemId: String,
    val title: String,
    val type: String,
    val poster: String,
    val url: String,
    val year: String,
    val genre: String,
    val description: String,
    val epgId: String,
    val remoteId: String,
    val season: Int,
    val episode: Int,
    val favorite: Boolean,
    val watchedAt: Long,
    val position: Long,
    val duration: Long,
    /** Diziler için: son izlenen bölümün kimliği. Satırın kimliği dizinin kimliğidir. */
    val episodeId: String = "",
    val completed: Boolean = false,
)

@Dao
interface LiLiDao {
    @Query("SELECT * FROM profiles ORDER BY id")
    fun profiles(): Flow<List<ProfileEntity>>

    @Insert
    suspend fun insert(profile: ProfileEntity): Long

    @Update
    suspend fun update(profile: ProfileEntity)

    @Query("DELETE FROM profiles WHERE id = :id")
    suspend fun deleteProfile(id: Long)

    @Query("SELECT * FROM profiles WHERE cloudId != '' LIMIT 1")
    suspend fun cloudProfile(): ProfileEntity?

    @Query("UPDATE profiles SET cloudId = '', cloudRevision = 0 WHERE cloudId != ''")
    suspend fun detachCloud()

    @Query("DELETE FROM library WHERE profileId = :id")
    suspend fun deleteLibrary(id: Long)

    @Query("SELECT * FROM library WHERE profileId = :profileId ORDER BY watchedAt DESC")
    fun library(profileId: Long): Flow<List<LibraryEntity>>

    @Query("SELECT * FROM library WHERE profileId = :profileId AND itemId = :itemId")
    suspend fun entry(profileId: Long, itemId: String): LibraryEntity?

    @Query("DELETE FROM library WHERE profileId = :profileId AND favorite = 0")
    suspend fun deleteWatchedOnly(profileId: Long)

    @Query("UPDATE library SET watchedAt = 0, position = 0, episodeId = '', completed = 0 WHERE profileId = :profileId")
    suspend fun resetHistory(profileId: Long)

    @Upsert
    suspend fun upsert(entry: LibraryEntity)
}

@Database(entities = [ProfileEntity::class, LibraryEntity::class], version = 3, exportSchema = false)
abstract class LiLiDatabase : RoomDatabase() {
    abstract fun dao(): LiLiDao
}
