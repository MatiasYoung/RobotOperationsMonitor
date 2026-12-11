package ar.edu.dai.robotmonitor.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import ar.edu.dai.robotmonitor.remote.RobotDto
import ar.edu.dai.robotmonitor.repository.RobotRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class RobotFilter { ALL, CRITICAL }
enum class OperationStatus { IN_PROGRESS, ACCEPTED, REJECTED, UNKNOWN }

data class OperationUi(val status: OperationStatus, val message: String)

data class RobotUiState(
    val robots: List<RobotDto> = emptyList(),
    val hasSuccessfulFetch: Boolean = false,
    val refreshing: Boolean = true,
    val fleetMessage: String = "Cargando flota...",
    val filter: RobotFilter = RobotFilter.ALL,
    val search: String = "",
    val nowMillis: Long = System.currentTimeMillis(),
    val operations: Map<String, OperationUi> = emptyMap(),
    val operatorLoading: Boolean = false,
    val operatorMessage: String = "Sin consulta"
) {
    val visibleRobots: List<RobotDto>
        get() = robots.filter { robot ->
            val matchesFilter = filter == RobotFilter.ALL ||
                robot.status.equals("ERROR", ignoreCase = true) || robot.battery < 20
            val matchesSearch = robot.name.contains(search, ignoreCase = true) ||
                robot.id.contains(search, ignoreCase = true)
            matchesFilter && matchesSearch
        }
}

class RobotViewModel(private val repository: RobotRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(RobotUiState())
    val uiState = _uiState.asStateFlow()

    init {
        // Room is the source observed by the UI. The one initial fetch belongs to the ViewModel,
        // so recomposition and configuration changes never trigger additional requests.
        viewModelScope.launch {
            var firstSnapshot = true
            repository.storedFleet.collect { stored ->
                _uiState.update { current ->
                    val updated = current.copy(
                        robots = stored.robots,
                        hasSuccessfulFetch = stored.hasSuccessfulFetch
                    )
                    if (!current.refreshing && !current.fleetMessage.startsWith("Error")) {
                        updated.copy(fleetMessage = messageForStoredFleet(stored.robots, stored.hasSuccessfulFetch))
                    } else updated
                }
                if (firstSnapshot) {
                    firstSnapshot = false
                    // Load the durable snapshot first, so a fast HTTP failure can still report
                    // accurately whether cached robots (or a confirmed empty fleet) exist.
                    viewModelScope.launch { refresh() }
                }
            }
        }
        viewModelScope.launch {
            while (true) {
                delay(1_000)
                _uiState.update { it.copy(nowMillis = System.currentTimeMillis()) }
            }
        }
    }

    fun setFilter(filter: RobotFilter) = _uiState.update { it.copy(filter = filter) }
    fun setSearch(search: String) = _uiState.update { it.copy(search = search) }

    fun actualizar() {
        if (_uiState.value.refreshing) return
        viewModelScope.launch { refresh() }
    }

    private suspend fun refresh() {
        _uiState.update {
            it.copy(
                refreshing = true,
                fleetMessage = if (it.hasSuccessfulFetch) "Actualizando; se conserva la última flota guardada..." else "Cargando flota..."
            )
        }
        try {
            repository.refreshFleet()
            val stored = _uiState.value
            _uiState.update {
                it.copy(
                    refreshing = false,
                    fleetMessage = messageForStoredFleet(stored.robots, hasFetch = true),
                    hasSuccessfulFetch = true
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val current = _uiState.value
            val message = when {
                current.robots.isNotEmpty() -> "Error de comunicación; se conservan los datos guardados."
                current.hasSuccessfulFetch -> "Error de comunicación; se conserva la flota vacía confirmada."
                else -> "Error de comunicación; todavía no hay datos guardados."
            }
            _uiState.update { it.copy(refreshing = false, fleetMessage = message) }
        }
    }

    fun denialReason(robot: RobotDto): String? = denialReason(robot, _uiState.value)

    private fun denialReason(robot: RobotDto, state: RobotUiState): String? {
        if (robot.status.trim().uppercase() != "IDLE") return "No disponible: el estado debe ser IDLE."
        if (robot.battery < 20) return "No disponible: la batería debe ser de al menos 20%."
        val ageMillis = state.nowMillis - robot.updatedAt
        if (ageMillis > 30_000L) return "No disponible: la telemetría tiene más de 30 segundos."
        if (state.operations[robot.id]?.status == OperationStatus.IN_PROGRESS) {
            return "No disponible: ya hay una solicitud en curso para este robot."
        }
        return null
    }

    fun solicitarOperacion(id: String) {
        val robot = _uiState.value.robots.firstOrNull { it.id == id } ?: return
        val reason = denialReason(robot, _uiState.value)
        if (reason != null) {
            _uiState.update { state ->
                state.copy(operations = state.operations + (id to OperationUi(OperationStatus.REJECTED, reason)))
            }
            return
        }

        // Mark in-flight synchronously before launching the HTTP call to close the double-tap race.
        _uiState.update { state ->
            state.copy(operations = state.operations + (id to OperationUi(OperationStatus.IN_PROGRESS, "Enviando solicitud...")))
        }
        viewModelScope.launch {
            try {
                val reply = repository.requestOperation(id)
                val result = if (reply.accepted) {
                    OperationUi(OperationStatus.ACCEPTED, "Solicitud aceptada; esto no confirma ejecución física.")
                } else {
                    OperationUi(OperationStatus.REJECTED, "Solicitud rechazada explícitamente: ${reply.detail}")
                }
                _uiState.update { it.copy(operations = it.operations + (id to result)) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(operations = it.operations + (id to OperationUi(
                        OperationStatus.UNKNOWN,
                        "Resultado desconocido: falló la comunicación. No se reenvió la solicitud."
                    )))
                }
            }
        }
    }

    fun consultarOperador() {
        if (_uiState.value.operatorLoading) return
        _uiState.update { it.copy(operatorLoading = true, operatorMessage = "Consultando operador...") }
        viewModelScope.launch {
            try {
                val result = repository.consultOperator()
                _uiState.update {
                    it.copy(operatorLoading = false,
                        operatorMessage = "${result.source}: ${result.operator.name} (${result.operator.username})")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(operatorLoading = false, operatorMessage = "No se pudo consultar el operador.") }
            }
        }
    }

    private fun messageForStoredFleet(robots: List<RobotDto>, hasFetch: Boolean): String = when {
        !hasFetch -> "Sin información; todavía no se confirmó una consulta exitosa."
        robots.isEmpty() -> "Flota vacía confirmada."
        else -> "Consulta finalizada; ${robots.size} robots guardados localmente."
    }

    class Factory(private val repository: RobotRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(RobotViewModel::class.java))
            return RobotViewModel(repository) as T
        }
    }
}
