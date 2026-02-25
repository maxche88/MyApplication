package com.example.myapplication

/**
 * Классификация ошибок подключения для понятных сообщений пользователю
 */
sealed class ConnectionError(
    val message: String,      // Понятное сообщение
    val isCritical: Boolean   // Показывать ли Toast
) {
    // ✅ Критические ошибки (показываем пользователю)
    object UnknownHost : ConnectionError("Неверный IP-адрес сервера", true)
    object ConnectionRefused : ConnectionError("Сервер не отвечает. Проверьте, запущен ли Flask", true)
    object Timeout : ConnectionError("Превышено время подключения. Проверьте сеть и брандмауэр", true)
    object NetworkUnavailable : ConnectionError("Нет подключения к интернету", true)
    object InvalidPort : ConnectionError("Неверный номер порта", true)

    // ⚠️ Некритические (только в лог)
    object Unknown : ConnectionError("Ошибка подключения", false)

    companion object {
        /**
         * Классифицирует исключение в тип ошибки
         */
        fun fromException(exception: Throwable): ConnectionError {
            val message = exception.message?.lowercase() ?: ""

            return when {
                // Неверный IP-адрес
                exception is java.net.UnknownHostException -> UnknownHost

                // Порт неверный
                message.contains("port") && message.contains("invalid") -> InvalidPort

                // Сервер не запущен или порт закрыт
                exception is java.net.ConnectException ||
                        message.contains("connection refused") -> ConnectionRefused

                // Таймаут сети
                exception is java.net.SocketTimeoutException ||
                        message.contains("timeout") ||
                        message.contains("timed out") -> Timeout

                // XHR Poll Error (проблемы с транспортом)
                message.contains("xhr") && message.contains("poll") -> Timeout

                // Нет сети
                message.contains("network") && message.contains("unavailable") -> NetworkUnavailable

                // EngineIO ошибки
                message.contains("engineio") -> {
                    when {
                        message.contains("timeout") -> Timeout
                        message.contains("refused") -> ConnectionRefused
                        else -> Timeout
                    }
                }

                // Всё остальное
                else -> Unknown
            }
        }
    }
}