package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.example.data.ChatRepository
import com.example.data.FirestoreProvider
import com.example.data.UserRepository
import com.example.model.Chat
import com.example.model.MessageType
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

class NotificationReplyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val chatId = intent.getStringExtra(ConnectroNotificationManager.EXTRA_CHAT_ID) ?: return
        val action = intent.action ?: return

        if (action == ConnectroNotificationManager.ACTION_MARK_READ) {
            ConnectroNotificationManager.clearChatNotification(context, chatId)
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val uid = Firebase.auth.currentUser?.uid
                    if (uid != null) {
                        val db = FirestoreProvider.getInstance(context)
                        ChatRepository(db).markChatSeen(chatId, emptyList())
                    }
                } catch (_: Exception) {
                } finally {
                    pendingResult.finish()
                }
            }
            return
        }

        if (action == ConnectroNotificationManager.ACTION_REPLY) {
            val replyText = RemoteInput.getResultsFromIntent(intent)
                ?.getCharSequence(ConnectroNotificationManager.KEY_TEXT_REPLY)
                ?.toString()
                ?.trim()
                .orEmpty()
            if (replyText.isBlank()) return

            // Immediately show sent reply in notification shade so Android's reply spinner finishes
            ConnectroNotificationManager.appendSelfReplyAndUpdate(context, chatId, replyText)

            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val firebaseUser = Firebase.auth.currentUser
                    if (firebaseUser != null) {
                        val db = FirestoreProvider.getInstance(context)
                        val chatRepo = ChatRepository(db)
                        val userRepo = UserRepository(db)

                        val chat = withTimeoutOrNull(2500L) {
                            try {
                                db.collection("chats").document(chatId).get().await()
                                    .toObject(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            } catch (_: Exception) {
                                null
                            }
                        }

                        val senderProfile = userRepo.getUser(firebaseUser.uid).getOrNull()
                            ?: UserProfile(
                                uid = firebaseUser.uid,
                                displayName = firebaseUser.displayName ?: "Connectro User"
                            )

                        if (chat != null) {
                            chatRepo.sendMessage(
                                chat = chat,
                                sender = senderProfile,
                                type = MessageType.TEXT,
                                text = replyText
                            )
                            chatRepo.markChatSeen(chatId, emptyList())
                        }
                    }
                } catch (_: Exception) {
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
