package com.pablo.mandosamsung

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

enum class Conn { OFF, CONNECTING, ON }

/** Cliente del protocolo WebSocket de las Samsung Tizen (2016+). */
class TvClient(context: Context) {
    private val ctx = context.applicationContext
    private val prefs = ctx.getSharedPreferences("tv", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())

    val conn = MutableStateFlow(Conn.OFF)
    val message = MutableStateFlow("")

    var ip: String
        get() = prefs.getString("ip", "") ?: ""
        set(v) { prefs.edit().putString("ip", v).apply() }
    var name: String
        get() = prefs.getString("name", "Mando Pablo") ?: "Mando Pablo"
        set(v) { prefs.edit().putString("name", v).apply() }
    var token: String
        get() = prefs.getString("token", "") ?: ""
        set(v) { prefs.edit().putString("token", v).apply() }
    private var mac: String
        get() = prefs.getString("mac", "") ?: ""
        set(v) { prefs.edit().putString("mac", v).apply() }

    private var ws: WebSocket? = null
    private var wanted = false
    private var attempts = 0
    private var secure = true
    private var lastMsg = ""
    private var blocked = false   // la tele ha rechazado: no reintentar solos
    private val retryRun = Runnable { connect() }

    // La tele usa un certificado propio: se acepta solo para la IP de la tele.
    private val client: OkHttpClient by lazy {
        val tm = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
        }
        val sc = SSLContext.getInstance("TLS")
        sc.init(null, arrayOf(tm), SecureRandom())
        OkHttpClient.Builder()
            .sslSocketFactory(sc.socketFactory, tm)
            .hostnameVerifier { _, _ -> true }
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
    }

    fun start() {
        wanted = true
        attempts = 0
        if (ip.isNotBlank() && conn.value == Conn.OFF) connect()
    }

    fun stop() {
        wanted = false
        main.removeCallbacks(retryRun)
        ws?.cancel()
        ws = null
        conn.value = Conn.OFF
    }

    fun connect(manual: Boolean = false) {
        if (manual) { blocked = false; secure = true; lastMsg = "" }
        main.removeCallbacks(retryRun)
        ws?.cancel()
        ws = null
        if (ip.isBlank()) { message.value = "Configura la IP de la tele"; return }
        conn.value = Conn.CONNECTING
        message.value = "Conectando… mira la tele: debe salir un aviso con Permitir"
        val n = Base64.encodeToString(name.toByteArray(), Base64.NO_WRAP)
        val t = if (token.isNotBlank()) "&token=$token" else ""
        val req = Request.Builder()
            .url(if (secure) "wss://$ip:8002/api/v2/channels/samsung.remote.control?name=$n$t"
                 else "ws://$ip:8001/api/v2/channels/samsung.remote.control?name=$n$t")
            .build()
        var self: WebSocket? = null
        self = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                message.value = "Acepta el aviso en la tele (Permitir)"
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val o = JSONObject(text)
                    lastMsg = o.optString("event") + " " + text.take(120)
                    when (o.optString("event")) {
                        "ms.channel.connect" -> {
                            val tk = o.optJSONObject("data")?.optString("token").orEmpty()
                            if (tk.isNotBlank()) token = tk
                            attempts = 0
                            message.value = ""
                            conn.value = Conn.ON
                            fetchMac()
                        }
                        "ms.channel.timeOut" -> message.value = "La tele no aceptó la conexión (timeOut)"
                        "ms.channel.unauthorized" -> { blocked = true; message.value = "La tele ha rechazado este mando. Cambia el nombre, pulsa Conectar y mira la tele." }
                    }
                } catch (_: Exception) {}
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = lost(webSocket, "Cerrada ($code $reason)")
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) =
                lost(webSocket, "${if (secure) "8002" else "8001"}: ${t.javaClass.simpleName} ${t.message ?: ""} ${response?.code ?: ""}".trim())

            private fun lost(w: WebSocket, info: String) {
                if (w !== ws && w !== self) return
                val wasOn = conn.value == Conn.ON
                conn.value = Conn.OFF
                if (blocked) return
                if (!wasOn) secure = !secure   // alterna wss:8002 / ws:8001 mientras no conecte
                message.value = "Sin conexión con la tele. $info" + if (lastMsg.isNotBlank()) " | Tele: $lastMsg" else ""
                if (wanted) {
                    attempts++
                    main.postDelayed(retryRun, minOf(2000L * attempts, 10000L))
                }
            }
        })
        ws = self
    }

    private fun send(o: JSONObject): Boolean = ws?.takeIf { conn.value == Conn.ON }?.send(o.toString()) ?: false

    fun key(k: String, cmd: String = "Click"): Boolean = send(
        JSONObject().put("method", "ms.remote.control").put(
            "params", JSONObject()
                .put("Cmd", cmd).put("DataOfCmd", k)
                .put("Option", "false").put("TypeOfRemote", "SendRemoteKey")
        )
    )

    fun launchApp(id: String): Boolean = send(
        JSONObject().put("method", "ms.channel.emit").put(
            "params", JSONObject().put("event", "ed.apps.launch").put("to", "host").put(
                "data", JSONObject().put("action_type", "DEEP_LINK").put("appId", id)
            )
        )
    )

    /** Si está conectada apaga; si no, intenta encenderla con Wake-on-LAN. */
    fun power() {
        if (conn.value == Conn.ON) { key("KEY_POWER"); return }
        Thread { wake() }.start()
        message.value = "Enviando señal de encendido…"
        if (wanted) { attempts = 0; main.postDelayed(retryRun, 4000) }
    }

    private fun fetchMac() {
        if (mac.isNotBlank()) return
        Thread {
            try {
                val r = client.newCall(Request.Builder().url("https://$ip:8002/api/v2/").build()).execute()
                r.use {
                    val m = JSONObject(it.body?.string().orEmpty()).optJSONObject("device")?.optString("wifiMac").orEmpty()
                    if (m.isNotBlank()) mac = m
                }
            } catch (_: Exception) {}
        }.start()
    }

    private fun wake() {
        val bytes = mac.split(":", "-").mapNotNull { it.toIntOrNull(16)?.toByte() }
        if (bytes.size != 6) { message.value = "Aún no conozco la MAC de la tele: conéctala una vez con ella encendida"; return }
        val magic = ByteArray(6) { 0xFF.toByte() } + ByteArray(96) { bytes[it % 6] }
        val targets = mutableListOf("255.255.255.255")
        val p = ip.split(".")
        if (p.size == 4) targets += "${p[0]}.${p[1]}.${p[2]}.255"
        try {
            DatagramSocket().use { s ->
                s.broadcast = true
                for (t in targets) for (port in intArrayOf(9, 7)) {
                    s.send(DatagramPacket(magic, magic.size, InetAddress.getByName(t), port))
                }
            }
        } catch (_: Exception) {}
    }

    /** Busca teles Samsung en la red (SSDP). */
    suspend fun discover(): List<String> = withContext(Dispatchers.IO) {
        val wm = ctx.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val lock = wm.createMulticastLock("mando")
        lock.setReferenceCounted(false)
        lock.acquire()
        val found = linkedSetOf<String>()
        try {
            DatagramSocket().use { s ->
                s.soTimeout = 1000
                val q = ("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\n" +
                    "MAN: \"ssdp:discover\"\r\nMX: 2\r\n" +
                    "ST: urn:dial-multiscreen-org:service:dial:1\r\n\r\n").toByteArray()
                repeat(2) {
                    s.send(DatagramPacket(q, q.size, InetAddress.getByName("239.255.255.250"), 1900))
                }
                val end = System.currentTimeMillis() + 3500
                val buf = ByteArray(2048)
                while (System.currentTimeMillis() < end) {
                    try {
                        val pk = DatagramPacket(buf, buf.size)
                        s.receive(pk)
                        val txt = String(pk.data, 0, pk.length)
                        if (txt.contains("samsung", ignoreCase = true)) pk.address.hostAddress?.let { found.add(it) }
                    } catch (_: SocketTimeoutException) {}
                }
            }
        } catch (_: Exception) {
        } finally {
            lock.release()
        }
        found.toList()
    }
}
