package com.mypay.app.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase

@Dao
interface UserDao {
    @Query("SELECT * FROM users WHERE email = :email COLLATE NOCASE LIMIT 1")
    suspend fun findByEmail(email: String): UserAccount?

    @Query("SELECT * FROM users WHERE recipientId = :recipientId LIMIT 1")
    suspend fun findByRecipientId(recipientId: String): UserAccount?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(account: UserAccount)
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions WHERE ownerUserId = :userId ORDER BY createdAt DESC")
    suspend fun listForUser(userId: String): List<PaymentTransaction>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(transaction: PaymentTransaction)
}

@Dao
interface BankLinkDao {
    @Query("SELECT * FROM bank_links WHERE userId = :userId ORDER BY linkedAt DESC")
    suspend fun listForUser(userId: String): List<BankLink>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(link: BankLink)
}

@Database(
    entities = [UserAccount::class, BankLink::class, PaymentTransaction::class],
    version = 1,
    exportSchema = true
)
abstract class MyPayDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun transactionDao(): TransactionDao
    abstract fun bankLinkDao(): BankLinkDao
}
