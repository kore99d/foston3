package com.oficina.patinetetool.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.oficina.patinetetool.ScooterViewModel
import com.oficina.patinetetool.data.ExportHelper

/**
 * Bancada de ensaios: pensada pra testar, em laboratório, os limites
 * seguros de corrente/velocidade de controladoras e displays fabricados
 * na oficina. NÃO existe trava física aqui — a segurança real continua
 * sendo a bancada de teste, o fusível e a supervisão de quem está
 * testando. O que o app garante é não mandar, pelo software, nada acima
 * do limite configurado, e cortar sozinho se a telemetria ultrapassar.
 */
@Composable
fun BenchScreen(vm: ScooterViewModel) {
    val context = LocalContext.current
    var startAmps by remember { mutableStateOf("1") }
    var stepAmps by remember { mutableStateOf("1") }
    var intervalS by remember { mutableStateOf("3") }
    var targetAmps by remember { mutableStateOf(vm.selectedProfile.value.maxSafeCurrentAmps.toString()) }

    LaunchedEffect(vm.ble.lastStatusBytes.value) {
        vm.ble.lastStatusBytes.value?.let { vm.onTelemetryBytes(it) }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Bancada de Ensaios", style = MaterialTheme.typography.titleMedium)
        Text(
            "Perfil ativo: ${vm.selectedProfile.value.displayName}  •  " +
                "limite seguro: ${vm.selectedProfile.value.maxSafeCurrentAmps} A / " +
                "${vm.selectedProfile.value.maxSafeSpeedKmh} km/h",
            style = MaterialTheme.typography.bodySmall
        )

        Spacer(Modifier.height(8.dp))
        Card {
            Column(Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = vm.immobilityConfirmed.value,
                        onCheckedChange = { vm.immobilityConfirmed.value = it }
                    )
                    Text("Confirmo que a roda/motor está preso e imobilizado na bancada, seguro para girar sob carga.")
                }
                Text(
                    "Os botões de ensaio só ficam ativos com essa confirmação marcada.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Text("Telemetria ao vivo:", style = MaterialTheme.typography.labelLarge)
        if (vm.lastTelemetry.value.isEmpty()) {
            Text(
                "Nenhum dado ainda. Configure os campos de telemetria no perfil (Explorador BLE > Salvar como perfil) para ver aqui.",
                style = MaterialTheme.typography.bodySmall
            )
        } else {
            vm.lastTelemetry.value.forEach { (k, v) -> Text("$k: ${"%.2f".format(v)}") }
        }

        TelemetryChart(samples = vm.samples, modifier = Modifier.fillMaxWidth().height(120.dp).padding(vertical = 8.dp))

        Divider()
        Text("Rampa de corrente", style = MaterialTheme.typography.labelLarge)
        Row {
            OutlinedTextField(startAmps, { startAmps = it }, label = { Text("Início (A)") }, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(4.dp))
            OutlinedTextField(stepAmps, { stepAmps = it }, label = { Text("Passo (A)") }, modifier = Modifier.weight(1f))
        }
        Row {
            OutlinedTextField(intervalS, { intervalS = it }, label = { Text("Intervalo (s)") }, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(4.dp))
            OutlinedTextField(targetAmps, { targetAmps = it }, label = { Text("Alvo (A)") }, modifier = Modifier.weight(1f))
        }
        Row(modifier = Modifier.padding(top = 4.dp)) {
            Button(
                enabled = vm.immobilityConfirmed.value && !vm.rampRunning.value,
                onClick = {
                    vm.startCurrentRamp(
                        startAmps.toDoubleOrNull() ?: 1.0,
                        stepAmps.toDoubleOrNull() ?: 1.0,
                        (intervalS.toDoubleOrNull() ?: 3.0).toLong() * 1000,
                        targetAmps.toDoubleOrNull() ?: vm.selectedProfile.value.maxSafeCurrentAmps
                    )
                }
            ) { Text(if (vm.rampRunning.value) "Rampa em andamento..." else "Iniciar rampa") }
            Spacer(Modifier.width(8.dp))
            Button(onClick = { vm.stopRamp() }) { Text("Parar rampa") }
        }

        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { vm.emergencyStop("Acionada pelo operador") },
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
        ) { Text("PARADA DE EMERGÊNCIA") }

        Spacer(Modifier.height(8.dp))
        Row {
            Button(enabled = vm.immobilityConfirmed.value, onClick = { vm.identifyFirmware() }) {
                Text("Identificar firmware")
            }
            Spacer(Modifier.width(8.dp))
            Button(enabled = vm.immobilityConfirmed.value, onClick = { vm.backupParameters() }) {
                Text("Backup de parâmetros")
            }
        }

        Row(modifier = Modifier.padding(top = 4.dp)) {
            Button(onClick = {
                val file = ExportHelper.exportSamplesCsv(context, vm.selectedProfile.value.displayName, vm.samples)
                ExportHelper.shareFile(context, file)
            }) { Text("Exportar ensaio (CSV)") }
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                val file = ExportHelper.exportReportTxt(context, vm.selectedProfile.value.displayName, vm.lastReport.value)
                ExportHelper.shareFile(context, file)
            }) { Text("Exportar relatório") }
        }

        if (vm.lastReport.value.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(vm.lastReport.value, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun TelemetryChart(samples: List<com.oficina.patinetetool.data.TelemetrySample>, modifier: Modifier = Modifier) {
    val key = samples.lastOrNull()?.values?.keys?.firstOrNull()
    Canvas(modifier = modifier) {
        if (key == null || samples.size < 2) return@Canvas
        val values = samples.mapNotNull { it.values[key] }
        val minV = values.min()
        val maxV = values.max().let { if (it == minV) minV + 1.0 else it }
        val w = size.width
        val h = size.height
        val stepX = w / (values.size - 1).coerceAtLeast(1)
        for (i in 0 until values.size - 1) {
            val y1 = h - ((values[i] - minV) / (maxV - minV) * h).toFloat()
            val y2 = h - ((values[i + 1] - minV) / (maxV - minV) * h).toFloat()
            drawLine(
                color = Color(0xFF1565C0),
                start = Offset(i * stepX, y1),
                end = Offset((i + 1) * stepX, y2),
                strokeWidth = 4f
            )
        }
    }
}
