package com.webapp.riddhiramansarkar.com.model

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "saved_sites")
data class SavedSiteEntity(
    @PrimaryKey val id: String,
    val name: String,
    val url: String,
    val position: Int,
    val badgeText: String,
    val colorHex: Long,
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB)
    val iconPng: ByteArray? = null,
    val adBlockEnabled: Boolean = true,
    val javaScriptEnabled: Boolean = true,
    val keepRunningInBackground: Boolean = false,
    val keepRunningMode: String = SiteKeepRunningMode.DEFAULT.storageValue,
    val deviceMaskProfile: String = DeviceMaskProfile.DEFAULT.storageValue,
    val deviceCpuArch: String = DeviceCpuArch.DEFAULT.storageValue,
    val lockSite: Boolean = false,
    val hideSite: Boolean = false
) {
    val resolvedKeepRunningMode: SiteKeepRunningMode
        get() = SiteKeepRunningMode.fromStorage(keepRunningMode, keepRunningInBackground)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SavedSiteEntity) return false
        return id == other.id &&
            name == other.name &&
            url == other.url &&
            position == other.position &&
            badgeText == other.badgeText &&
            colorHex == other.colorHex &&
            iconPng.contentEquals(other.iconPng) &&
            adBlockEnabled == other.adBlockEnabled &&
            javaScriptEnabled == other.javaScriptEnabled &&
            keepRunningInBackground == other.keepRunningInBackground &&
            keepRunningMode == other.keepRunningMode &&
            deviceMaskProfile == other.deviceMaskProfile &&
            deviceCpuArch == other.deviceCpuArch &&
            lockSite == other.lockSite &&
            hideSite == other.hideSite
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + name.hashCode()
        result = 31 * result + url.hashCode()
        result = 31 * result + position
        result = 31 * result + badgeText.hashCode()
        result = 31 * result + colorHex.hashCode()
        result = 31 * result + (iconPng?.contentHashCode() ?: 0)
        result = 31 * result + adBlockEnabled.hashCode()
        result = 31 * result + javaScriptEnabled.hashCode()
        result = 31 * result + keepRunningInBackground.hashCode()
        result = 31 * result + keepRunningMode.hashCode()
        result = 31 * result + deviceMaskProfile.hashCode()
        result = 31 * result + deviceCpuArch.hashCode()
        result = 31 * result + lockSite.hashCode()
        result = 31 * result + hideSite.hashCode()
        return result
    }
}

@Dao
interface SavedSiteDao {
    @Query("SELECT * FROM saved_sites ORDER BY position ASC")
    fun observeAll(): Flow<List<SavedSiteEntity>>

    @Query("SELECT * FROM saved_sites ORDER BY position ASC")
    suspend fun getAll(): List<SavedSiteEntity>

    @Query("SELECT * FROM saved_sites WHERE iconPng IS NULL ORDER BY position ASC")
    suspend fun getSitesMissingIcons(): List<SavedSiteEntity>

    @Query("SELECT COUNT(*) FROM saved_sites")
    suspend fun count(): Int

    @Query("SELECT position FROM saved_sites")
    suspend fun getAllPositions(): List<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(site: SavedSiteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(sites: List<SavedSiteEntity>)

    @Query("UPDATE saved_sites SET position = :position WHERE id = :id")
    suspend fun updatePosition(id: String, position: Int)

    @Query("UPDATE saved_sites SET iconPng = :iconPng WHERE id = :id AND iconPng IS NULL")
    suspend fun updateIconIfMissing(id: String, iconPng: ByteArray): Int

    @Query(
        "UPDATE saved_sites SET name = :name, url = :url, badgeText = :badgeText, " +
            "colorHex = :colorHex, iconPng = :iconPng WHERE id = :id"
    )
    suspend fun updateDetails(
        id: String,
        name: String,
        url: String,
        badgeText: String,
        colorHex: Long,
        iconPng: ByteArray?
    )

    @Query(
        "UPDATE saved_sites SET adBlockEnabled = :adBlockEnabled, " +
            "javaScriptEnabled = :javaScriptEnabled, " +
            "keepRunningInBackground = :keepRunningInBackground, " +
            "keepRunningMode = :keepRunningMode, " +
            "deviceMaskProfile = :deviceMaskProfile, " +
            "deviceCpuArch = :deviceCpuArch, " +
            "lockSite = :lockSite, " +
            "hideSite = :hideSite WHERE id = :id"
    )
    suspend fun updateSettings(
        id: String,
        adBlockEnabled: Boolean,
        javaScriptEnabled: Boolean,
        keepRunningInBackground: Boolean,
        keepRunningMode: String,
        deviceMaskProfile: String,
        deviceCpuArch: String,
        lockSite: Boolean,
        hideSite: Boolean
    )

    @Query("DELETE FROM saved_sites WHERE id = :id")
    suspend fun deleteById(id: String)

    @Transaction
    suspend fun moveToSlot(
        movingId: String,
        fromSlot: Int,
        toSlot: Int,
        occupantId: String?
    ) {
        if (occupantId != null && occupantId != movingId) {
            updatePosition(occupantId, fromSlot)
        }
        updatePosition(movingId, toSlot)
    }
}

@Database(entities = [SavedSiteEntity::class], version = 7, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun savedSiteDao(): SavedSiteDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE saved_sites ADD COLUMN adBlockEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE saved_sites ADD COLUMN javaScriptEnabled INTEGER NOT NULL DEFAULT 1")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE saved_sites ADD COLUMN keepRunningInBackground INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE saved_sites ADD COLUMN deviceMaskProfile TEXT NOT NULL DEFAULT 'android_phone'"
                )
                db.execSQL(
                    "ALTER TABLE saved_sites ADD COLUMN deviceCpuArch TEXT NOT NULL DEFAULT 'arm64'"
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "UPDATE saved_sites SET deviceMaskProfile = 'android_phone', deviceCpuArch = 'arm64' " +
                        "WHERE deviceMaskProfile = 'linux_mobile' AND deviceCpuArch = 'armv7'"
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE saved_sites ADD COLUMN keepRunningMode TEXT NOT NULL DEFAULT 'keep_state_on_home'"
                )
                db.execSQL(
                    "UPDATE saved_sites SET keepRunningMode = 'keep_running_exit_lock' WHERE keepRunningInBackground = 1"
                )
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE saved_sites ADD COLUMN lockSite INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE saved_sites ADD COLUMN hideSite INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "webapps.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7
                    )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
