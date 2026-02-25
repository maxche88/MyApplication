package com.example.myapplication

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class ChatFragment : Fragment() {

    private lateinit var chatStatus: TextView
    private lateinit var messagesRecyclerView: RecyclerView
    private lateinit var messageInput: EditText
    private lateinit var sendButton: Button

    private val messages = mutableListOf<Message>()
    private lateinit var adapter: MessageAdapter
    private val socketManager = SocketManager.getInstance()

    private val socketListener = object : SocketManager.SocketListener {
        override fun onConnectionStateChanged(connected: Boolean, message: String) {
            requireActivity().runOnUiThread {
                if (connected) {
                    val room = socketManager.getCurrentRoom()
                    val roomDisplay = room?.replace("room_", "") ?: "N/A"
                    chatStatus.text = "💬 Диалог: $roomDisplay"
                    chatStatus.setTextColor(
                        ContextCompat.getColor(requireContext(), android.R.color.holo_green_dark)
                    )
                } else {
                    chatStatus.text = "❌ Ошибка подключения"
                    chatStatus.setTextColor(
                        ContextCompat.getColor(requireContext(), android.R.color.holo_red_dark)
                    )
                }
                messageInput.isEnabled = connected
                sendButton.isEnabled = connected
            }
        }

        override fun onNewMessage(text: String, sender: String, timestamp: String, senderId: String) {
            requireActivity().runOnUiThread {
                val myClientId = socketManager.getClientId()
                val isMyMessage = (senderId == myClientId)

                val message = Message(
                    text = text,
                    sender = sender,
                    timestamp = timestamp,
                    isMyMessage = isMyMessage,
                    senderId = senderId
                )
                messages.add(message)
                adapter.notifyItemInserted(messages.size - 1)
                messagesRecyclerView.scrollToPosition(messages.size - 1)
            }
        }

        override fun onClientsUpdated(clients: List<Map<String, String>>) {}

        override fun onConnectionError(error: ConnectionError, rawMessage: String?) {
            requireActivity().runOnUiThread {
                if (error.isCritical) {
                    chatStatus.text = "❌ ${error.message}"
                    messageInput.isEnabled = false
                    sendButton.isEnabled = false
                }
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_chat, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        chatStatus = view.findViewById(R.id.chatStatus)
        messagesRecyclerView = view.findViewById(R.id.messagesRecyclerView)
        messageInput = view.findViewById(R.id.messageInput)
        sendButton = view.findViewById(R.id.sendButton)

        adapter = MessageAdapter(messages)
        messagesRecyclerView.layoutManager = LinearLayoutManager(requireContext())
        messagesRecyclerView.adapter = adapter

        socketManager.addListener(socketListener)
        updateUiState()

        sendButton.setOnClickListener { sendMessage() }
        messageInput.setOnEditorActionListener { _, _, _ ->
            sendMessage()
            true
        }
    }

    private fun updateUiState() {
        val connected = socketManager.isConnected()
        if (connected) {
            val room = socketManager.getCurrentRoom()
            val roomDisplay = room?.replace("room_", "") ?: "N/A"
            chatStatus.text = "💬 Диалог: $roomDisplay"
            chatStatus.setTextColor(
                ContextCompat.getColor(requireContext(), android.R.color.holo_green_dark)
            )
        } else {
            chatStatus.text = "❌ Ошибка подключения"
            chatStatus.setTextColor(
                ContextCompat.getColor(requireContext(), android.R.color.holo_red_dark)
            )
        }
        messageInput.isEnabled = connected
        sendButton.isEnabled = connected
    }

    private fun sendMessage() {
        if (!socketManager.isConnected()) {
            Toast.makeText(requireContext(), "Сначала подключитесь", Toast.LENGTH_SHORT).show()
            return
        }

        val text = messageInput.text.toString().trim()
        if (text.isEmpty()) return

        val message = Message(
            text = text,
            sender = "Я",
            timestamp = "",
            isMyMessage = true,
            senderId = socketManager.getClientId() ?: ""
        )
        messages.add(message)
        adapter.notifyItemInserted(messages.size - 1)
        messagesRecyclerView.scrollToPosition(messages.size - 1)

        socketManager.sendMessage(text, clientType = "user")
        messageInput.text.clear()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        socketManager.removeListener(socketListener)
    }
}