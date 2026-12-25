package com.example

import android.app.Application
import com.example.data.db.AppDatabase
import com.example.data.repository.AppRepository
import com.example.security.AndroidKeystoreCipher

class MikroTikStudioApp : Application() {
    lateinit var repository: AppRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val db = AppDatabase.getInstance(this)
        val cipher = AndroidKeystoreCipher()
        repository = AppRepository(db, cipher)
    }
}
