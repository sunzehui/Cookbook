// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

@Database(
        entities = {RecipeEntity.class, GroceryItemEntity.class, MealPlanEntity.class, PantryItemEntity.class,
                RecipeLabelEntity.class, RecipeLabelCrossRef.class},
        version = 10,
        exportSchema = true
)
public abstract class AppDatabase extends RoomDatabase {

    public abstract RecipeDao recipeDao();
    public abstract GroceryDao groceryDao();
    public abstract MealPlanDao mealPlanDao();
    public abstract PantryDao pantryDao();
    public abstract RecipeLabelDao recipeLabelDao();

    void setGroceryPurchased(GroceryItemEntity item, boolean purchased) {
        runInTransaction(() -> {
            if (groceryDao().updatePurchasedStatus(item.getId(), purchased) == 0 || !purchased) return;
            String name = item.getName() == null ? "" : item.getName().trim();
            if (name.isEmpty()) return;
            PantryDao pantry = pantryDao();
            PantryItemEntity existing = GroceryGroupingHelper.findPantryItem(
                    pantry.getAllPantryItemsList(), name);
            if (existing == null) {
                pantry.insertPantryItem(new PantryItemEntity(name, GroceryGroupingHelper.PANTRY_IN_STOCK));
            } else if (!existing.isAvailable()) {
                existing.setAvailable(true);
                pantry.updatePantryItem(existing);
            }
        });
    }

    public static final Migration MIGRATION_5_6 = new Migration(5, 6) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE recipes ADD COLUMN servings INTEGER NOT NULL DEFAULT 2");
        }
    };

    public static final Migration MIGRATION_6_7 = new Migration(6, 7) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE IF NOT EXISTS `recipe_labels` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT COLLATE NOCASE)");
            database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_recipe_labels_name` ON `recipe_labels` (`name`)");
            database.execSQL("CREATE TABLE IF NOT EXISTS `recipe_label_cross_ref` (`recipeId` INTEGER NOT NULL, `labelId` INTEGER NOT NULL, PRIMARY KEY(`recipeId`, `labelId`), FOREIGN KEY(`recipeId`) REFERENCES `recipes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`labelId`) REFERENCES `recipe_labels`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_recipe_label_cross_ref_labelId` ON `recipe_label_cross_ref` (`labelId`)");
        }
    };

    public static final Migration MIGRATION_7_8 = new Migration(7, 8) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE pantry_items ADD COLUMN expiryDateMillis INTEGER");
        }
    };

    public static final Migration MIGRATION_8_9 = new Migration(8, 9) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_recipes_category` ON `recipes` (`category`)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_recipes_isFavorite` ON `recipes` (`isFavorite`)");
        }
    };

    public static final Migration MIGRATION_9_10 = new Migration(9, 10) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE pantry_items ADD COLUMN imageUri TEXT");
        }
    };

    private static volatile AppDatabase INSTANCE;

    public static AppDatabase getInstance(Context context) {
        if (INSTANCE == null) {
            synchronized (AppDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    AppDatabase.class,
                                    "annapurna_database"
                            )
                            .addMigrations(MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9,
                                    MIGRATION_9_10)
                            // Allow destructive upgrade only from legacy dev schemas 1..4; future versions must supply explicit Migrations
                            .fallbackToDestructiveMigrationFrom(true, 1, 2, 3, 4)
                            .build();
                }
            }
        }
        return INSTANCE;
    }
}
