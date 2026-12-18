package com.example.data

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor

// This phone's database. The same schema on Android and iOS. Android opens it (and migrates
// older phones) in AppDatabase.android.kt; iOS opens a fresh one in AppDatabase.ios.kt.
@Database(
    entities = [
        BarcodeMapping::class, InventoryListing::class, CustomDocument::class, DocumentZone::class,
        ShopUnitEntity::class, OutboxEntry::class, LegacyUpload::class
    ],
    version = 4,
    exportSchema = true
)
@ConstructedBy(AppDatabaseConstructor::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun barcodeDao(): BarcodeDao
    abstract fun shopDao(): ShopDao

    companion object
}

// Room generates the actual objects.
@Suppress("KotlinNoActualForExpect")
expect object AppDatabaseConstructor : RoomDatabaseConstructor<AppDatabase> {
    override fun initialize(): AppDatabase
}

// Copied from the schema Room generated for version 3 (app/schemas/.../3.json), so the migrated
// database matches a fresh install exactly. AppDatabaseMigrationTest checks this.
internal val MIGRATION_2_3_SQL = listOf(
    "CREATE TABLE IF NOT EXISTS `shop_units` (`localId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `id` TEXT NOT NULL, `vin` TEXT, `vinCheck` TEXT NOT NULL, `year` INTEGER, `make` TEXT NOT NULL, `model` TEXT NOT NULL, `subModel` TEXT NOT NULL, `color` TEXT NOT NULL, `unitType` TEXT NOT NULL, `priceCents` INTEGER NOT NULL, `status` TEXT NOT NULL, `notes` TEXT NOT NULL, `version` INTEGER NOT NULL, `updatedAt` TEXT NOT NULL, `updatedBy` TEXT NOT NULL)",
    "CREATE UNIQUE INDEX IF NOT EXISTS `index_shop_units_id` ON `shop_units` (`id`)",
    "CREATE INDEX IF NOT EXISTS `index_shop_units_vin` ON `shop_units` (`vin`)",
    "CREATE TABLE IF NOT EXISTS `outbox` (`seq` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `itemId` TEXT NOT NULL, `kind` TEXT NOT NULL, `payloadJson` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `attempts` INTEGER NOT NULL, `state` TEXT NOT NULL, `problemCode` TEXT, `problemMessage` TEXT, `problemDetails` TEXT)",
    "CREATE INDEX IF NOT EXISTS `index_outbox_itemId` ON `outbox` (`itemId`)",
    "CREATE TABLE IF NOT EXISTS `legacy_uploads` (`legacyId` INTEGER NOT NULL, `itemId` TEXT NOT NULL, `queuedAt` INTEGER NOT NULL, PRIMARY KEY(`legacyId`))"
)
