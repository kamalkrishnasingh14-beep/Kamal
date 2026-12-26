package com.paisaflow.app

import android.app.Application
import com.paisaflow.app.data.repository.PaisaFlowRepository
import com.paisaflow.app.data.security.AppLockManager

class PaisaFlowApp : Application() {
    lateinit var repository: PaisaFlowRepository
        private set

    lateinit var appLockManager: AppLockManager
        private set

    override fun onCreate() {
        super.onCreate()
        repository = PaisaFlowRepository(this)
        appLockManager = AppLockManager(this)
    }
}
