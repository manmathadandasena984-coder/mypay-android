package com.mypay.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "users", indices = [Index(value = ["email"], unique = true)])
data class UserAccount(
    @PrimaryKey val id: String,
    val email: String,
    val displayName: String,
    val recipientId: String,
    val passwordSalt: String,
    val passwordHash: String,
    val createdAt: Long
)

@Entity(tableName = "bank_links")
data class BankLink(
    @PrimaryKey val id: String,
    val userId: String,
    val providerId: String,
    val maskedAccount: String,
    val status: String,
    val linkedAt: Long
)

@Entity(
    tableName = "transactions",
    indices = [Index(value = ["ownerUserId", "createdAt"])]
)
data class PaymentTransaction(
    @PrimaryKey val id: String,
    val ownerUserId: String,
    val recipientName: String,
    val amountPaise: Long,
    val currency: String,
    val providerReference: String?,
    val status: String,
    val createdAt: Long
)

data class Recipient(val id: String, val displayName: String, val email: String)
