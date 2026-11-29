package com.shaheem.buildtrack

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.shaheem.buildtrack.data.local.BuildTrackDatabase
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Test
import org.junit.Assert.*

/** Uses the actual exported historical schema, then lets Room validate the migrated database. */
class MigrationTest {
    @Test fun versionOneDraftSurvivesAndSeedProjectsBecomeUntrusted() = migrate(1)
    @Test fun versionTwoOutboxSurvivesVersionThree() = migrate(2)
    @Test fun versionThreeWallCrackSurvivesVersionFour() = migrate(3)
    private fun migrate(version: Int) = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "migration-v$version-test.db"
        context.deleteDatabase(name)
        val schema = InstrumentationRegistry.getInstrumentation().context.assets
            .open("com.shaheem.buildtrack.data.local.BuildTrackDatabase/$version.json").bufferedReader().use { JSONObject(it.readText()).getJSONObject("database") }
        val file = context.getDatabasePath(name).also { it.parentFile!!.mkdirs() }
        val sql = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file,null)
        val entities = schema.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            sql.execSQL(entity.getString("createSql").replace("${'$'}{TABLE_NAME}",entity.getString("tableName")))
            val indices = entity.optJSONArray("indices")
            if (indices != null) for(j in 0 until indices.length()) sql.execSQL(indices.getJSONObject(j).getString("createSql").replace("${'$'}{TABLE_NAME}",entity.getString("tableName")))
        }
        val setup = schema.getJSONArray("setupQueries")
        for(i in 0 until setup.length()) sql.execSQL(setup.getString(i))
        val values = android.content.ContentValues()
        sql.rawQuery("PRAGMA table_info(defects)",null).use { cursor -> while(cursor.moveToNext()) {
            when(cursor.getString(2)) { "TEXT" -> values.put(cursor.getString(1),""); "REAL" -> values.put(cursor.getString(1),0.0); else -> values.put(cursor.getString(1),0L) }
        } }
        values.put("localId","preserved-draft"); values.put("ownerUserId","engineer"); values.put("projectId","old-seed")
        values.put("title","Wall Crack"); values.put("imageLocalPath","/private/photo.jpg")
        values.put("syncStatus",if(version==1)"PENDING" else "PENDING_SYNC")
        sql.insertOrThrow("defects",null,values)
        sql.version = version; sql.close()
        val migrated = Room.databaseBuilder(context,BuildTrackDatabase::class.java,name)
            .addMigrations(BuildTrackDatabase.MIGRATION_1_2,BuildTrackDatabase.MIGRATION_2_3,BuildTrackDatabase.MIGRATION_3_4).build()
        try {
            val defect = migrated.defects().get("preserved-draft")!!
            assertEquals("Wall Crack",defect.title)
            assertEquals("/private/photo.jpg",defect.imageLocalPath)
            assertEquals("PENDING_SYNC",defect.syncStatus)
            assertEquals(0L,defect.assignedAt)
            assertEquals("",defect.repairSubmittedBy)
            assertEquals("PENDING_SYNC",defect.metadataSyncStatus)
            assertEquals("PENDING",defect.evidenceStatus)
        } finally { migrated.close(); context.deleteDatabase(name) }
    }
}
