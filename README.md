# Robot Operations Monitor — Base del examen final DAI

Proyecto adaptado de **Jornadas** (`android.zip`) con el mismo Gradle Wrapper, AGP, Kotlin, compilador Compose, SDK y conjunto de dependencias. Se reemplazó el caso de jornadas por supervisión de robots y se cambió el identificador de aplicación para no sobrescribir Jornadas en el dispositivo. Se configuró Release con minificación para mantener la concordancia con la defensa escrita.

## Abrir y ejecutar

1. Descomprimir en una carpeta nueva y abrir esta carpeta (`RobotOperationsMonitor`) en Android Studio.
2. Seleccionar JDK 17 en Gradle JDK. Android SDK 34 debe estar instalado.
3. Sincronizar Gradle y ejecutar `app` en el emulador/dispositivo. El Wrapper ya está incluido; no ejecutar scripts de instalación ni actualizar versiones.


| Componente | Versión conservada de Jornadas |
|---|---|
| Gradle | 8.7 |
| AGP | 8.5.2 |
| Kotlin y kapt | 1.9.24 |
| Compose Compiler | 1.5.14 |
| Compose BOM | 2024.06.00 |
| Lifecycle | 2.8.3 |
| Room | 2.6.1 |
| Retrofit y converter-gson | 2.11.0 |
| compileSdk / targetSdk | 34 / 34 |
| minSdk / JDK | 26 / 17 |

No se agregaron dependencias directas nuevas. OkHttp y Gson se utilizan a través de las dependencias transitivas ya presentes en Jornadas. Para el ViewModel se puede usar `by viewModels()` de Activity, como en el proyecto anterior.

## Fuentes de datos

- **Flota y operaciones:** cliente Retrofit con interceptor OkHttp local. `GET /robots` y `POST /robots/{id}/operations` producen JSON y errores reproducibles. La URL `https://robot-exam.invalid/` es nominal; nunca se abre una conexión real. No hay servidor ni robot físico. El archivo `mock_config.json` selecciona los escenarios para las próximas llamadas.
- **Directorio ficticio de operadores:** `GET https://jsonplaceholder.typicode.com/users/1`, consulta pública por HTTPS (443), sin token. Muestra nombre y usuario. No se envían datos de flota ni credenciales. El cliente público es independiente del interceptor local y tiene un timeout total configurado de 8 segundos. No es autenticación ni autorización.
- **GET alternativo local:** mismo contrato `OperatorApi`, respuesta local controlada a `/users/1`. Permite probar el caso sin Internet. El origen se muestra explícitamente al obtener una respuesta; no hay fallback automático que oculte un error real. Los contadores GET/POST de flota no incluyen las consultas de directorio.

El GET público es complementario; las cuatro consignas se pueden resolver íntegramente sin conexión después del build. Si la red del aula falla, configurar `operatorSource` en `MOCK`. Las dependencias deben estar cacheadas por separado de la conectividad en ejecución.

## Implementación

La solución está organizada en capas: `ui/` contiene Compose y el `RobotViewModel`, `repository/` concentra el acceso a las fuentes, `local/` implementa Room y `remote/` conserva Retrofit y el contrato del mock.

- El ViewModel expone `StateFlow`; la pantalla lo recolecta con `collectAsStateWithLifecycle`. La carga inicial se inicia una sola vez desde el ViewModel y las actualizaciones manuales se disparan con el botón.
- Room observa la flota. Cada GET exitoso reemplaza la lista completa en una transacción, incluso cuando la respuesta es vacía. Un error no modifica la última copia local. Room conserva además la marca de consulta exitosa para identificar una flota vacía confirmada tras reiniciar la aplicación.
- El filtro crítico incluye estado `ERROR` o batería menor al 20%; la búsqueda por nombre e ID se combina con el filtro. El filtro y la búsqueda viven en el ViewModel y sobreviven a cambios de configuración.
- La solicitud operativa valida estado `IDLE`, batería mínima del 20%, telemetría de hasta 30 segundos y ausencia de otra solicitud en curso para ese robot. El ViewModel vuelve a validar al procesar la acción, bloquea dobles envíos y diferencia aceptación, rechazo explícito y resultado desconocido. No reintenta solicitudes.
- La aceptación se informa como aceptación de la solicitud, sin afirmar que el robot ejecutó físicamente la operación. El GET de operador sigue siendo auxiliar y no autentica ni autoriza.

`mock/` y `escenarios/` mantienen los escenarios suministrados; no se incorporaron controles de escenario a la interfaz. La tarea completa está en `CONSIGNA.md`.

El estado crítico, el filtrado, la persistencia, el aislamiento de capas y las reglas de operación son trabajo del estudiante. No se proporciona una solución.

## Configurar el mock sin interfaz de pruebas

El archivo por defecto es `app/src/main/assets/mock_config.json`. Para cambiarlo en el código, editarlo y volver a ejecutar la app. No se requiere cambiar Kotlin ni Gradle. El mock lee la configuración en cada consulta; la copia privada `files/mock_config.json`, si existe, tiene prioridad sobre el asset. Esto permite modificar un escenario sin recompilar, reiniciar, rotar ni borrar Room.

```json
{
  "fetchMode": "NORMAL",
  "operationMode": "ACCEPTED",
  "operatorSource": "PUBLIC"
}
```

`fetchMode`: NORMAL, LOW_BATTERY, RECOVERED, THRESHOLD, WORKING, EMPTY, HTTP_ERROR, TIMEOUT, STALE o CUSTOM. `operationMode`: ACCEPTED, REJECTED, TIMEOUT. `operatorSource`: PUBLIC o MOCK. Los valores son sensibles a mayúsculas. En CUSTOM, `robots` es una lista de objetos con `id`, `name`, `sector`, `battery`, `status`, `ageSeconds`; ver `escenarios/custom.json`. `ageSeconds` es relativo al momento de la consulta, no un timestamp absoluto. Los datos inválidos producen un error, nunca se reemplazan silenciosamente por el escenario normal. Los presets conservan las flotas de los exámenes.

