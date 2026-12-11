package ar.edu.dai.robotmonitor.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

// Infraestructura disponible, todavía no integrada en la aplicación inicial.
@Entity(tableName = "robots")
data class RobotEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sector: String,
    val battery: Int,
    val status: String,
    val updatedAt: Long
)

@Dao
interface RobotDao {
    @Query("SELECT * FROM robots ORDER BY id")
    fun observarTodos(): Flow<List<RobotEntity>>

    @Query("DELETE FROM robots")
    suspend fun eliminarTodos()

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertarTodos(robots: List<RobotEntity>)

    @Query("SELECT * FROM fleet_sync WHERE id = 1")
    fun observarSincronizacion(): Flow<FleetSyncEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarSincronizacion(sync: FleetSyncEntity)

}

@Entity(tableName = "fleet_sync")
data class FleetSyncEntity(
    @PrimaryKey val id: Int = 1,
    val lastSuccessfulFetch: Long
)

@Database(entities = [RobotEntity::class, FleetSyncEntity::class], version = 2, exportSchema = false)
abstract class RobotDatabase : RoomDatabase() {
    abstract fun robotDao(): RobotDao

    companion object {
        @Volatile private var instance: RobotDatabase? = null
        fun get(context: Context): RobotDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext,
                RobotDatabase::class.java, "robots.db")
                .fallbackToDestructiveMigration()
                .build().also { instance = it }
        }
    }
}
