package com.example.btkeyboard

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.window.Dialog
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {

    private var bluetoothAdapter: BluetoothAdapter? = null
    private var hidDevice: BluetoothHidDevice? = null
    private var hostDevice: BluetoothDevice? = null

    private val statusText = mutableStateOf("Nepřipojeno")
    private val isConnected = mutableStateOf(false)
    private val isScanning = mutableStateOf(false)
    private val showDeviceDialog = mutableStateOf(false)
    private val discoveredDevices = mutableStateListOf<BluetoothDevice>()

    // HID deskriptor pro standardní USB/BT klávesnici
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

    // BroadcastReceiver pro příjem nalezených Bluetooth zařízení při skenování
    private val discoveryReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    if (device != null && discoveredDevices.none { it.address == device.address }) {
                        discoveredDevices.add(device)
                    }
                }
                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> {
                    isScanning.value = true
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    isScanning.value = false
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        registerReceiver(discoveryReceiver, filter)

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

    override fun onDestroy() {
        super.onDestroy()
        try {
            unregisterReceiver(discoveryReceiver)
        } catch (_: IllegalArgumentException) {
            // Receiver už mohl být odregistrován
        }
        stopDiscovery()
        cleanupBluetooth()
    }

    @SuppressLint("MissingPermission")
    private fun cleanupBluetooth() {
        hidDevice?.unregisterApp()
        bluetoothAdapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, hidDevice)
        hidDevice = null
        hostDevice = null
        isConnected.value = false
    }

    @SuppressLint("MissingPermission")
    private fun initBluetooth() {
        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        bluetoothAdapter = bluetoothManager.adapter ?: return

        bluetoothAdapter?.getProfileProxy(this, object : BluetoothProfile.ServiceListener {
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
    private fun startDiscoveryAndPairing() {
        val adapter = bluetoothAdapter ?: return

        // Požádá o zviditelnění zařízení na 120 sekund
        val discoverableIntent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
            putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120)
        }
        startActivity(discoverableIntent)

        // Načte již spárovaná zařízení a spustí nové hledání
        discoveredDevices.clear()
        adapter.bondedDevices?.let { bonded ->
            discoveredDevices.addAll(bonded)
        }

        if (adapter.isDiscovering) {
            adapter.cancelDiscovery()
        }
        adapter.startDiscovery()
        showDeviceDialog.value = true
        statusText.value = "Hledám zařízení…"
    }

    @SuppressLint("MissingPermission")
    private fun stopDiscovery() {
        if (bluetoothAdapter?.isDiscovering == true) {
            bluetoothAdapter?.cancelDiscovery()
        }
        isScanning.value = false
    }

    @SuppressLint("MissingPermission")
    private fun connectToDevice(device: BluetoothDevice) {
        stopDiscovery()
        showDeviceDialog.value = false
        statusText.value = "Připojuji se k ${device.name ?: device.address}…"
        hidDevice?.connect(device)
    }

    @SuppressLint("MissingPermission")
    private fun sendKey(keyCode: Byte) {
        val device = hostDevice ?: return
        val hid = hidDevice ?: return

        hid.sendReport(device, 0, byteArrayOf(0x00, 0x00, keyCode, 0x00, 0x00, 0x00, 0x00, 0x00))
        hid.sendReport(device, 0, byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00))
    }

    @SuppressLint("MissingPermission")
    @Composable
    fun BilliardKeyboardScreen(onCloseApp: () -> Unit) {
        val status by remember { statusText }
        val connected by remember { isConnected }
        val scanning by remember { isScanning }
        val dialogVisible by remember { showDeviceDialog }
        var lastPressed by remember { mutableStateOf("-") }

        val permissionLauncher = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { permissions ->
            if (permissions.values.all { it }) {
                initBluetooth()
            }
        }

        LaunchedEffect(Unit) {
            val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                arrayOf(
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_ADVERTISE,
                    Manifest.permission.BLUETOOTH_SCAN
                )
            } else {
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION
                )
            }
            permissionLauncher.launch(permissions)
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

            // Stavový řádek: vlevo stav, uprostřed poslední akce, vpravo BT Párování a tlačítko X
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

                Row(
                    modifier = Modifier.align(Alignment.CenterEnd),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { startDiscoveryAndPairing() },
                        modifier = Modifier.height(36.dp),
                        shape = RoundedCornerShape(6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF1565C0),
                            contentColor = Color.White
                        ),
                        border = BorderStroke(1.dp, Color.White),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = "BT Párování",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Button(
                        onClick = onCloseApp,
                        modifier = Modifier.size(36.dp),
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
                    label = "000",
                    keyCode = 0x0A,
                    containerColor = Color(0xFF1C1C1C),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) { lastPressed = it }

                BilliardButton(
                    label = "Konec hry",
                    keyCode = 0x0B,
                    containerColor = Color(0xFFB71C1C),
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

                BilliardButton(
                    label = "-",
                    keyCode = 0x09,
                    containerColor = Color(0xFF6A1B9A),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) { lastPressed = it }
            }
        }

        // Dialog pro výběr nalezeného Bluetooth zařízení
        if (dialogVisible) {
            Dialog(onDismissRequest = {
                stopDiscovery()
                showDeviceDialog.value = false
            }) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF0F172A),
                    border = BorderStroke(1.dp, Color(0xFF38BDF8)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (scanning) "Hledám zařízení Bluetooth…" else "Vyberte zařízení",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "✕",
                                color = Color(0xFFCBD5E1),
                                fontSize = 18.sp,
                                modifier = Modifier
                                    .clickable {
                                        stopDiscovery()
                                        showDeviceDialog.value = false
                                    }
                                    .padding(4.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        if (discoveredDevices.isEmpty()) {
                            Text(
                                text = if (scanning) "Vyhledávám okolní zařízení…" else "Žádná zařízení nenalezena.",
                                color = Color(0xFF94A3B8),
                                fontSize = 14.sp,
                                modifier = Modifier.padding(vertical = 24.dp)
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.weight(1f, fill = false),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(discoveredDevices) { device ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFF1E293B),
                                        border = BorderStroke(1.dp, Color(0xFF334155)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { connectToDevice(device) }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = device.name ?: "Neznámé zařízení",
                                                    color = Color.White,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 15.sp
                                                )
                                                Text(
                                                    text = device.address,
                                                    color = Color(0xFF94A3B8),
                                                    fontSize = 12.sp
                                                )
                                            }
                                            Text(
                                                text = "Připojit",
                                                color = Color(0xFF38BDF8),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Button(
                            onClick = { startDiscoveryAndPairing() },
                            modifier = Modifier.align(Alignment.End),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                        ) {
                            Text("Hledat znovu")
                        }
                    }
                }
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
