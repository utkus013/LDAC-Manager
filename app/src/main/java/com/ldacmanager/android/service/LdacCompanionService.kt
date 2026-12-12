package com.ldacmanager.android.service

import android.companion.CompanionDeviceService
import com.ldacmanager.android.util.DiagnosticLogger

@Suppress("DEPRECATION")
class LdacCompanionService : CompanionDeviceService() {

    private lateinit var restorer: RestorationCoordinator

    override fun onCreate() {
        super.onCreate()

        restorer = QualityRestorer.get(applicationContext)

        DiagnosticLogger.log(
            "Companion service started"
        )
    }

    override fun onDeviceAppeared(address: String) {
        DiagnosticLogger.log(
            "Companion device appeared"
        )

        restorer.schedule(address)
    }

    override fun onDeviceDisappeared(address: String) {
        DiagnosticLogger.log(
            "Companion device disappeared"
        )

        restorer.disconnected(address)
    }

    override fun onDestroy() {
        DiagnosticLogger.log(
            "Companion service stopped"
        )

        super.onDestroy()
    }
}
