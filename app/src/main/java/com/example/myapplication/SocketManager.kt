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

    interface SocketListener {
        fun onConnectionStateChanged(connected: Boolean, message: String)
        fun onNewMessage(text: String, sender: String, timestamp: String, senderId: String)
        fun onClientsUpdated(clients: List<Map<String, String>>)
        fun onConnectionError(error: ConnectionError, rawMessage: String?)
    }

    private val listeners = mutableListOf<SocketListener>()

    fun addListener(listener: SocketListener) {
        listeners.add(listener)
    }

    fun removeListener(listener: SocketListener) {
        listeners.remove(listener)
    }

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
            val opts = IO.Options()
            opts.transports = arrayOf("websocket")
            opts.reconnection = false
            opts.timeout = 10000

            socket = IO.socket(url, opts)

            socket?.on(Socket.EVENT_CONNECT, onConnect)
            socket?.on(Socket.EVENT_DISCONNECT, onDisconnect)
            socket?.on(Socket.EVENT_CONNECT_ERROR, onConnectError)
            socket?.on("new_message", onNewMessage)
            socket?.on("connected", onConnected)
            socket?.on("clients_updated", onClientsUpdated)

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

    fun isConnected(): Boolean = isConnected
    fun getClientId(): String? = clientId
    fun getCurrentRoom(): String? = currentRoom

    // ============================================================
    // ВСПОМОГАТЕЛЬНЫЕ ФУНКЦИИ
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
    // ОБРАБОТЧИКИ СОБЫТИЙ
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
            val firstArg = args?.getOrNull(0)

            val jsonData = when (firstArg) {
                is JSONObject -> firstArg
                is String -> JSONObject(firstArg)
                is Map<*, *> -> {
                    val json = JSONObject()
                    firstArg.forEach { (key, value) ->
                        if (key is String) json.put(key, value)
                    }
                    json
                }
                is org.json.JSONArray -> {
                    if (firstArg.length() > 0) firstArg.get(0) as? JSONObject else null
                }
                else -> null
            }

            clientId = jsonData?.optString("client_id", "")?.takeIf { it.isNotEmpty() }
            currentRoom = jsonData?.optString("room", "")?.takeIf { it.isNotEmpty() }

            Log.d(TAG, "Client ID: $clientId")
            Log.d(TAG, "Room: $currentRoom")

        } catch (e: Exception) {
            Log.e(TAG, "Error parsing connected event", e)
        }
    }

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

    fun cleanup() {
        disconnect()
        listeners.clear()
    }
}