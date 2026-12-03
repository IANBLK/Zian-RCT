package com.ianblk.zianrct;

import java.util.HashMap;
import java.util.Map;

/** Aviso a los OP al 50 % y al 80 % de un tope; solo avisa al subir de nivel. Sin tipos de Minecraft para poder probarse. */
public final class UsageAlerts {
    private UsageAlerts() {}
    private static final Map<String, Integer> LEVELS = new HashMap<>();

    public static int level(long used, long cap) { return used * 10 >= cap * 8 ? 2 : used * 2 >= cap ? 1 : 0; }

    /** Un diario quedó bloqueado por un error de almacenamiento: aviso a los OP conectados y a los que entren. */
    public static void failed(String id, String what, Throwable error) {
        try { OpAlerts.failureAlert(id, what, String.valueOf(error.getMessage())); }
        catch (LinkageError withoutMinecraft) { /* pruebas unitarias sin Minecraft */ }
    }

    public static synchronized void reset() { LEVELS.clear(); }

    /** Devuelve el nivel recién alcanzado (1 = 50 %, 2 = 80 %) o 0 si no hay nada nuevo que avisar. */
    public static synchronized int check(String id, String what, long used, long cap) {
        int level = level(used, cap);
        if (level <= LEVELS.getOrDefault(id, 0)) return 0;
        LEVELS.put(id, level);
        try { OpAlerts.usageAlert(id, what, level, used, cap); }
        catch (LinkageError withoutMinecraft) { /* pruebas unitarias sin Minecraft */ }
        return level;
    }
}
