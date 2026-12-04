package org.teyoo.xitijiapp

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Session.init(this)
    }
}
