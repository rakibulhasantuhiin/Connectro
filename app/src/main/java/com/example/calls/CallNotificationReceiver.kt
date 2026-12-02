package com.example.calls

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

class CallNotificationReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_ANSWER = "com.example.calls.ACTION_ANSWER"
        const val ACTION_DECLINE = "com.example.calls.ACTION_DECLINE"
        const val ACTION_HANGUP = "com.example.calls.ACTION_HANGUP"
        const val ACTION_TOGGLE_MUTE = "com.example.calls.ACTION_TOGGLE_MUTE"
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_ANSWER -> {
                val isVideo = ConnectroCallManager.activeCall.value?.isVideo == true
                val hasMic = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                val hasCamera = !isVideo || ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                if (hasMic && hasCamera) {
                    ConnectroCallManager.acceptIncomingCall(context.applicationContext)
                    ConnectroCallManager.openCallActivity(context.applicationContext, autoAccept = false)
                } else {
                    ConnectroCallManager.openCallActivity(context.applicationContext, autoAccept = true)
                }
            }
            ACTION_DECLINE -> ConnectroCallManager.declineIncomingCall(context.applicationContext)
            ACTION_HANGUP -> ConnectroCallManager.endCall(context.applicationContext)
            ACTION_TOGGLE_MUTE -> ConnectroCallManager.toggleMute(context.applicationContext)
        }
    }
}
