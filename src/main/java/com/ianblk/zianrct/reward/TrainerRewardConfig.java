package com.ianblk.zianrct.reward;
import com.ianblk.zianrct.storage.StorageFiles;

import com.google.gson.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import com.ianblk.zianrct.LocalizedException;

public final class TrainerRewardConfig {
    /** Aviso de fallos no fatales (el servicio lo conecta al log; las pruebas no necesitan logger). */
    private volatile java.util.function.BiConsumer<String, Throwable> warn = (message, error) -> {};
    public void onWarn(java.util.function.BiConsumer<String, Throwable> warn) { this.warn = warn; }
    /** Quién hace el cambio (para el registro); la consola usa el UUID cero. */
    public record Actor(UUID id, String name) { public static final Actor CONSOLE = new Actor(new UUID(0, 0), "console"); }
    private final Path path;
    private final RewardConfigHistory history;
    private Model model;
    private TrainerRewardConfig(Path path, Model model, List<String> chain) { this.path = path; this.model = model; this.chain = List.copyOf(chain); this.history = new RewardConfigHistory(path, RewardConfigHistory.KEEP, java.time.Clock.systemUTC()); }
    /** Sin cadena de la liga: no siembra premios de ejemplo (pruebas y usos sin liga). */
    public static TrainerRewardConfig open(Path path) throws IOException { return open(path, List.of(), false); }
    /** Abre (o crea) el archivo; si es v1/v2 o nuevo, siembra los ejemplos de la cadena que falten y escribe v3. */
    public static TrainerRewardConfig open(Path path, List<String> chain) throws IOException {
        return open(path, chain, chain.isEmpty());
    }
    private static TrainerRewardConfig open(Path path, List<String> chain, boolean deferSeeding) throws IOException {
        var config = new TrainerRewardConfig(path, new Model(CURRENT_VERSION, true, Map.of()), chain); config.deferSeeding = deferSeeding;
        config.load();
        return config;
    }
    /** Resumen de la última migración o creación con ejemplos, para el log INFO de quien abre; null si no hubo. */
    public synchronized String migrationNote() { return migrationNote; }
    private static final int CURRENT_VERSION = 3;
    private final List<String> chain;
    private String migrationNote, deferredNote;
    private boolean deferSeeding;
    /** Aviso (WARN) si no se sembró por tener la cadena vacía; null si no. */
    public synchronized String deferredNote() { return deferredNote; }
    private void load() throws IOException {
        migrationNote = null; deferredNote = null;
        if (!StorageFiles.exists(path)) {
            if (deferSeeding) { deferredNote = "Cadena de la Liga vacía (configuración no cargada): no se crea zianrct-rewards.json ni se siembran ejemplos; se reintentará en el siguiente arranque"; return; }
            Model initial = seeded(new Model(CURRENT_VERSION, true, Map.of()));
            RewardFiles.write(path, initial);
            model = initial;
            if (initial.trainers().size() > 0) migrationNote = "Archivo de recompensas nuevo con " + initial.trainers().size() + " premios de ejemplo de la Liga";
            return;
        }
        Model loaded = parse(RewardFiles.read(path, 1048576));
        if (loaded.schemaVersion() < CURRENT_VERSION && deferSeeding) deferredNote = "Cadena de la Liga vacía (configuración no cargada): zianrct-rewards.json sigue en v" + loaded.schemaVersion() + "; la migración con ejemplos se reintentará en el siguiente arranque";
        else if (loaded.schemaVersion() < CURRENT_VERSION) {
            Model migrated = seeded(new Model(CURRENT_VERSION, loaded.enabled(), loaded.trainers()));
            Path backup = path.resolveSibling(path.getFileName() + ".v" + loaded.schemaVersion() + ".bak");
            if (StorageFiles.exists(backup)) backup = path.resolveSibling(path.getFileName() + ".v" + loaded.schemaVersion() + "-" + System.currentTimeMillis() + ".bak");
            RewardFiles.writeEncoded(backup, new String(StorageFiles.readAllBytes(path), java.nio.charset.StandardCharsets.UTF_8));
            RewardFiles.write(path, migrated);
            migrationNote = "Recompensas migradas de v" + loaded.schemaVersion() + " a v" + CURRENT_VERSION + ": "
                    + (migrated.trainers().size() - loaded.trainers().size()) + " premios de ejemplo añadidos; copia en " + backup.getFileName();
            loaded = migrated;
        }
        model = loaded;
    }
    /** Añade el ejemplo de cada ID de la cadena que no tenga entrada; nunca toca una existente. */
    private Model seeded(Model base) {
        Map<String, RewardDefinition> next = new LinkedHashMap<>(base.trainers());
        for (String id : chain) if (!next.containsKey(id) && next.size() < 256) next.put(id, LeagueRewardDefaults.example(chain, id));
        return new Model(base.schemaVersion(), base.enabled(), Collections.unmodifiableMap(next));
    }
    static Model parse(JsonElement root) throws IOException {
        try {
            var json = root.getAsJsonObject();
            requireKeys(json, Set.of("schemaVersion", "enabled", "trainers"));
            int version=json.get("schemaVersion").getAsBigDecimal().intValueExact();
            if(version<1 || version>CURRENT_VERSION)throw new IllegalArgumentException("Versión no soportada");
            if (!json.get("enabled").isJsonPrimitive() || !json.get("enabled").getAsJsonPrimitive().isBoolean())
                throw new IllegalArgumentException("enabled debe ser booleano");
            var trainers = json.getAsJsonObject("trainers");
            if (trainers.size() > 256) throw new IllegalArgumentException("Máximo 256 entrenadores");
            Map<String, RewardDefinition> definitions = new LinkedHashMap<>();
            for (var entry : trainers.entrySet()) {
                validId(entry.getKey());
                var definition = entry.getValue().getAsJsonObject();
                requireKeys(definition, version==1?Set.of("currency", "coins", "items"):Set.of("currency", "coins", "items","mode","cooldownMinutes"));
                List<String> items = new ArrayList<>();
                for (var item : definition.getAsJsonArray("items")) {
                    if (!item.isJsonPrimitive() || !item.getAsJsonPrimitive().isString()) throw new IllegalArgumentException("Objeto inválido");
                    items.add(item.getAsString());
                }
                definitions.put(entry.getKey(), new RewardDefinition(definition.get("currency").getAsString(),
                        definition.get("coins").getAsBigDecimal().longValueExact(), items,
                        version==1?RewardDefinition.Mode.UNIQUE:RewardDefinition.Mode.valueOf(definition.get("mode").getAsString()),
                        version==1?0:definition.get("cooldownMinutes").getAsBigDecimal().longValueExact()));
            }
            return new Model(version, json.get("enabled").getAsBoolean(), Collections.unmodifiableMap(definitions));
        } catch (RuntimeException error) { throw new IOException("Configuración de recompensas inválida", error); }
    }
    private static void requireKeys(JsonObject object, Set<String> keys) {
        if (!object.keySet().equals(keys)) throw new IllegalArgumentException("Campos incompletos o desconocidos");
    }
    static void validId(String id) {
        if (id == null || id.length() > 128 || !id.matches("[a-z0-9_.-]+")) throw new IllegalArgumentException("ID de entrenador inválido");
    }
    public synchronized boolean enabled() { return model.enabled(); }
    public synchronized Map<String, RewardDefinition> definitions() { return Map.copyOf(model.trainers()); }
    public synchronized RewardDefinition definition(String trainer) { return model.trainers().get(trainer); }
    public synchronized void set(String trainer, RewardDefinition definition) throws IOException {
        set(trainer, definition, Actor.CONSOLE, definition == null ? "remove" : "set");
    }
    public synchronized void set(String trainer, RewardDefinition definition, Actor actor, String operation) throws IOException {
        validId(trainer);
        Map<String, RewardDefinition> next = new LinkedHashMap<>(model.trainers());
        if (definition == null) next.remove(trainer); else next.put(trainer, definition);
        if (next.size() > 256) throw new IOException("Máximo 256 entrenadores");
        Model candidate = new Model(CURRENT_VERSION, model.enabled(), Collections.unmodifiableMap(next));
        save(candidate, actor, trainer + " " + operation); model = candidate;
    }
    public synchronized void enabled(boolean enabled) throws IOException { enabled(enabled, Actor.CONSOLE); }
    public synchronized void enabled(boolean enabled, Actor actor) throws IOException {
        Model candidate = new Model(CURRENT_VERSION, enabled, model.trainers());
        save(candidate, actor, "- enabled=" + enabled); model = candidate;
    }
    /** Copia el archivo actual, escribe y registra. Si el actual existe y no se puede leer o no es válido, no se escribe nada. */
    private void save(Model candidate, Actor actor, String summary) throws IOException {
        if (RewardFiles.GSON.toJson(candidate).getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 1048576)
            throw new IOException("La configuración supera 1 MiB; se conserva la anterior");
        if (StorageFiles.exists(path)) {
            try { parse(RewardFiles.read(path, 1048576)); }
            catch (IOException | RuntimeException error) {
                throw new LocalizedException.State("zianrct.err.reward_file_unreadable","No se pudo leer zianrct-rewards.json (%s); no se escribió nada. Corrige el archivo o restaura una copia de config/zianrct/config-backups.",String.valueOf(error.getCause() == null ? error.getMessage() : error.getCause().getMessage()));
            }
        }
        Path backup = history.backup();
        try { RewardFiles.write(path, candidate); }
        catch (IOException | RuntimeException error) { try { history.discard(backup); } catch (IOException discardError) { warn.accept("No se pudo descartar la copia de una escritura fallida", discardError); } throw error; }
        record(actor, summary);
    }
    private void record(Actor actor, String summary) {
        try { history.record(actor.id(), actor.name(), "rewards", summary); }
        catch (IOException | RuntimeException error) { warn.accept("No se pudo anotar el cambio de recompensas en el registro", error); }
    }
    /** IDs que quedarían en REPEAT al deshacer y hoy no lo están (para validar su origen antes de escribir). */
    public synchronized Set<String> undoNewRepeats() throws IOException {
        byte[] previous = history.latest();
        if (previous == null) return Set.of();
        Model restored;
        try { restored = parse(com.google.gson.JsonParser.parseString(new String(previous, java.nio.charset.StandardCharsets.UTF_8))); }
        catch (RuntimeException error) { throw new IOException("La copia más reciente no es válida; no se restauró nada", error); }
        Set<String> ids = new java.util.LinkedHashSet<>();
        restored.trainers().forEach((id, d) -> { var now = model.trainers().get(id); if (d.mode() == RewardDefinition.Mode.REPEAT && (now == null || now.mode() != RewardDefinition.Mode.REPEAT)) ids.add(id); });
        return ids;
    }
    /** Deshacer el último cambio: restaura la copia más reciente y la consume. False si no hay copia. */
    public synchronized boolean undo(Actor actor) throws IOException {
        byte[] previous = history.latest();
        if (previous == null) return false;
        Model restored;
        try { restored = parse(com.google.gson.JsonParser.parseString(new String(previous, java.nio.charset.StandardCharsets.UTF_8))); }
        catch (RuntimeException error) { throw new IOException("La copia más reciente no es válida; no se restauró nada", error); }
        history.undoLast(warn);
        model = restored;
        record(actor, "- undo");
        return true;
    }
    public synchronized void reload() throws IOException { load(); }
    record Model(int schemaVersion, boolean enabled, Map<String, RewardDefinition> trainers) {}
}
