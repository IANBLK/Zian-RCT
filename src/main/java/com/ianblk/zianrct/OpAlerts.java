package com.ianblk.zianrct;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import java.util.*;

/** Avisos para los OP: los conectados al momento y los que entren mientras el problema siga activo. */
public final class OpAlerts {
    private OpAlerts() {}
    private static final Map<String, Component> ACTIVE = new LinkedHashMap<>();
    private static final Map<String, Long> LAST_LOG = new HashMap<>();
    private static MinecraftServer server;

    public static synchronized void bind(MinecraftServer s) { server = s; ACTIVE.clear(); LAST_LOG.clear(); }
    public static synchronized void unbind() { server = null; ACTIVE.clear(); LAST_LOG.clear(); }

    /** Registra el aviso (se repite a quien entre) y lo manda ahora a los OP conectados si es nuevo o cambió. */
    public static synchronized void raise(String id, Component message) {
        var old = ACTIVE.put(id, message);
        if (old != null && old.equals(message)) return;
        ZianRCT.LOGGER.error("[ZIAN-ALERT] {}: {}", id, Messages.plain(message));
        if (server != null) for (var player : server.getPlayerList().getPlayers()) send(player, message);
    }

    public static synchronized void clear(String id) { ACTIVE.remove(id); }

    public static synchronized void onJoin(ServerPlayer player) {
        for (var message : ACTIVE.values()) send(player, message);
    }

    private static void send(ServerPlayer player, Component message) {
        if (server != null && server.getPlayerList().isOp(player.getGameProfile()))
            player.sendSystemMessage(Messages.format(message.copy().withStyle(net.minecraft.ChatFormatting.RED)));
    }

    static synchronized void usageAlert(String id, String what, int level, long used, long cap) {
        raise("usage:" + id, Component.translatableWithFallback("zianrct.alert.usage",
                "%s ha llegado al %s de su límite (%s de %s). Revísalo antes de que se llene.",
                what, level == 2 ? "80 %" : "50 %", String.format(Locale.ROOT, "%,d", used), String.format(Locale.ROOT, "%,d", cap)));
    }

    static void failureAlert(String id, String what, String detail) {
        raise("failed:" + id, Component.translatableWithFallback("zianrct.alert.journal_blocked",
                "%s se ha bloqueado por un error de escritura (%s). Revisa el log y reinicia tras comprobar el archivo.", what, detail));
    }

    /** true como mucho una vez por intervalo y clave; para no llenar el log con el mismo error. */
    public static synchronized boolean logAllowed(String key, long intervalMillis) {
        long now = System.currentTimeMillis();
        Long last = LAST_LOG.get(key);
        if (last != null && now - last < intervalMillis) return false;
        if (LAST_LOG.size() > 256) LAST_LOG.clear();
        LAST_LOG.put(key, now);
        return true;
    }

    /** Error tragado hasta ahora: log con límite de frecuencia (una vez por minuto y clave). */
    public static void warnLimited(String key, String message, Throwable error) {
        if (logAllowed(key, 60_000L)) ZianRCT.LOGGER.warn("{} (aviso limitado a uno por minuto)", message, error);
    }
}
