package com.oficina.patinetetool.data

/**
 * Descreve ONDE, dentro do pacote de notificação (BLE), fica um valor de
 * telemetria (corrente, tensão, temperatura, RPM...). Como quem vai
 * fabricar a controladora/firmware é a própria oficina, é a oficina quem
 * define esse layout — não existe "padrão" aqui, é o formato que vocês
 * mesmos projetarem no firmware.
 *
 * Leitura: 2 bytes little-endian a partir de byteOffset, multiplicados
 * por "scale" pra virar a unidade real (ex: se o firmware manda
 * miliamperes como inteiro, scale = 0.001 vira Amperes).
 */
data class TelemetryFieldSpec(
    val label: String,       // ex: "Corrente (A)"
    val byteOffset: Int,
    val scale: Double = 1.0,
    val signed: Boolean = true
)

data class TelemetrySample(val timestampMs: Long, val values: Map<String, Double>)

fun parseTelemetry(bytes: ByteArray, fields: List<TelemetryFieldSpec>): Map<String, Double> {
    val result = mutableMapOf<String, Double>()
    for (f in fields) {
        if (f.byteOffset < 0 || f.byteOffset + 1 >= bytes.size) continue
        val lo = bytes[f.byteOffset].toInt() and 0xFF
        val hi = bytes[f.byteOffset + 1].toInt() and 0xFF
        var raw = (hi shl 8) or lo
        if (f.signed && raw > 32767) raw -= 65536
        result[f.label] = raw * f.scale
    }
    return result
}
