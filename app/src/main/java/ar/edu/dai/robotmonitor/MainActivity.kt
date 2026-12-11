package ar.edu.dai.robotmonitor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ar.edu.dai.robotmonitor.local.RobotDatabase
import ar.edu.dai.robotmonitor.mock.MockSettings
import ar.edu.dai.robotmonitor.remote.ApiClient
import ar.edu.dai.robotmonitor.repository.RobotRepository
import ar.edu.dai.robotmonitor.ui.RobotCard
import ar.edu.dai.robotmonitor.ui.RobotFilter
import ar.edu.dai.robotmonitor.ui.RobotViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: RobotViewModel by viewModels {
        val client = ApiClient(MockSettings(applicationContext))
        val repository = RobotRepository(RobotDatabase.get(applicationContext), client)
        RobotViewModel.Factory(repository)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF174C72))) {
                RobotScreen(viewModel)
            }
        }
    }
}

@Composable
private fun RobotScreen(viewModel: RobotViewModel) {
    val state = viewModel.uiState.collectAsStateWithLifecycle().value

    Scaffold { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text("Robot Operations Monitor", style = MaterialTheme.typography.headlineSmall)
                Text("DAI · Monitor de flota", style = MaterialTheme.typography.labelMedium)
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("Operador", style = MaterialTheme.typography.titleSmall)
                        OutlinedButton(onClick = viewModel::consultarOperador, enabled = !state.operatorLoading) {
                            Text("Consultar operador")
                        }
                        if (state.operatorLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(state.operatorMessage, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = state.search,
                    onValueChange = viewModel::setSearch,
                    label = { Text("Buscar por nombre o ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.filter == RobotFilter.ALL,
                        onClick = { viewModel.setFilter(RobotFilter.ALL) },
                        label = { Text("Todos") }
                    )
                    FilterChip(
                        selected = state.filter == RobotFilter.CRITICAL,
                        onClick = { viewModel.setFilter(RobotFilter.CRITICAL) },
                        label = { Text("Críticos") }
                    )
                }
            }
            item {
                Button(onClick = viewModel::actualizar, enabled = !state.refreshing,
                    modifier = Modifier.fillMaxWidth()) { Text("Actualizar") }
                if (state.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(state.fleetMessage, style = MaterialTheme.typography.bodyMedium)
            }
            item { Text("Robots: ${state.visibleRobots.size}", style = MaterialTheme.typography.titleMedium) }
            items(state.visibleRobots, key = { it.id }) { robot ->
                RobotCard(
                    robot = robot,
                    nowMillis = state.nowMillis,
                    operation = state.operations[robot.id],
                    denialReason = viewModel.denialReason(robot),
                    onOperation = { viewModel.solicitarOperacion(robot.id) }
                )
            }
        }
    }
}
