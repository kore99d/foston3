package com.oficina.patinetetool

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.oficina.patinetetool.data.ScooterProtocols
import com.oficina.patinetetool.ui.BenchScreen
import com.oficina.patinetetool.ui.ExplorerScreen

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: ScooterViewModel

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* resultado tratado pela UI ao tentar escanear de novo */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel = ScooterViewModel(applicationContext)

        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        permissionLauncher.launch(perms)

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppScreen(viewModel)
                }
            }
        }
    }
}

@Composable
fun AppScreen(vm: ScooterViewModel) {
    var mode by remember { mutableStateOf(0) } // 0=controle, 1=explorador, 2=bancada

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = mode) {
            Tab(selected = mode == 0, onClick = { mode = 0 }, text = { Text("Controle") })
            Tab(selected = mode == 1, onClick = { mode = 1 }, text = { Text("Explorador BLE") })
            Tab(selected = mode == 2, onClick = { mode = 2 }, text = { Text("Bancada") })
        }
        when (mode) {
            0 -> ControlScreen(vm)
            1 -> ExplorerScreen(vm)
            else -> BenchScreen(vm)
        }
    }
}

@Composable
fun ControlScreen(vm: ScooterViewModel) {
    val state by vm.ble.connectionState
    var expanded by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Oficina Patinete Tool", style = MaterialTheme.typography.headlineSmall)
        Text("Status: $state", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(12.dp))

        // Seletor de modelo/marca (inclui perfis salvos pela oficina)
        Box {
            OutlinedButton(onClick = { expanded = true }) {
                Text("Modelo: ${vm.selectedProfile.value.displayName}")
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                vm.profiles.forEach { profile ->
                    DropdownMenuItem(
                        text = { Text(profile.displayName) },
                        onClick = {
                            vm.selectProfile(profile)
                            expanded = false
                        }
                    )
                }
            }
        }
        Text(
            "Não achou a marca/modelo? Vá na aba \"Explorador BLE\" para descobrir o protocolo e salvar um perfil novo.",
            style = MaterialTheme.typography.bodySmall
        )

        Spacer(Modifier.height(12.dp))
        Row {
            Button(onClick = { vm.ble.startScan() }) { Text("Procurar patinetes") }
            Spacer(Modifier.width(8.dp))
            Button(onClick = { vm.ble.stopScan() }) { Text("Parar busca") }
        }

        Spacer(Modifier.height(8.dp))
        LazyColumn(modifier = Modifier.weight(1f)) {
            items(vm.ble.discovered) { dev ->
                ListItem(
                    headlineContent = { Text(dev.name) },
                    supportingContent = { Text(dev.address) },
                    modifier = Modifier.clickable {
                        vm.ble.stopScan()
                        vm.ble.connect(dev.device, vm.selectedProfile.value)
                    }
                )
            }
        }

        Divider(modifier = Modifier.padding(vertical = 12.dp))

        Text(
            "Velocidade máxima: ${vm.speedKmh.value} km/h " +
                "(limite de segurança do perfil: ${vm.selectedProfile.value.maxSafeSpeedKmh} km/h)"
        )
        Slider(
            value = vm.speedKmh.value.toFloat(),
            onValueChange = { vm.applySpeed(it.toInt()) },
            valueRange = 0f..vm.selectedProfile.value.maxSafeSpeedKmh.toFloat()
        )

        Text(
            "Limite de corrente: ${"%.1f".format(vm.currentAmps.value)} A " +
                "(limite de segurança do perfil: ${vm.selectedProfile.value.maxSafeCurrentAmps} A)"
        )
        Slider(
            value = vm.currentAmps.value.toFloat(),
            onValueChange = { vm.applyCurrentLimit(it.toDouble()) },
            valueRange = 0f..vm.selectedProfile.value.maxSafeCurrentAmps.toFloat()
        )
        Text(
            "Esses limites de segurança são definidos no perfil (Explorador BLE > Salvar como perfil) — " +
                "ajuste lá para liberar mais faixa de teste.",
            style = MaterialTheme.typography.bodySmall
        )

        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Travar roda")
            Spacer(Modifier.width(8.dp))
            Switch(
                checked = vm.wheelLocked.value,
                onCheckedChange = { vm.toggleWheelLock(it) }
            )
        }

        Spacer(Modifier.height(8.dp))
        Button(onClick = { vm.requestStatus() }) { Text("Consultar status") }

        vm.ble.lastStatusBytes.value?.let {
            Text("Último pacote recebido: ${it.joinToString(" ") { b -> "%02X".format(b) }}")
        }

        Divider(modifier = Modifier.padding(vertical = 8.dp))
        Text("Diagnóstico:", style = MaterialTheme.typography.labelLarge)
        LazyColumn(modifier = Modifier.heightIn(max = 120.dp)) {
            items(vm.ble.rawLog.take(20)) { entry ->
                Text(
                    "${entry.direction}: ${entry.text}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (entry.direction == "ERRO")
                        MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
