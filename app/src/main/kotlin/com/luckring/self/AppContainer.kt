package com.luckring.self

import android.content.Context
import com.luckring.self.ble.BleCentral
import com.luckring.self.ble.DeviceSession
import com.luckring.self.ble.createBleCentral
import com.luckring.self.data.RingRepository
import com.luckring.self.data.db.RingDatabase
import com.luckring.self.data.prefs.UserPreferencesStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Hand-written ServiceLocator composition root (selected in Phase 0 over Hilt). */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val logStore: DiagnosticLogStore = DiagnosticLogStore(appContext)
    val bleCentral: BleCentral = createBleCentral(appContext, logger = logStore)
    val deviceSession: DeviceSession = DeviceSession(
        central = bleCentral,
        scope = appScope,
        logger = logStore,
    )
    val database: RingDatabase = RingDatabase.create(appContext)
    val userPreferences: UserPreferencesStore = UserPreferencesStore(appContext)
    val ringRepository: RingRepository = RingRepository(
        session = deviceSession,
        database = database,
        prefs = userPreferences,
        scope = appScope,
        logger = logStore,
    )
}
