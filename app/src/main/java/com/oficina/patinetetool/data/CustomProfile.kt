package com.oficina.patinetetool.data

import java.util.UUID

/**
 * Perfil criado PELA OFICINA (pelo Explorador BLE, ou escrito à mão pra
 * uma placa fabricada por vocês). Campos *Hex guardam bytes em texto,
 * ex: "55 AA 03 01 19 7F". Use "{V}" para marcar onde entra o valor
 * (km/h ou amperagem x10) como um byte hexadecimal.
 */
data class CustomProfileData(
    val name: String,
    val serviceUuid: String,
    val writeCharUuid: String,
    val notifyCharUuid: String,
    val maxSafeSpeedKmh: Int = 70,
    val maxSafeCurrentAmps: Double = 20.0,
    val speedTemplateHex: String = "",
    val lockOnHex: String = "",
    val lockOffHex: String = "",
    val currentTemplateHex: String = "",
    val statusHex: String = "",
    val telemetryFields: List<TelemetryFieldSpec> = emptyList(),
    val identifyCommandHex: String = "",
    val backupReadCommandsHex: List<String> = emptyList()
)

fun parseHex(hex: String): ByteArray =
    hex.trim().split(Regex("\\s+"))
        .filter { it.isNotBlank() }
        .map { it.removePrefix("0x").toInt(16).toByte() }
        .toByteArray()

fun bytesToHex(bytes: ByteArray): String =
    bytes.joinToString(" ") { "%02X".format(it) }

private class CustomCommandSet(private val data: CustomProfileData) : ScooterCommandSet {
    override fun setSpeedLimit(kmh: Int): ByteArray {
        val valueHex = "%02X".format(kmh.coerceIn(0, 255))
        return parseHex(data.speedTemplateHex.replace("{V}", valueHex))
    }

    override fun setWheelLock(locked: Boolean): ByteArray =
        parseHex(if (locked) data.lockOnHex else data.lockOffHex)

    override fun setCurrentLimitAmps(amps: Double): ByteArray {
        val valueHex = "%02X".format((amps * 10).toInt().coerceIn(0, 255))
        return parseHex(data.currentTemplateHex.replace("{V}", valueHex))
    }

    override fun requestStatus(): ByteArray = parseHex(data.statusHex)
}

fun CustomProfileData.toProfile(): ScooterProtocolProfile = ScooterProtocolProfile(
    modelId = "CUSTOM_$name",
    displayName = "$name (perfil salvo)",
    serviceUuid = UUID.fromString(serviceUuid),
    writeCharUuid = UUID.fromString(writeCharUuid),
    notifyCharUuid = UUID.fromString(notifyCharUuid),
    maxSafeSpeedKmh = maxSafeSpeedKmh,
    maxSafeCurrentAmps = maxSafeCurrentAmps,
    commands = CustomCommandSet(this),
    telemetryFields = telemetryFields,
    identifyCommandHex = identifyCommandHex,
    backupReadCommandsHex = backupReadCommandsHex
)
