package ir.musika.app.storage

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ir.musika.engine.*

@Entity(tableName = "tracks")
data class TrackEntity(@PrimaryKey val id: String, val sourceId: String, val pageUrl: String,
    val title: String, val artist: String, val variant: String = "UNKNOWN", val favorite: Boolean = false,
    val localPath: String? = null, val addedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "1") val inLibrary: Boolean = true, val coverUrl: String? = null) {
    fun candidate() = TrackCandidate(sourceId, pageUrl, title, artist, Variant.valueOf(variant), coverUrl = coverUrl)
    companion object { fun from(c: TrackCandidate) = TrackEntity(c.provisionalId, c.sourceId, c.pageUrl, c.title, c.artist, c.variant.name, coverUrl = c.coverUrl) }
}
fun TrackEntity.hasDownloadedAudio(): Boolean = localPath?.let {
    val file = java.io.File(it)
    file.isFile && file.length() > 0 && file.canRead()
} == true

@Entity(tableName = "collections")
data class CollectionEntity(@PrimaryKey val id: String, val title: String, val kind: String = "PERSONAL_ALBUM")
data class CollectionSummary(val id: String, val title: String, val trackCount: Int, val coverUrl: String?)
@Entity(tableName = "collection_tracks", primaryKeys = ["collectionId", "trackId"],
    foreignKeys = [ForeignKey(entity=CollectionEntity::class,parentColumns=["id"],childColumns=["collectionId"],onDelete=ForeignKey.CASCADE),
        ForeignKey(entity=TrackEntity::class,parentColumns=["id"],childColumns=["trackId"],onDelete=ForeignKey.CASCADE)], indices=[Index("trackId")])
data class CollectionTrack(val collectionId: String, val trackId: String, val position: Int)
@Entity(tableName="acquisitions", indices=[Index("acquiredAt")])
data class Acquisition(@PrimaryKey val trackId: String, val countedFree: Boolean, val acquiredAt: Long,
    @ColumnInfo(defaultValue = "0") val countedSubscription: Boolean = false)
@Entity(tableName="downloads", indices=[Index("trackId"), Index("createdAt")])
data class DownloadEntity(@PrimaryKey val id: String, val trackId: String, val state: String,
    val reserveFreeSlot: Boolean, @ColumnInfo(defaultValue = "0") val reserveSubscriptionSlot: Boolean = false,
    val path: String? = null, val error: String? = null, val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0") val downloadedBytes: Long = 0, val totalBytes: Long? = null)

@Dao
interface MusicDao {
    @Query("SELECT * FROM tracks ORDER BY addedAt DESC") fun observeTracks(): Flow<List<TrackEntity>>
    @Query("SELECT * FROM tracks WHERE favorite=1 ORDER BY addedAt DESC") fun observeFavoriteTracks(): Flow<List<TrackEntity>>
    @Query("SELECT * FROM tracks WHERE favorite=1 OR localPath IS NOT NULL ORDER BY addedAt DESC") fun observeHomeTracks(): Flow<List<TrackEntity>>
    @Query("SELECT * FROM collections ORDER BY title") fun observeCollections(): Flow<List<CollectionEntity>>
    @Query("SELECT c.id,c.title,COUNT(ct.trackId) AS trackCount,(SELECT t.coverUrl FROM tracks t JOIN collection_tracks x ON t.id=x.trackId WHERE x.collectionId=c.id AND t.coverUrl IS NOT NULL ORDER BY x.position LIMIT 1) AS coverUrl FROM collections c LEFT JOIN collection_tracks ct ON c.id=ct.collectionId GROUP BY c.id ORDER BY c.title")
    fun observeCollectionSummaries(): Flow<List<CollectionSummary>>
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC") fun observeDownloads(): Flow<List<DownloadEntity>>
    @Query("SELECT * FROM tracks WHERE id=:id") suspend fun track(id: String): TrackEntity?
    @Query("SELECT * FROM tracks WHERE localPath IS NOT NULL ORDER BY addedAt DESC") suspend fun downloadedTracksOnce(): List<TrackEntity>
    @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun insertTrack(track: TrackEntity)
    @Query("UPDATE tracks SET coverUrl=:cover WHERE id=:id AND :cover IS NOT NULL") suspend fun updateCover(id: String, cover: String?)
    @Query("UPDATE tracks SET favorite=NOT favorite WHERE id=:id") suspend fun toggleFavorite(id: String)
    @Query("UPDATE tracks SET localPath=:path WHERE id=:id") suspend fun setLocalPath(id: String,path: String)
    @Query("UPDATE tracks SET favorite=0 WHERE id=:id") suspend fun removeFavorite(id: String)
    @Insert suspend fun addCollection(collection: CollectionEntity)
    @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun addToCollection(row: CollectionTrack)
    @Query("SELECT COALESCE(MAX(position),-1)+1 FROM collection_tracks WHERE collectionId=:collectionId") suspend fun nextPosition(collectionId: String): Int
    @Query("SELECT t.* FROM tracks t JOIN collection_tracks c ON t.id=c.trackId WHERE c.collectionId=:id ORDER BY c.position") fun collectionTracks(id: String): Flow<List<TrackEntity>>
    @Query("SELECT t.* FROM tracks t JOIN collection_tracks c ON t.id=c.trackId WHERE c.collectionId=:id ORDER BY c.position") suspend fun collectionTracksOnce(id: String): List<TrackEntity>
    @Query("DELETE FROM collection_tracks WHERE collectionId=:collectionId AND trackId=:trackId") suspend fun removeFromCollection(collectionId: String,trackId: String)
    @Query("DELETE FROM collections WHERE id=:id") suspend fun deleteCollection(id: String)
    @Query("SELECT * FROM acquisitions WHERE trackId=:id") suspend fun acquired(id: String): Acquisition?
    @Query("SELECT COUNT(*) FROM acquisitions WHERE countedFree=1") suspend fun freeUsed(): Int
    @Query("SELECT COUNT(*) FROM acquisitions WHERE countedFree=1") fun observeFreeUsed(): Flow<Int>
    @Query("SELECT COUNT(*) FROM acquisitions WHERE countedSubscription=1 AND acquiredAt>=:since AND acquiredAt<=:through") suspend fun subscriptionUsed(since: Long, through: Long): Int
    @Query("SELECT COUNT(*) FROM acquisitions WHERE countedSubscription=1 AND acquiredAt >= (CAST(strftime('%s','now') AS INTEGER) * 1000 - 2592000000)") fun observeSubscriptionUsed(): Flow<Int>
    @Query("SELECT COUNT(*) FROM downloads WHERE reserveFreeSlot=1 AND state IN ('QUEUED','RUNNING')") suspend fun reservedFree(): Int
    @Query("SELECT COUNT(*) FROM downloads WHERE reserveSubscriptionSlot=1 AND state IN ('QUEUED','RUNNING')") suspend fun reservedSubscription(): Int
    @Query("SELECT COUNT(*) FROM collections WHERE kind='PERSONAL_ALBUM'") suspend fun albumCount(): Int
    @Query("SELECT * FROM downloads WHERE trackId=:trackId AND state IN ('QUEUED','RUNNING') LIMIT 1") suspend fun active(trackId: String): DownloadEntity?
    @Query("SELECT * FROM downloads WHERE id=:id") suspend fun download(id: String): DownloadEntity?
    @Insert suspend fun insertDownload(download: DownloadEntity)
    @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun acquire(acquisition: Acquisition)
    @Query("UPDATE downloads SET state=:state,error=:error,path=:path WHERE id=:id") suspend fun updateDownload(id: String,state: String,error: String?=null,path: String?=null)
    @Query("UPDATE downloads SET state='QUEUED',error=NULL,path=NULL,createdAt=:createdAt,reserveFreeSlot=:reserveFree,reserveSubscriptionSlot=:reserveSubscription,downloadedBytes=0,totalBytes=NULL WHERE id=:id")
    suspend fun requeueDownload(id: String, createdAt: Long, reserveFree: Boolean, reserveSubscription: Boolean)
    @Query("UPDATE downloads SET downloadedBytes=:bytes,totalBytes=:total WHERE id=:id AND state='RUNNING'")
    suspend fun updateProgress(id: String, bytes: Long, total: Long?)
    @Query("UPDATE downloads SET downloadedBytes=0,totalBytes=NULL WHERE id=:id")
    suspend fun resetProgress(id: String)
    @Query("UPDATE downloads SET state='INTERRUPTED',error='Process was stopped; tap retry' WHERE state IN ('QUEUED','RUNNING')") suspend fun markInterrupted()
}
@Database(entities=[TrackEntity::class,CollectionEntity::class,CollectionTrack::class,Acquisition::class,DownloadEntity::class],version=5,exportSchema=true)
abstract class MusikaDatabase : RoomDatabase() { abstract fun music(): MusicDao }

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE tracks ADD COLUMN inLibrary INTEGER NOT NULL DEFAULT 1")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE downloads ADD COLUMN downloadedBytes INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE downloads ADD COLUMN totalBytes INTEGER")
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE tracks ADD COLUMN coverUrl TEXT")
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE acquisitions ADD COLUMN countedSubscription INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE downloads ADD COLUMN reserveSubscriptionSlot INTEGER NOT NULL DEFAULT 0")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_acquisitions_acquiredAt ON acquisitions(acquiredAt)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_downloads_createdAt ON downloads(createdAt)")
    }
}

class LibraryRepository(private val db: MusikaDatabase) {
    val dao = db.music()
    suspend fun downloadedTrack(candidate: TrackCandidate): TrackEntity? = withContext(Dispatchers.IO) {
        // A saved search result with no file must not hide an offline copy from another source.
        dao.track(candidate.provisionalId)?.takeIf { it.hasDownloadedAudio() }
            ?: dao.downloadedTracksOnce().firstOrNull {
                SearchResultGrouping.sameResult(it.candidate(), candidate) && it.hasDownloadedAudio()
            }
    }
    suspend fun save(candidate: TrackCandidate): TrackEntity {
        val value=TrackEntity.from(candidate); dao.insertTrack(value); dao.updateCover(value.id, candidate.coverUrl); return dao.track(value.id)!!
    }
    suspend fun removeFavorite(trackId: String) = dao.removeFavorite(trackId)
    suspend fun favorite(candidate: TrackCandidate) = db.withTransaction { val track=save(candidate); dao.toggleFavorite(track.id) }
    suspend fun newAlbum(title: String, maxAlbums: Int?): String = db.withTransaction {
        require(title.trim().length in 1..80)
        check(QuotaPolicy.canCreateAlbum(maxAlbums,dao.albumCount())) { "ALBUM_LIMIT_REACHED" }
        val id=java.util.UUID.randomUUID().toString(); dao.addCollection(CollectionEntity(id,title.trim()));id
    }
    suspend fun newAlbumWithTrack(title: String, candidate: TrackCandidate, maxAlbums: Int?): String = db.withTransaction {
        require(title.trim().length in 1..80)
        check(QuotaPolicy.canCreateAlbum(maxAlbums,dao.albumCount())) { "ALBUM_LIMIT_REACHED" }
        val id=java.util.UUID.randomUUID().toString()
        dao.addCollection(CollectionEntity(id,title.trim()))
        val track=save(candidate)
        dao.addToCollection(CollectionTrack(id,track.id,dao.nextPosition(id)))
        id
    }
    suspend fun addToAlbum(collectionId: String,candidate: TrackCandidate) = db.withTransaction {
        val track=save(candidate)
        dao.addToCollection(CollectionTrack(collectionId,track.id,dao.nextPosition(collectionId)))
    }
    // Removing from a personal album never deletes the track file or favorite state.
    suspend fun removeFromAlbum(collectionId: String,trackId: String) { dao.removeFromCollection(collectionId,trackId) }
    suspend fun deleteAlbum(collectionId: String) { dao.deleteCollection(collectionId) }
    suspend fun collectionTracksOnce(collectionId: String): List<TrackEntity> = dao.collectionTracksOnce(collectionId)
}
internal class DownloadQuotaExceededException(val limit: Int, val committed: Int, val reserved: Int,
    val subscriptionActive: Boolean) : IllegalStateException(
        if (subscriptionActive) "SUBSCRIPTION_DOWNLOAD_LIMIT_REACHED" else "FREE_LIMIT_REACHED")

class DownloadRepository(private val db: MusikaDatabase) {
    private val dao=db.music()
    /** Early, read-only feedback; reserve/requeue still enforce the same check atomically. */
    suspend fun requireQuota(trackId: String, subscriptionActive: Boolean, subscriptionLimit: Int?,
        nowMs: Long = System.currentTimeMillis()) = db.withTransaction {
        requireQuotaInternal(trackId, subscriptionActive, subscriptionLimit, nowMs)
    }

    private suspend fun requireQuotaInternal(trackId: String, subscriptionActive: Boolean, subscriptionLimit: Int?, nowMs: Long) {
        val acquired = dao.acquired(trackId) != null
        val limit = if (subscriptionActive) subscriptionLimit else QuotaPolicy.FREE_LIMIT
        val committed = if (subscriptionActive) dao.subscriptionUsed(QuotaPolicy.subscriptionWindowStart(nowMs), nowMs) else dao.freeUsed()
        val reserved = if (subscriptionActive) dao.reservedSubscription() else dao.reservedFree()
        if (!QuotaPolicy.canReserve(limit, acquired, committed, reserved)) {
            throw DownloadQuotaExceededException(requireNotNull(limit), committed, reserved, subscriptionActive)
        }
    }
    suspend fun reserve(track: TrackCandidate, subscriptionActive: Boolean, subscriptionLimit: Int?, nowMs: Long = System.currentTimeMillis()): DownloadEntity = db.withTransaction {
        dao.insertTrack(TrackEntity.from(track))
        val id=track.provisionalId
        dao.active(id)?.let { return@withTransaction it }
        val acquired=dao.acquired(id)!=null
        requireQuotaInternal(id, subscriptionActive, subscriptionLimit, nowMs)
        val job=DownloadEntity(java.util.UUID.randomUUID().toString(),id,"QUEUED",
            reserveFreeSlot = !subscriptionActive && !acquired,
            reserveSubscriptionSlot = subscriptionActive && !acquired,
            createdAt = nowMs)
        dao.insertDownload(job);job
    }
    suspend fun completed(id: String,path: String) = db.withTransaction {
        val job=dao.download(id) ?: error("Missing download")
        dao.acquire(Acquisition(job.trackId,job.reserveFreeSlot,System.currentTimeMillis(),job.reserveSubscriptionSlot))
        dao.setLocalPath(job.trackId,path)
        dao.updateDownload(id,"COMPLETED",path=path)
    }
    suspend fun failed(id: String,code: String) { dao.updateDownload(id,"FAILED",error=code) }
    /** Re-checks quota while atomically reserving a slot for a retried job. */
    suspend fun requeue(id: String, subscriptionActive: Boolean, subscriptionLimit: Int?, nowMs: Long = System.currentTimeMillis()) = db.withTransaction {
        val job=dao.download(id) ?: error("Missing download")
        check(job.state in setOf("FAILED","INTERRUPTED","CANCELLED")) { "JOB_NOT_RETRYABLE" }
        check(dao.active(job.trackId) == null) { "JOB_ALREADY_ACTIVE" }
        val acquired=dao.acquired(job.trackId)!=null
        requireQuotaInternal(job.trackId, subscriptionActive, subscriptionLimit, nowMs)
        dao.requeueDownload(id,nowMs,!subscriptionActive && !acquired,subscriptionActive && !acquired)
    }
}
