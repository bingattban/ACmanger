package com.najimwifi.app.data.di

import android.content.Context
import com.najimwifi.app.backup.LocalBackupManager
import com.najimwifi.app.data.local.NajimDatabase
import com.najimwifi.app.data.repository.AccountingRepositoryImpl
import com.najimwifi.app.data.repository.CatalogRepositoryImpl
import com.najimwifi.app.domain.contract.AccountingRepository
import com.najimwifi.app.domain.contract.CatalogRepository
import com.najimwifi.app.domain.service.SettlementService
import com.najimwifi.app.ui.home.HomeViewModel
import com.najimwifi.app.ui.management.ManagementViewModel

/** App-scoped dependency owner; shared singleton per process so Room is never opened twice. */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    val database: NajimDatabase by lazy(
        LazyThreadSafetyMode.SYNCHRONIZED
    ) {
        NajimDatabase.create(appContext)
    }

    val localBackupManager: LocalBackupManager by lazy(
        LazyThreadSafetyMode.SYNCHRONIZED
    ) {
        LocalBackupManager(appContext, database)
    }

    val accountingRepository: AccountingRepository by lazy(
        LazyThreadSafetyMode.SYNCHRONIZED
    ) {
        AccountingRepositoryImpl(database)
    }

    val settlementService: SettlementService by lazy(
        LazyThreadSafetyMode.SYNCHRONIZED
    ) {
        SettlementService(accountingRepository)
    }

    val catalogRepository: CatalogRepository by lazy(
        LazyThreadSafetyMode.SYNCHRONIZED
    ) {
        CatalogRepositoryImpl(database)
    }

    /**
     * Pre-warms the encrypted SQLCipher native library, AndroidKeyStore key unwrapping,
     * and Room singleton on a background thread so the UI thread never blocks on SynchronizedLazyImpl.
     */
    fun warmUpDatabase() {
        val db = database
        catalogRepository
        settlementService
        // Backup configuration is optional and is not needed for the first home frame.
        // Construct its manager only when backup work or the expanded settings requests it.
        db.openHelper.readableDatabase
    }

    /** Navigation must scope ViewModels to destination lifecycles. */
    fun newManagementViewModel(): ManagementViewModel =
        ManagementViewModel(catalogRepository)

    fun newHomeViewModel(): HomeViewModel =
        HomeViewModel(
            database = database,
            catalog = catalogRepository,
            settlementService = settlementService
        )

    companion object {
        @Volatile
        private var instance: AppContainer? = null

        fun getInstance(context: Context): AppContainer =
            instance ?: synchronized(this) {
                instance ?: AppContainer(context.applicationContext).also { instance = it }
            }
    }
}