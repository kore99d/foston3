package com.oficina.patinetetool.ble

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import com.oficina.patinetetool.data.ScooterProtocolProfile
import com.oficina.patinetetool.data.bytesToHex
import java.util.UUID

data class DiscoveredDevice(val name: String, val address: String, val device: BluetoothDevice)

data class DiscoveredChar(
    val serviceUuid: UUID,
    val charUuid: UUID,
    val canRead: Boolean,
    val canWrite: Boolean,
    val canNotify: Boolean
)

data class LogEntry(val direction: String, val text: String) // TX, RX, INFO, ERRO

@SuppressLint("MissingPermission")
class BleManager(private val context: Context) {

    private val adapter: BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter

    private val mainHandler = Handler(Looper.getMainLooper())
    private var scanner: BluetoothLeScanner? = null
    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private var connectAttempts = 0
    private var pendingDevice: BluetoothDevice? = null
    private var pendingProfile: ScooterProtocolProfile? = null
    private var explorationMode = false

    val discovered = mutableStateListOf<DiscoveredDevice>()
    val connectionState = mutableStateOf("Desconectado")
    val lastStatusBytes = mutableStateOf<ByteArray?>(null)

    // --- Modo explorador genérico (funciona com qualquer marca/controladora) ---
    val exploredChars = mutableStateListOf<DiscoveredChar>()
    val rawLog = mutableStateListOf<LogEntry>()

    private fun log(direction: String, text: String) {
        rawLog.add(0, LogEntry(direction, text))
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val dev = result.device
            val name = dev.name ?: result.scanRecord?.deviceName ?: "Dispositivo sem nome"
            if (discovered.none { it.address == dev.address }) {
                discovered.add(DiscoveredDevice(name, dev.address, dev))
            }
        }

        override fun onScanFailed(errorCode: Int) {
            log("ERRO", "Busca falhou (código $errorCode). Verifique se o Bluetooth do celular está ligado e as permissões foram concedidas.")
        }
    }

    fun startScan() {
        if (adapter == null || !adapter.isEnabled) {
            log("ERRO", "Bluetooth do celular está desligado ou indisponível.")
            return
        }
        discovered.clear()
        scanner = adapter.bluetoothLeScanner
        if (scanner == null) {
            log("ERRO", "Não foi possível acessar o scanner BLE. Confirme as permissões do app.")
            return
        }
        try {
            scanner?.startScan(scanCallback)
            log("INFO", "Buscando dispositivos BLE perto...")
        } catch (e: SecurityException) {
            log("ERRO", "Permissão de Bluetooth não concedida. Abra as configurações do app e permita Bluetooth/Localização.")
        }
    }

    fun stopScan() {
        scanner?.stopScan(scanCallback)
    }

    /** Conecta usando um perfil conhecido (já sabe UUIDs e comandos). */
    fun connect(device: BluetoothDevice, profile: ScooterProtocolProfile) {
        explorationMode = false
        pendingDevice = device
        pendingProfile = profile
        connectAttempts = 0
        doConnect(device, profile)
    }

    /** Conecta em modo exploração: não assume nada, só descobre tudo. */
    fun connectForExploration(device: BluetoothDevice) {
        explorationMode = true
        pendingDevice = device
        pendingProfile = null
        connectAttempts = 0
        exploredChars.clear()
        doConnect(device, null)
    }

    private fun doConnect(device: BluetoothDevice, profile: ScooterProtocolProfile?) {
        connectAttempts++
        connectionState.value = "Conectando... (tentativa $connectAttempts)"
        log("INFO", "Conectando a ${device.address}...")

        // Pequena espera depois do scan evita o erro comum "status 133" do Android.
        mainHandler.postDelayed({
            try {
                gatt = device.connectGatt(context, false, buildCallback(profile))
            } catch (e: SecurityException) {
                connectionState.value = "Sem permissão de Bluetooth"
                log("ERRO", "Permissão de Bluetooth não concedida. Abra as configurações do app e permita Bluetooth/Localização.")
            }
        }, 400)
    }

    private fun buildCallback(profile: ScooterProtocolProfile?) = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                connectionState.value = "Conectado"
                log("INFO", "Conectado. Descobrindo serviços...")
                g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                if (status != BluetoothGatt.GATT_SUCCESS && connectAttempts < 3) {
                    // Falha típica (status 133 etc.): fecha e tenta de novo.
                    log("ERRO", "Falha ao conectar (status $status). Tentando de novo...")
                    g.close()
                    val dev = pendingDevice
                    if (dev != null) {
                        mainHandler.postDelayed({ doConnect(dev, pendingProfile) }, 600)
                    }
                } else {
                    connectionState.value = if (status == BluetoothGatt.GATT_SUCCESS)
                        "Desconectado" else "Desconectado (erro $status após $connectAttempts tentativas)"
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        log("ERRO", "Não conectou depois de $connectAttempts tentativas (status $status). " +
                            "Cheque se o patinete está ligado, perto, e se não está pareado/conectado em outro app/celular ao mesmo tempo.")
                    }
                }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                log("ERRO", "Falha ao descobrir serviços (status $status).")
                return
            }
            log("INFO", "Serviços encontrados: ${g.services.size}")

            if (explorationMode) {
                exploredChars.clear()
                for (service in g.services) {
                    for (c in service.characteristics) {
                        val props = c.properties
                        exploredChars.add(
                            DiscoveredChar(
                                serviceUuid = service.uuid,
                                charUuid = c.uuid,
                                canRead = props and BluetoothGattCharacteristic.PROPERTY_READ != 0,
                                canWrite = props and (BluetoothGattCharacteristic.PROPERTY_WRITE or
                                        BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0,
                                canNotify = props and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0
                            )
                        )
                        if (props and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) {
                            enableNotify(g, c)
                        }
                    }
                }
                if (exploredChars.isEmpty()) {
                    log("ERRO", "O dispositivo conectou mas não expôs nenhuma característica. Pode ser que precise parear (bond) antes, pelo menu de Bluetooth do Android.")
                }
            } else if (profile != null) {
                val service = g.getService(profile.serviceUuid)
                writeChar = service?.getCharacteristic(profile.writeCharUuid)
                enableNotify(g, service?.getCharacteristic(profile.notifyCharUuid))
                if (writeChar == null) {
                    connectionState.value = "Conectado, mas o perfil '${profile.displayName}' não bateu com este aparelho."
                    log("ERRO", "UUID de serviço/característica do perfil não encontrado neste dispositivo. Use o Explorador BLE para achar os UUIDs reais dele.")
                }
            }
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            lastStatusBytes.value = c.value
            log(if (explorationMode) "RX  [${c.uuid}]" else "RX", bytesToHex(c.value ?: ByteArray(0)))
        }

        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            log("READ [${c.uuid}]", bytesToHex(c.value ?: ByteArray(0)))
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                log("ERRO", "Escrita em ${c.uuid} falhou (status $status).")
            }
        }
    }

    private fun enableNotify(g: BluetoothGatt, c: BluetoothGattCharacteristic?) {
        if (c == null) return
        g.setCharacteristicNotification(c, true)
        val cccd = c.getDescriptor(UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"))
        cccd?.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        cccd?.let { g.writeDescriptor(it) }
    }

    fun disconnect() {
        gatt?.disconnect()
        gatt?.close()
        gatt = null
    }

    /** Envio usando o perfil conhecido (telas normais do app). */
    fun sendCommand(bytes: ByteArray) {
        val g = gatt ?: run { log("ERRO", "Não há conexão ativa para enviar o comando."); return }
        val c = writeChar ?: run { log("ERRO", "Característica de escrita não encontrada neste perfil/dispositivo."); return }
        writeRaw(g, c, bytes)
    }

    /** Envio manual no modo exploração: escolhe serviço/característica na hora. */
    fun sendRawTo(serviceUuid: UUID, charUuid: UUID, bytes: ByteArray) {
        val g = gatt ?: return
        val c = g.getService(serviceUuid)?.getCharacteristic(charUuid) ?: return
        writeRaw(g, c, bytes)
        log("TX  [$charUuid]", bytesToHex(bytes))
    }

    fun readFrom(serviceUuid: UUID, charUuid: UUID) {
        val g = gatt ?: return
        val c = g.getService(serviceUuid)?.getCharacteristic(charUuid) ?: return
        g.readCharacteristic(c)
    }

    private fun writeRaw(g: BluetoothGatt, c: BluetoothGattCharacteristic, bytes: ByteArray) {
        c.value = bytes
        c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        g.writeCharacteristic(c)
    }
}
