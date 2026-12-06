package dev.brayansantamaria.sla;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import static dev.brayansantamaria.sla.MotorSla.*;

/** Se ejecuta con java, sin bibliotecas externas ni necesidad de activar -ea. */
public final class PruebasSla {
    private static final ZoneId ZONA = ZoneId.of("America/Bogota");
    private static int completadas;
    private static Instant t(String fecha) { return OffsetDateTime.parse(fecha).toInstant(); }
    private static void igual(Object esperado, Object real) {
        if (!Objects.equals(esperado, real)) throw new AssertionError("Esperado " + esperado + "; obtenido " + real);
    }
    private static void rechaza(Runnable accion) {
        try { accion.run(); } catch (IllegalArgumentException e) { return; }
        throw new AssertionError("Debía rechazar la entrada");
    }
    private static void caso(String nombre, Runnable accion) {
        accion.run(); completadas++; System.out.println("OK: " + nombre);
    }
    public static void main(String[] args) throws Exception {
        CalendarioLaboral calendario = CalendarioLaboral.oficina(ZONA, Set.of());
        caso("viernes cruza a lunes", () -> igual(t("2026-12-07T11:30:00-05:00"),
                calendario.sumar(t("2026-12-04T16:30:00-05:00"), Duration.ofHours(4))));
        caso("sábado empieza a contar el lunes", () -> igual(t("2026-12-07T12:00:00-05:00"),
                calendario.sumar(t("2026-12-05T10:00:00-05:00"), Duration.ofHours(4))));
        caso("antes de apertura", () -> igual(t("2026-12-07T09:00:00-05:00"),
                calendario.sumar(t("2026-12-07T06:00:00-05:00"), Duration.ofHours(1))));
        caso("cierre exacto se conserva", () -> igual(t("2026-12-04T17:00:00-05:00"),
                calendario.sumar(t("2026-12-04T16:00:00-05:00"), Duration.ofHours(1))));
        caso("apertura en cierre empieza el día siguiente", () -> igual(t("2026-12-07T09:00:00-05:00"),
                calendario.sumar(t("2026-12-04T17:00:00-05:00"), Duration.ofHours(1))));
        caso("festivo explícito y salto de año", () -> {
            var c = CalendarioLaboral.oficina(ZONA, Set.of(LocalDate.of(2027, 1, 1)));
            igual(t("2027-01-04T09:00:00-05:00"), c.sumar(t("2026-12-31T16:00:00-05:00"), Duration.ofHours(2)));
        });
        caso("consumo excluye noches y fin de semana", () -> igual(Duration.ofMinutes(90),
                calendario.transcurrido(t("2026-12-04T16:30:00-05:00"), t("2026-12-07T09:00:00-05:00"))));
        caso("duración cero y negativa", () -> {
            Instant inicio=t("2026-12-05T01:00:00-05:00");
            igual(inicio, calendario.sumar(inicio, Duration.ZERO));
            rechaza(() -> calendario.sumar(inicio, Duration.ofNanos(-1)));
            rechaza(() -> calendario.transcurrido(inicio.plusSeconds(1), inicio));
        });
        caso("cambio de hora se calcula con instantes", () -> {
            var c = new CalendarioLaboral(ZoneId.of("America/New_York"), LocalTime.of(1, 0), LocalTime.of(4, 0),
                    EnumSet.of(DayOfWeek.SUNDAY), Set.of());
            igual(t("2026-03-08T04:00:00-04:00"), c.sumar(t("2026-03-08T01:00:00-05:00"), Duration.ofHours(2)));
        });
        caso("crítica cuenta 24x7", () -> {
            var m = new MotorSla(calendario, Clock.fixed(t("2026-12-05T01:00:00-05:00"), ZONA));
            var r = m.evaluar(new Incidencia("C1", Prioridad.CRITICA, t("2026-12-04T23:50:00-05:00"), null));
            igual(t("2026-12-05T00:20:00-05:00"), r.vencimiento()); igual(Estado.ABIERTO_VENCIDO, r.estado());
        });
        caso("igualdad al plazo y un nanosegundo tarde", () -> {
            Instant abre=t("2026-12-07T08:00:00-05:00"), vence=abre.plusSeconds(30*60);
            var m = new MotorSla(calendario, Clock.fixed(vence, ZONA));
            igual(Estado.ABIERTO_EN_PLAZO, m.evaluar(new Incidencia("C1",Prioridad.CRITICA,abre,null)).estado());
            igual(Estado.RESUELTO_EN_PLAZO, m.evaluar(new Incidencia("C1",Prioridad.CRITICA,abre,vence)).estado());
            var tarde = new MotorSla(calendario, Clock.fixed(vence.plusNanos(1), ZONA));
            igual(Estado.ABIERTO_VENCIDO,tarde.evaluar(new Incidencia("C1",Prioridad.CRITICA,abre,null)).estado());
            igual(Estado.RESUELTO_FUERA_DE_PLAZO,tarde.evaluar(new Incidencia("C1",Prioridad.CRITICA,abre,vence.plusNanos(1))).estado());
        });
        caso("rechaza fechas futuras e invertidas", () -> {
            Instant ahora=t("2026-12-07T08:00:00-05:00"); var m=new MotorSla(calendario,Clock.fixed(ahora,ZONA));
            rechaza(() -> m.evaluar(new Incidencia("X",Prioridad.ALTA,ahora.plusSeconds(1),null)));
            rechaza(() -> m.evaluar(new Incidencia("X",Prioridad.ALTA,ahora,ahora.plusSeconds(1))));
            rechaza(() -> new Incidencia("X",Prioridad.ALTA,ahora,ahora.minusSeconds(1)));
        });
        caso("calendario inválido", () -> {
            rechaza(() -> new CalendarioLaboral(ZONA, LocalTime.NOON, LocalTime.NOON, Set.of(DayOfWeek.MONDAY),Set.of()));
            rechaza(() -> new CalendarioLaboral(ZONA, LocalTime.of(8,0), LocalTime.of(17,0), Set.of(),Set.of()));
        });
        caso("CSV conserva comillas, separadores, BOM y multilínea", () -> {
            var filas=List.of(List.of("a;b","una \"cita\"","dos\nlíneas",""));
            igual(filas,Csv.leer("\ufeff"+Csv.escribir(filas)));
            igual(List.of(List.of("a","b","")),Csv.leer("a;b;\r\n"));
            rechaza(() -> Csv.leer("\"sin cierre")); rechaza(() -> Csv.leer("\"a\"b;c"));
        });
        Path temp=Files.createTempDirectory("motor-sla-test-");
        try {
            Path entrada=temp.resolve("entrada.csv"), salida=temp.resolve("resultado.csv");
            String cabecera="id;prioridad;apertura;resolucion\n";
            Files.writeString(entrada,cabecera+"A1;ALTA;2026-12-04T16:30:00-05:00;\n",StandardCharsets.UTF_8);
            String[] comando={"--entrada",entrada.toString(),"--salida",salida.toString(),"--ahora","2026-12-07T12:00:00-05:00"};
            PrintStream silencio=new PrintStream(OutputStream.nullOutputStream());
            caso("CLI produce reporte reproducible", () -> {
                igual(0,Main.ejecutar(comando,silencio,silencio));
                try {
                    var fila=Csv.leer(Files.readString(salida)).get(1);
                    igual("2026-12-07T11:30-05:00",fila.get(4)); igual("ABIERTO_VENCIDO",fila.get(5));
                    igual("270",fila.get(6));
                } catch(IOException e) { throw new UncheckedIOException(e); }
            });
            Files.writeString(salida,"reporte anterior",StandardCharsets.UTF_8);
            Files.writeString(entrada,cabecera+"A1;ALTA;2026-12-04T16:30:00-05:00;\nA1;BAJA;2026-12-04T16:30:00-05:00;\n",StandardCharsets.UTF_8);
            caso("error no reemplaza un reporte anterior", () -> {
                igual(1,Main.ejecutar(comando,silencio,silencio));
                try { igual("reporte anterior",Files.readString(salida)); } catch(IOException e) { throw new UncheckedIOException(e); }
            });
            caso("CLI rechaza sobrescribir entrada y opciones repetidas", () -> {
                igual(1,Main.ejecutar(new String[]{"--entrada",entrada.toString(),"--salida",entrada.toString()},silencio,silencio));
                igual(1,Main.ejecutar(new String[]{"--entrada","a","--entrada","b"},silencio,silencio));
            });
        } finally {
            try (var files=Files.list(temp)) { for(Path file:files.toList()) Files.delete(file); }
            Files.delete(temp);
        }
        System.out.println("Pruebas completadas: " + completadas);
    }
}
