package com.luckring.self

import android.app.Application
import android.content.Intent
import com.luckring.self.service.RingServiceBridge
import timber.log.Timber

class RingApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        Timber.plant(Timber.DebugTree())
        container = AppContainer(this)
        RingServiceBridge.register(
            session = container.deviceSession,
            repository = container.ringRepository,
            logger = container.logStore,
            createLaunchIntent = { ctx ->
                Intent(ctx, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
            },
        )
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                container.logStore.log(
                    "CRASH",
                    "Uncaught on ${thread.name}:\n${throwable.stackTraceToString()}",
                )
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }
}
