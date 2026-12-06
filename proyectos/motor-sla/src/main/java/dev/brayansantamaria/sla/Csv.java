package dev.brayansantamaria.sla;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** CSV UTF-8 con separador punto y coma, comillas escapadas y filas multilínea. */
public final class Csv {
    private Csv() {}
    public static List<List<String>> leer(String texto) {
        if (texto.startsWith("\ufeff")) texto = texto.substring(1);
        List<List<String>> filas = new ArrayList<>();
        List<String> fila = new ArrayList<>();
        StringBuilder celda = new StringBuilder();
        boolean comillas = false, cerrada = false;
        for (int i = 0; i < texto.length(); i++) {
            char c = texto.charAt(i);
            if (comillas) {
                if (c == '"') {
                    if (i + 1 < texto.length() && texto.charAt(i + 1) == '"') { celda.append('"'); i++; }
                    else { comillas = false; cerrada = true; }
                } else celda.append(c);
            } else if (c == ';' || c == '\n' || c == '\r') {
                fila.add(celda.toString()); celda.setLength(0); cerrada = false;
                if (c != ';') {
                    if (c == '\r' && i + 1 < texto.length() && texto.charAt(i + 1) == '\n') i++;
                    filas.add(List.copyOf(fila)); fila.clear();
                }
            } else if (c == '"') {
                if (cerrada || !celda.isEmpty()) throw new IllegalArgumentException("Comillas inesperadas en CSV");
                comillas = true;
            } else {
                if (cerrada) throw new IllegalArgumentException("Texto después de comillas de cierre");
                celda.append(c);
            }
        }
        if (comillas) throw new IllegalArgumentException("CSV con comillas sin cerrar");
        if (!fila.isEmpty() || !celda.isEmpty() || cerrada) { fila.add(celda.toString()); filas.add(List.copyOf(fila)); }
        return List.copyOf(filas);
    }
    public static String escribir(List<List<String>> filas) {
        StringBuilder texto = new StringBuilder();
        for (List<String> fila : filas) {
            StringJoiner linea = new StringJoiner(";");
            for (String celda : fila) linea.add("\"" + celda.replace("\"", "\"\"") + "\"");
            texto.append(linea).append('\n');
        }
        return texto.toString();
    }
    public static void guardar(Path destino, String contenido) throws IOException {
        Path absoluto = destino.toAbsolutePath().normalize();
        Files.createDirectories(absoluto.getParent());
        Path temporal = Files.createTempFile(absoluto.getParent(), ".sla-", ".tmp");
        try {
            Files.writeString(temporal, contenido, StandardCharsets.UTF_8);
            try { Files.move(temporal, absoluto, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (AtomicMoveNotSupportedException e) { Files.move(temporal, absoluto, StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(temporal); }
    }
}
