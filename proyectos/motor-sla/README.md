# Motor de SLA para incidencias de red

Primera versión ejecutable en **Java 17 o superior**, sin dependencias externas. Convierte un CSV de incidencias en un reporte con vencimiento, tiempo consumido y cumplimiento del plazo. Amplía el ejercicio [AcuerdosNivelServicio](../../java-intermedio/soluciones/AcuerdosNivelServicio.java) con calendario laboral y una aplicación de consola.

## Política de esta demostración

| Prioridad | Objetivo de resolución | Calendario |
| --- | ---: | --- |
| CRITICA | 30 minutos | Tiempo continuo, 24x7 |
| ALTA | 4 horas | Lunes a viernes, 08:00–17:00 |
| NORMAL | 8 horas | Lunes a viernes, 08:00–17:00 |
| BAJA | 16 horas | Lunes a viernes, 08:00–17:00 |

La zona predeterminada es `America/Bogota`. Los límites son una política ficticia de laboratorio, no un compromiso contractual. El festivo solo se excluye si lo proporcionas en el archivo de fechas. No se consulta un calendario oficial ni se descuentan almuerzos, pausas o estados de espera.

## Ejecutar en Windows

Necesitas un **JDK**, con `java` y `javac` en PATH; un JRE por sí solo no compila el código. Abre PowerShell en esta carpeta:

```powershell
.\ejecutar.ps1 -Probar
.\ejecutar.ps1 -Ahora '2026-12-07T12:00:00-05:00'
```

El segundo comando evalúa los cinco tickets de ejemplo con un reloj fijo. La fecha es deliberadamente explícita para que la demo produzca siempre el mismo resultado, aunque la ejecutes antes o después de ese día. El informe queda en `salidas/informe.csv`.

Para tus datos, omite `-Ahora` si deseas usar el instante real de ejecución:

```powershell
.\ejecutar.ps1 -Entrada 'mis-incidencias.csv' -Salida 'salidas/mi-informe.csv' -Festivos 'ejemplos/festivos.txt'
```

El script siempre compila antes de ejecutar y detiene la operación si hay errores. `-Probar` ejecuta la suite en lugar de generar el reporte. No requiere cambiar la política de ejecución: si tu equipo bloquea scripts, usa los comandos Java de la sección siguiente.

## Linux/macOS o ejecución manual

Desde esta carpeta:

```sh
sh verificar.sh
java -cp build/classes dev.brayansantamaria.sla.Main --entrada ejemplos/incidencias.csv --salida salidas/informe.csv --ahora 2026-12-07T12:00:00-05:00
```

En cualquier sistema puedes compilar los cuatro archivos de `src/main/java/dev/brayansantamaria/sla` con `javac --release 17 -encoding UTF-8 -d build/classes` seguido de sus rutas. Para ver las opciones:

```sh
java -cp build/classes dev.brayansantamaria.sla.Main --ayuda
```

## Formato de entrada

CSV UTF-8, separador **punto y coma**, encabezados exactos:

```csv
id;prioridad;apertura;resolucion
INC-001;ALTA;2026-12-04T16:30:00-05:00;2026-12-07T11:00:00-05:00
INC-002;CRITICA;2026-12-07T10:00:00-05:00;
```

- ID único de hasta 64 caracteres: letras, números, guion o guion bajo; empieza con letra o número.
- Prioridades: CRITICA, ALTA, NORMAL, BAJA. Se admiten minúsculas, sin acentos.
- Fechas ISO 8601 **con offset**, como `-05:00` o `Z`. No se aceptan fechas sin zona horaria.
- La resolución vacía significa que sigue abierta. Ninguna fecha puede superar el instante de evaluación ni la resolución preceder a la apertura.
- El lector admite comillas escapadas, BOM y finales de línea CRLF/LF. La cabecera sigue siendo exacta.
- Los festivos se proporcionan como `AAAA-MM-DD`, uno por línea; se omiten líneas vacías y comentarios que empiezan con `#`.

La CLI también acepta `--zona America/Bogota`, `--festivos fechas.txt`, `--entrada`, `--salida` y `--ahora`. El script PowerShell expone las mismas opciones con un guion y nombres en español.

## Cómo se calcula

Una incidencia ALTA abierta el viernes 4 de diciembre de 2026 a las 16:30 consume 30 minutos ese día y las 3 horas y media restantes el lunes 7, de 08:00 a 11:30. Su vencimiento es **lunes 11:30**. Una CRITICA abierta el mismo viernes a las 16:50 vence a las **17:20**, aunque la jornada termine a las 17:00.

El instante exacto del vencimiento todavía cumple el plazo; un nanosegundo posterior ya lo supera. Los estados son:

- `ABIERTO_EN_PLAZO` / `ABIERTO_VENCIDO`.
- `RESUELTO_EN_PLAZO` / `RESUELTO_FUERA_DE_PLAZO`.

El tiempo consumido de un ticket resuelto se detiene en su resolución. En un ticket abierto se detiene en el instante de evaluación. Para prioridades laborales se suman únicamente las intersecciones con jornadas hábiles; para CRITICA se usa la duración continua. `minutos_consumidos` redondea hacia abajo a minutos completos, pero el estado compara instantes sin ese redondeo.

El plazo es un instante fijo. Una incidencia que venció al cierre sigue vencida durante la noche, aunque sus minutos hábiles consumidos no aumenten hasta la siguiente jornada. La suma opera con instantes y fechas locales para respetar cambios de offset si eliges otra zona.

## Salida y trazabilidad

El CSV contiene ID, prioridad, apertura, resolución, vencimiento, estado, minutos consumidos, minutos objetivo, instante de evaluación y zona. Todas las filas usan el mismo reloj. Puedes abrirlo en una hoja de cálculo indicando UTF-8 y punto y coma.

El lote se valida completo antes de escribir. Si una fila es inválida, el proceso termina con código 1 y conserva un informe anterior. La salida se escribe primero en un temporal y se reemplaza al terminar. Nunca se permite usar el archivo de entrada como salida. Una ejecución correcta sí reemplaza el reporte del destino seleccionado.

## Código y pruebas

- `CalendarioLaboral`: suma y consumo de tiempo en jornadas, fines de semana y festivos configurados.
- `MotorSla`: prioridades, fecha límite y estados, con `Clock` inyectable.
- `Csv`: lectura, escape y escritura mediante archivo temporal.
- `Main`: validación del lote y CLI.
- `PruebasSla`: **17 casos** sin bibliotecas externas; incluye cambio de hora, igualdad al vencimiento, CSV malformado, fechas futuras y conservación del reporte ante errores.

La compilación usa `--release 17`; se comprobó en JDK 25. El workflow ejecuta la suite en JDK 17. Es una herramienta de lote: todavía no hay API, base de datos, calendario automático, interfaz ni integración con la mesa de ayuda.
