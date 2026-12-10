package com.arca.expressive.installer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.core.content.IntentCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

data class InstallOutcome(
    val success: Boolean,
    val message: String,
    val confirmationIntent: Intent? = null
)

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                _events.tryEmit(InstallOutcome(false, "User confirmation required", confirm))
            }
            PackageInstaller.STATUS_SUCCESS -> {
                _events.tryEmit(InstallOutcome(true, "Application installed successfully"))
            }
            else -> {
                _events.tryEmit(InstallOutcome(false, message.ifEmpty { "Install failed (code $status)" }))
            }
        }
    }

    companion object {
        private val _events = MutableSharedFlow<InstallOutcome>(extraBufferCapacity = 8)
        val events: SharedFlow<InstallOutcome> = _events
    }
}
