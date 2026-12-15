package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        HighScoreRecord::class,
        CareerProfile::class,
        SavedRunCheckpoint::class,
        DailyContractRecord::class,
        DailyOperationRecord::class,
        MonetizationCacheEntity::class,
    ],
    version = 10,
    exportSchema = true,
)
abstract class AtomStrikeDatabase : RoomDatabase() {
    abstract fun highScoreDao(): HighScoreDao

    abstract fun careerProfileDao(): CareerProfileDao

    abstract fun runCheckpointDao(): RunCheckpointDao

    abstract fun dailyOpsDao(): DailyOpsDao

    abstract fun monetizationCacheDao(): MonetizationCacheDao

    companion object {
        const val DATABASE_NAME = "atom_strike_local.db"

        val MIGRATION_1_2: Migration =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "ALTER TABLE career_profile ADD COLUMN selectedMapName TEXT NOT NULL DEFAULT 'NEO_TOKYO'",
                    )
                    db.execSQL(
                        "ALTER TABLE high_scores ADD COLUMN mapName TEXT NOT NULL DEFAULT ''",
                    )
                }
            }

        val MIGRATION_2_3: Migration =
            object : Migration(2, 3) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "ALTER TABLE career_profile ADD COLUMN reducedMotionEnabled INTEGER NOT NULL DEFAULT 0",
                    )
                }
            }

        val MIGRATION_3_4: Migration =
            object : Migration(3, 4) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "ALTER TABLE career_profile ADD COLUMN dailyBountyEpochDay INTEGER NOT NULL DEFAULT 0",
                    )
                    db.execSQL(
                        "ALTER TABLE career_profile ADD COLUMN dailyBountyProgress INTEGER NOT NULL DEFAULT 0",
                    )
                    db.execSQL(
                        "ALTER TABLE career_profile ADD COLUMN dailyBountyClaimed INTEGER NOT NULL DEFAULT 0",
                    )
                    db.execSQL(
                        "ALTER TABLE career_profile ADD COLUMN loginStreakDays INTEGER NOT NULL DEFAULT 0",
                    )
                }
            }

        val MIGRATION_4_5: Migration =
            object : Migration(4, 5) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "ALTER TABLE career_profile ADD COLUMN sfxVolume REAL NOT NULL DEFAULT 1.0",
                    )
                    db.execSQL(
                        "ALTER TABLE career_profile ADD COLUMN reducedFlashAndShake INTEGER NOT NULL DEFAULT 0",
                    )
                }
            }

        val MIGRATION_5_6: Migration =
            object : Migration(5, 6) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `saved_run_checkpoint` (
                            `id` INTEGER NOT NULL,
                            `mapName` TEXT NOT NULL,
                            `skinName` TEXT NOT NULL,
                            `difficultyName` TEXT NOT NULL,
                            `warheadModeName` TEXT NOT NULL,
                            `wave` INTEGER NOT NULL,
                            `score` INTEGER NOT NULL,
                            `kills` INTEGER NOT NULL,
                            `bossesDefeated` INTEGER NOT NULL,
                            `hull` REAL NOT NULL,
                            `maxHull` REAL NOT NULL,
                            `shield` REAL NOT NULL,
                            `maxShield` REAL NOT NULL,
                            `empCharge` REAL NOT NULL,
                            `laserCharge` REAL NOT NULL,
                            `nukeCharge` REAL NOT NULL,
                            `upgradeStacksEncoded` TEXT NOT NULL,
                            `activePhaseName` TEXT NOT NULL,
                            `pendingUpgradeChoicesEncoded` TEXT NOT NULL,
                            `savedAtMs` INTEGER NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent(),
                    )
                }
            }

        val MIGRATION_6_7: Migration =
            object : Migration(6, 7) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `monetization_cache` (
                            `id` INTEGER NOT NULL,
                            `uid` TEXT NOT NULL DEFAULT '',
                            `pilotDisplayName` TEXT NOT NULL DEFAULT '',
                            `isSignedIn` INTEGER NOT NULL DEFAULT 0,
                            `atomCores` INTEGER NOT NULL DEFAULT 0,
                            `removeAdsOwned` INTEGER NOT NULL DEFAULT 0,
                            `ownedSkinsCsv` TEXT NOT NULL DEFAULT '',
                            `bonusDraftRerolls` INTEGER NOT NULL DEFAULT 0,
                            `lastSyncedEpochMs` INTEGER NOT NULL DEFAULT 0,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent(),
                    )
                }
            }

        val MIGRATION_7_8: Migration =
            object : Migration(7, 8) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "ALTER TABLE career_profile ADD COLUMN tutorialCompleted INTEGER NOT NULL DEFAULT 0",
                    )
                }
            }

        val MIGRATION_8_9: Migration =
            object : Migration(8, 9) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE career_profile ADD COLUMN alloyBalance INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE career_profile ADD COLUMN selectedShipName TEXT NOT NULL DEFAULT 'VANGUARD_SILO'")
                    db.execSQL("ALTER TABLE career_profile ADD COLUMN unlockedShipNames TEXT NOT NULL DEFAULT 'VANGUARD_SILO'")
                    db.execSQL("ALTER TABLE career_profile ADD COLUMN hullUpgradeRank INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE career_profile ADD COLUMN shieldUpgradeRank INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE career_profile ADD COLUMN fireRateUpgradeRank INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE career_profile ADD COLUMN turretUpgradeRank INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE career_profile ADD COLUMN warheadUpgradeRank INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE career_profile ADD COLUMN reactorUpgradeRank INTEGER NOT NULL DEFAULT 0")
                }
            }

        val MIGRATION_9_10: Migration =
            object : Migration(9, 10) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE career_profile ADD COLUMN commandCredits INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE career_profile ADD COLUMN currentStreak INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE career_profile ADD COLUMN bestStreak INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE career_profile ADD COLUMN lastStreakEpochDay INTEGER NOT NULL DEFAULT -1")
                    db.execSQL("ALTER TABLE career_profile ADD COLUMN lastStreakRewardClaimedEpochDay INTEGER NOT NULL DEFAULT -1")
                    db.execSQL("ALTER TABLE career_profile ADD COLUMN completedContractsTotal INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE career_profile ADD COLUMN completedDailyOpsTotal INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE career_profile ADD COLUMN unlockedBadges TEXT NOT NULL DEFAULT ''")
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `daily_contracts` (
                            `id` TEXT NOT NULL,
                            `epochDay` INTEGER NOT NULL,
                            `slotIndex` INTEGER NOT NULL,
                            `templateId` TEXT NOT NULL,
                            `title` TEXT NOT NULL,
                            `metricType` TEXT NOT NULL,
                            `targetMapName` TEXT,
                            `targetValue` INTEGER NOT NULL,
                            `progress` INTEGER NOT NULL,
                            `rewardCredits` INTEGER NOT NULL,
                            `isClaimed` INTEGER NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS `daily_operations` (
                            `epochDay` INTEGER NOT NULL,
                            `codeName` TEXT NOT NULL,
                            `seed` INTEGER NOT NULL,
                            `seedDisplayCode` TEXT NOT NULL,
                            `mapName` TEXT NOT NULL,
                            `difficultyName` TEXT NOT NULL,
                            `modifierId` TEXT NOT NULL,
                            `modifierLabel` TEXT NOT NULL,
                            `scoreBonusPercent` INTEGER NOT NULL,
                            `rewardCredits` INTEGER NOT NULL,
                            `bestScore` INTEGER NOT NULL,
                            `bestWave` INTEGER NOT NULL,
                            `attempts` INTEGER NOT NULL,
                            `isCompleted` INTEGER NOT NULL,
                            `completionRewardClaimed` INTEGER NOT NULL,
                            PRIMARY KEY(`epochDay`)
                        )
                        """.trimIndent(),
                    )
                }
            }

        /**
         * Explicit Room schema migration registry. Every future schema version bump must
         * append a verified [Migration] here instead of dropping tables.
         */
        val MIGRATIONS: Array<Migration> =
            arrayOf(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9,
                MIGRATION_9_10,
            )

        @Volatile
        private var instance: AtomStrikeDatabase? = null

        fun getInstance(context: Context): AtomStrikeDatabase =
            instance ?: synchronized(this) {
                instance ?: Room
                    .databaseBuilder(
                        context.applicationContext,
                        AtomStrikeDatabase::class.java,
                        DATABASE_NAME,
                    ).addMigrations(*MIGRATIONS)
                    .build()
                    .also { instance = it }
            }
    }
}
