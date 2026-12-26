package com.oficina.patinetetool

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oficina.patinetetool.ble.BleManager
import com.oficina.patinetetool.data.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class ScooterViewModel(context: Context) : ViewModel() {

    val ble = BleManager(context)
    private val customStore = CustomProfileStore(context)

    val profiles = mutableStateListOf<ScooterProtocolProfile>().apply {
        addAll(ScooterProtocols.allProfiles(customStore))
    }
    val selectedProfile = mutableStateOf(profiles.first())
    val speedKmh = mutableStateOf(25)
    val currentAmps = mutableStateOf(5.0)
    val wheelLocked = mutableStateOf(false)

    // ---- Bancada de ensaios ----
    val immobilityConfirmed = mutableStateOf(false)
    val samples = mutableStateListOf<TelemetrySample>()
    val lastTelemetry = mutableStateOf<Map<String, Double>>(emptyMap())
    val rampRunning = mutableStateOf(false)
    val safeTempLimitC = mutableStateOf(60.0)
    val lastReport = mutableStateOf("")
    private var rampJob: Job? = null

    fun reloadProfiles() {
        profiles.clear()
        profiles.addAll(ScooterProtocols.allProfiles(customStore))
    }

    fun selectProfile(profile: ScooterProtocolProfile) {
        selectedProfile.value = profile
        speedKmh.value = profile.maxSafeSpeedKmh.coerceAtMost(25)
        currentAmps.value = profile.maxSafeCurrentAmps.coerceAtMost(5.0)
        stopRamp()
        immobilityConfirmed.value = false
        samples.clear()
    }

    private fun clampSpeed(kmh: Int) = kmh.coerceIn(0, selectedProfile.value.maxSafeSpeedKmh)
    private fun clampCurrent(amps: Double) = amps.coerceIn(0.0, selectedProfile.value.maxSafeCurrentAmps)

    fun applySpeed(kmh: Int) {
        val safe = clampSpeed(kmh)
        speedKmh.value = safe
        ble.sendCommand(selectedProfile.value.commands.setSpeedLimit(safe))
    }

    fun applyCurrentLimit(amps: Double) {
        val safe = clampCurrent(amps)
        currentAmps.value = safe
        ble.sendCommand(selectedProfile.value.commands.setCurrentLimitAmps(safe))
    }

    fun toggleWheelLock(locked: Boolean) {
        wheelLocked.value = locked
        ble.sendCommand(selectedProfile.value.commands.setWheelLock(locked))
    }

    fun requestStatus() {
        ble.sendCommand(selectedProfile.value.commands.requestStatus())
    }

    fun saveCustomProfile(data: CustomProfileData) {
        customStore.save(data)
        reloadProfiles()
    }

    fun deleteCustomProfile(name: String) {
        customStore.delete(name)
        reloadProfiles()
    }

    /** Chamado pela tela sempre que um pacote de notificação chega. */
    fun onTelemetryBytes(bytes: ByteArray) {
        val fields = selectedProfile.value.telemetryFields
        if (fields.isEmpty()) return
        val values = parseTelemetry(bytes, fields)
        if (values.isEmpty()) return
        lastTelemetry.value = values
        samples.add(TelemetrySample(System.currentTimeMillis(), values))
        if (samples.size > 400) samples.removeAt(0)
        checkSafety(values)
    }

    private fun checkSafety(values: Map<String, Double>) {
        val current = values.entries.firstOrNull { it.key.contains("orrente") || it.key.contains("urrent") }?.value
        val temp = values.entries.firstOrNull { it.key.contains("emperatura") || it.key.contains("emp") }?.value
        val profile = selectedProfile.value
        if (current != null && current > profile.maxSafeCurrentAmps) {
            emergencyStop("Corrente lida (${"%.1f".format(current)}A) passou do limite de segurança.")
        } else if (temp != null && temp > safeTempLimitC.value) {
            emergencyStop("Temperatura lida (${"%.1f".format(temp)}°C) passou do limite de segurança.")
        }
    }

    /** Rampa gradual de corrente, com corte automático por segurança. */
    fun startCurrentRamp(startAmps: Double, stepAmps: Double, intervalMs: Long, targetAmps: Double) {
        if (!immobilityConfirmed.value) return
        stopRamp()
        rampRunning.value = true
        rampJob = viewModelScope.launch {
            var value = startAmps
            val target = clampCurrent(targetAmps)
            while (rampRunning.value && value <= target) {
                applyCurrentLimit(value)
                requestStatus()
                delay(intervalMs)
                value += stepAmps
            }
            rampRunning.value = false
        }
    }

    fun stopRamp() {
        rampJob?.cancel()
        rampJob = null
        rampRunning.value = false
    }

    /** Parada de emergência: zera corrente, trava roda, cancela qualquer ensaio em curso. */
    fun emergencyStop(reason: String = "Parada manual") {
        stopRamp()
        ble.sendCommand(selectedProfile.value.commands.emergencyStop())
        ble.sendCommand(selectedProfile.value.commands.setWheelLock(true))
        wheelLocked.value = true
        lastReport.value = "PARADA DE EMERGÊNCIA: $reason"
    }

    fun identifyFirmware() {
        val hex = selectedProfile.value.identifyCommandHex
        if (hex.isBlank()) {
            lastReport.value = "Este perfil não tem comando de identificação configurado."
            return
        }
        ble.sendCommand(parseHex(hex))
    }

    /** Envia, em sequência, todos os comandos de leitura configurados no perfil
     * e junta as respostas num relatório simples (usa o log de RX do BleManager). */
    fun backupParameters() {
        viewModelScope.launch {
            val commands = selectedProfile.value.backupReadCommandsHex
            if (commands.isEmpty()) {
                lastReport.value = "Este perfil não tem comandos de backup configurados."
                return@launch
            }
            val report = StringBuilder("Backup de parâmetros — ${selectedProfile.value.displayName}\n")
            for (hex in commands) {
                ble.sendCommand(parseHex(hex))
                delay(300)
                val resposta = ble.rawLog.firstOrNull { it.direction.startsWith("RX") }?.text ?: "(sem resposta)"
                report.append("Comando $hex -> $resposta\n")
            }
            lastReport.value = report.toString()
        }
    }
}
