package com.example.myapplication

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment

class SettingsFragment : Fragment() {

    private lateinit var ipInput: EditText
    private lateinit var portInput: EditText
    private lateinit var connectButton: Button
    private lateinit var connectionStatus: TextView
    private lateinit var clientIdText: TextView
    private lateinit var connectionProgress: ProgressBar

    private val socketManager = SocketManager.getInstance()
    private var isConnecting = false

    private val socketListener = object : SocketManager.SocketListener {
        override fun onConnectionStateChanged(connected: Boolean, message: String) {
            requireActivity().runOnUiThread {
                isConnecting = false
                connectionProgress.visibility = View.GONE

                if (connected) {
                    connectionStatus.text = "✅ $message"
                    connectionStatus.setTextColor(
                        ContextCompat.getColor(requireContext(), android.R.color.holo_green_dark)
                    )
                    connectButton.text = "Отключиться"
                    connectButton.isEnabled = true

                    val clientId = socketManager.getClientId()
                    val room = socketManager.getCurrentRoom()
                    clientIdText.text = "ID: ${clientId ?: "N/A"}\nКомната: ${room ?: "N/A"}"
                } else {
                    connectionStatus.text = if (message.contains("Ошибка")) "❌ $message" else "⚪ $message"
                    connectionStatus.setTextColor(
                        ContextCompat.getColor(requireContext(), android.R.color.holo_red_dark)
                    )
                    connectButton.text = "Подключиться"
                    connectButton.isEnabled = true
                    clientIdText.text = ""
                }
            }
        }

        override fun onNewMessage(text: String, sender: String, timestamp: String, senderId: String) {}

        override fun onClientsUpdated(clients: List<Map<String, String>>) {}

        override fun onConnectionError(error: ConnectionError, rawMessage: String?) {
            requireActivity().runOnUiThread {
                if (error.isCritical) {
                    Toast.makeText(context, error.message, Toast.LENGTH_LONG).show()
                }
            }
        }
        override fun onDialogListUpdated(dialogs: List<DialogInfo>, count: Int, limit: Int) {
            // В настройках список диалогов не отображаем — заглушка
        }

        override fun onDialogCreated(dialogId: String, roomId: String, createdAt: String, autoCreated: Boolean) {
            // В настройках создание диалога не обрабатываем — заглушка
        }

        override fun onDialogDeleted(dialogId: String) {
            // В настройках удаление диалога не обрабатываем — заглушка
        }

        override fun onDialogError(error: String, message: String) {
            // В настройках ошибки диалогов не обрабатываем — заглушка
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_settings, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        ipInput = view.findViewById(R.id.ipInput)
        portInput = view.findViewById(R.id.portInput)
        connectButton = view.findViewById(R.id.connectButton)
        connectionStatus = view.findViewById(R.id.connectionStatus)
        clientIdText = view.findViewById(R.id.clientIdText)
        connectionProgress = view.findViewById(R.id.connectionProgress)

        socketManager.addListener(socketListener)
        updateConnectionStatus()

        connectButton.setOnClickListener {
            if (socketManager.isConnected()) {
                socketManager.disconnect()
            } else {
                val ip = ipInput.text.toString().trim()
                val port = portInput.text.toString().trim()

                if (ip.isEmpty() || port.isEmpty()) {
                    Toast.makeText(context, "Заполните IP и порт", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }

                isConnecting = true
                connectButton.isEnabled = false
                connectionProgress.visibility = View.VISIBLE
                connectionStatus.text = "🔄 Подключение..."
                connectionStatus.setTextColor(
                    ContextCompat.getColor(requireContext(), android.R.color.holo_orange_dark)
                )
                clientIdText.text = ""

                socketManager.connect(ip, port)
            }
        }
    }

    private fun updateConnectionStatus() {
        if (socketManager.isConnected()) {
            isConnecting = false
            connectionStatus.text = "✅ Подключено"
            connectionStatus.setTextColor(
                ContextCompat.getColor(requireContext(), android.R.color.holo_green_dark)
            )
            connectButton.text = "Отключиться"
            connectButton.isEnabled = true

            val clientId = socketManager.getClientId()
            val room = socketManager.getCurrentRoom()
            clientIdText.text = "ID: ${clientId ?: "N/A"}\nКомната: ${room ?: "N/A"}"
        } else {
            isConnecting = false
            connectionStatus.text = "⚪ Не подключено"
            connectionStatus.setTextColor(
                ContextCompat.getColor(requireContext(), android.R.color.darker_gray)
            )
            connectButton.text = "Подключиться"
            connectButton.isEnabled = true
            clientIdText.text = ""
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        socketManager.removeListener(socketListener)
    }
}