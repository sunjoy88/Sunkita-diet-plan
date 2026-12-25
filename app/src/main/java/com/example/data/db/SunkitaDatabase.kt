package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.DietPlanEntity
import com.example.data.model.DietTemplateEntity
import com.example.data.model.FoodItemEntity
import com.example.data.model.FoodSourceEntity
import com.example.data.model.FoodSourceIds
import com.example.data.model.FoodSourceStatus
import com.example.data.model.LabParameterEntity
import com.example.data.model.MealItemEntity
import com.example.data.model.RecipeEntity
import com.example.data.model.RecipeIngredientEntity
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Database(
    entities = [
        FoodItemEntity::class,
        FoodSourceEntity::class,
        DietPlanEntity::class,
        MealItemEntity::class,
        LabParameterEntity::class,
        DietTemplateEntity::class,
        RecipeEntity::class,
        RecipeIngredientEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class SunkitaDatabase : RoomDatabase() {
    abstract fun sunkitaDao(): SunkitaDao

    companion object {
        @Volatile
        private var INSTANCE: SunkitaDatabase? = null
        private val initMutex = Mutex()

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE food_items ADD COLUMN externalId TEXT NOT NULL DEFAULT ''",
                )
                db.execSQL(
                    "UPDATE food_items SET externalId = 'legacy_' || id WHERE externalId = ''",
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_food_items_source_externalId ON food_items(source, externalId)",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS food_sources (
                        sourceId TEXT NOT NULL PRIMARY KEY,
                        displayName TEXT NOT NULL,
                        version TEXT NOT NULL,
                        itemCount INTEGER NOT NULL,
                        lastSyncedAtMillis INTEGER NOT NULL,
                        lastSyncedLabel TEXT NOT NULL,
                        sha256 TEXT NOT NULL,
                        status TEXT NOT NULL,
                        errorMessage TEXT NOT NULL,
                        attributionUrl TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS recipe_ingredients (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        recipeId INTEGER NOT NULL,
                        foodName TEXT NOT NULL,
                        source TEXT NOT NULL,
                        externalId TEXT NOT NULL DEFAULT '',
                        grams REAL NOT NULL,
                        kcalPer100g REAL NOT NULL,
                        carbsPer100g REAL NOT NULL,
                        proteinPer100g REAL NOT NULL,
                        fatPer100g REAL NOT NULL,
                        fibrePer100g REAL NOT NULL,
                        sodiumMgPer100g REAL NOT NULL,
                        potassiumMgPer100g REAL NOT NULL,
                        FOREIGN KEY(recipeId) REFERENCES recipes(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_recipe_ingredients_recipeId ON recipe_ingredients(recipeId)",
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE diet_plans ADD COLUMN totalDays INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE diet_plans ADD COLUMN activeDay INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE diet_plans ADD COLUMN activeSlot TEXT NOT NULL DEFAULT 'Early'")
                db.execSQL("ALTER TABLE diet_plans ADD COLUMN activeTab TEXT NOT NULL DEFAULT 'DETAILS'")
                db.execSQL("ALTER TABLE diet_plans ADD COLUMN activePatientStep INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE diet_plans ADD COLUMN recommendedOil TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE diet_plans ADD COLUMN recommendedWater TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE diet_plans ADD COLUMN nutritionistAdvice TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE meal_items ADD COLUMN dayNumber INTEGER NOT NULL DEFAULT 1")
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE diet_plans ADD COLUMN showMacrosOnPdf INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE diet_templates ADD COLUMN isDraft INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE diet_templates ADD COLUMN notes TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE diet_templates ADD COLUMN source TEXT NOT NULL DEFAULT 'CUSTOM'")
                db.execSQL("ALTER TABLE diet_templates ADD COLUMN updatedAtMillis INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE recipes ADD COLUMN isDraft INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE recipes ADD COLUMN preparationNotes TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE recipes ADD COLUMN methodSteps TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE recipes ADD COLUMN imagePath TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE recipes ADD COLUMN tagsCsv TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE recipes ADD COLUMN source TEXT NOT NULL DEFAULT 'CUSTOM'")
                db.execSQL("ALTER TABLE recipes ADD COLUMN sourceUrl TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE recipes ADD COLUMN servings INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE recipes ADD COLUMN updatedAtMillis INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE recipe_ingredients ADD COLUMN measureLabel TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): SunkitaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SunkitaDatabase::class.java,
                    "sunkita_clinical.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }

        /**
         * Ensures only the metadata rows for the 4 official food sources exist.
         * Never inserts sample patients, plans, templates, recipes, or fake food rows.
         */
        suspend fun ensureInitialized(db: SunkitaDatabase) {
            initMutex.withLock {
                val dao = db.sunkitaDao()
                val defaults = listOf(
                    FoodSourceEntity(
                        sourceId = FoodSourceIds.IFCT,
                        displayName = "ICMR-NIN IFCT 2017",
                        version = "—",
                        itemCount = 0,
                        lastSyncedAtMillis = 0L,
                        lastSyncedLabel = "Not synced",
                        sha256 = "",
                        status = FoodSourceStatus.NOT_SYNCED,
                        errorMessage = "",
                        attributionUrl = "https://ifct2017.github.io/",
                    ),
                    FoodSourceEntity(
                        sourceId = FoodSourceIds.INDB,
                        displayName = "Anuvaad INDB",
                        version = "—",
                        itemCount = 0,
                        lastSyncedAtMillis = 0L,
                        lastSyncedLabel = "Not synced",
                        sha256 = "",
                        status = FoodSourceStatus.NOT_SYNCED,
                        errorMessage = "",
                        attributionUrl = "https://www.anuvaad.org.in/",
                    ),
                    FoodSourceEntity(
                        sourceId = FoodSourceIds.USDA,
                        displayName = "USDA FoodData Central",
                        version = "Live REST",
                        itemCount = 0,
                        lastSyncedAtMillis = 0L,
                        lastSyncedLabel = "Live API ready",
                        sha256 = "",
                        status = FoodSourceStatus.LIVE_API,
                        errorMessage = "",
                        attributionUrl = "https://fdc.nal.usda.gov/",
                    ),
                    FoodSourceEntity(
                        sourceId = FoodSourceIds.COFID,
                        displayName = "UK CoFID 2021",
                        version = "—",
                        itemCount = 0,
                        lastSyncedAtMillis = 0L,
                        lastSyncedLabel = "Not synced",
                        sha256 = "",
                        status = FoodSourceStatus.NOT_SYNCED,
                        errorMessage = "",
                        attributionUrl = "https://www.gov.uk/government/publications/composition-of-foods-integrated-dataset-cofid",
                    ),
                )
                for (entry in defaults) {
                    val existing = dao.getFoodSource(entry.sourceId)
                    val realCount = dao.getFoodCountBySource(entry.sourceId)
                    if (existing == null) {
                        val initialStatus = if (realCount > 0) FoodSourceStatus.SYNCED else entry.status
                        dao.upsertFoodSource(entry.copy(itemCount = realCount, status = initialStatus))
                    } else if (existing.itemCount != realCount) {
                        val adjustedStatus = when {
                            realCount > 0 && existing.status == FoodSourceStatus.NOT_SYNCED -> FoodSourceStatus.SYNCED
                            realCount == 0 && existing.sourceId == FoodSourceIds.USDA && existing.status == FoodSourceStatus.SYNCED -> FoodSourceStatus.LIVE_API
                            else -> existing.status
                        }
                        dao.upsertFoodSource(existing.copy(itemCount = realCount, status = adjustedStatus))
                    }
                }
            }
        }
    }
}
