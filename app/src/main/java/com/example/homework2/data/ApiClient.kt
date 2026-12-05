package com.example.homework2.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.DataOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

interface TokenStore {
    fun getToken(): String?
    fun saveToken(token: String?)
}

class InMemoryTokenStore : TokenStore {
    private var token: String? = null
    override fun getToken(): String? = token
    override fun saveToken(token: String?) {
        this.token = token
    }
}

class PrefsTokenStore(context: Context) : TokenStore {
    private val prefs = context.getSharedPreferences("digital_verify_prefs", Context.MODE_PRIVATE)
    override fun getToken(): String? = prefs.getString("auth_token", null)
    override fun saveToken(token: String?) {
        prefs.edit().apply {
            if (token.isNullOrBlank()) remove("auth_token") else putString("auth_token", token)
        }.apply()
    }
}

data class AuthResult(
    val success: Boolean,
    val token: String = "",
    val userId: Long = 0L,
    val fullName: String = "",
    val username: String = "",
    val email: String = "",
    val kycStatus: String = "NOT_STARTED",
    val errorMessage: String = ""
)

data class KycStatusResult(
    val success: Boolean,
    val kycStatus: String = "NOT_STARTED",
    val latestCaseStatus: String = "",
    val decisionNotes: String = "",
    val errorMessage: String = ""
)

data class NotificationItem(
    val id: Long,
    val title: String,
    val message: String,
    val category: String,
    val isRead: Boolean,
    val createdAt: String
)

data class KycSubmitResult(
    val success: Boolean,
    val caseId: Long = 0L,
    val errorMessage: String = ""
)

class ApiClient(
    private val context: Context?,
    private val baseUrl: String = overrideBaseUrl ?: BASE_URL,
    private val tokenStore: TokenStore = context?.let { PrefsTokenStore(it) } ?: InMemoryTokenStore()
) {

    companion object {
        // 10.0.2.2 apunta al localhost del PC desde el emulador de Android Studio.
        // Si pruebas en un dispositivo fisico en la misma red Wi-Fi, cambia por la IP local de tu PC.
        const val BASE_URL = "http://192.168.40.26:8080/api"

        @Volatile
        var overrideBaseUrl: String? = null
    }

    fun getToken(): String? = tokenStore.getToken()

    fun saveToken(token: String?) = tokenStore.saveToken(token)

    suspend fun login(email: String, password: String): AuthResult = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("email", email.trim())
            put("password", password)
        }
        val (code, json) = requestJson("POST", "/auth/login", body, includeAuth = false)
        if (code in 200..299 && json.optBoolean("success", false)) {
            val token = json.optString("token", "")
            saveToken(token)
            AuthResult(
                success = true,
                token = token,
                userId = json.optLong("userId", 0L),
                fullName = json.optString("fullName", ""),
                username = json.optString("username", email.substringBefore("@")),
                email = json.optString("email", email),
                kycStatus = json.optString("kycStatus", "PENDING")
            )
        } else {
            AuthResult(
                success = false,
                errorMessage = json.optString("message", "Error de autenticación ($code)")
            )
        }
    }

    suspend fun register(
        username: String,
        fullName: String,
        email: String,
        password: String,
        dob: String
    ): AuthResult = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("username", username.trim())
            put("fullName", fullName.trim())
            put("email", email.trim())
            put("password", password)
            put("confirmPassword", password)
            if (dob.isNotBlank()) put("dob", dob.trim())
            put("termsAccepted", true)
        }
        val (code, json) = requestJson("POST", "/auth/register", body, includeAuth = false)
        if (code in 200..299 && json.optBoolean("success", false)) {
            AuthResult(
                success = true,
                userId = json.optLong("userId", 0L),
                fullName = json.optString("fullName", fullName),
                username = json.optString("username", username),
                email = json.optString("email", email),
                kycStatus = json.optString("kycStatus", "PENDING")
            )
        } else {
            AuthResult(
                success = false,
                errorMessage = extractFirstError(json, "Error al registrar ($code)")
            )
        }
    }

    suspend fun getKycStatus(): KycStatusResult = withContext(Dispatchers.IO) {
        val (code, json) = requestJson("GET", "/kyc/status", null, includeAuth = true)
        if (code in 200..299 && json.optBoolean("success", false)) {
            val latest = json.optJSONObject("latestCase")
            KycStatusResult(
                success = true,
                kycStatus = json.optStringOrEmpty("kycStatus", "NOT_STARTED"),
                latestCaseStatus = latest?.optStringOrEmpty("status") ?: "",
                decisionNotes = latest?.optStringOrEmpty("decisionNotes") ?: ""
            )
        } else {
            KycStatusResult(
                success = false,
                errorMessage = json.optStringOrEmpty("message", "Error obteniendo estado ($code)")
            )
        }
    }

    suspend fun submitKyc(
        documentType: String = "Cédula de Ciudadanía",
        documentNumber: String = "1020849214",
        birthDate: String = "1997-04-12",
        address: String = "Cra 15 #85-32, Bogotá D.C.",
        phone: String = "+57 312 458 9921"
    ): KycSubmitResult = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("documentType", documentType)
            put("documentNumber", documentNumber)
            put("birthDate", birthDate)
            put("address", address)
            put("phone", phone)
        }
        val (code, json) = requestJson("POST", "/kyc/submit", body, includeAuth = true)
        if (code in 200..299 && json.optBoolean("success", false)) {
            val caseObj = json.optJSONObject("case")
            KycSubmitResult(
                success = true,
                caseId = caseObj?.optLong("id", 0L) ?: 0L
            )
        } else {
            KycSubmitResult(
                success = false,
                errorMessage = extractFirstError(json, "Error al enviar solicitud KYC ($code)")
            )
        }
    }

    suspend fun uploadDocumentFromUri(
        caseId: Long,
        documentType: String,
        uri: Uri
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val ctx = context ?: return@withContext Pair(false, "Contexto no disponible")
        val resolver = ctx.contentResolver
        val fileName = getFileName(uri) ?: "${documentType.lowercase()}.jpg"
        val mimeType = resolver.getType(uri) ?: "image/jpeg"
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return@withContext Pair(false, "No se pudo leer el archivo $fileName")
        uploadDocumentBytes(caseId, documentType, fileName, mimeType, bytes)
    }

    suspend fun uploadDocumentBytes(
        caseId: Long,
        documentType: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val boundary = "----DigitalVerifyBoundary${UUID.randomUUID()}"
        val url = URL("$baseUrl/upload")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 10000
            readTimeout = 15000
            setRequestProperty("bypass-tunnel-reminder", "true")
            setRequestProperty("Bypass-Tunnel-Reminder", "true")
            setRequestProperty("ngrok-skip-browser-warning", "true")
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            getToken()?.let { setRequestProperty("Authorization", "Bearer $it") }
        }

        try {
            DataOutputStream(conn.outputStream).use { out ->
                fun writeField(name: String, value: String) {
                    out.writeBytes("--$boundary\r\n")
                    out.writeBytes("Content-Disposition: form-data; name=\"$name\"\r\n\r\n")
                    out.writeBytes("$value\r\n")
                }

                writeField("caseId", caseId.toString())
                writeField("documentType", documentType)

                out.writeBytes("--$boundary\r\n")
                out.writeBytes("Content-Disposition: form-data; name=\"file\"; filename=\"$fileName\"\r\n")
                out.writeBytes("Content-Type: $mimeType\r\n\r\n")
                out.write(bytes)
                out.writeBytes("\r\n--$boundary--\r\n")
                out.flush()
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: "{}"
            val json = runCatching { JSONObject(text) }.getOrDefault(JSONObject())
            if (code in 200..299 && json.optBoolean("success", false)) {
                Pair(true, fileName)
            } else {
                Pair(false, json.optString("message", "Error subiendo $fileName ($code)"))
            }
        } catch (e: Exception) {
            Pair(false, e.message ?: "Error de red al subir documento")
        } finally {
            conn.disconnect()
        }
    }

    suspend fun getNotifications(): List<NotificationItem> = withContext(Dispatchers.IO) {
        val (code, arr) = requestJsonArray("GET", "/notifications")
        if (code !in 200..299) return@withContext emptyList()
        val list = mutableListOf<NotificationItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            list.add(
                NotificationItem(
                    id = obj.optLong("id", 0L),
                    title = obj.optString("title", ""),
                    message = obj.optString("message", ""),
                    category = obj.optString("category", "INFO"),
                    isRead = obj.optBoolean("read", obj.optBoolean("isRead", false)),
                    createdAt = obj.optString("createdAt", "")
                )
            )
        }
        list
    }

    suspend fun markAllNotificationsRead(): Boolean = withContext(Dispatchers.IO) {
        val (code, _) = requestJson("POST", "/notifications/mark-all-read", JSONObject(), includeAuth = true)
        code in 200..299
    }

    suspend fun markNotificationRead(id: Long): Boolean = withContext(Dispatchers.IO) {
        val (code, json) = requestJson("POST", "/notifications/$id/read", JSONObject(), includeAuth = true)
        code in 200..299 && json.optBoolean("success", false)
    }

    suspend fun dismissNotification(id: Long): Boolean = withContext(Dispatchers.IO) {
        val (code, json) = requestJson("POST", "/notifications/$id/dismiss", JSONObject(), includeAuth = true)
        code in 200..299 && json.optBoolean("success", false)
    }

    suspend fun health(): Pair<Boolean, JSONObject> = withContext(Dispatchers.IO) {
        val (code, json) = requestJson("GET", "/health", null, includeAuth = false)
        Pair(code in 200..299, json)
    }

    suspend fun loginEmployee(email: String, password: String): AuthResult = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("email", email.trim())
            put("password", password)
        }
        val (code, json) = requestJson("POST", "/auth/employee/login", body, includeAuth = false)
        if (code in 200..299 && json.optBoolean("success", false)) {
            val token = json.optString("token", "")
            saveToken(token)
            AuthResult(
                success = true,
                token = token,
                userId = json.optLong("userId", 0L),
                fullName = json.optString("fullName", ""),
                username = json.optString("username", email.substringBefore("@")),
                email = json.optString("email", email),
                kycStatus = "APPROVED"
            )
        } else {
            AuthResult(success = false, errorMessage = json.optString("message", "Error ($code)"))
        }
    }

    suspend fun getMe(): Pair<Boolean, JSONObject> = withContext(Dispatchers.IO) {
        val (code, json) = requestJson("GET", "/auth/me", null, includeAuth = true)
        Pair(code in 200..299 && json.optBoolean("success", false), json)
    }

    suspend fun getPlayerProfile(): Pair<Boolean, JSONObject> = withContext(Dispatchers.IO) {
        val (code, json) = requestJson("GET", "/player/profile", null, includeAuth = true)
        Pair(code in 200..299 && json.optBoolean("success", false), json)
    }

    suspend fun updatePlayerProfile(
        fullName: String,
        phone: String,
        country: String,
        username: String = ""
    ): Pair<Boolean, JSONObject> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("fullName", fullName)
            put("phone", phone)
            put("country", country)
            if (username.isNotBlank()) put("username", username)
        }
        val (code, json) = requestJson("PUT", "/player/profile", body, includeAuth = true)
        Pair(code in 200..299 && json.optBoolean("success", false), json)
    }

    suspend fun updatePlayerSettings(
        language: String,
        timezone: String,
        queueAlertsEnabled: Boolean
    ): Pair<Boolean, JSONObject> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("language", language)
            put("timezone", timezone)
            put("queueAlertsEnabled", queueAlertsEnabled)
        }
        val (code, json) = requestJson("PUT", "/player/settings", body, includeAuth = true)
        Pair(code in 200..299 && json.optBoolean("success", false), json)
    }

    suspend fun updatePlayerPassword(
        currentPassword: String,
        newPassword: String,
        confirmPassword: String
    ): Pair<Boolean, JSONObject> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("currentPassword", currentPassword)
            put("newPassword", newPassword)
            put("confirmPassword", confirmPassword)
        }
        val (code, json) = requestJson("PUT", "/player/password", body, includeAuth = true)
        Pair(code in 200..299 && json.optBoolean("success", false), json)
    }

    suspend fun getPlayerBets(status: String = ""): Pair<Boolean, JSONObject> = withContext(Dispatchers.IO) {
        val query = if (status.isNotBlank()) "?status=$status" else ""
        val (code, json) = requestJson("GET", "/player/bets$query", null, includeAuth = true)
        Pair(code in 200..299 && json.optBoolean("success", false), json)
    }

    suspend fun getCases(status: String = "", search: String = ""): Pair<Boolean, JSONArray> = withContext(Dispatchers.IO) {
        val params = mutableListOf<String>()
        if (status.isNotBlank()) params.add("status=$status")
        if (search.isNotBlank()) params.add("search=$search")
        val qs = if (params.isEmpty()) "" else "?${params.joinToString("&")}"
        val (code, arr) = requestJsonArray("GET", "/cases$qs")
        Pair(code in 200..299, arr)
    }

    suspend fun getCaseById(id: Long): Pair<Boolean, JSONObject> = withContext(Dispatchers.IO) {
        val (code, json) = requestJson("GET", "/cases/$id", null, includeAuth = true)
        Pair(code in 200..299, json)
    }

    suspend fun assignCase(id: Long, operatorName: String): Pair<Boolean, JSONObject> = withContext(Dispatchers.IO) {
        val body = JSONObject().put("operatorName", operatorName)
        val (code, json) = requestJson("POST", "/cases/$id/assign", body, includeAuth = true)
        Pair(code in 200..299 && json.optBoolean("success", false), json)
    }

    suspend fun makeCaseDecision(
        id: Long,
        status: String,
        verificationDecision: String,
        accountStatusDecision: String,
        decisionNotes: String
    ): Pair<Boolean, JSONObject> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("status", status)
            put("verificationDecision", verificationDecision)
            put("accountStatusDecision", accountStatusDecision)
            put("decisionNotes", decisionNotes)
        }
        val (code, json) = requestJson("POST", "/cases/$id/decision", body, includeAuth = true)
        Pair(code in 200..299 && json.optBoolean("success", false), json)
    }

    suspend fun requestAdditionalDoc(id: Long, note: String): Pair<Boolean, JSONObject> = withContext(Dispatchers.IO) {
        val body = JSONObject().put("note", note)
        val (code, json) = requestJson("POST", "/cases/$id/request-doc", body, includeAuth = true)
        Pair(code in 200..299 && json.optBoolean("success", false), json)
    }

    suspend fun getDashboardStats(): Pair<Boolean, JSONObject> = withContext(Dispatchers.IO) {
        val (code, json) = requestJson("GET", "/stats/dashboard", null, includeAuth = true)
        Pair(code in 200..299, json)
    }

    suspend fun getAuditLogs(): Pair<Boolean, JSONArray> = withContext(Dispatchers.IO) {
        val (code, arr) = requestJsonArray("GET", "/audit-logs")
        Pair(code in 200..299, arr)
    }

    suspend fun getActivityLogs(): Pair<Boolean, JSONArray> = withContext(Dispatchers.IO) {
        val (code, arr) = requestJsonArray("GET", "/activity-logs")
        Pair(code in 200..299, arr)
    }

    suspend fun getMonthlyReport(originMonth: String = "", compMonth: String = "", goal: Int = 20): Pair<Boolean, JSONObject> =
        withContext(Dispatchers.IO) {
            val params = mutableListOf("goal=$goal")
            if (originMonth.isNotBlank()) params.add("originMonth=$originMonth")
            if (compMonth.isNotBlank()) params.add("compMonth=$compMonth")
            val (code, json) = requestJson("GET", "/reports/monthly?${params.joinToString("&")}", null, includeAuth = true)
            Pair(code in 200..299 && json.optBoolean("success", false), json)
        }

    suspend fun exportReportsCsv(): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        requestText("GET", "/reports/export.csv")
    }

    suspend fun updateEmployeeSettings(
        language: String,
        timezone: String,
        queueAlertsEnabled: Boolean
    ): Pair<Boolean, JSONObject> = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("language", language)
            put("timezone", timezone)
            put("queueAlertsEnabled", queueAlertsEnabled)
        }
        val (code, json) = requestJson("PUT", "/employee/settings", body, includeAuth = true)
        Pair(code in 200..299 && json.optBoolean("success", false), json)
    }

    suspend fun viewDocumentBytes(id: Long): Pair<Boolean, ByteArray> = withContext(Dispatchers.IO) {
        requestRawBytes("GET", "/documents/$id/view")
    }

    suspend fun downloadDocumentBytes(id: Long): Pair<Boolean, ByteArray> = withContext(Dispatchers.IO) {
        requestRawBytes("GET", "/documents/$id/download")
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        runCatching { requestJson("POST", "/auth/logout", JSONObject(), includeAuth = true) }
        saveToken(null)
    }

    private fun getFileName(uri: Uri): String? {
        val ctx = context ?: return uri.lastPathSegment?.substringAfterLast('/')
        if (uri.scheme == "content") {
            ctx.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx)
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun extractFirstError(json: JSONObject, fallback: String): String {
        val errors = json.optJSONObject("errors")
        if (errors != null) {
            val keys = errors.keys()
            if (keys.hasNext()) {
                return errors.optString(keys.next(), fallback)
            }
        }
        return json.optString("message", fallback)
    }

    private fun JSONObject.optStringOrEmpty(key: String, fallback: String = ""): String {
        if (isNull(key)) return fallback
        val value = optString(key, fallback)
        return if (value.equals("null", ignoreCase = true) && fallback != "null") fallback else value
    }

    private fun requestJson(
        method: String,
        path: String,
        body: JSONObject?,
        includeAuth: Boolean
    ): Pair<Int, JSONObject> {
        return try {
            val conn = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
                requestMethod = method
                useCaches = false
                connectTimeout = 15000
                readTimeout = 20000
                setRequestProperty("bypass-tunnel-reminder", "true")
                setRequestProperty("Bypass-Tunnel-Reminder", "true")
                setRequestProperty("ngrok-skip-browser-warning", "true")
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("Accept", "application/json")
                if (includeAuth) {
                    getToken()?.let { setRequestProperty("Authorization", "Bearer $it") }
                }
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                }
            }
            if (body != null) {
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: "{}"
            Log.d("ApiClient", "Request $method $path -> Code: $code, Body: $text")
            conn.disconnect()
            val parsed = runCatching { JSONObject(text) }.getOrElse {
                JSONObject().apply {
                    put("success", false)
                    put("message", "Respuesta inválida del servidor ($code)")
                }
            }
            Pair(code, parsed)
        } catch (e: Exception) {
            Pair(0, JSONObject().apply { put("message", e.message ?: "No se pudo conectar al servidor") })
        }
    }

    private fun requestJsonArray(method: String, path: String): Pair<Int, JSONArray> {
        return try {
            val conn = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
                requestMethod = method
                useCaches = false
                connectTimeout = 15000
                readTimeout = 20000
                setRequestProperty("bypass-tunnel-reminder", "true")
                setRequestProperty("Bypass-Tunnel-Reminder", "true")
                setRequestProperty("ngrok-skip-browser-warning", "true")
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("Accept", "application/json")
                getToken()?.let { setRequestProperty("Authorization", "Bearer $it") }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: "[]"
            conn.disconnect()
            Pair(code, runCatching { JSONArray(text) }.getOrDefault(JSONArray()))
        } catch (e: Exception) {
            Pair(0, JSONArray())
        }
    }

    private fun requestText(method: String, path: String): Pair<Boolean, String> {
        return try {
            val conn = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
                requestMethod = method
                useCaches = false
                connectTimeout = 15000
                readTimeout = 20000
                setRequestProperty("bypass-tunnel-reminder", "true")
                setRequestProperty("Bypass-Tunnel-Reminder", "true")
                setRequestProperty("ngrok-skip-browser-warning", "true")
                getToken()?.let { setRequestProperty("Authorization", "Bearer $it") }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
            conn.disconnect()
            Pair(code in 200..299, text)
        } catch (e: Exception) {
            Pair(false, e.message ?: "")
        }
    }

    private fun requestRawBytes(method: String, path: String): Pair<Boolean, ByteArray> {
        return try {
            val conn = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
                requestMethod = method
                useCaches = false
                connectTimeout = 15000
                readTimeout = 20000
                setRequestProperty("bypass-tunnel-reminder", "true")
                setRequestProperty("Bypass-Tunnel-Reminder", "true")
                setRequestProperty("ngrok-skip-browser-warning", "true")
                getToken()?.let { setRequestProperty("Authorization", "Bearer $it") }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
            conn.disconnect()
            Pair(code in 200..299, bytes)
        } catch (e: Exception) {
            Pair(false, ByteArray(0))
        }
    }
}
