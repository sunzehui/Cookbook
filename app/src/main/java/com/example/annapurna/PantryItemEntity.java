// Copyright (c) 2026 Shashank Singh
// SPDX-License-Identifier: MIT

package com.example.annapurna;

import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

@Entity(tableName = "pantry_items")
public class PantryItemEntity {

    @PrimaryKey(autoGenerate = true)
    private int id;

    private String name;
    private String quantity;
    private boolean isAvailable;
    /** Expiry date as epoch millis at local start of day, or null when unset. */
    private Long expiryDateMillis;
    /** Optional image for the item: a file:// Uri copied into app-private storage, or null. */
    private String imageUri;

    public PantryItemEntity() {
        this.isAvailable = true;
    }

    @Ignore
    public PantryItemEntity(String name, String quantity) {
        this(name, quantity, null);
    }

    @Ignore
    public PantryItemEntity(String name, String quantity, Long expiryDateMillis) {
        this.name = name;
        this.quantity = quantity;
        this.isAvailable = true;
        this.expiryDateMillis = expiryDateMillis;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getQuantity() {
        return quantity;
    }

    public void setQuantity(String quantity) {
        this.quantity = quantity;
    }

    public boolean isAvailable() {
        return isAvailable;
    }

    public void setAvailable(boolean available) {
        isAvailable = available;
    }

    public Long getExpiryDateMillis() {
        return expiryDateMillis;
    }

    public void setExpiryDateMillis(Long expiryDateMillis) {
        this.expiryDateMillis = expiryDateMillis;
    }

    public String getImageUri() {
        return imageUri;
    }

    public void setImageUri(String imageUri) {
        this.imageUri = imageUri;
    }
}
