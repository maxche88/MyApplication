package com.example.myapplication

data class DialogInfo(
    val dialogId: String,
    val roomId: String,
    val createdAt: String,
    val lastMessage: String = "",
    var isExpanded: Boolean = true,
    val messageCount: Int = 0
)