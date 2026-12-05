package com.example.homework2

import com.example.homework2.data.ApiClient
import com.example.homework2.data.InMemoryTokenStore
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicBoolean

class ApiClientConnectionTest {

    private lateinit var server: LocalHttpServer
    private lateinit var baseUrl: String
    private lateinit var tokenStore: InMemoryTokenStore
    private lateinit var apiClient: ApiClient

    private val calledEndpoints = CopyOnWriteArraySet<String>()
    @Volatile
    private var lastAuthHeader: String? = null
    @Volatile
    private var lastUploadBody: String = ""

    @Before
    fun setUp() {
        server = LocalHttpServer { req ->
            lastAuthHeader = req.headers["authorization"]
            calledEndpoints.add("${req.method} ${req.path}")

            when {
                req.path == "/api/health" ->
                    jsonResponse(200, JSONObject().put("status", "UP").toString())

                req.path == "/api/auth/register" -> {
                    val bodyJson = JSONObject(req.bodyText())
                    val res = JSONObject().apply {
                        put("success", true)
                        put("userId", 11L)
                        put("username", bodyJson.optString("username"))
                        put("fullName", bodyJson.optString("fullName"))
                        put("email", bodyJson.optString("email"))
                        put("kycStatus", "PENDING")
                    }
                    jsonResponse(201, res.toString())
                }

                req.path == "/api/auth/login" -> {
                    val bodyJson = JSONObject(req.bodyText())
                    if (bodyJson.optString("email") == "carlos.mendoza@email.com" &&
                        bodyJson.optString("password") == "password123"
                    ) {
                        val res = JSONObject().apply {
                            put("success", true)
                            put("token", "hmac.player.token")
                            put("userId", 1L)
                            put("fullName", "Carlos Mendoza")
                            put("username", "carlos_m99")
                            put("email", bodyJson.optString("email"))
                            put("kycStatus", "IN_REVIEW")
                        }
                        jsonResponse(200, res.toString())
                    } else {
                        jsonResponse(
                            401,
                            JSONObject().put("success", false).put("message", "Credenciales incorrectas.").toString()
                        )
                    }
                }

                req.path == "/api/auth/employee/login" -> {
                    val bodyJson = JSONObject(req.bodyText())
                    if (bodyJson.optString("email") == "paola.castro@control-desk.com") {
                        val res = JSONObject().apply {
                            put("success", true)
                            put("token", "hmac.employee.token")
                            put("userId", 7L)
                            put("fullName", "Paola Castro")
                            put("role", "EMPLOYEE")
                        }
                        jsonResponse(200, res.toString())
                    } else {
                        jsonResponse(
                            403,
                            JSONObject().put("success", false).put("message", "Acceso denegado").toString()
                        )
                    }
                }

                req.path == "/api/auth/me" ->
                    jsonResponse(
                        200,
                        JSONObject().put("success", true).put("user", JSONObject().put("username", "carlos_m99")).toString()
                    )

                req.path == "/api/auth/logout" ->
                    jsonResponse(200, JSONObject().put("success", true).toString())

                req.path == "/api/player/profile" -> {
                    if (req.method == "PUT") {
                        val bodyJson = JSONObject(req.bodyText())
                        jsonResponse(200, JSONObject().put("success", true).put("profile", bodyJson).toString())
                    } else {
                        jsonResponse(
                            200,
                            JSONObject().put("success", true).put("profile", JSONObject().put("username", "carlos_m99")).toString()
                        )
                    }
                }

                req.path == "/api/player/settings" ->
                    jsonResponse(
                        200,
                        JSONObject().put("success", true).put("settings", JSONObject().put("language", "es")).toString()
                    )

                req.path == "/api/player/password" ->
                    jsonResponse(200, JSONObject().put("success", true).toString())

                req.path == "/api/player/bets" ->
                    jsonResponse(200, JSONObject().put("success", true).put("bets", JSONArray()).toString())

                req.path == "/api/kyc/submit" -> {
                    val res = JSONObject().put("success", true).put("case", JSONObject().put("id", 99L).put("status", "pending"))
                    jsonResponse(201, res.toString())
                }

                req.path == "/api/kyc/status" -> {
                    val latest = JSONObject().put("id", 42L).put("status", "action_required").put("decisionNotes", "Upload clearer ID")
                    jsonResponse(
                        200,
                        JSONObject().put("success", true).put("kycStatus", "ACTION_REQUIRED").put("latestCase", latest).toString()
                    )
                }

                req.path.startsWith("/api/cases") -> {
                    when {
                        req.path.endsWith("/assign") ->
                            jsonResponse(200, JSONObject().put("success", true).toString())
                        req.path.endsWith("/decision") ->
                            jsonResponse(200, JSONObject().put("success", true).put("status", "approved").toString())
                        req.path.endsWith("/request-doc") ->
                            jsonResponse(200, JSONObject().put("success", true).put("status", "action_required").toString())
                        req.path == "/api/cases" ->
                            jsonResponse(
                                200,
                                JSONArray().put(JSONObject().put("id", 1L).put("playerName", "carlos_m99")).toString()
                            )
                        else ->
                            jsonResponse(
                                200,
                                JSONObject().put("case", JSONObject().put("id", 1L))
                                    .put("documents", JSONArray())
                                    .put("seguimiento", JSONArray())
                                    .toString()
                            )
                    }
                }

                req.path == "/api/stats/dashboard" ->
                    jsonResponse(200, JSONObject().put("totalCases", 11).put("pendingCases", 3).toString())

                req.path == "/api/audit-logs" ->
                    jsonResponse(200, JSONArray().put(JSONObject().put("action", "Assigned Case")).toString())

                req.path == "/api/activity-logs" ->
                    jsonResponse(200, JSONArray().put(JSONObject().put("tipoEvento", "APROBACIÓN_EXPEDIENTE")).toString())

                req.path == "/api/reports/monthly" ->
                    jsonResponse(200, JSONObject().put("success", true).put("report", JSONObject().put("goal", 20)).toString())

                req.path == "/api/reports/export.csv" -> {
                    val csv = "ID,CaseNumber,PlayerName\n1,DV-1024,carlos_m99\n".toByteArray(Charsets.UTF_8)
                    LocalHttpResponse(200, "text/csv; charset=utf-8", csv)
                }

                req.path == "/api/employee/settings" ->
                    jsonResponse(200, JSONObject().put("success", true).toString())

                req.path.startsWith("/api/notifications") -> {
                    when {
                        req.path.endsWith("/read") ||
                            req.path.endsWith("/dismiss") ||
                            req.path.endsWith("/mark-all-read") ->
                            jsonResponse(200, JSONObject().put("success", true).toString())
                        else -> {
                            val arr = JSONArray().put(
                                JSONObject()
                                    .put("id", 1L)
                                    .put("title", "Verificación KYC en Proceso")
                                    .put("message", "En revisión")
                                    .put("category", "INFO")
                                    .put("read", false)
                                    .put("createdAt", "2026-11-26")
                            )
                            jsonResponse(200, arr.toString())
                        }
                    }
                }

                req.path == "/api/upload" -> {
                    lastUploadBody = req.bodyText()
                    jsonResponse(200, JSONObject().put("success", true).put("documentId", 7L).toString())
                }

                req.path.startsWith("/api/documents") -> {
                    val bytes = byteArrayOf(0x25, 0x50, 0x44, 0x46) // %PDF
                    LocalHttpResponse(200, "application/pdf", bytes)
                }

                else -> jsonResponse(404, JSONObject().put("success", false).toString())
            }
        }
        server.start()
        baseUrl = "http://127.0.0.1:${server.port}/api"
        tokenStore = InMemoryTokenStore()
        apiClient = ApiClient(context = null, baseUrl = baseUrl, tokenStore = tokenStore)
    }

    @After
    fun tearDown() {
        server.stop()
    }

    @Test
    fun allThirtyOneNodeJsEndpoints_connectAndRespondProperly() = runBlocking {
        // 1. Health
        val (healthOk, healthJson) = apiClient.health()
        assertTrue(healthOk)
        assertEquals("UP", healthJson.optString("status"))

        // 2-6. Auth endpoints
        val regRes = apiClient.register("nuevo_user", "Nuevo User", "nuevo@email.com", "Password123", "1998-05-10")
        assertTrue(regRes.success)
        assertEquals("nuevo_user", regRes.username)

        val badLogin = apiClient.login("carlos.mendoza@email.com", "wrong")
        assertFalse(badLogin.success)

        val loginRes = apiClient.login("carlos.mendoza@email.com", "password123")
        assertTrue(loginRes.success)
        assertEquals("carlos_m99", loginRes.username)
        assertEquals("hmac.player.token", apiClient.getToken())

        val (meOk, meJson) = apiClient.getMe()
        assertTrue(meOk)
        assertEquals("carlos_m99", meJson.getJSONObject("user").optString("username"))

        // 7-11. Player Portal endpoints
        val (profOk, profJson) = apiClient.getPlayerProfile()
        assertTrue(profOk)
        assertEquals("carlos_m99", profJson.getJSONObject("profile").optString("username"))

        val (updProfOk, _) = apiClient.updatePlayerProfile("Carlos Mendoza", "+57 300 000 0000", "CO", "carlos_m99")
        assertTrue(updProfOk)

        val (setOk, _) = apiClient.updatePlayerSettings("es", "utc-5", true)
        assertTrue(setOk)

        val (passOk, _) = apiClient.updatePlayerPassword("password123", "Password456", "Password456")
        assertTrue(passOk)

        val (betsOk, _) = apiClient.getPlayerBets("PENDING")
        assertTrue(betsOk)

        // 12-13. Player KYC endpoints
        val submitRes = apiClient.submitKyc()
        assertTrue(submitRes.success)
        assertEquals(99L, submitRes.caseId)

        val kycStatus = apiClient.getKycStatus()
        assertTrue(kycStatus.success)
        assertEquals("action_required", kycStatus.latestCaseStatus)

        // 14-18. Backoffice Employee Auth & Case endpoints
        val empLogin = apiClient.loginEmployee("paola.castro@control-desk.com", "operator123")
        assertTrue(empLogin.success)
        assertEquals("hmac.employee.token", apiClient.getToken())

        val (casesOk, casesArr) = apiClient.getCases(status = "pending", search = "carlos")
        assertTrue(casesOk)
        assertEquals(1, casesArr.length())

        val (caseDetailOk, _) = apiClient.getCaseById(1L)
        assertTrue(caseDetailOk)

        val (assignOk, _) = apiClient.assignCase(1L, "Paola Castro")
        assertTrue(assignOk)

        val (decisionOk, _) = apiClient.makeCaseDecision(1L, "approved", "Approve Verification", "Reactivate Account", "OK")
        assertTrue(decisionOk)

        val (reqDocOk, _) = apiClient.requestAdditionalDoc(1L, "Upload clearer ID")
        assertTrue(reqDocOk)

        // 19-24. Stats, Audit, Activity, Reports, Employee Settings
        val (statsOk, statsJson) = apiClient.getDashboardStats()
        assertTrue(statsOk)
        assertEquals(11, statsJson.optInt("totalCases"))

        val (auditOk, auditArr) = apiClient.getAuditLogs()
        assertTrue(auditOk)
        assertEquals(1, auditArr.length())

        val (actOk, actArr) = apiClient.getActivityLogs()
        assertTrue(actOk)
        assertEquals(1, actArr.length())

        val (repOk, repJson) = apiClient.getMonthlyReport("2026-09", "2026-08", 20)
        assertTrue(repOk)
        assertEquals(20, repJson.getJSONObject("report").optInt("goal"))

        val (csvOk, csvText) = apiClient.exportReportsCsv()
        assertTrue(csvOk)
        assertTrue(csvText.contains("carlos_m99"))

        val (empSetOk, _) = apiClient.updateEmployeeSettings("es", "utc-5", true)
        assertTrue(empSetOk)

        // 25-28. Notifications endpoints
        val notifs = apiClient.getNotifications()
        assertEquals(1, notifs.size)
        assertTrue(apiClient.markNotificationRead(1L))
        assertTrue(apiClient.markAllNotificationsRead())
        assertTrue(apiClient.dismissNotification(1L))

        // 29-31. Documents Upload / View / Download
        val (upOk, upName) = apiClient.uploadDocumentBytes(99L, "NATIONAL_ID_FRONT", "id_front.jpg", "image/jpeg", byteArrayOf(1, 2, 3))
        assertTrue(upOk)
        assertEquals("id_front.jpg", upName)
        assertTrue(lastUploadBody.contains("NATIONAL_ID_FRONT"))

        val (viewOk, viewBytes) = apiClient.viewDocumentBytes(7L)
        assertTrue(viewOk)
        assertArrayEquals(byteArrayOf(0x25, 0x50, 0x44, 0x46), viewBytes)

        val (dlOk, dlBytes) = apiClient.downloadDocumentBytes(7L)
        assertTrue(dlOk)
        assertArrayEquals(byteArrayOf(0x25, 0x50, 0x44, 0x46), dlBytes)

        // Logout
        apiClient.logout()
        assertNull(apiClient.getToken())

        // Verify ALL 31 endpoints were exercised
        val expectedEndpoints = listOf(
            "GET /api/health",
            "POST /api/auth/register",
            "POST /api/auth/login",
            "POST /api/auth/employee/login",
            "GET /api/auth/me",
            "POST /api/auth/logout",
            "GET /api/player/profile",
            "PUT /api/player/profile",
            "PUT /api/player/settings",
            "PUT /api/player/password",
            "GET /api/player/bets",
            "POST /api/kyc/submit",
            "GET /api/kyc/status",
            "GET /api/cases",
            "GET /api/cases/1",
            "POST /api/cases/1/decision",
            "POST /api/cases/1/request-doc",
            "POST /api/cases/1/assign",
            "GET /api/stats/dashboard",
            "GET /api/audit-logs",
            "GET /api/activity-logs",
            "GET /api/reports/monthly",
            "GET /api/reports/export.csv",
            "PUT /api/employee/settings",
            "GET /api/notifications",
            "POST /api/notifications/1/read",
            "POST /api/notifications/1/dismiss",
            "POST /api/notifications/mark-all-read",
            "POST /api/upload",
            "GET /api/documents/7/view",
            "GET /api/documents/7/download"
        )
        for (ep in expectedEndpoints) {
            assertTrue("Missing endpoint call: $ep", calledEndpoints.contains(ep))
        }
    }

    @Test
    fun getKycStatus_sendsNgrokBypassHeader_andHandlesNullDecisionNotes() = runBlocking {
        var ngrokHeader: String? = null
        val customServer = LocalHttpServer { req ->
            ngrokHeader = req.headers["ngrok-skip-browser-warning"]
            jsonResponse(
                200,
                """{"success":true,"kycStatus":"APPROVED","latestCase":{"id":14,"status":"approved","decisionNotes":null}}"""
            )
        }
        customServer.start()
        try {
            val client = ApiClient(
                context = null,
                baseUrl = "http://127.0.0.1:${customServer.port}/api",
                tokenStore = InMemoryTokenStore().apply { saveToken("tok") }
            )
            val res = client.getKycStatus()
            assertTrue(res.success)
            assertEquals("true", ngrokHeader)
            assertEquals("approved", res.latestCaseStatus)
            assertEquals("", res.decisionNotes)
        } finally {
            customServer.stop()
        }
    }

    @Test
    fun unreachableServer_returnsGracefulFailure() = runBlocking {
        val offlineClient = ApiClient(context = null, baseUrl = "http://127.0.0.1:1/api", tokenStore = InMemoryTokenStore())
        val res = offlineClient.login("a@b.com", "12345678")
        assertFalse(res.success)
        assertTrue(res.errorMessage.isNotBlank())
    }

    private fun jsonResponse(statusCode: Int, json: String): LocalHttpResponse =
        LocalHttpResponse(statusCode, "application/json; charset=UTF-8", json.toByteArray(Charsets.UTF_8))

    private class LocalHttpRequest(
        val method: String,
        val path: String,
        val headers: Map<String, String>,
        val body: ByteArray
    ) {
        fun bodyText(): String = body.toString(Charsets.UTF_8)
    }

    private class LocalHttpResponse(
        val statusCode: Int,
        val contentType: String,
        val body: ByteArray
    )

    private class LocalHttpServer(
        private val handler: (LocalHttpRequest) -> LocalHttpResponse
    ) {
        private val serverSocket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        private val running = AtomicBoolean(true)
        val port: Int get() = serverSocket.localPort

        fun start() {
            Thread {
                while (running.get()) {
                    try {
                        val socket = serverSocket.accept()
                        Thread { handleSocket(socket) }.start()
                    } catch (_: Exception) {
                        // Socket closed on stop()
                    }
                }
            }.start()
        }

        fun stop() {
            running.set(false)
            runCatching { serverSocket.close() }
        }

        private fun handleSocket(socket: Socket) {
            socket.use { s ->
                val input = BufferedInputStream(s.getInputStream())
                val requestLine = readLine(input) ?: return
                val parts = requestLine.split(" ")
                val method = parts.getOrNull(0) ?: "GET"
                val rawTarget = parts.getOrNull(1) ?: "/"
                val path = rawTarget.substringBefore("?")

                val headers = ConcurrentHashMap<String, String>()
                while (true) {
                    val line = readLine(input) ?: break
                    if (line.isEmpty()) break
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                    }
                }

                val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
                val body = ByteArray(contentLength)
                var read = 0
                while (read < contentLength) {
                    val r = input.read(body, read, contentLength - read)
                    if (r == -1) break
                    read += r
                }

                val response = handler(LocalHttpRequest(method, path, headers, body.copyOf(read)))
                val out = s.getOutputStream()
                val headerText = "HTTP/1.1 ${response.statusCode} OK\r\n" +
                    "Content-Type: ${response.contentType}\r\n" +
                    "Content-Length: ${response.body.size}\r\n" +
                    "Connection: close\r\n\r\n"
                out.write(headerText.toByteArray(Charsets.UTF_8))
                out.write(response.body)
                out.flush()
            }
        }

        private fun readLine(input: BufferedInputStream): String? {
            val baos = ByteArrayOutputStream()
            var prev = -1
            while (true) {
                val b = input.read()
                if (b == -1) {
                    return if (baos.size() == 0) null else baos.toString(Charsets.UTF_8.name())
                }
                if (b == '\n'.code) {
                    val bytes = baos.toByteArray()
                    val len = if (prev == '\r'.code && bytes.isNotEmpty()) bytes.size - 1 else bytes.size
                    return String(bytes, 0, len, Charsets.UTF_8)
                }
                baos.write(b)
                prev = b
            }
        }
    }
}
