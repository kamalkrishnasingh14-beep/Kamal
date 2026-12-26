package com.paisaflow.app

import android.app.Application
import android.content.Context
import com.paisaflow.app.data.repository.PaisaFlowRepository
import com.paisaflow.app.data.security.AppLockManager

class PaisaFlowApp : Application() {
    lateinit var repository: PaisaFlowRepository
        private set

    lateinit var appLockManager: AppLockManager
        private set

    override fun onCreate() {
        super.onCreate()
        installCrashRecorder()
        repository = PaisaFlowRepository(this)
        appLockManager = AppLockManager(this)
    }

    private fun installCrashRecorder() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val summary = "${throwable::class.java.simpleName}: ${throwable.message ?: "no message"}"
                getSharedPreferences(CRASH_PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_LAST_CRASH, summary)
                    .commit()
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun consumeLastCrashSummary(): String? {
        val prefs = getSharedPreferences(CRASH_PREFS, Context.MODE_PRIVATE)
        val msg = prefs.getString(KEY_LAST_CRASH, null)
        if (msg != null) {
            prefs.edit().remove(KEY_LAST_CRASH).apply()
        }
        return msg
    }

    companion object {
        private const val CRASH_PREFS = "paisaflow_diagnostics"
        private const val KEY_LAST_CRASH = "last_crash_summary"
    }
}
