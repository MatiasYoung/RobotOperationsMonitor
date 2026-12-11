package ar.edu.dai.robotmonitor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ar.edu.dai.robotmonitor.remote.RobotDto

@Composable
fun RobotCard(
    robot: RobotDto,
    nowMillis: Long,
    operation: OperationUi?,
    denialReason: String?,
    onOperation: () -> Unit
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("${robot.id} · ${robot.name}", style = MaterialTheme.typography.titleMedium)
            Text("Sector: ${robot.sector}")
            Text("Batería: ${robot.battery}% · Estado: ${robot.status}")
            LinearProgressIndicator(
                progress = (robot.battery / 100f).coerceIn(0f, 1f),
                modifier = Modifier.fillMaxWidth()
            )
            val seconds = ((nowMillis - robot.updatedAt) / 1000L).coerceAtLeast(0)
            Text("Antigüedad de telemetría: ${seconds}s", style = MaterialTheme.typography.bodySmall)
            if (denialReason != null) Text(denialReason, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error)
            Button(
                onClick = onOperation,
                enabled = denialReason == null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (operation?.status == OperationStatus.IN_PROGRESS) "Solicitud en curso..." else "Solicitar operación")
            }
            operation?.let {
                Text(it.message, style = MaterialTheme.typography.bodySmall,
                    color = if (it.status == OperationStatus.REJECTED || it.status == OperationStatus.UNKNOWN)
                        MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
        }
    }
}
