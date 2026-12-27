package com.dendra.app.data.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Error del servidor con un mensaje que se le puede mostrar al usuario. */
class ServerException(message: String) : IOException(message)

/** Cliente HTTP del servidor de Dendra (backend/): guarda la cuenta cifrada del panel web. */
class ServerClient(private val baseUrl: () -> String) {

    suspend fun call(method: String, path: String, body: JSONObject?): JSONObject =
        withContext(Dispatchers.IO) {
            val base = baseUrl().trimEnd('/')
            if (base.isBlank()) throw ServerException("Falta configurar el servidor")
            val conn = (URL(base + path).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 10_000
                readTimeout = 20_000
                setRequestProperty("Accept", "application/json")
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
            }
            try {
                if (body != null) conn.outputStream.use { it.write(body.toString().toByteArray()) }
                val code = conn.responseCode
                val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                val json = runCatching { JSONObject(text) }.getOrElse { JSONObject() }
                if (code !in 200..299) throw ServerException(json.optString("error").ifBlank { "Error $code del servidor" })
                json
            } finally {
                conn.disconnect()
            }
        }
}
