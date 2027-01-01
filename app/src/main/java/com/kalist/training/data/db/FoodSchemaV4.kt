package com.kalist.training.data.db

/** SQL of the tables added in schema v4, copied from app/schemas/.../4.json. */
internal val FOOD_V4_SQL = listOf(
    "CREATE TABLE IF NOT EXISTS `food` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `brand` TEXT, `barcode` TEXT, `kcal` REAL NOT NULL, `protein` REAL NOT NULL, `carbs` REAL NOT NULL, `fat` REAL NOT NULL, `fiber` REAL, `sugars` REAL, `salt` REAL, `servingGrams` REAL, `servingLabel` TEXT, `source` TEXT NOT NULL, `favorite` INTEGER NOT NULL, `archived` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
    "CREATE UNIQUE INDEX IF NOT EXISTS `index_food_barcode` ON `food` (`barcode`)",
    "CREATE INDEX IF NOT EXISTS `index_food_name` ON `food` (`name`)",
    "CREATE TABLE IF NOT EXISTS `food_entry` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `date` INTEGER NOT NULL, `meal` TEXT NOT NULL, `foodId` INTEGER, `nameSnapshot` TEXT NOT NULL, `brandSnapshot` TEXT, `grams` REAL NOT NULL, `kcal` REAL NOT NULL, `protein` REAL NOT NULL, `carbs` REAL NOT NULL, `fat` REAL NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`foodId`) REFERENCES `food`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
    "CREATE INDEX IF NOT EXISTS `index_food_entry_date` ON `food_entry` (`date`)",
    "CREATE INDEX IF NOT EXISTS `index_food_entry_foodId` ON `food_entry` (`foodId`)",
)
