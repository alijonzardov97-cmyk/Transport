package com.transport.app

import android.app.Application
import com.transport.app.data.FakeRepository
import com.transport.app.data.Repository

/** Ручной DI: пока без Hilt, чтобы не усложнять сборку. */
class App : Application() {
    lateinit var repository: Repository
        private set

    override fun onCreate() {
        super.onCreate()
        // TODO: при USE_FAKE=false подключить сетевую реализацию (Retrofit + FreightApi).
        repository = FakeRepository()
    }
}
