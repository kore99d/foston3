package com.oficina.patinetetool.data

import java.util.UUID

/**
 * Perfil de protocolo de UM modelo/firmware/placa.
 *
 * maxSafeSpeedKmh e maxSafeCurrentAmps NÃO são limites "de fábrica" —
 * são limites de SEGURANÇA DE BANCADA que você define por ensaio, antes
 * de começar um teste. O app nunca manda um valor acima deles, mesmo que
 * você arraste o slider mais longe.
 */
data class ScooterProtocolProfile(
    val modelId: String,
    val displayName: String,
    val serviceUuid: UUID,
    val writeCharUuid: UUID,
    val notifyCharUuid: UUID,
    val maxSafeSpeedKmh: Int,
    val maxSafeCurrentAmps: Double,
    val commands: ScooterCommandSet,
    val telemetryFields: List<TelemetryFieldSpec> = emptyList(),
    val identifyCommandHex: String = "",
    val backupReadCommandsHex: List<String> = emptyList()
)

interface ScooterCommandSet {
    fun setSpeedLimit(kmh: Int): ByteArray
    fun setWheelLock(locked: Boolean): ByteArray
    fun setCurrentLimitAmps(amps: Double): ByteArray
    fun requestStatus(): ByteArray
    /** Comando "zera tudo/para já" usado na parada de emergência. */
    fun emergencyStop(): ByteArray = setCurrentLimitAmps(0.0)
}
