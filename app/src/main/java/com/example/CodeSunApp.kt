package com.example

import android.app.Application
import com.example.core.storage.StudioRepository

class CodeSunApp : Application() {
    lateinit var repository: StudioRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = StudioRepository(this)
    }
}
