package com.pablo.mandosamsung

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Bg = Color(0xFF0B0D12)
private val Panel = Color(0xFF151922)
private val Btn = Color(0xFF1D2230)
private val Acc = Color(0xFF4F8CFF)
private val Red = Color(0xFFFF4D5E)
private val Txt = Color(0xFFEEF1F7)
private val Mut = Color(0xFF8B93A7)
private val Ok = Color(0xFF2ECC8F)
private val Wait = Color(0xFFF5B335)

class MainActivity : ComponentActivity() {
    private lateinit var tv: TvClient

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tv = TvClient(applicationContext)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Acc, background = Bg, surface = Panel)) {
                RemoteScreen(tv)
            }
        }
    }

    override fun onStart() { super.onStart(); tv.start() }
    override fun onStop() { super.onStop(); tv.stop() }
}

@Composable
fun KeyBtn(
    modifier: Modifier = Modifier,
    bg: Color = Btn,
    shape: Shape = RoundedCornerShape(18.dp),
    hold: Boolean = false,
    onPress: () -> Unit,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val cur by rememberUpdatedState(onPress)
    var down by remember { mutableStateOf(false) }
    Box(
        modifier
            .clip(shape)
            .background(if (down) bg.copy(alpha = 0.6f).compositeOverBg() else bg)
            .pointerInput(hold) {
                detectTapGestures(onPress = {
                    down = true
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    cur()
                    val job = if (hold) scope.launch {
                        delay(420)
                        while (true) { cur(); delay(130) }
                    } else null
                    try { tryAwaitRelease() } finally { job?.cancel(); down = false }
                })
            },
        contentAlignment = Alignment.Center,
    ) { content() }
}

private fun Color.compositeOverBg(): Color {
    val a = alpha
    return Color(red * a + Bg.red * (1 - a), green * a + Bg.green * (1 - a), blue * a + Bg.blue * (1 - a))
}

@Composable
fun T(s: String, size: Int = 22, color: Color = Txt) =
    Text(s, color = color, fontSize = size.sp, fontWeight = FontWeight.SemiBold)

@Composable
fun RemoteScreen(tv: TvClient) {
    val conn by tv.conn.collectAsState()
    val msg by tv.message.collectAsState()
    var setup by remember { mutableStateOf(tv.ip.isBlank()) }
    var nums by remember { mutableStateOf(false) }

    LaunchedEffect(conn) { if (conn == Conn.ON) setup = false }

    fun k(code: String) = { if (!tv.key(code)) { if (tv.ip.isBlank()) setup = true } ; Unit }
    fun app(id: String) = { if (!tv.launchApp(id) && tv.ip.isBlank()) setup = true; Unit }

    Box(Modifier.fillMaxSize().background(Bg), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 460.dp).fillMaxWidth()
                .statusBarsPadding().navigationBarsPadding()
                .verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Cabecera
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(
                    when (conn) { Conn.ON -> Ok; Conn.CONNECTING -> Wait; else -> Color(0xFF555B6B) }))
                Spacer(Modifier.size(8.dp))
                Text(
                    when (conn) { Conn.ON -> "Conectado"; Conn.CONNECTING -> "Conectando…"; else -> "Sin conexión" },
                    color = Mut, fontSize = 14.sp, modifier = Modifier.weight(1f),
                )
                Box(Modifier.size(44.dp).clip(CircleShape).clickable { setup = true }, contentAlignment = Alignment.Center) {
                    T("⚙", 22, Mut)
                }
            }
            if (msg.isNotBlank() && conn != Conn.ON) Text(msg, color = Mut, fontSize = 13.sp)

            // Fila superior
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KeyBtn(Modifier.weight(1f).height(56.dp), bg = Red, onPress = { tv.power() }) { T("⏻") }
                KeyBtn(Modifier.weight(1f).height(56.dp), onPress = k("KEY_SOURCE")) { T("Fuente", 14) }
                KeyBtn(Modifier.weight(1f).height(56.dp), onPress = k("KEY_MUTE")) { T("🔇", 20) }
            }

            // Cruceta
            Box(Modifier.align(Alignment.CenterHorizontally).size(236.dp).clip(CircleShape).background(Panel)) {
                KeyBtn(Modifier.align(Alignment.TopCenter).padding(top = 6.dp).size(76.dp),
                    bg = Color.Transparent, shape = CircleShape, hold = true, onPress = k("KEY_UP")) { T("▲") }
                KeyBtn(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).size(76.dp),
                    bg = Color.Transparent, shape = CircleShape, hold = true, onPress = k("KEY_DOWN")) { T("▼") }
                KeyBtn(Modifier.align(Alignment.CenterStart).padding(start = 6.dp).size(76.dp),
                    bg = Color.Transparent, shape = CircleShape, hold = true, onPress = k("KEY_LEFT")) { T("◀") }
                KeyBtn(Modifier.align(Alignment.CenterEnd).padding(end = 6.dp).size(76.dp),
                    bg = Color.Transparent, shape = CircleShape, hold = true, onPress = k("KEY_RIGHT")) { T("▶") }
                KeyBtn(Modifier.align(Alignment.Center).size(76.dp),
                    bg = Acc, shape = CircleShape, onPress = k("KEY_ENTER")) { T("OK", 18) }
            }

            // Atrás / Inicio / Menú
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KeyBtn(Modifier.weight(1f).height(56.dp), onPress = k("KEY_RETURN")) { T("↩") }
                KeyBtn(Modifier.weight(1f).height(56.dp), onPress = k("KEY_HOME")) { T("⌂") }
                KeyBtn(Modifier.weight(1f).height(56.dp), onPress = k("KEY_MENU")) { T("☰") }
            }

            // Volumen / centro / canal
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(Modifier.fillMaxWidth().height(122.dp).clip(RoundedCornerShape(22.dp)).background(Btn)) {
                        KeyBtn(Modifier.weight(1f).fillMaxWidth(), bg = Color.Transparent, shape = RoundedCornerShape(0.dp),
                            hold = true, onPress = k("KEY_VOLUP")) { T("+", 26) }
                        KeyBtn(Modifier.weight(1f).fillMaxWidth(), bg = Color.Transparent, shape = RoundedCornerShape(0.dp),
                            hold = true, onPress = k("KEY_VOLDOWN")) { T("−", 26) }
                    }
                    Text("VOL", color = Mut, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    KeyBtn(Modifier.fillMaxWidth().height(56.dp), onPress = k("KEY_INFO")) { T("ⓘ", 20) }
                    KeyBtn(Modifier.fillMaxWidth().height(56.dp), onPress = k("KEY_GUIDE")) { T("GUÍA", 13) }
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(Modifier.fillMaxWidth().height(122.dp).clip(RoundedCornerShape(22.dp)).background(Btn)) {
                        KeyBtn(Modifier.weight(1f).fillMaxWidth(), bg = Color.Transparent, shape = RoundedCornerShape(0.dp),
                            onPress = k("KEY_CHUP")) { T("▲", 18) }
                        KeyBtn(Modifier.weight(1f).fillMaxWidth(), bg = Color.Transparent, shape = RoundedCornerShape(0.dp),
                            onPress = k("KEY_CHDOWN")) { T("▼", 18) }
                    }
                    Text("CANAL", color = Mut, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }

            // Apps
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KeyBtn(Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(14.dp), onPress = app("11101200001")) { T("Netflix", 12, Color(0xFFFF2A3A)) }
                KeyBtn(Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(14.dp), onPress = app("111299001912")) { T("YouTube", 12, Color(0xFFFF5555)) }
                KeyBtn(Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(14.dp), onPress = app("3201910019365")) { T("Prime", 12, Color(0xFF4CC3FF)) }
                KeyBtn(Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(14.dp), onPress = app("3201901017640")) { T("Disney+", 12, Color(0xFF8FB4FF)) }
            }

            // Reproducción
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KeyBtn(Modifier.weight(1f).height(56.dp), onPress = k("KEY_REWIND")) { T("⏪", 18) }
                KeyBtn(Modifier.weight(1f).height(56.dp), onPress = k("KEY_PLAY")) { T("▶", 18) }
                KeyBtn(Modifier.weight(1f).height(56.dp), onPress = k("KEY_PAUSE")) { T("⏸", 18) }
                KeyBtn(Modifier.weight(1f).height(56.dp), onPress = k("KEY_FF")) { T("⏩", 18) }
            }

            // Números
            Box(Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(12.dp)).clickable { nums = !nums }.padding(12.dp)) {
                Text(if (nums) "Ocultar teclado numérico" else "Mostrar teclado numérico", color = Mut, fontSize = 13.sp)
            }
            if (nums) {
                val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("PRE", "0", "EXIT"))
                for (r in rows) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (n in r) {
                        val code = when (n) { "PRE" -> "KEY_PRECH"; "EXIT" -> "KEY_EXIT"; else -> "KEY_$n" }
                        KeyBtn(Modifier.weight(1f).height(56.dp), onPress = k(code)) { T(n, if (n.length > 1) 13 else 22) }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (setup) SetupDialog(tv, msg, conn) { setup = false }
}

@Composable
fun SetupDialog(tv: TvClient, msg: String, conn: Conn, onClose: () -> Unit) {
    var ip by remember { mutableStateOf(tv.ip) }
    var nm by remember { mutableStateOf(tv.name) }
    var searching by remember { mutableStateOf(false) }
    val found = remember { mutableStateListOf<String>() }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Panel,
        title = { Text("Conectar con tu tele", color = Txt) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "El móvil y la tele deben estar en la misma Wi‑Fi. Pulsa Buscar o escribe la IP " +
                        "(Ajustes → General → Red → Estado de red).",
                    color = Mut, fontSize = 13.sp,
                )
                OutlinedTextField(
                    value = ip, onValueChange = { ip = it.trim() }, singleLine = true,
                    label = { Text("IP de la tele") }, placeholder = { Text("192.168.1.50") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                OutlinedTextField(value = nm, onValueChange = { nm = it }, singleLine = true, label = { Text("Nombre del mando") })
                TextButton(onClick = {
                    searching = true; found.clear()
                    scope.launch {
                        found.addAll(tv.discover())
                        if (found.size == 1) ip = found[0]
                        searching = false
                    }
                }) { Text(if (searching) "Buscando…" else "Buscar tele en la red") }
                for (f in found) TextButton(onClick = { ip = f }) { Text("Samsung en $f") }
                if (!searching && found.isEmpty()) { /* nada */ }
                val s = when {
                    conn == Conn.CONNECTING -> "Conectando… mira la tele y pulsa Permitir"
                    else -> msg
                }
                if (s.isNotBlank()) Text(s, color = if (conn == Conn.ON) Ok else Wait, fontSize = 13.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (ip != tv.ip || nm != tv.name) tv.token = ""
                tv.ip = ip; tv.name = nm.ifBlank { "Mando Pablo" }
                tv.connect(true)
            }) { Text("Conectar") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cerrar") } },
    )
}
