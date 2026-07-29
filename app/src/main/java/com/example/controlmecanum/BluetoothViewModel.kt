package com.example.controlmecanum

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.UUID

// 1. Estados posibles de la conexión
enum class ConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR
}

// 2. Centralización del estado de la UI
data class BluetoothUiState(
    val isScanning: Boolean = false,
    val showDialog: Boolean = false,
    val discoveredDevices: List<BluetoothDevice> = emptyList(),
    val connectionMessage: String = "",
    val status: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val logs: List<String> = emptyList()
)

@SuppressLint("MissingPermission")
class BluetoothViewModel : ViewModel() {

    private val myUUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private var bluetoothSocket: BluetoothSocket? = null
    private var readJob: kotlinx.coroutines.Job? = null
    
    // Canal de comandos para envío secuencial ultra-rápido
    private val commandChannel = Channel<String>(Channel.UNLIMITED)

    private val _uiState = MutableStateFlow(BluetoothUiState())
    val uiState: StateFlow<BluetoothUiState> = _uiState.asStateFlow()

    init {
        // Iniciar el procesador de comandos desde el principio
        startCommandProcessor()
    }

    private fun startCommandProcessor() {
        viewModelScope.launch(Dispatchers.IO) {
            for (comando in commandChannel) {
                if (_uiState.value.status == ConnectionStatus.CONNECTED) {
                    try {
                        bluetoothSocket?.outputStream?.write(comando.toByteArray())
                        bluetoothSocket?.outputStream?.flush()
                        addLog("ENVIADO: $comando (OK)")
                    } catch (e: IOException) {
                        e.printStackTrace()
                        _uiState.update { 
                            it.copy(
                                connectionMessage = "Fallo al enviar comando",
                                status = ConnectionStatus.ERROR
                            ) 
                        }
                        addLog("ERROR: Fallo al enviar $comando")
                    }
                }
            }
        }
    }

    fun setShowDialog(show: Boolean) {
        _uiState.update { it.copy(showDialog = show) }
    }

    fun setScanning(scanning: Boolean) {
        _uiState.update { it.copy(isScanning = scanning) }
    }

    fun addDevice(device: BluetoothDevice) {
        val currentList = _uiState.value.discoveredDevices.toMutableList()
        if (!currentList.contains(device)) {
            currentList.add(device)
            _uiState.update { it.copy(discoveredDevices = currentList) }
        }
    }

    fun clearDevices() {
        _uiState.update { it.copy(discoveredDevices = emptyList()) }
    }

    fun addDevices(devices: Collection<BluetoothDevice>) {
        val currentList = _uiState.value.discoveredDevices.toMutableList()
        devices.forEach {
            if (!currentList.contains(it)) currentList.add(it)
        }
        _uiState.update { it.copy(discoveredDevices = currentList) }
    }

    fun clearConnectionMessage() {
        _uiState.update { it.copy(connectionMessage = "") }
    }

    fun addLog(message: String) {
        _uiState.update { 
            val newList = it.logs.toMutableList()
            newList.add(0, message) // Agregar al inicio para ver lo más reciente arriba
            if (newList.size > 50) newList.removeAt(newList.size - 1) // Limitar a 50 entradas
            it.copy(logs = newList) 
        }
    }

    // 2. Conexión usando Corrutinas
    fun connectToDevice(device: BluetoothDevice, adapter: BluetoothAdapter?) {
        setShowDialog(false)
        if (adapter?.isDiscovering == true) {
            adapter.cancelDiscovery()
        }

        _uiState.update { it.copy(status = ConnectionStatus.CONNECTING) }
        addLog("Conectando a ${device.name ?: device.address}...")

        viewModelScope.launch(Dispatchers.IO) {
            try {
                bluetoothSocket?.close()
                readJob?.cancel()
                
                bluetoothSocket = device.createInsecureRfcommSocketToServiceRecord(myUUID)
                bluetoothSocket?.connect()

                _uiState.update { 
                    it.copy(
                        connectionMessage = "Conectado",
                        status = ConnectionStatus.CONNECTED
                    ) 
                }
                addLog("CONECTADO")
                
                // Iniciar bucle de lectura para detectar desconexión real-time
                startReadLoop()
                
            } catch (e: IOException) {
                e.printStackTrace()
                _uiState.update { 
                    it.copy(
                        connectionMessage = "Error de conexión",
                        status = ConnectionStatus.ERROR
                    ) 
                }
                addLog("ERROR: No se pudo conectar")
            }
        }
    }

    private fun startReadLoop() {
        readJob = viewModelScope.launch(Dispatchers.IO) {
            val inputStream = bluetoothSocket?.inputStream ?: return@launch
            val buffer = ByteArray(1024)
            
            while (true) {
                try {
                    val bytes = inputStream.read(buffer)
                    if (bytes > 0) {
                        val incomingData = String(buffer, 0, bytes)
                        addLog("RECIBIDO: $incomingData")
                    }
                } catch (e: IOException) {
                    // Si el read falla, es que se perdió la conexión (ej: robot apagado)
                    _uiState.update { 
                        it.copy(
                            connectionMessage = "Conexión perdida",
                            status = ConnectionStatus.ERROR
                        ) 
                    }
                    addLog("DESCONECTADO: Se perdió el enlace")
                    break
                }
            }
        }
    }

    // Envío de comandos ultra-rápido usando un canal
    fun sendCommand(comando: String) {
        if (_uiState.value.status != ConnectionStatus.CONNECTED) {
            // Log de depuración para saber si la UI está enviando el comando pero no hay conexión
            if (comando != "S") addLog("DEBUG: Intento de enviar $comando sin conexión")
            return
        }
        
        // Simplemente arrojamos el comando al canal
        viewModelScope.launch {
            commandChannel.send(comando)
        }
    }

    override fun onCleared() {
        super.onCleared()
        try {
            bluetoothSocket?.close()
        } catch (e: IOException) {
            e.printStackTrace()
        }
    }
}