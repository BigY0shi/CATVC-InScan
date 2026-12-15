package com.example.data

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// v3 adds this phone's copy of shop-system items, the queue of changes waiting to send, and
// the record of which old items have been queued for upload.
// The v2 tables are left exactly as they were, so nothing already on the phone is lost.
val AppDatabase.Companion.MIGRATION_2_3: Migration get() = Migration23

private object Migration23 : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_2_3_SQL.forEach { db.execSQL(it) }
    }
}

// v4 adds when each unit first went In stock, as the shop system reports it.
val AppDatabase.Companion.MIGRATION_3_4: Migration get() = Migration34

private object Migration34 : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `shop_units` ADD COLUMN `inStockSince` TEXT")
    }
}

private object AndroidDatabase {
    @Volatile var instance: AppDatabase? = null
}

// Tests only: close and forget the open database so the next test starts from a clean one.
fun AppDatabase.Companion.resetForTests() = synchronized(AndroidDatabase) {
    AndroidDatabase.instance?.close()
    AndroidDatabase.instance = null
}

fun AppDatabase.Companion.getDatabase(context: Context): AppDatabase =
    AndroidDatabase.instance ?: synchronized(AndroidDatabase) {
        AndroidDatabase.instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "dealer_scan_database")
            // No destructive fallback: a schema change without a migration must fail loudly,
            // never wipe the shop's records. Add a Migration for every version bump.
            .addMigrations(MIGRATION_2_3, MIGRATION_3_4)
            .build()
            .also { AndroidDatabase.instance = it }
    }
