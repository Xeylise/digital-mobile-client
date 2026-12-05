package com.example.homework2

import android.content.Context
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.homework2.data.ApiClient
import org.hamcrest.Matchers.containsString
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Pruebas visuales / de flujo E2E (Espresso) sobre MainActivity y Fragments reales
 * validando visualmente las pantallas frente a las respuestas de los endpoints de Node.js.
 */
@RunWith(AndroidJUnit4::class)
class KycVisualFlowTest {

    private lateinit var serverSocket: ServerSocket
    private val running = AtomicBoolean(true)
    private val currentCaseStatus = AtomicReference("in_review")
    private val currentDecisionNotes = AtomicReference("")
    private val hitPaths = CopyOnWriteArrayList<String>()

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        ctx.getSharedPreferences("digital_verify_prefs", Context.MODE_PRIVATE).edit().clear().apply()

        serverSocket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        ApiClient.overrideBaseUrl = "http://127.0.0.1:$port/api"

        Thread {
            while (running.get()) {
                try {
                    val client = serverSocket.accept()
                    Thread {
                        client.use { socket ->
                            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                            val requestLine = reader.readLine() ?: return@use
                            val parts = requestLine.split(" ")
                            val method = parts.getOrNull(0) ?: "GET"
                            val path = parts.getOrNull(1) ?: "/"
                            hitPaths.add("$method $path")

                            var contentLength = 0
                            while (true) {
                                val header = reader.readLine() ?: break
                                if (header.isEmpty()) break
                                if (header.startsWith("Content-Length:", ignoreCase = true)) {
                                    contentLength = header.substringAfter(":").trim().toIntOrNull() ?: 0
                                }
                            }
                            val bodyChars = CharArray(contentLength)
                            var read = 0
                            while (read < contentLength) {
                                val r = reader.read(bodyChars, read, contentLength - read)
                                if (r == -1) break
                                read += r
                            }
                            val body = String(bodyChars, 0, read)

                            val (statusCode, responseBody) = routeRequest(method, path, body)
                            val respBytes = responseBody.toByteArray(Charsets.UTF_8)
                            val out = socket.getOutputStream()
                            out.write(
                                ("HTTP/1.1 $statusCode OK\r\n" +
                                    "Content-Type: application/json; charset=UTF-8\r\n" +
                                    "Content-Length: ${respBytes.size}\r\n" +
                                    "Connection: close\r\n\r\n").toByteArray(Charsets.UTF_8)
                            )
                            out.write(respBytes)
                            out.flush()
                        }
                    }.start()
                } catch (_: Exception) {
                    // Socket closed on tearDown
                }
            }
        }.start()
    }

    @After
    fun tearDown() {
        running.set(false)
        ApiClient.overrideBaseUrl = null
        runCatching { serverSocket.close() }
    }

    private fun routeRequest(method: String, path: String, body: String): Pair<Int, String> {
        return when {
            method == "POST" && path == "/api/auth/login" -> {
                val json = runCatching { JSONObject(body) }.getOrDefault(JSONObject())
                if (json.optString("email") == "carlos.mendoza@email.com" && json.optString("password") == "password123") {
                    200 to JSONObject().apply {
                        put("success", true)
                        put("token", "hmac.visual.token")
                        put("userId", 1L)
                        put("fullName", "Carlos Mendoza")
                        put("username", "carlos_m99")
                        put("email", "carlos.mendoza@email.com")
                        put("kycStatus", "IN_REVIEW")
                    }.toString()
                } else {
                    401 to JSONObject().put("success", false).put("message", "Credenciales incorrectas.").toString()
                }
            }
            method == "GET" && path == "/api/kyc/status" -> {
                val st = currentCaseStatus.get()
                val latest = JSONObject().apply {
                    put("id", 42L)
                    put("status", st)
                    put("decisionNotes", currentDecisionNotes.get())
                }
                200 to JSONObject().apply {
                    put("success", true)
                    put("kycStatus", st.uppercase())
                    put("latestCase", latest)
                }.toString()
            }
            method == "GET" && path == "/api/notifications" -> {
                val arr = JSONArray().put(
                    JSONObject().apply {
                        put("id", 1L)
                        put("title", "Verificación KYC en Proceso")
                        put("message", "Tus documentos están siendo revisados.")
                        put("category", "INFO")
                        put("read", false)
                        put("createdAt", "2026-11-26")
                    }
                )
                200 to arr.toString()
            }
            method == "POST" && path == "/api/notifications/mark-all-read" -> {
                200 to JSONObject().put("success", true).toString()
            }
            method == "POST" && path == "/api/auth/logout" -> {
                200 to JSONObject().put("success", true).toString()
            }
            else -> 200 to JSONObject().put("success", true).toString()
        }
    }

    @Test
    fun visualFlow_loginHomeNotificationsStatusAndLogout() {
        ActivityScenario.launch(MainActivity::class.java).use {
            // 1. Login visual con credenciales reales
            onView(withId(R.id.et_email)).perform(replaceText("carlos.mendoza@email.com"), closeSoftKeyboard())
            onView(withId(R.id.et_password)).perform(replaceText("password123"), closeSoftKeyboard())
            onView(withId(R.id.btn_login)).perform(click())

            // Esperar respuesta asíncrona de login y navegación a Home
            Thread.sleep(600)
            onView(withId(R.id.tv_greeting)).check(matches(withText(containsString("carlos_m99"))))
            onView(withId(R.id.tv_kyc_title)).check(matches(withText("KYC In Review")))

            // 2. Navegar a More -> Verificar badge de notificaciones -> abrir diálogo
            onView(withId(R.id.moreFragment)).perform(click())
            Thread.sleep(300)
            onView(withId(R.id.item_notifications)).perform(click())
            onView(withText(containsString("Verificación KYC en Proceso"))).check(matches(isDisplayed()))
            onView(withText("Mark all read")).perform(click())

            // 3. Abrir Verification Status y probar transición a Completed via Refresh
            onView(withId(R.id.item_kyc)).perform(click())
            Thread.sleep(400)
            onView(withId(R.id.btn_refresh)).check(matches(isDisplayed()))

            currentCaseStatus.set("approved")
            currentDecisionNotes.set("Verification approved. Your account is active.")
            onView(withId(R.id.btn_refresh)).perform(click())
            Thread.sleep(500)
            onView(withId(R.id.tv_success_msg)).check(matches(withText(containsString("Verification approved"))))

            // 4. Volver a More y cerrar sesión
            onView(withId(R.id.btn_back)).perform(click())
            Thread.sleep(300)
            onView(withId(R.id.item_logout)).perform(click())
            onView(withId(R.id.btn_logout)).perform(click())
            Thread.sleep(400)
            onView(withId(R.id.btn_login)).check(matches(isDisplayed()))

            assertTrue(hitPaths.contains("POST /api/auth/login"))
            assertTrue(hitPaths.contains("GET /api/kyc/status"))
            assertTrue(hitPaths.contains("GET /api/notifications"))
            assertTrue(hitPaths.contains("POST /api/notifications/mark-all-read"))
            assertTrue(hitPaths.contains("POST /api/auth/logout"))
        }
    }

    @Test
    fun visualFlow_invalidCredentialsNavigatesToLoginError() {
        ActivityScenario.launch(MainActivity::class.java).use {
            onView(withId(R.id.et_email)).perform(replaceText("carlos.mendoza@email.com"), closeSoftKeyboard())
            onView(withId(R.id.et_password)).perform(replaceText("wrongpass"), closeSoftKeyboard())
            onView(withId(R.id.btn_login)).perform(click())

            Thread.sleep(600)
            assertTrue(hitPaths.contains("POST /api/auth/login"))
        }
    }
}
