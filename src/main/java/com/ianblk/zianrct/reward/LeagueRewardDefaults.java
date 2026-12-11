package com.ianblk.zianrct.reward;

import com.ianblk.zianrct.config.ConfigState;
import com.ianblk.zianrct.config.ZianRctConfig;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Premios de ejemplo de la Liga: solo AveCoins (coppercoin), únicos. El OP los ajusta a su servidor. */
public final class LeagueRewardDefaults {
    public static final String CURRENCY = "avecoins:coppercoin";
    /** Líderes en el orden de la cadena; el último de la cadena (maestra) cobra {@link #MASTER}. */
    static final long[] LEADERS = {100, 150, 200, 250, 300, 350, 400, 450, 500};
    static final long MASTER = 1000;
    private LeagueRewardDefaults() {}

    /** Cadena del perfil activo (vacía si la configuración aún no está cargada). */
    public static List<String> activeChain() {
        try {
            return ConfigState.current().activeProfileConfig().chain().stream().map(ZianRctConfig.ChainEntry::trainer)
                    .filter(id -> id != null && id.length() <= 128 && id.matches("[a-z0-9_.-]+")).toList();
        } catch (RuntimeException notLoaded) { return List.of(); }
    }
    /** True si AveCoins está y gestiona la moneda de los ejemplos (para avisar al OP; no cambia la siembra). */
    public static boolean currencyAvailable() {
        try { return AvecoinsWallet.bind().currency(CURRENCY); }
        catch (RuntimeException | LinkageError unavailable) { return false; }
    }
    /** Premio de ejemplo de un ID de la cadena, o null si no pertenece a ella. */
    public static RewardDefinition example(List<String> chain, String id) {
        int index = chain.indexOf(id);
        if (index < 0) return null;
        return new RewardDefinition(CURRENCY, index == chain.size() - 1 ? MASTER : LEADERS[Math.min(index, LEADERS.length - 1)], List.of());
    }
    public static Map<String, RewardDefinition> examples(List<String> chain) {
        Map<String, RewardDefinition> result = new LinkedHashMap<>();
        for (String id : chain) result.put(id, example(chain, id));
        return result;
    }
    public static boolean isExample(List<String> chain, String id, RewardDefinition definition) {
        return definition != null && definition.equals(example(chain, id));
    }
}
