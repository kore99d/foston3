package com.oficina.patinetetool.data

import java.util.UUID

/**
 * Formato de frame genérico "55 AA LEN CMD PAYLOAD... CHECKSUM" — padrão
 * muito comum em controladoras clone e em firmware caseiro (é um bom
 * ponto de partida pra placa própria, já que soma simples é fácil de
 * implementar no microcontrolador também).
 */
private fun genericFrame(cmd: Byte, payload: ByteArray): ByteArray {
    val body = byteArrayOf(cmd) + payload
    val len = body.size.toByte()
    val header = byteArrayOf(0x55, 0xAA.toByte(), len)
    val frame = header + body
    val checksum = frame.fold(0) { acc, b -> acc + (b.toInt() and 0xFF) }.toByte()
    return frame + checksum
}

private class GenericCloneCommandSet(
    private val cmdSpeed: Byte = 0x01,
    private val cmdLock: Byte = 0x02,
    private val cmdCurrent: Byte = 0x03,
    private val cmdStatus: Byte = 0x10
) : ScooterCommandSet {
    override fun setSpeedLimit(kmh: Int): ByteArray =
        genericFrame(cmdSpeed, byteArrayOf(kmh.coerceIn(0, 255).toByte()))

    override fun setWheelLock(locked: Boolean): ByteArray =
        genericFrame(cmdLock, byteArrayOf(if (locked) 0x01 else 0x00))

    override fun setCurrentLimitAmps(amps: Double): ByteArray =
        genericFrame(cmdCurrent, byteArrayOf((amps * 10).toInt().coerceIn(0, 255).toByte()))

    override fun requestStatus(): ByteArray = genericFrame(cmdStatus, byteArrayOf())
}

object ScooterProtocols {

    // UUID genérico de serial-over-BLE no padrão Nordic UART — comum em
    // placas baseadas em nRF.
    private val NUS_SERVICE = UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E")
    private val NUS_WRITE = UUID.fromString("6E400002-B5A3-F393-E0A9-E50E24DCCA9E")
    private val NUS_NOTIFY = UUID.fromString("6E400003-B5A3-F393-E0A9-E50E24DCCA9E")

    // UUID FFE0/FFE1: o MAIS comum do mundo em módulos BLE baratos
    // (HM-10, AT-09, JDY-08/23/31, muitos clones "HC-xx BLE"). Muita
    // controladora/display chinês genérico, e provavelmente a placa que
    // vocês forem fabricar, vai usar justamente esse módulo ou um clone
    // dele. Aqui a MESMA característica (0xFFE1) é usada pra escrever E
    // pra receber notificação.
    private val FFE0_SERVICE = UUID.fromString("0000FFE0-0000-1000-8000-00805F9B34FB")
    private val FFE1_CHAR = UUID.fromString("0000FFE1-0000-1000-8000-00805F9B34FB")

    val PROFILES: List<ScooterProtocolProfile> = listOf(
        ScooterProtocolProfile(
            modelId = "GENERIC_UART_FFE0",
            displayName = "Genérico BLE UART — FFE0/FFE1 (HM-10 / AT-09 / JDY)",
            serviceUuid = FFE0_SERVICE,
            writeCharUuid = FFE1_CHAR,
            notifyCharUuid = FFE1_CHAR,
            maxSafeSpeedKmh = 70,
            maxSafeCurrentAmps = 30.0,
            commands = GenericCloneCommandSet()
        ),
        ScooterProtocolProfile(
            modelId = "GENERIC_NUS",
            displayName = "Genérico BLE UART — Nordic UART Service (template)",
            serviceUuid = NUS_SERVICE,
            writeCharUuid = NUS_WRITE,
            notifyCharUuid = NUS_NOTIFY,
            maxSafeSpeedKmh = 70,
            maxSafeCurrentAmps = 30.0,
            commands = GenericCloneCommandSet()
        ),
        ScooterProtocolProfile(
            modelId = "FOSTON_TEMPLATE",
            displayName = "Foston (template — confirme no Explorador BLE)",
            serviceUuid = FFE0_SERVICE,
            writeCharUuid = FFE1_CHAR,
            notifyCharUuid = FFE1_CHAR,
            maxSafeSpeedKmh = 70,
            maxSafeCurrentAmps = 30.0,
            commands = GenericCloneCommandSet()
        )
    )

    fun byId(modelId: String): ScooterProtocolProfile? = PROFILES.find { it.modelId == modelId }

    /** Perfis de fábrica + perfis que a oficina já salvou neste celular. */
    fun allProfiles(customStore: CustomProfileStore): List<ScooterProtocolProfile> =
        PROFILES + customStore.loadAll().map { it.toProfile() }
}
