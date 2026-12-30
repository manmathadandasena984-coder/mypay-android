package com.mypay.app

import android.app.Application
import androidx.room.Room
import com.mypay.app.data.MyPayDatabase
import com.mypay.app.data.AuthRepository
import com.mypay.app.security.SessionStore

class MyPayApplication : Application() {
    lateinit var database: MyPayDatabase
        private set
    lateinit var authRepository: AuthRepository
        private set
    lateinit var sessionStore: SessionStore
        private set

    override fun onCreate() {
        super.onCreate()
        database = Room.databaseBuilder(
            applicationContext,
            MyPayDatabase::class.java,
            "mypay.db"
        ).setJournalMode(androidx.room.RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING).build()
        authRepository = AuthRepository(database.userDao())
        sessionStore = SessionStore(applicationContext)
    }
}
