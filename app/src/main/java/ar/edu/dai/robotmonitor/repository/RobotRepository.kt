package ar.edu.dai.robotmonitor.repository

import ar.edu.dai.robotmonitor.local.RobotDatabase
import ar.edu.dai.robotmonitor.local.RobotEntity
import ar.edu.dai.robotmonitor.local.FleetSyncEntity
import ar.edu.dai.robotmonitor.mock.OperatorSource
import ar.edu.dai.robotmonitor.remote.ApiClient
import ar.edu.dai.robotmonitor.remote.OperatorDto
import ar.edu.dai.robotmonitor.remote.RobotDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import androidx.room.withTransaction

data class StoredFleet(val robots: List<RobotDto>, val hasSuccessfulFetch: Boolean)
data class OperatorResult(val source: String, val operator: OperatorDto)

class RobotRepository(
    private val database: RobotDatabase,
    private val client: ApiClient
) {
    private val dao = database.robotDao()

    val storedFleet: Flow<StoredFleet> = combine(
        dao.observarTodos(), dao.observarSincronizacion()
    ) { robots, sync ->
        StoredFleet(robots.map(RobotEntity::toDto), sync != null)
    }

    suspend fun refreshFleet() = withContext(Dispatchers.IO) {
        val completeFleet = client.api.obtenerRobots()
        // GET /robots is a full snapshot. Save even an empty list, atomically with its sync marker.
        database.withTransaction {
            dao.eliminarTodos()
            if (completeFleet.isNotEmpty()) dao.insertarTodos(completeFleet.map(RobotDto::toEntity))
            dao.guardarSincronizacion(FleetSyncEntity(lastSuccessfulFetch = System.currentTimeMillis()))
        }
    }

    suspend fun consultOperator(): OperatorResult = withContext(Dispatchers.IO) {
        val publicSource = client.operatorSource() == OperatorSource.PUBLIC
        val api = if (publicSource) client.publicOperator else client.mockOperator
        val operator = api.consultarOperador()
        OperatorResult(if (publicSource) "HTTPS público" else "Mock local", operator)
    }

    suspend fun requestOperation(id: String) = withContext(Dispatchers.IO) {
        client.api.solicitarOperacion(id)
    }
}

private fun RobotEntity.toDto() = RobotDto(id, name, sector, battery, status, updatedAt)
private fun RobotDto.toEntity() = RobotEntity(id, name, sector, battery, status, updatedAt)
