package com.muteify.app.feature.update

import androidx.lifecycle.ViewModel
import com.muteify.app.data.update.AppUpdater
import com.muteify.app.data.update.UpdateState
import kotlinx.coroutines.flow.StateFlow

/** The app's own updates, for the dialog that offers one and the Settings row. */
class UpdateViewModel(private val updater: AppUpdater) : ViewModel() {
    /** False in debug builds without a test source: nothing to show. */
    val enabled: Boolean get() = updater.enabled

    val state: StateFlow<UpdateState> = updater.state

    /** Android lets the app install packages (a setting the user grants once). */
    fun canInstall(): Boolean = updater.canInstall()

    fun checkNow() = updater.checkNow()

    /** Installs the downloaded update, or first opens the page that grants the permission. */
    fun install() = if (updater.canInstall()) updater.installNow() else updater.openInstallPermission()
}
