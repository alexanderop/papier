package io.github.alexanderop.papier.app.runtime

import android.app.Application

class PapierApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Before any receiver, service or activity: they all read and dispatch to the same model.
        Papier.begin(this)
    }
}
