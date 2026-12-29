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
import androidx.compose.ui.text.style.TextAlign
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
                color = Color(0xFF050C17)
            ) {
                BilliardKeyboardScreen(
                    onCloseApp = { finishAffinity() }
                )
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
    fun BilliardKeyboardScreen(onCloseApp: () -> Unit) {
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
            // Zvětšený a vycentrovaný zlatý nadpis
            Text(
                text = "Klávesnice pro počítadlo kulečníku",
                modifier = Modifier.fillMaxWidth(),
                color = Color(0xFFFFD54F),
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Stavový řádek: vlevo stav, uprostřed poslední akce, vpravo tlačítko X ve stylu Windows
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier.align(Alignment.CenterStart),
                    verticalAlignment = Alignment.CenterVertically
                ) {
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
                        fontSize = 15.sp
                    )
                }

                Text(
                    text = "Poslední akce: $lastPressed",
                    modifier = Modifier.align(Alignment.Center),
                    color = Color(0xFFCBD5E1),
                    fontSize = 15.sp
                )

                Button(
                    onClick = onCloseApp,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(36.dp),
                    shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFB71C1C),
                        contentColor = Color.White
                    ),
                    border = BorderStroke(1.dp, Color.White),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text(
                        text = "✕",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Horní řada tlačítek
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                BilliardButton(
                    label = "Hráč",
                    keyCode = 0x04,
                    containerColor = Color(0xFF1565C0),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) { lastPressed = it }

                BilliardButton(
                    label = "-",
                    keyCode = 0x09,
                    containerColor = Color(0xFF6A1B9A),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) { lastPressed = it }

                BilliardButton(
                    label = "000",
                    keyCode = 0x0A,
                    containerColor = Color(0xFF1C1C1C),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) { lastPressed = it }
            }

            // Spodní řada tlačítek
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                BilliardButton(
                    label = "1",
                    keyCode = 0x05,
                    containerColor = Color(0xFF2E7D32),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) { lastPressed = it }

                BilliardButton(
                    label = "2",
                    keyCode = 0x06,
                    containerColor = Color(0xFF2E7D32),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) { lastPressed = it }

                BilliardButton(
                    label = "10",
                    keyCode = 0x07,
                    containerColor = Color(0xFF2E7D32),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) { lastPressed = it }

                BilliardButton(
                    label = "20",
                    keyCode = 0x08,
                    containerColor = Color(0xFF2E7D32),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) { lastPressed = it }
            }
        }
    }

    @Composable
    fun BilliardButton(
        label: String,
        keyCode: Byte,
        containerColor: Color,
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
                containerColor = containerColor,
                contentColor = Color.White
            ),
            border = BorderStroke(2.dp, Color.White),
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
