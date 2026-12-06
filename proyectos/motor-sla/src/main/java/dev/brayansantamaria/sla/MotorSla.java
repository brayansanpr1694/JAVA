package dev.brayansantamaria.sla;

import java.time.*;
import java.util.Objects;

public final class MotorSla {
    public enum Prioridad {
        CRITICA(Duration.ofMinutes(30), false), ALTA(Duration.ofHours(4), true),
        NORMAL(Duration.ofHours(8), true), BAJA(Duration.ofHours(16), true);
        private final Duration objetivo;
        private final boolean laboral;
        Prioridad(Duration objetivo, boolean laboral) { this.objetivo = objetivo; this.laboral = laboral; }
        public Duration objetivo() { return objetivo; }
    }
    public enum Estado { ABIERTO_EN_PLAZO, ABIERTO_VENCIDO, RESUELTO_EN_PLAZO, RESUELTO_FUERA_DE_PLAZO }
    public record Incidencia(String id, Prioridad prioridad, Instant apertura, Instant resolucion) {
        public Incidencia {
            if (id == null || !id.matches("[A-Za-z0-9][A-Za-z0-9_-]{0,63}")) {
                throw new IllegalArgumentException("ID requerido: 1–64 letras, dígitos, guion o guion bajo");
            }
            Objects.requireNonNull(prioridad, "Prioridad requerida");
            Objects.requireNonNull(apertura, "Apertura requerida");
            if (resolucion != null && resolucion.isBefore(apertura)) {
                throw new IllegalArgumentException("La resolución precede a la apertura: " + id);
            }
        }
    }
    public record Resultado(Incidencia incidencia, Instant vencimiento, Estado estado,
                            Duration consumido, Instant evaluadoEn) {}
    private final CalendarioLaboral calendario;
    private final Clock reloj;
    public MotorSla(CalendarioLaboral calendario, Clock reloj) {
        this.calendario = Objects.requireNonNull(calendario);
        this.reloj = Objects.requireNonNull(reloj);
    }
    public Resultado evaluar(Incidencia incidencia) {
        Instant ahora = reloj.instant();
        Instant fin = incidencia.resolucion() == null ? ahora : incidencia.resolucion();
        if (incidencia.apertura().isAfter(ahora) || fin.isAfter(ahora)) {
            throw new IllegalArgumentException("La incidencia contiene fechas futuras: " + incidencia.id());
        }
        Prioridad prioridad = incidencia.prioridad();
        Instant vence = prioridad.laboral ? calendario.sumar(incidencia.apertura(), prioridad.objetivo)
                : incidencia.apertura().plus(prioridad.objetivo);
        boolean tarde = fin.isAfter(vence); // El instante exacto del vencimiento aún cumple.
        Estado estado = incidencia.resolucion() == null
                ? tarde ? Estado.ABIERTO_VENCIDO : Estado.ABIERTO_EN_PLAZO
                : tarde ? Estado.RESUELTO_FUERA_DE_PLAZO : Estado.RESUELTO_EN_PLAZO;
        Duration consumido = prioridad.laboral ? calendario.transcurrido(incidencia.apertura(), fin)
                : Duration.between(incidencia.apertura(), fin);
        return new Resultado(incidencia, vence, estado, consumido, ahora);
    }
}
