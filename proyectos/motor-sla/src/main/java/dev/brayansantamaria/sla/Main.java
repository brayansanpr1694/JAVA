package dev.brayansantamaria.sla;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import static dev.brayansantamaria.sla.MotorSla.*;

public final class Main {
    private Main() {}
    public static void main(String[] args) {
        if (args.length == 0 || Arrays.asList(args).contains("--ayuda")) {
            System.out.println("Motor SLA: --entrada incidencias.csv --salida informe.csv [--ahora ISO-con-offset] [--zona America/Bogota] [--festivos fechas.txt]");
            return;
        }
        int codigo = ejecutar(args, System.out, System.err);
        if (codigo != 0) System.exit(codigo);
    }

    static int ejecutar(String[] args, PrintStream salida, PrintStream error) {
        try {
            Map<String, String> opciones = new HashMap<>();
            Set<String> permitidas = Set.of("--entrada", "--salida", "--ahora", "--zona", "--festivos");
            for (int i = 0; i < args.length; i += 2) {
                if (!permitidas.contains(args[i]) || i + 1 == args.length || opciones.putIfAbsent(args[i], args[i + 1]) != null) {
                    throw new IllegalArgumentException("Opción desconocida, repetida o sin valor: " + args[i]);
                }
            }
            if (!opciones.containsKey("--entrada") || !opciones.containsKey("--salida")) {
                throw new IllegalArgumentException("Se requieren --entrada y --salida");
            }
            Path entrada = Path.of(opciones.get("--entrada")).toAbsolutePath().normalize();
            Path destino = Path.of(opciones.get("--salida")).toAbsolutePath().normalize();
            if (entrada.equals(destino) || (Files.exists(destino) && Files.isSameFile(entrada, destino))) {
                throw new IllegalArgumentException("La salida debe ser distinta de la entrada");
            }
            ZoneId zona = ZoneId.of(opciones.getOrDefault("--zona", "America/Bogota"));
            Instant ahora = opciones.containsKey("--ahora") ? OffsetDateTime.parse(opciones.get("--ahora")).toInstant() : Instant.now();
            Set<LocalDate> festivos = new HashSet<>();
            if (opciones.containsKey("--festivos")) {
                for (String linea : Files.readAllLines(Path.of(opciones.get("--festivos")), StandardCharsets.UTF_8)) {
                    String fecha = linea.strip();
                    if (!fecha.isEmpty() && !fecha.startsWith("#")) festivos.add(LocalDate.parse(fecha));
                }
            }
            var motor = new MotorSla(CalendarioLaboral.oficina(zona, festivos), Clock.fixed(ahora, zona));
            List<List<String>> filas = Csv.leer(Files.readString(entrada, StandardCharsets.UTF_8));
            if (filas.isEmpty() || !filas.get(0).equals(List.of("id", "prioridad", "apertura", "resolucion"))) {
                throw new IllegalArgumentException("Encabezado esperado: id;prioridad;apertura;resolucion");
            }
            List<List<String>> informe = new ArrayList<>();
            informe.add(List.of("id", "prioridad", "apertura", "resolucion", "vencimiento", "estado", "minutos_consumidos", "minutos_objetivo", "evaluado_en", "zona"));
            Set<String> ids = new HashSet<>();
            for (int i = 1; i < filas.size(); i++) {
                List<String> fila = filas.get(i);
                if (fila.size() == 1 && fila.get(0).isBlank()) continue;
                if (fila.size() != 4) throw new IllegalArgumentException("Registro " + (i + 1) + ": se requieren cuatro columnas");
                String id = fila.get(0).strip();
                if (!ids.add(id)) throw new IllegalArgumentException("ID repetido: " + id);
                Incidencia ticket = new Incidencia(id, Prioridad.valueOf(fila.get(1).strip().toUpperCase(Locale.ROOT)),
                        OffsetDateTime.parse(fila.get(2).strip()).toInstant(), fila.get(3).isBlank() ? null : OffsetDateTime.parse(fila.get(3).strip()).toInstant());
                Resultado r = motor.evaluar(ticket);
                informe.add(List.of(id, ticket.prioridad().name(), fecha(ticket.apertura(), zona), fecha(ticket.resolucion(), zona),
                        fecha(r.vencimiento(), zona), r.estado().name(), Long.toString(r.consumido().toMinutes()),
                        Long.toString(ticket.prioridad().objetivo().toMinutes()), fecha(ahora, zona), zona.getId()));
            }
            if (ids.isEmpty()) throw new IllegalArgumentException("El CSV no contiene incidencias");
            Csv.guardar(destino, Csv.escribir(informe));
            salida.println("Incidencias evaluadas: " + ids.size() + "\nInforme: " + destino);
            return 0;
        } catch (IOException | IllegalArgumentException | DateTimeException e) {
            error.println("Error: " + e.getMessage());
            return 1;
        }
    }
    private static String fecha(Instant instante, ZoneId zona) {
        return instante == null ? "" : instante.atZone(zona).toOffsetDateTime().toString();
    }
}
