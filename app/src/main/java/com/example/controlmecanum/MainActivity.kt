package com.example.controlmecanum

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.controlmecanum.ui.theme.ControlMecanumTheme

class MainActivity : ComponentActivity() {

    // Instanciamos el ViewModel que creamos en el otro archivo
    private val viewModel: BluetoothViewModel by viewModels()

    private val bluetoothAdapter: BluetoothAdapter? by lazy {
        val bluetoothManager = getSystemService(BLUETOOTH_SERVICE) as BluetoothManager
        bluetoothManager.adapter
    }

    private val receiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    device?.let { viewModel.addDevice(it) }
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    viewModel.setScanning(false)
                }
            }
        }
    }

    private val requestPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissions ->
        if (permissions.entries.all { it.value }) {
            abrirSelectorDispositivos()
        } else {
            Toast.makeText(this, "Permisos denegados", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        registerReceiver(receiver, filter)

        setContent {
            ControlMecanumTheme {
                // Observamos el estado centralizado
                val uiState by viewModel.uiState.collectAsState()

                // Mostramos Toasts de manera segura desde Compose
                LaunchedEffect(uiState.connectionMessage) {
                    if (uiState.connectionMessage.isNotEmpty()) {
                        Toast.makeText(this@MainActivity, uiState.connectionMessage, Toast.LENGTH_SHORT).show()
                        viewModel.clearConnectionMessage()
                    }
                }

                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    MecanumControlScreen(
                        modifier = Modifier.padding(innerPadding),
                        uiState = uiState,
                        onConnectClick = { verificarPermisos() },
                        onCommand = { cmd -> viewModel.sendCommand(cmd) },
                        onDismissDialog = { viewModel.setShowDialog(false) },
                        onScanClick = { iniciarEscaneo() },
                        onDeviceSelected = { device ->
                            viewModel.connectToDevice(device, bluetoothAdapter)
                        }
                    )
                }
            }
        }
    }

    private fun verificarPermisos() {
        val permissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissions.add(Manifest.permission.BLUETOOTH_CONNECT)
            permissions.add(Manifest.permission.BLUETOOTH_SCAN)
        }
        permissions.add(Manifest.permission.ACCESS_FINE_LOCATION)

        val neededPermissions = permissions.filter {
            checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
        }

        if (neededPermissions.isEmpty()) {
            abrirSelectorDispositivos()
        } else {
            requestPermissionsLauncher.launch(neededPermissions.toTypedArray())
        }
    }

    @SuppressLint("MissingPermission")
    private fun abrirSelectorDispositivos() {
        viewModel.clearDevices()
        bluetoothAdapter?.bondedDevices?.let { viewModel.addDevices(it) }
        viewModel.setShowDialog(true)
    }

    @SuppressLint("MissingPermission")
    private fun iniciarEscaneo() {
        if (bluetoothAdapter?.isDiscovering == true) {
            bluetoothAdapter?.cancelDiscovery()
        }
        viewModel.setScanning(true)
        viewModel.clearDevices()
        bluetoothAdapter?.bondedDevices?.let { viewModel.addDevices(it) }
        bluetoothAdapter?.startDiscovery()
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(receiver)
    }
}

// ---------------- COMPOSE UI ---------------- //

@Composable
fun MecanumControlScreen(
    modifier: Modifier = Modifier,
    uiState: BluetoothUiState,
    onConnectClick: () -> Unit,
    onCommand: (String) -> Unit,
    onDismissDialog: () -> Unit,
    onScanClick: () -> Unit,
    onDeviceSelected: (BluetoothDevice) -> Unit
) {
    if (uiState.showDialog) {
        DeviceSelectionDialog(
            devices = uiState.discoveredDevices,
            isScanning = uiState.isScanning,
            onDismiss = onDismissDialog,
            onScanClick = onScanClick,
            onDeviceSelected = onDeviceSelected
        )
    }

    val buttonColor = when (uiState.status) {
        ConnectionStatus.DISCONNECTED -> Color(0xFF2196F3) // Azul
        ConnectionStatus.CONNECTING -> Color(0xFFFFEB3B)  // Amarillo
        ConnectionStatus.CONNECTED -> Color(0xFF4CAF50)   // Verde
        ConnectionStatus.ERROR -> Color(0xFFF44336)       // Rojo
    }

    val buttonText = when (uiState.status) {
        ConnectionStatus.DISCONNECTED -> "Conectar Robot"
        ConnectionStatus.CONNECTING -> "Conectando..."
        ConnectionStatus.CONNECTED -> "Robot Conectado"
        ConnectionStatus.ERROR -> "Desconectado"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = onConnectClick,
            modifier = Modifier.fillMaxWidth(0.7f),
            colors = ButtonDefaults.buttonColors(
                containerColor = buttonColor,
                contentColor = if (uiState.status == ConnectionStatus.CONNECTING) Color.Black else Color.White
            )
        ) {
            Text(buttonText)
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Control Grid (Traslación y Rotación)
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Rejilla 3x3 de Traslación (incluye Strafe lateral V y X)
            Row {
                ControlButton("↖ (G)", "G", onCommand)
                ControlButton("↑ (F)", "F", onCommand)
                ControlButton("↗ (I)", "I", onCommand)
            }
            Row {
                ControlButton("← (V)", "V", onCommand) // Strafe Izquierda
                Box(modifier = Modifier.size(80.dp))   // Espacio central vacío
                ControlButton("→ (X)", "X", onCommand) // Strafe Derecha
            }
            Row {
                ControlButton("↙ (H)", "H", onCommand)
                ControlButton("↓ (B)", "B", onCommand)
                ControlButton("↘ (J)", "J", onCommand)
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Fila de Rotación independiente
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                ControlButton("Giro (L)", "L", onCommand)
                Spacer(modifier = Modifier.width(32.dp))
                ControlButton("Giro (R)", "R", onCommand)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Panel de Logs / Terminal
        LogPanel(logs = uiState.logs)
    }
}

@Composable
fun LogPanel(logs: List<String>) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp),
        color = Color.Black,
        shape = MaterialTheme.shapes.medium,
        tonalElevation = 8.dp
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Text(
                "MONITOR SERIAL",
                color = Color.Gray,
                style = MaterialTheme.typography.labelSmall
            )
            Spacer(modifier = Modifier.height(4.dp))
            
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                reverseLayout = false // Ya los ordenamos al agregarlos en el ViewModel
            ) {
                items(logs) { log ->
                    val color = when {
                        log.startsWith("ERROR") || log.startsWith("DESCONECTADO") -> Color(0xFFF44336)
                        log.startsWith("ENVIADO") -> Color(0xFF81C784)
                        log.startsWith("RECIBIDO") -> Color(0xFF64B5F6)
                        log.startsWith("CONECTADO") -> Color(0xFF4CAF50)
                        else -> Color.LightGray
                    }
                    Text(
                        text = "> $log",
                        color = color,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 1.dp)
                    )
                }
            }
        }
    }
}

@SuppressLint("MissingPermission")
@Composable
fun DeviceSelectionDialog(
    devices: List<BluetoothDevice>,
    isScanning: Boolean,
    onDismiss: () -> Unit,
    onScanClick: () -> Unit,
    onDeviceSelected: (BluetoothDevice) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Dispositivos Bluetooth") },
        text = {
            Column {
                if (isScanning) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text("Buscando dispositivos...", style = MaterialTheme.typography.bodySmall)
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp)
                ) {
                    items(devices) { device ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onDeviceSelected(device) }
                                .padding(vertical = 8.dp)
                        ) {
                            Text(text = device.name ?: "Dispositivo desconocido", style = MaterialTheme.typography.bodyLarge)
                            Text(text = device.address, style = MaterialTheme.typography.bodySmall)
                            HorizontalDivider()
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onScanClick, enabled = !isScanning) {
                Text("Escanear")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

// Botón personalizado de bajo nivel para máxima fiabilidad táctil
@Composable
fun ControlButton(label: String, command: String, onCommand: (String) -> Unit) {
    var isPressed by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .size(80.dp)
            .padding(4.dp)
            .onPressAndRelease(
                onPress = { 
                    isPressed = true
                    onCommand(command) 
                },
                onRelease = { 
                    isPressed = false
                    onCommand("S") 
                }
            ),
        shape = MaterialTheme.shapes.medium,
        color = if (isPressed) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
        tonalElevation = if (isPressed) 0.dp else 4.dp,
        shadowElevation = if (isPressed) 0.dp else 2.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (isPressed) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}