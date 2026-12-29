package com.example.btkeyboard

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {

    private var hidDevice: BluetoothHidDevice? = null
    private var hostDevice: BluetoothDevice? = null
    private val statusText = mutableStateOf("Nepřipojeno")
    private val isConnected = mutableStateOf(false)

    private val hidDescriptor = byteArrayOf(
        0x05.toByte(), 0x01.toByte(), 0x09.toByte(), 0x06.toByte(),
        0xA1.toByte(), 0x01.toByte(), 0x05.toByte(), 0x07.toByte(),
        0x19.toByte(), 0xE0.toByte(), 0x29.toByte(), 0xE7.toByte(),
        0x15.toByte(), 0x00.toByte(), 0x25.toByte(), 0x01.toByte(),
        0x75.toByte(), 0x01.toByte(), 0x95.toByte(), 0x08.toByte(),
        0x81.toByte(), 0x02.toByte(), 0x95.toByte(), 0x01.toByte(),
        0x75.toByte(), 0x08.toByte(), 0x81.toByte(), 0x01.toByte(),
        0x95.toByte(), 0x06.toByte(), 0x75.toByte(), 0x08.toByte(),
        0x15.toByte(), 0x00.toByte(), 0x25.toByte(), 0x65.toByte(),
        0x05.toByte(), 0x07.toByte(), 0x19.toByte(), 0x00.toByte(),
        0x29.toByte(), 0x65.toByte(), 0x81.toByte(), 0x00.toByte(),
        0xC0.toByte()
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color(0xFF141B22)
            ) {
                BilliardKeyboardScreen()
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun initBluetooth() {
        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val adapter = bluetoothManager.adapter ?: return

        adapter.getProfileProxy(this, object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                if (profile == BluetoothProfile.HID_DEVICE) {
                    hidDevice = proxy as BluetoothHidDevice
                    val sdp = BluetoothHidDeviceAppSdpSettings(
                        "Klávesnice kulečník",
                        "Ovladač počítadla",
                        "Android",
                        BluetoothHidDevice.SUBCLASS1_KEYBOARD,
                        hidDescriptor
                    )
                    hidDevice?.registerApp(
                        sdp,
                        null,
                        null,
                        Executors.newSingleThreadExecutor(),
                        object : BluetoothHidDevice.Callback() {
                            override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
                                statusText.value = if (registered) "Připraveno ke spárování" else "Chyba registrace"
                            }

                            override fun onConnectionStateChanged(device: BluetoothDevice?, state: Int) {
                                when (state) {
                                    BluetoothProfile.STATE_CONNECTED -> {
                                        hostDevice = device
                                        isConnected.value = true
                                        statusText.value = "Připojeno (${device?.name ?: "PC"})"
                                    }
                                    BluetoothProfile.STATE_DISCONNECTED -> {
                                        hostDevice = null
                                        isConnected.value = false
                                        statusText.value = "Odpojeno"
                                    }
                                }
                            }
                        }
                    )
                }
            }

            override fun onServiceDisconnected(profile: Int) {
                hidDevice = null
                isConnected.value = false
            }
        }, BluetoothProfile.HID_DEVICE)
    }

    @SuppressLint("MissingPermission")
    private fun sendKey(keyCode: Byte) {
        val device = hostDevice ?: return
        val hid = hidDevice ?: return

        hid.sendReport(device, 0, byteArrayOf(0x00, 0x00, keyCode, 0x00, 0x00, 0x00, 0x00, 0x00))
        hid.sendReport(device, 0, byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00))
    }

    @Composable
    fun BilliardKeyboardScreen() {
        val status by remember { statusText }
        val connected by remember { isConnected }
        var lastPressed by remember { mutableStateOf("-") }

        val permissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { permissions ->
            if (permissions.values.all { it }) {
                initBluetooth()
            }
        }

        LaunchedEffect(Unit) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.BLUETOOTH_CONNECT,
                        Manifest.permission.BLUETOOTH_ADVERTISE
                    )
                )
            } else {
                initBluetooth()
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Klávesnice pro počítadlo kulečníku",
                color = Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(
                                color = if (connected) Color(0xFF4ADE80) else Color(0xFFFBBF24),
                                shape = CircleShape
                            )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Stav: $status",
                        color = if (connected) Color(0xFF4ADE80) else Color(0xFFCBD5E1),
                        fontSize = 14.sp
                    )
                }

                Text(
                    text = "Poslední akce: $lastPressed",
                    color = Color(0xFFCBD5E1),
                    fontSize = 14.sp
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                BilliardButton("Hráč", 0x04, Modifier.weight(1f).fillMaxHeight()) { lastPressed = it }
                BilliardButton("-", 0x09, Modifier.weight(1f).fillMaxHeight()) { lastPressed = it }
                BilliardButton("000", 0x0A, Modifier.weight(1f).fillMaxHeight()) { lastPressed = it }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                BilliardButton("1", 0x05, Modifier.weight(1f).fillMaxHeight()) { lastPressed = it }
                BilliardButton("2", 0x06, Modifier.weight(1f).fillMaxHeight()) { lastPressed = it }
                BilliardButton("10", 0x07, Modifier.weight(1f).fillMaxHeight()) { lastPressed = it }
                BilliardButton("20", 0x08, Modifier.weight(1f).fillMaxHeight()) { lastPressed = it }
            }
        }
    }

    @Composable
    fun BilliardButton(
        label: String,
        keyCode: Byte,
        modifier: Modifier = Modifier,
        onPressed: (String) -> Unit
    ) {
        val haptic = LocalHapticFeedback.current

        Button(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                sendKey(keyCode)
                onPressed(label)
            },
            modifier = modifier,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF25323F),
                contentColor = Color.White
            ),
            border = BorderStroke(1.5.dp, Color(0xFF3E5266)),
            contentPadding = PaddingValues(0.dp)
        ) {
            Text(
                text = label,
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
