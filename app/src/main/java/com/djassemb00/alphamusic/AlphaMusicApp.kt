package com.djassemb00.alphamusic

import android.app.Application
import com.djassemb00.alphamusic.di.AppContainer

class AlphaMusicApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
