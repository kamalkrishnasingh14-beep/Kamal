package com.paisaflow.app

import android.app.Application
import com.paisaflow.app.data.repository.PaisaFlowRepository

class PaisaFlowApp : Application() {
    lateinit var repository: PaisaFlowRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = PaisaFlowRepository(this)
    }
}
