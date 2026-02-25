package com.example.myapplication

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.cardview.widget.CardView
import androidx.core.graphics.toColorInt
import androidx.recyclerview.widget.RecyclerView
import androidx.core.content.ContextCompat

class MessageAdapter(private val messages: List<Message>) :
    RecyclerView.Adapter<MessageAdapter.MessageViewHolder>() {

    class MessageViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val senderName: TextView = view.findViewById(R.id.senderName)
        val messageText: TextView = view.findViewById(R.id.messageText)
        val messageTime: TextView = view.findViewById(R.id.messageTime)
        val replyButton: TextView = view.findViewById(R.id.replyButton)
        val cardView: CardView = view.findViewById(R.id.messageCard)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MessageViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_message, parent, false)
        return MessageViewHolder(view)
    }

    override fun onBindViewHolder(holder: MessageViewHolder, position: Int) {
        val message = messages[position]

        // Цвет фона (одинаковый для всех)
        holder.cardView.setCardBackgroundColor("#E3F2FD".toColorInt())

        // Текст и время
        holder.messageText.text = message.text
        holder.messageTime.text = formatTime(message.timestamp)

        // ✅ ЛОГИКА ОТОБРАЖЕНИЯ: Своё vs Чужое сообщение
        if (message.isMyMessage) {
            // Своё сообщение: показываем "Я" тёмно-зелёным цветом
            holder.senderName.visibility = View.VISIBLE
            holder.senderName.text = "Я"
            ContextCompat.getColor(holder.itemView.context, android.R.color.holo_green_dark)
            holder.replyButton.visibility = View.GONE  // Кнопку скрываем
        } else {
            // Чужое сообщение: показываем имя отправителя (синий цвет)
            holder.senderName.visibility = View.VISIBLE
            holder.senderName.text = message.sender
            ContextCompat.getColor(holder.itemView.context, android.R.color.holo_blue_dark)
            holder.replyButton.visibility = View.VISIBLE  // Кнопку показываем
        }

        // Заглушка для кнопки "Ответить"
        holder.replyButton.setOnClickListener {
            Toast.makeText(
                holder.itemView.context,
                "Функция ответа будет реализована позже",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    override fun getItemCount() = messages.size

    // Форматирование времени
    private fun formatTime(timestamp: String): String {
        return if (timestamp.isEmpty()) {
            java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
                .format(java.util.Date())
        } else {
            try {
                val inputFormat = java.text.SimpleDateFormat(
                    "yyyy-MM-dd'T'HH:mm:ss",
                    java.util.Locale.getDefault()
                )
                val outputFormat = java.text.SimpleDateFormat(
                    "HH:mm",
                    java.util.Locale.getDefault()
                )
                val date = inputFormat.parse(timestamp)
                if (date != null) {
                    outputFormat.format(date)
                } else {
                    java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
                        .format(java.util.Date())
                }
            } catch (e: Exception) {
                java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
                    .format(java.util.Date())
            }
        }
    }
}