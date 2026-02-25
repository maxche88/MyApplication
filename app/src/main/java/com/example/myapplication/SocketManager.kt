package com.example.myapplication

import android.util.Log
import io.socket.client.IO
import io.socket.client.Socket
import io.socket.emitter.Emitter
import org.json.JSONObject
import java.net.URISyntaxException

class SocketManager private constructor() {

    companion object {
        private const val TAG = "SocketManager"
        @Volatile private var instance: SocketManager? = null

        fun getInstance(): SocketManager {
            return instance ?: synchronized(this) {
                instance ?: SocketManager().also { instance = it }
            }
        }
    }

    private var socket: Socket? = null
    private var isConnected = false
    private var isConnecting = false
    private var clientId: String? = null
    private var currentRoom: String? = null

    // ✅ Интерфейс для уведомлений UI (все методы в одном месте)
    interface SocketListener {
        fun onConnectionStateChanged(connected: Boolean, message: String)
        fun onNewMessage(text: String, sender: String, timestamp: String, senderId: String)
        fun onClientsUpdated(clients: List<Map<String, String>>)
        fun onConnectionError(error: ConnectionError, rawMessage: String?)

        // ✅ Методы для управления диалогами
        fun onDialogListUpdated(dialogs: List<DialogInfo>, count: Int, limit: Int)
        fun onDialogCreated(dialogId: String, roomId: String, createdAt: String, autoCreated: Boolean)
        fun onDialogDeleted(dialogId: String)
        fun onDialogError(error: String, message: String)
    }

    private val listeners = mutableListOf<SocketListener>()

    fun addListener(listener: SocketListener) {
        listeners.add(listener)
    }

    fun removeListener(listener: SocketListener) {
        listeners.remove(listener)
    }

    // ============================================================
    // МЕТОДЫ УВЕДОМЛЕНИЯ
    // ============================================================

    private fun notifyConnectionStateChanged(connected: Boolean, message: String) {
        listeners.forEach { it.onConnectionStateChanged(connected, message) }
    }

    private fun notifyConnectionError(error: ConnectionError, rawMessage: String?) {
        listeners.forEach { it.onConnectionError(error, rawMessage) }
        Log.e(TAG, "Connection error: ${error.message}")
    }

    private fun notifyNewMessage(text: String, sender: String, timestamp: String, senderId: String) {
        listeners.forEach { it.onNewMessage(text, sender, timestamp, senderId) }
    }

    private fun notifyClientsUpdated(clients: List<Map<String, String>>) {
        listeners.forEach { it.onClientsUpdated(clients) }
    }

    private fun notifyDialogListUpdated(dialogs: List<DialogInfo>, count: Int, limit: Int) {
        listeners.forEach {
            it.onDialogListUpdated(dialogs, count, limit)
        }
    }

    private fun notifyDialogCreated(dialogId: String, roomId: String, createdAt: String, autoCreated: Boolean) {
        listeners.forEach {
            it.onDialogCreated(dialogId, roomId, createdAt, autoCreated)
        }
    }

    private fun notifyDialogDeleted(dialogId: String) {
        listeners.forEach {
            it.onDialogDeleted(dialogId)
        }
    }

    private fun notifyDialogError(error: String, message: String) {
        listeners.forEach {
            it.onDialogError(error, message)
        }
    }

    // ============================================================
    // ПУБЛИЧНЫЕ МЕТОДЫ: ПОДКЛЮЧЕНИЕ
    // ============================================================

    fun connect(ip: String, port: String) {
        if (isConnected) {
            notifyConnectionStateChanged(true, "Уже подключено")
            return
        }
        if (isConnecting) {
            notifyConnectionStateChanged(false, "Уже идёт подключение")
            return
        }

        if (!isValidIp(ip)) {
            notifyConnectionStateChanged(false, "Неверный формат IP-адреса")
            return
        }

        if (!isValidPort(port)) {
            notifyConnectionStateChanged(false, "Порт должен быть от 1 до 65535")
            return
        }

        val url = "http://$ip:$port"
        Log.d(TAG, "Connecting to: $url")

        try {
            // ✅ Настройка опций подключения
            val opts = IO.Options()
            opts.transports = arrayOf("websocket")  // Только WebSocket
            opts.reconnection = false               // Без авто-переподключения
            opts.timeout = 10000                    // 10 секунд таймаут

            socket = IO.socket(url, opts)

            // ✅ Регистрируем ВСЕ обработчики событий
            socket?.on(Socket.EVENT_CONNECT, onConnect)
            socket?.on(Socket.EVENT_DISCONNECT, onDisconnect)
            socket?.on(Socket.EVENT_CONNECT_ERROR, onConnectError)
            socket?.on("connected", onConnected)
            socket?.on("new_message", onNewMessage)
            socket?.on("clients_updated", onClientsUpdated)

            // ✅ Обработчики для диалогов
            socket?.on("dialog_list_updated", onDialogListUpdated)
            socket?.on("dialog_created", onDialogCreated)
            socket?.on("dialog_deleted", onDialogDeleted)
            socket?.on("dialog_error", onDialogError)

            socket?.connect()

        } catch (e: URISyntaxException) {
            isConnecting = false
            Log.e(TAG, "Invalid URL", e)
            notifyConnectionError(ConnectionError.UnknownHost, e.message)
            notifyConnectionStateChanged(false, "Неверный формат адреса")
        } catch (e: Exception) {
            isConnecting = false
            Log.e(TAG, "Unexpected error", e)
            val error = ConnectionError.fromException(e)
            notifyConnectionError(error, e.message)
            notifyConnectionStateChanged(false, error.message)
        }
    }

    fun disconnect() {
        socket?.disconnect()
        socket = null
        isConnected = false
        isConnecting = false
        clientId = null
        currentRoom = null
        notifyConnectionStateChanged(false, "Отключено")
    }

    fun isConnected(): Boolean = isConnected
    fun getClientId(): String? = clientId
    fun getCurrentRoom(): String? = currentRoom

    // ============================================================
    // ПУБЛИЧНЫЕ МЕТОДЫ: СООБЩЕНИЯ
    // ============================================================

    fun sendMessage(text: String, clientType: String = "user") {
        if (!isConnected) {
            notifyConnectionStateChanged(false, "Нет соединения")
            return
        }

        val json = JSONObject()
        json.put("text", text)
        json.put("sender_id", clientId)
        json.put("client_type", clientType)
        json.put("room", currentRoom)

        socket?.emit("send_message", json)
        Log.d(TAG, "Message sent: $text")
    }

    // ============================================================
    // ПУБЛИЧНЫЕ МЕТОДЫ: ДИАЛОГИ
    // ============================================================

    fun getDialogs() {
        if (!isConnected) return
        val json = JSONObject().put("client_id", clientId)
        socket?.emit("get_dialogs", json)
    }

    fun createDialog() {
        if (!isConnected) {
            notifyConnectionError(ConnectionError.Unknown, "Нет соединения")
            return
        }
        val json = JSONObject().put("client_id", clientId)
        socket?.emit("create_dialog", json)
        Log.d(TAG, "Request to create dialog")
    }

    fun deleteDialog(dialogId: String) {
        if (!isConnected) return
        val json = JSONObject()
            .put("dialog_id", dialogId)
            .put("client_id", clientId)
        socket?.emit("delete_dialog", json)
        Log.d(TAG, "Request to delete dialog: $dialogId")
    }

    // ============================================================
    // ВСПОМОГАТЕЛЬНЫЕ ФУНКЦИИ: ВАЛИДАЦИЯ
    // ============================================================

    private fun isValidIp(ip: String): Boolean {
        val ipPattern = "^((25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\\.){3}" +
                "(25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)$"
        return ip.matches(ipPattern.toRegex())
    }

    private fun isValidPort(port: String): Boolean {
        return port.toIntOrNull()?.let { it in 1..65535 } ?: false
    }

    // ============================================================
    // ОБРАБОТЧИКИ СОБЫТИЙ: ПОДКЛЮЧЕНИЕ
    // ============================================================

    private val onConnect = Emitter.Listener {
        isConnecting = false
        isConnected = true
        notifyConnectionStateChanged(true, "Подключено")
        Log.d(TAG, "Socket.IO connected")
    }

    private val onDisconnect = Emitter.Listener {
        isConnecting = false
        isConnected = false
        clientId = null
        currentRoom = null
        notifyConnectionStateChanged(false, "Отключено")
        Log.d(TAG, "Socket.IO disconnected")
    }

    private val onConnectError = Emitter.Listener { args ->
        isConnecting = false
        isConnected = false

        val error = args.getOrNull(0)
        val errorMessage = error?.toString() ?: "Неизвестная ошибка"
        Log.e(TAG, "Connection error: $errorMessage")

        val connectionError = when {
            errorMessage.lowercase().contains("unknown host") -> ConnectionError.UnknownHost
            errorMessage.lowercase().contains("refused") -> ConnectionError.ConnectionRefused
            errorMessage.lowercase().contains("timeout") -> ConnectionError.Timeout
            errorMessage.lowercase().contains("xhr") ||
                    errorMessage.lowercase().contains("poll") -> ConnectionError.Timeout
            else -> ConnectionError.fromException(error as? Throwable ?: Exception(errorMessage))
        }

        notifyConnectionError(connectionError, errorMessage)

        if (connectionError.isCritical) {
            notifyConnectionStateChanged(false, connectionError.message)
        } else {
            notifyConnectionStateChanged(false, "Ошибка подключения")
        }
    }

    private val onConnected = Emitter.Listener { args ->
        try {
            Log.d(TAG, "=== 🎯 onConnected ВЫЗВАН ===")
            Log.d(TAG, "args count: ${args?.size ?: 0}")

            // ✅ Ищем JSONObject среди всех аргументов
            var jsonData: JSONObject? = null

            args?.forEachIndexed { index, arg ->
                Log.d(TAG, "  [$index] class: ${arg?.javaClass?.name}, value: $arg")

                when (arg) {
                    is JSONObject -> {
                        Log.d(TAG, "  ✓ Нашли JSONObject на позиции $index")
                        jsonData = arg
                    }
                    is String -> {
                        // Пробуем распарсить строку как JSON (если это не просто "connected")
                        if (arg.startsWith("{")) {
                            try {
                                Log.d(TAG, "  ✓ Пробуем парсить String как JSON")
                                jsonData = JSONObject(arg)
                            } catch (e: Exception) {
                                Log.w(TAG, "  ✗ Не удалось парсить строку: $arg")
                            }
                        }
                    }
                    is Map<*, *> -> {
                        Log.d(TAG, "  ✓ Нашли Map на позиции $index, конвертируем")
                        val json = JSONObject()
                        arg.forEach { (key, value) ->
                            if (key is String) json.put(key, value)
                        }
                        jsonData = json
                    }
                }
            }

            if (jsonData != null) {
                // ✅ Извлекаем данные
                clientId = jsonData?.optString("client_id", "")?.takeIf { it.isNotEmpty() }
                currentRoom = jsonData?.optString("room", "")?.takeIf { it.isNotEmpty() }

                Log.d(TAG, "🎉 PARSED: clientId=$clientId, room=$currentRoom")
            } else {
                Log.e(TAG, "❌ Не удалось найти JSON данные в аргументах")
            }

            Log.d(TAG, "=== 🎯 END onConnected ===")

        } catch (e: Exception) {
            Log.e(TAG, "❌ Error parsing connected event", e)
        }
    }

    // ============================================================
    // ОБРАБОТЧИКИ СОБЫТИЙ: СООБЩЕНИЯ
    // ============================================================

    private val onNewMessage = Emitter.Listener { args ->
        try {
            val data = args.getOrNull(0) as? JSONObject ?: return@Listener
            val text = data.getString("text")
            val sender = data.getString("sender")
            val timestamp = data.optString("timestamp", "")
            val senderId = data.optString("sender_id", "")

            listeners.forEach {
                it.onNewMessage(text, sender, timestamp, senderId)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing message", e)
        }
    }

    private val onClientsUpdated = Emitter.Listener { args ->
        try {
            val data = args.getOrNull(0) as? JSONObject ?: return@Listener
            val clientsArray = data.getJSONArray("clients")
            val clientsList = mutableListOf<Map<String, String>>()

            for (i in 0 until clientsArray.length()) {
                val client = clientsArray.getJSONObject(i)
                clientsList.add(mapOf(
                    "id" to client.getString("id"),
                    "name" to client.getString("name")
                ))
            }
            notifyClientsUpdated(clientsList)
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing clients", e)
        }
    }

    // ============================================================
    // ОБРАБОТЧИКИ СОБЫТИЙ: ДИАЛОГИ
    // ============================================================

    private val onDialogListUpdated = Emitter.Listener { args ->
        try {
            val data = args.getOrNull(0) as? JSONObject ?: return@Listener
            val dialogsArray = data.getJSONArray("dialogs")
            val count = data.optInt("count", 0)
            val limit = data.optInt("limit", 10)

            val dialogList = mutableListOf<DialogInfo>()
            for (i in 0 until dialogsArray.length()) {
                val dialog = dialogsArray.getJSONObject(i)
                dialogList.add(
                    DialogInfo(
                        dialogId = dialog.optString("dialog_id", ""),
                        roomId = dialog.optString("room_id", ""),
                        createdAt = dialog.optString("created_at", ""),
                        lastMessage = dialog.optString("last_message", ""),
                        messageCount = dialog.optInt("message_count", 0)
                    )
                )
            }

            notifyDialogListUpdated(dialogList, count, limit)

        } catch (e: Exception) {
            Log.e(TAG, "Error parsing dialog list", e)
        }
    }

    private val onDialogCreated = Emitter.Listener { args ->
        try {
            val data = args.getOrNull(0) as? JSONObject ?: return@Listener
            val dialogId = data.optString("dialog_id", "")
            val roomId = data.optString("room_id", "")
            val createdAt = data.optString("created_at", "")
            val autoCreated = data.optBoolean("auto_created", false)

            notifyDialogCreated(dialogId, roomId, createdAt, autoCreated)

        } catch (e: Exception) {
            Log.e(TAG, "Error parsing dialog created", e)
        }
    }

    private val onDialogDeleted = Emitter.Listener { args ->
        try {
            val data = args.getOrNull(0) as? JSONObject ?: return@Listener
            val dialogId = data.optString("dialog_id", "")

            notifyDialogDeleted(dialogId)

        } catch (e: Exception) {
            Log.e(TAG, "Error parsing dialog deleted", e)
        }
    }

    private val onDialogError = Emitter.Listener { args ->
        try {
            val data = args.getOrNull(0) as? JSONObject ?: return@Listener
            val error = data.optString("error", "")
            val message = data.optString("message", "")

            notifyDialogError(error, message)

        } catch (e: Exception) {
            Log.e(TAG, "Error parsing dialog error", e)
        }
    }

    // ============================================================
    // ОЧИСТКА
    // ============================================================

    fun cleanup() {
        disconnect()
        listeners.clear()
    }
}