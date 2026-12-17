package com.derekflores.contractorofficepro

import android.app.Application
import com.derekflores.contractorofficepro.session.Session

class App : Application() {
    lateinit var session: Session
        private set

    override fun onCreate() {
        super.onCreate()
        session = Session(this)
    }
}
