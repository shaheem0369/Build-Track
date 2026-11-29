package com.shaheem.buildtrack.data.local

import androidx.room.*
import com.shaheem.buildtrack.domain.*
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "defects",
    indices = [
        Index("ownerUserId"),
        Index("projectId"),
        Index("syncStatus"),
        Index(value = ["remoteId"], unique = true)
    ]
)
data class DefectEntity(
    @PrimaryKey val localId: String,
    val remoteId: String? = null,
    val ownerUserId: String,
    val ownerName: String = "",
    val projectId: String,
    val projectName: String = "",
    val title: String,
    val description: String,
    val category: String = DefectCategory.STRUCTURAL.name,
    val priority: String = DefectPriority.MEDIUM.name,
    val building: String = "",
    val floor: String = "",
    val room: String = "",
    val latitude: Double,
    val longitude: Double,
    val imageLocalPath: String = "",
    val imageRemoteUrl: String = "",
    val repairLocalPath: String = "",
    val repairRemoteUrl: String = "",
    val status: String = DefectStatus.PENDING.name,
    val assignedTo: String = "",
    val assignedToName: String = "",
    val deadline: Long = 0,
    val managerNote: String = "",
    val createdAt: Long,
    val updatedAt: Long,
    val syncStatus: String = SyncStatus.PENDING.name,
    val isDeleted: Boolean = false,
    val revision: Long = 1,
    val syncError: String = "",
    @ColumnInfo(defaultValue = "'OWNER'") val pendingAction: String = "OWNER",
    @ColumnInfo(defaultValue = "''") val actionUserId: String = "",
    @ColumnInfo(defaultValue = "''") val actionNote: String = "",
    @ColumnInfo(defaultValue = "''") val lastMutation: String = "",
    @ColumnInfo(defaultValue = "''") val operationId: String = "",
    @ColumnInfo(defaultValue = "0") val assignedAt: Long = 0,
    @ColumnInfo(defaultValue = "''") val repairDescription: String = "",
    @ColumnInfo(defaultValue = "0") val repairSubmittedAt: Long = 0,
    @ColumnInfo(defaultValue = "''") val repairSubmittedBy: String = "",
    @ColumnInfo(defaultValue = "''") val verifiedBy: String = "",
    @ColumnInfo(defaultValue = "0") val verifiedAt: Long = 0,
    @ColumnInfo(defaultValue = "''") val lastInspectionNote: String = "",
    @ColumnInfo(defaultValue = "'PENDING_SYNC'") val metadataSyncStatus: String = "PENDING_SYNC",
    @ColumnInfo(defaultValue = "'PENDING'") val evidenceStatus: String = "PENDING"
)

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val projectId: String,
    val projectName: String,
    val projectDescription: String,
    val siteAddress: String,
    val latitude: Double,
    val longitude: Double,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0") val authorized: Boolean = false,
    @ColumnInfo(defaultValue = "''") val buildings: String = "",
    @ColumnInfo(defaultValue = "'ACTIVE'") val projectStatus: String = "ACTIVE",
    @ColumnInfo(defaultValue = "0") val startDate: Long = 0,
    @ColumnInfo(defaultValue = "0") val expectedCompletionDate: Long = 0,
    @ColumnInfo(defaultValue = "''") val createdBy: String = ""
)

@Entity(tableName = "project_members", primaryKeys = ["projectId", "userId"])
data class ProjectMemberEntity(val projectId: String, val userId: String, val fullName: String, val role: String,
    @ColumnInfo(defaultValue = "0") val assignedAt: Long = 0,
    @ColumnInfo(defaultValue = "1") val active: Boolean = true)

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey val userId: String,
    val fullName: String,
    val email: String,
    val role: String = UserRole.SITE_ENGINEER.name,
    val cachedAt: Long
)

@Entity(
    tableName = "defect_photos",
    indices = [Index("defectLocalId")]
)
data class DefectPhotoEntity(
    @PrimaryKey val photoId: String,
    val defectLocalId: String,
    val localPath: String,
    val remoteStoragePath: String = "",
    val photoType: String = PhotoType.BEFORE.name,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "defect_history",
    indices = [Index("defectId")]
)
data class DefectStatusHistoryEntity(
    @PrimaryKey val historyId: String,
    val defectId: String,
    val previousStatus: String,
    val newStatus: String,
    val updatedBy: String,
    val updatedByName: String = "",
    val updatedAt: Long,
    val comment: String
)

@Entity(tableName = "weather")
data class WeatherCacheEntity(
    @PrimaryKey val locationKey: String,
    val temperature: Double,
    val humidity: Double,
    val precipitation: Double,
    val weatherCode: Int,
    val fetchedAt: Long
)

@Dao
interface DefectDao {
    @Query("SELECT * FROM defects WHERE isDeleted = 0 ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DefectEntity>>

    @Query("SELECT * FROM defects WHERE projectId = :projectId AND isDeleted = 0 ORDER BY createdAt DESC")
    fun observeByProject(projectId: String): Flow<List<DefectEntity>>

    @Query("SELECT * FROM defects WHERE localId = :id")
    suspend fun get(id: String): DefectEntity?

    @Query("SELECT * FROM defects WHERE (actionUserId = :uid OR (actionUserId = '' AND ownerUserId = :uid)) AND syncStatus != 'SYNCED'")
    suspend fun pending(uid: String): List<DefectEntity>

    @Query("SELECT * FROM defects WHERE syncStatus != 'SYNCED'")
    fun outbox(): Flow<List<DefectEntity>>

    @Query("SELECT defects.* FROM defects INNER JOIN projects ON defects.projectId = projects.projectId WHERE projects.authorized = 1 AND defects.isDeleted = 0 ORDER BY defects.createdAt DESC")
    fun observeAuthorized(): Flow<List<DefectEntity>>

    @Upsert
    suspend fun put(defect: DefectEntity)

    @Upsert
    suspend fun putAll(defects: List<DefectEntity>)

    @Query("UPDATE defects SET syncStatus = :state, syncError = :error WHERE localId = :id AND revision = :revision")
    suspend fun state(id: String, revision: Long, state: String, error: String = "")

    @Query("UPDATE defects SET metadataSyncStatus = :metadata, evidenceStatus = :evidence WHERE localId = :id AND revision = :revision")
    suspend fun evidenceState(id: String, revision: Long, metadata: String, evidence: String)

    @Query("UPDATE defects SET remoteId = :id, imageRemoteUrl = :path, repairRemoteUrl = :repairPath, syncStatus = 'SYNCED', metadataSyncStatus = 'SYNCED', evidenceStatus = :evidence, syncError = '' WHERE localId = :id AND revision = :revision")
    suspend fun acknowledge(id: String, revision: Long, path: String, repairPath: String = "", evidence: String = "UPLOADED")

    @Query("DELETE FROM defects WHERE localId = :id AND revision = :revision")
    suspend fun remove(id: String, revision: Long)

    @Query("DELETE FROM defects WHERE syncStatus = 'SYNCED' AND metadataSyncStatus = 'SYNCED' AND evidenceStatus IN ('UPLOADED','REMOTE') AND imageRemoteUrl != '' AND isDeleted = 0 AND localId NOT IN (:ids)")
    suspend fun pruneSynced(ids: List<String>)

    @Query("DELETE FROM defects WHERE projectId = :projectId AND syncStatus = 'SYNCED' AND metadataSyncStatus = 'SYNCED' AND evidenceStatus IN ('UPLOADED','REMOTE') AND imageRemoteUrl != '' AND localId NOT IN (:ids)")
    suspend fun pruneProject(projectId: String, ids: List<String>)

    @Query("SELECT * FROM defect_history WHERE defectId = :id ORDER BY updatedAt ASC")
    fun history(id: String): Flow<List<DefectStatusHistoryEntity>>

    @Upsert
    suspend fun putHistory(entries: List<DefectStatusHistoryEntity>)

    @Query("SELECT * FROM defect_photos WHERE defectLocalId = :defectId ORDER BY createdAt ASC")
    fun photos(defectId: String): Flow<List<DefectPhotoEntity>>

    @Upsert
    suspend fun putPhotos(photos: List<DefectPhotoEntity>)

    @Query("SELECT * FROM defect_photos WHERE photoId = :id")
    suspend fun getPhoto(id: String): DefectPhotoEntity?
}

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects WHERE authorized = 1 ORDER BY projectName ASC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE projectId = :id")
    suspend fun get(id: String): ProjectEntity?

    @Upsert
    suspend fun putProjects(projects: List<ProjectEntity>)

    @Query("UPDATE projects SET authorized = 0 WHERE projectId NOT IN (:ids)")
    suspend fun revokeAbsent(ids: List<String>)

    @Query("SELECT * FROM project_members WHERE projectId = :projectId ORDER BY fullName")
    fun members(projectId: String): Flow<List<ProjectMemberEntity>>

    @Query("SELECT * FROM project_members WHERE projectId = :projectId AND userId = :uid")
    suspend fun member(projectId: String, uid: String): ProjectMemberEntity?

    @Query("DELETE FROM project_members WHERE projectId = :id")
    suspend fun clearMembers(id: String)

    @Upsert suspend fun putMembers(members: List<ProjectMemberEntity>)
}

@Dao
interface CacheDao {
    @Query("SELECT * FROM users WHERE userId = :uid")
    fun profile(uid: String): Flow<UserEntity?>

    @Upsert
    suspend fun putUser(user: UserEntity)

    @Query("SELECT * FROM weather WHERE locationKey = :key")
    suspend fun weather(key: String): WeatherCacheEntity?

    @Upsert
    suspend fun putWeather(weather: WeatherCacheEntity)
}

@Database(
    entities = [
        DefectEntity::class,
        ProjectEntity::class,
        UserEntity::class,
        DefectPhotoEntity::class,
        DefectStatusHistoryEntity::class,
        WeatherCacheEntity::class,
        ProjectMemberEntity::class
    ],
    version = 4,
    exportSchema = true
)
abstract class BuildTrackDatabase : RoomDatabase() {
    abstract fun defects(): DefectDao
    abstract fun projects(): ProjectDao
    abstract fun cache(): CacheDao

    companion object {
        val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE defects ADD COLUMN metadataSyncStatus TEXT NOT NULL DEFAULT 'PENDING_SYNC'")
                db.execSQL("ALTER TABLE defects ADD COLUMN evidenceStatus TEXT NOT NULL DEFAULT 'PENDING'")
                db.execSQL("UPDATE defects SET metadataSyncStatus = 'SYNCED', evidenceStatus = 'LEGACY' WHERE syncStatus = 'SYNCED'")
            }
        }
        val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                listOf("assignedAt", "repairSubmittedAt", "verifiedAt").forEach { db.execSQL("ALTER TABLE defects ADD COLUMN $it INTEGER NOT NULL DEFAULT 0") }
                listOf("repairDescription", "repairSubmittedBy", "verifiedBy", "lastInspectionNote").forEach { db.execSQL("ALTER TABLE defects ADD COLUMN $it TEXT NOT NULL DEFAULT ''") }
                listOf("startDate", "expectedCompletionDate").forEach { db.execSQL("ALTER TABLE projects ADD COLUMN $it INTEGER NOT NULL DEFAULT 0") }
                db.execSQL("ALTER TABLE projects ADD COLUMN createdBy TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE project_members ADD COLUMN assignedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE project_members ADD COLUMN active INTEGER NOT NULL DEFAULT 1")
            }
        }
        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                // Keep existing defects/photos. Old seeded projects are untrusted until a server membership is observed.
                db.execSQL("ALTER TABLE projects ADD COLUMN authorized INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE projects ADD COLUMN buildings TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE projects ADD COLUMN projectStatus TEXT NOT NULL DEFAULT 'ACTIVE'")
                db.execSQL("ALTER TABLE defects ADD COLUMN pendingAction TEXT NOT NULL DEFAULT 'OWNER'")
                db.execSQL("ALTER TABLE defects ADD COLUMN actionUserId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE defects ADD COLUMN actionNote TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE defects ADD COLUMN lastMutation TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE defects ADD COLUMN operationId TEXT NOT NULL DEFAULT ''")
                db.execSQL("CREATE TABLE IF NOT EXISTS project_members (projectId TEXT NOT NULL, userId TEXT NOT NULL, fullName TEXT NOT NULL, role TEXT NOT NULL, PRIMARY KEY(projectId, userId))")
                db.execSQL("UPDATE defects SET syncStatus = 'PENDING_SYNC' WHERE syncStatus = 'PENDING'")
                db.execSQL("UPDATE defects SET syncStatus = 'SYNC_FAILED' WHERE syncStatus = 'FAILED'")
            }
        }
    }
}
