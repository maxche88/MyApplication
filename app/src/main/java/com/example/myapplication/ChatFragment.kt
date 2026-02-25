package com.example.myapplication

import android.app.AlertDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class ChatFragment : Fragment() {

    private lateinit var chatStatus: TextView
    private lateinit var messageInput: EditText
    private lateinit var sendButton: Button
    private lateinit var newDialogButton: Button
    private lateinit var dialogCountText: TextView
    private lateinit var dialogsContainer: LinearLayout

    private val socketManager = SocketManager.getInstance()
    private val dialogs = mutableListOf<DialogInfo>()
    private var dialogLimit = 10

    // Хранилища для каждого диалога
    private val dialogAdapters = mutableMapOf<String, MessageAdapter>()
    private val dialogMessages = mutableMapOf<String, MutableList<Message>>()

    private val socketListener = object : SocketManager.SocketListener {

        override fun onConnectionStateChanged(connected: Boolean, message: String) {
            requireActivity().runOnUiThread {
                if (connected) {
                    chatStatus.text = "✅ Подключено"
                    chatStatus.setTextColor(
                        ContextCompat.getColor(requireContext(), android.R.color.holo_green_dark)
                    )
                    newDialogButton.isEnabled = true
                    messageInput.isEnabled = true
                    sendButton.isEnabled = true
                } else {
                    chatStatus.text = "❌ Ошибка подключения"
                    chatStatus.setTextColor(
                        ContextCompat.getColor(requireContext(), android.R.color.holo_red_dark)
                    )
                    newDialogButton.isEnabled = false
                    messageInput.isEnabled = false
                    sendButton.isEnabled = false
                }
            }
        }

        override fun onNewMessage(text: String, sender: String, timestamp: String, senderId: String) {
            requireActivity().runOnUiThread {
                // Находим диалог по roomId и добавляем сообщение
                val targetDialog = dialogs.firstOrNull { it.roomId == socketManager.getCurrentRoom() }
                if (targetDialog != null) {
                    val messages = dialogMessages.getOrPut(targetDialog.dialogId) { mutableListOf() }
                    val myClientId = socketManager.getClientId()
                    val isMyMessage = (senderId == myClientId)

                    messages.add(Message(text, sender, timestamp, isMyMessage, senderId))
                    dialogAdapters[targetDialog.dialogId]?.notifyItemInserted(messages.size - 1)

                    // Прокручиваем, если диалог развёрнут
                    if (targetDialog.isExpanded) {
                        // Можно добавить прокрутку конкретного RecyclerView
                    }
                }
            }
        }

        override fun onClientsUpdated(clients: List<Map<String, String>>) {}

        override fun onConnectionError(error: ConnectionError, rawMessage: String?) {
            requireActivity().runOnUiThread {
                if (error.isCritical) {
                    chatStatus.text = "❌ ${error.message}"
                }
            }
        }

        // ✅ ОБРАБОТКА ДИАЛОГОВ
        override fun onDialogListUpdated(dialogs: List<DialogInfo>, count: Int, limit: Int) {
            requireActivity().runOnUiThread {
                this@ChatFragment.dialogs.clear()
                this@ChatFragment.dialogs.addAll(dialogs)
                dialogLimit = limit

                dialogCountText.text = "$count/$limit диалогов"
                newDialogButton.isEnabled = (count < limit)

                renderDialogs()
            }
        }

        override fun onDialogCreated(dialogId: String, roomId: String, createdAt: String, autoCreated: Boolean) {
            requireActivity().runOnUiThread {
                val dialog = DialogInfo(dialogId, roomId, createdAt, isExpanded = true)
                dialogs.add(dialog)
                dialogMessages[dialogId] = mutableListOf()

                dialogCountText.text = "${dialogs.size}/$dialogLimit диалогов"
                newDialogButton.isEnabled = (dialogs.size < dialogLimit)

                renderDialogs()

                if (autoCreated) {
                    Toast.makeText(context, "Создан новый диалог", Toast.LENGTH_SHORT).show()
                }
            }
        }

        override fun onDialogDeleted(dialogId: String) {
            requireActivity().runOnUiThread {
                dialogs.removeAll { it.dialogId == dialogId }
                dialogMessages.remove(dialogId)
                dialogAdapters.remove(dialogId)

                dialogCountText.text = "${dialogs.size}/$dialogLimit диалогов"
                newDialogButton.isEnabled = (dialogs.size < dialogLimit)

                renderDialogs()
            }
        }

        override fun onDialogError(error: String, message: String) {
            requireActivity().runOnUiThread {
                if (error == "limit_reached") {
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                    newDialogButton.isEnabled = false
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

        // ✅ Инициализация элементов
        chatStatus = view.findViewById(R.id.chatStatus)
        messageInput = view.findViewById(R.id.messageInput)
        sendButton = view.findViewById(R.id.sendButton)
        newDialogButton = view.findViewById(R.id.newDialogButton)
        dialogCountText = view.findViewById(R.id.dialogCountText)
        dialogsContainer = view.findViewById(R.id.dialogsContainer)

        socketManager.addListener(socketListener)
        updateUiState()

        // ✅ Кнопка создания диалога
        newDialogButton.setOnClickListener {
            if (dialogs.size >= dialogLimit) {
                Toast.makeText(context, "Достигнут лимит диалогов ($dialogLimit)", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            socketManager.createDialog()
        }

        // ✅ Глобальная отправка сообщения (в активный диалог)
        sendButton.setOnClickListener { sendMessage() }
        messageInput.setOnEditorActionListener { _, _, _ ->
            sendMessage()
            true
        }
    }

    override fun onResume() {
        super.onResume()
        // ✅ Запрашиваем диалоги при возврате на вкладку
        if (socketManager.isConnected()) {
            socketManager.getDialogs()
        }
    }

    private fun updateUiState() {
        val connected = socketManager.isConnected()
        if (connected) {
            chatStatus.text = "✅ Подключено"
            chatStatus.setTextColor(
                ContextCompat.getColor(requireContext(), android.R.color.holo_green_dark)
            )
            newDialogButton.isEnabled = true
            messageInput.isEnabled = true
            sendButton.isEnabled = true
            // ✅ Запрашиваем список диалогов
            socketManager.getDialogs()
        } else {
            chatStatus.text = "❌ Ошибка подключения"
            chatStatus.setTextColor(
                ContextCompat.getColor(requireContext(), android.R.color.holo_red_dark)
            )
            newDialogButton.isEnabled = false
            messageInput.isEnabled = false
            sendButton.isEnabled = false
        }
    }

    private fun sendMessage() {
        if (!socketManager.isConnected()) {
            Toast.makeText(requireContext(), "Сначала подключитесь", Toast.LENGTH_SHORT).show()
            return
        }
        val text = messageInput.text.toString().trim()
        if (text.isEmpty()) return

        // ✅ Отправляем в активный (развёрнутый) диалог
        val activeDialog = dialogs.firstOrNull { it.isExpanded }
        if (activeDialog == null) {
            Toast.makeText(context, "Выберите диалог для отправки", Toast.LENGTH_SHORT).show()
            return
        }

        // Локальное добавление
        val messages = dialogMessages.getOrPut(activeDialog.dialogId) { mutableListOf() }
        val message = Message(
            text = text,
            sender = "Я",
            timestamp = "",
            isMyMessage = true,
            senderId = socketManager.getClientId() ?: ""
        )
        messages.add(message)
        dialogAdapters[activeDialog.dialogId]?.notifyItemInserted(messages.size - 1)

        // Отправка на сервер
        socketManager.sendMessage(text, clientType = "user")
        messageInput.text.clear()
    }

    /**
     * Отрисовка списка диалогов
     */
    private fun renderDialogs() {
        dialogsContainer.removeAllViews()
        dialogs.forEach { dialog ->
            val dialogView = createDialogBlock(dialog)
            dialogsContainer.addView(dialogView)
        }
    }

    /**
     * Создание UI блока диалога
     */
    private fun createDialogBlock(dialog: DialogInfo): View {
        val view = LayoutInflater.from(context).inflate(R.layout.item_dialog, dialogsContainer, false)

        val dialogTitle = view.findViewById<TextView>(R.id.dialogTitle)
        val dialogToggle = view.findViewById<TextView>(R.id.dialogToggle)
        val dialogContent = view.findViewById<View>(R.id.dialogContent)
        val dialogDelete = view.findViewById<TextView>(R.id.dialogDelete)
        val messagesRecyclerView = view.findViewById<RecyclerView>(R.id.dialogMessagesRecyclerView)
        val messageInput = view.findViewById<EditText>(R.id.dialogMessageInput)
        val sendButton = view.findViewById<Button>(R.id.dialogSendButton)

        // ✅ ОТОБРАЖЕНИЕ: "Диалог: <номер>"
        dialogTitle.text = "Диалог: ${dialog.dialogId}"

        // Сворачивание/разворачивание
        dialogToggle.text = if (dialog.isExpanded) "▼" else "▶"
        dialogContent.visibility = if (dialog.isExpanded) View.VISIBLE else View.GONE

        view.findViewById<View>(R.id.dialogHeader).setOnClickListener {
            dialog.isExpanded = !dialog.isExpanded
            dialogToggle.text = if (dialog.isExpanded) "▼" else "▶"
            dialogContent.visibility = if (dialog.isExpanded) View.VISIBLE else View.GONE
        }

        // Удаление с подтверждением
        dialogDelete.setOnClickListener {
            AlertDialog.Builder(requireContext())
                .setTitle("Удалить диалог?")
                .setMessage("История сообщений сохранится на сервере.")
                .setPositiveButton("Да") { _, _ ->
                    socketManager.deleteDialog(dialog.dialogId)
                }
                .setNegativeButton("Нет", null)
                .show()
        }

        // Настройка RecyclerView для этого диалога
        val messages = dialogMessages.getOrPut(dialog.dialogId) { mutableListOf() }
        val adapter = MessageAdapter(messages)
        messagesRecyclerView.layoutManager = LinearLayoutManager(requireContext())
        messagesRecyclerView.adapter = adapter
        dialogAdapters[dialog.dialogId] = adapter

        // Отправка сообщения из этого диалога
        sendButton.setOnClickListener {
            val text = messageInput.text.toString().trim()
            if (text.isNotEmpty() && socketManager.isConnected()) {
                messages.add(Message(text, "Я", "", true, socketManager.getClientId() ?: ""))
                adapter.notifyItemInserted(messages.size - 1)
                socketManager.sendMessage(text, clientType = "user")
                messageInput.text.clear()
            }
        }

        return view
    }

    override fun onDestroyView() {
        super.onDestroyView()
        socketManager.removeListener(socketListener)
    }
}