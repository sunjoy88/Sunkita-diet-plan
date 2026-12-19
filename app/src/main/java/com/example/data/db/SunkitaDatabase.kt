package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.DietPlanEntity
import com.example.data.model.DietTemplateEntity
import com.example.data.model.FoodItemEntity
import com.example.data.model.LabParameterEntity
import com.example.data.model.MealItemEntity
import com.example.data.model.RecipeEntity
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Database(
    entities = [
        FoodItemEntity::class,
        DietPlanEntity::class,
        MealItemEntity::class,
        LabParameterEntity::class,
        DietTemplateEntity::class,
        RecipeEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class SunkitaDatabase : RoomDatabase() {
    abstract fun sunkitaDao(): SunkitaDao

    companion object {
        @Volatile
        private var INSTANCE: SunkitaDatabase? = null
        private val seedMutex = Mutex()

        fun getInstance(context: Context): SunkitaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SunkitaDatabase::class.java,
                    "sunkita_clinical.db",
                ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }

        suspend fun ensureSeeded(db: SunkitaDatabase) {
            seedMutex.withLock {
                val dao = db.sunkitaDao()
                if (dao.getFoodCount() == 0) {
                    dao.insertFoods(SeedData.foods)
                    dao.insertTemplates(SeedData.templates)
                    dao.insertRecipes(SeedData.recipes)
                }
                if (dao.getPlanCount() == 0) {
                    SeedData.populateInitialPlans(dao)
                }
            }
        }
    }
}
