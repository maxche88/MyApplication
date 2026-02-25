package com.example.myapplication

data class Message(
    val text: String,
    val sender: String,
    val timestamp: String = "",
    val isMyMessage: Boolean = false,
    val senderId: String = ""
)