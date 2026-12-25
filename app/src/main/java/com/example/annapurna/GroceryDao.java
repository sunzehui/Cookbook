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
public interface GroceryDao {

    @Query("SELECT * FROM grocery_items ORDER BY id DESC")
    LiveData<List<GroceryItemEntity>> getAllGroceryItems();

    @Query("SELECT * FROM grocery_items ORDER BY isPurchased ASC, id DESC")
    List<GroceryItemEntity> getAllGroceryItemsList();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insertGroceryItem(GroceryItemEntity item);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertGroceryItems(List<GroceryItemEntity> items);

    @Update
    void updateGroceryItem(GroceryItemEntity item);

    @Query("UPDATE grocery_items SET isPurchased = :isPurchased WHERE id = :id")
    int updatePurchasedStatus(int id, boolean isPurchased);

    @Delete
    void deleteGroceryItem(GroceryItemEntity item);

    @Query("DELETE FROM grocery_items WHERE isPurchased = 1")
    void deletePurchasedItems();

    @Query("DELETE FROM grocery_items")
    void deleteAllGroceryItems();
}
