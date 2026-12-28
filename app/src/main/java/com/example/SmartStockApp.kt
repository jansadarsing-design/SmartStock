package com.example

import android.app.Application
import com.example.core.PreferencesManager
import com.example.core.SecureTokenStore
import com.example.data.local.SmartStockDatabase
import com.example.data.repository.AuthRepository
import com.example.data.repository.BackupRepository
import com.example.data.repository.InventorySalesRepository
import com.example.data.repository.SyncRepository

class AppContainer(application: Application) {
    val database = SmartStockDatabase.getInstance(application)
    val tokenStore = SecureTokenStore(application)
    val preferencesManager = PreferencesManager(application)
    val authRepository = AuthRepository(application, database, tokenStore, preferencesManager)
    val inventorySalesRepository = InventorySalesRepository(database)
    val syncRepository = SyncRepository(database, authRepository, tokenStore, preferencesManager)
    val backupRepository = BackupRepository(application, database, tokenStore, preferencesManager, authRepository)
}

class SmartStockApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
