package dev.brayansantamaria.sla;

import java.time.*;
import java.util.*;

/** Ventana diaria sin turnos nocturnos; toda la aritmética usa instantes. */
public final class CalendarioLaboral {
    private final ZoneId zona;
    private final LocalTime inicio, fin;
    private final Set<DayOfWeek> dias;
    private final Set<LocalDate> festivos;

    public CalendarioLaboral(ZoneId zona, LocalTime inicio, LocalTime fin,
                            Set<DayOfWeek> dias, Set<LocalDate> festivos) {
        this.zona = Objects.requireNonNull(zona);
        this.inicio = Objects.requireNonNull(inicio);
        this.fin = Objects.requireNonNull(fin);
        this.dias = Set.copyOf(dias);
        this.festivos = Set.copyOf(festivos);
        if (!inicio.isBefore(fin) || dias.isEmpty()) {
            throw new IllegalArgumentException("Se requiere una jornada creciente y al menos un día laboral");
        }
    }

    public static CalendarioLaboral oficina(ZoneId zona, Set<LocalDate> festivos) {
        return new CalendarioLaboral(zona, LocalTime.of(8, 0), LocalTime.of(17, 0),
                EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), festivos);
    }

    private boolean habil(LocalDate fecha) {
        return dias.contains(fecha.getDayOfWeek()) && !festivos.contains(fecha);
    }
    private Instant apertura(LocalDate fecha) { return fecha.atTime(inicio).atZone(zona).toInstant(); }
    private Instant cierre(LocalDate fecha) { return fecha.atTime(fin).atZone(zona).toInstant(); }

    public Instant sumar(Instant desde, Duration duracion) {
        Objects.requireNonNull(desde); Objects.requireNonNull(duracion);
        if (duracion.isNegative()) throw new IllegalArgumentException("Duración negativa");
        if (duracion.isZero()) return desde;
        LocalDate fecha = desde.atZone(zona).toLocalDate();
        Instant cursor = desde;
        Duration restante = duracion;
        while (true) {
            if (habil(fecha)) {
                Instant abre = apertura(fecha), cierra = cierre(fecha);
                if (cursor.isBefore(abre)) cursor = abre;
                if (cursor.isBefore(cierra)) {
                    Duration disponible = Duration.between(cursor, cierra);
                    if (restante.compareTo(disponible) <= 0) return cursor.plus(restante);
                    restante = restante.minus(disponible);
                }
            }
            fecha = fecha.plusDays(1);
            cursor = apertura(fecha);
        }
    }

    public Duration transcurrido(Instant desde, Instant hasta) {
        Objects.requireNonNull(desde); Objects.requireNonNull(hasta);
        if (hasta.isBefore(desde)) throw new IllegalArgumentException("El fin precede al inicio");
        Duration total = Duration.ZERO;
        LocalDate fecha = desde.atZone(zona).toLocalDate();
        LocalDate ultima = hasta.atZone(zona).toLocalDate();
        while (!fecha.isAfter(ultima)) {
            if (habil(fecha)) {
                Instant abre = apertura(fecha), cierra = cierre(fecha);
                Instant a = desde.isAfter(abre) ? desde : abre;
                Instant b = hasta.isBefore(cierra) ? hasta : cierra;
                if (a.isBefore(b)) total = total.plus(Duration.between(a, b));
            }
            fecha = fecha.plusDays(1);
        }
        return total;
    }
}
