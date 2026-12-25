// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import java.util.List;

@Dao
public interface PantryDao {

    @Query("SELECT * FROM pantry_items ORDER BY isAvailable DESC, id DESC")
    LiveData<List<PantryItemEntity>> getAllPantryItems();

    @Query("SELECT * FROM pantry_items WHERE isAvailable = 1")
    List<PantryItemEntity> getAvailablePantryItemsList();

    @Query("SELECT * FROM pantry_items ORDER BY isAvailable DESC, id DESC")
    List<PantryItemEntity> getAllPantryItemsList();

    @Query("SELECT * FROM pantry_items WHERE isAvailable = 1 "
            + "AND expiryDateMillis IS NOT NULL AND expiryDateMillis <= :thresholdMillis "
            + "ORDER BY expiryDateMillis ASC, id ASC")
    List<PantryItemEntity> getExpiringPantryItemsList(long thresholdMillis);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertPantryItem(PantryItemEntity item);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertPantryItems(List<PantryItemEntity> items);

    @Update
    void updatePantryItem(PantryItemEntity item);

    @Delete
    void deletePantryItem(PantryItemEntity item);

    @Query("DELETE FROM pantry_items")
    void deleteAllPantryItems();
}
