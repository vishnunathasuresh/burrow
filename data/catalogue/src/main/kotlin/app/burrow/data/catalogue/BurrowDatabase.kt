package app.burrow.data.catalogue

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "works", indices = [Index(value = ["provider", "externalKey"], unique = true)])
data class WorkEntity(
    @PrimaryKey val id: String,
    val provider: String,
    val externalKey: String,
    val payload: String,
)

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey val id: String = DEFAULT_PROFILE,
    val name: String = "My reading space",
)

@Entity(
    tableName = "readlist",
    primaryKeys = ["profileId", "workId"],
    foreignKeys =
        [
            ForeignKey(
                entity = WorkEntity::class,
                parentColumns = ["id"],
                childColumns = ["workId"],
                onDelete = ForeignKey.RESTRICT,
            ),
            ForeignKey(
                entity = ProfileEntity::class,
                parentColumns = ["id"],
                childColumns = ["profileId"],
                onDelete = ForeignKey.CASCADE,
            ),
        ],
    indices = [Index("workId")],
)
data class ReadlistEntity(
    val profileId: String,
    val workId: String,
    val state: String,
    val savedAt: Long,
)

data class SavedWorkRecord(
    @Embedded val entry: ReadlistEntity,
    @Relation(parentColumn = "workId", entityColumn = "id") val work: WorkEntity,
)

@Entity(tableName = "response_cache")
data class CacheEntity(@PrimaryKey val key: String, val payload: String, val fetchedAt: Long)

@Entity(
    tableName = "saved_series",
    primaryKeys = ["profileId", "seriesKey"],
    foreignKeys =
        [
            ForeignKey(
                entity = ProfileEntity::class,
                parentColumns = ["id"],
                childColumns = ["profileId"],
                onDelete = ForeignKey.CASCADE,
            )
        ],
)
data class SavedSeriesEntity(
    val profileId: String,
    val seriesKey: String,
    val payload: String,
    val savedAt: Long,
)

@Dao
interface BurrowDao {
    @Query("SELECT * FROM works WHERE id = :id") suspend fun work(id: String): WorkEntity?

    @Upsert suspend fun upsertWork(work: WorkEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun ensureProfile(profile: ProfileEntity)

    @Upsert suspend fun upsertReadlist(entry: ReadlistEntity)

    @Query("SELECT * FROM readlist WHERE profileId = :profile AND workId = :id")
    suspend fun entry(profile: String, id: String): ReadlistEntity?

    @Query("DELETE FROM readlist WHERE profileId = :profile AND workId = :id")
    suspend fun remove(profile: String, id: String)

    @Transaction
    @Query("SELECT * FROM readlist WHERE profileId = :profile ORDER BY savedAt DESC")
    fun saved(profile: String): Flow<List<SavedWorkRecord>>

    @Query("SELECT * FROM response_cache WHERE `key` = :key")
    suspend fun cache(key: String): CacheEntity?

    @Upsert suspend fun cache(response: CacheEntity)

    @Query(
        "DELETE FROM response_cache WHERE `key` NOT IN (SELECT `key` FROM response_cache ORDER BY fetchedAt DESC, `key` LIMIT 500)"
    )
    suspend fun pruneCache()

    @Upsert suspend fun saveSeries(series: SavedSeriesEntity)

    @Query("DELETE FROM saved_series WHERE profileId = :profile AND seriesKey = :key")
    suspend fun removeSeries(profile: String, key: String)

    @Query("SELECT * FROM saved_series WHERE profileId = :profile ORDER BY savedAt DESC")
    fun savedSeries(profile: String): Flow<List<SavedSeriesEntity>>

    @Query("SELECT * FROM saved_series WHERE profileId = :profile AND seriesKey = :key LIMIT 1")
    suspend fun savedSeries(profile: String, key: String): SavedSeriesEntity?
}

@Database(
    entities =
        [
            WorkEntity::class,
            ProfileEntity::class,
            ReadlistEntity::class,
            CacheEntity::class,
            SavedSeriesEntity::class,
        ],
    version = 1,
    exportSchema = true,
)
abstract class BurrowDatabase : RoomDatabase() {
    abstract fun dao(): BurrowDao

    companion object {
        fun open(context: Context, name: String = "burrow.db"): BurrowDatabase =
            Room.databaseBuilder(context, BurrowDatabase::class.java, name).build()
    }
}

const val DEFAULT_PROFILE = "default"
