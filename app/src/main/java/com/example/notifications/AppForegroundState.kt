package com.example.notifications

object AppForegroundState {
    @Volatile
    var isActivityVisible: Boolean = false

    @Volatile
    var activeChatId: String? = null
}
