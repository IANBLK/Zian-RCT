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
    private TrainerRewardConfig(Path path, Model model) { this.path = path; this.model = model; this.history = new RewardConfigHistory(path, RewardConfigHistory.KEEP, java.time.Clock.systemUTC()); }
    public static TrainerRewardConfig open(Path path) throws IOException {
        if (!StorageFiles.exists(path)) {
            Model initial = new Model(2, true, Map.of());
            RewardFiles.write(path, initial);
            return new TrainerRewardConfig(path, initial);
        }
        return new TrainerRewardConfig(path, parse(RewardFiles.read(path, 1048576)));
    }
    static Model parse(JsonElement root) throws IOException {
        try {
            var json = root.getAsJsonObject();
            requireKeys(json, Set.of("schemaVersion", "enabled", "trainers"));
            int version=json.get("schemaVersion").getAsBigDecimal().intValueExact();
            if(version!=1 && version!=2)throw new IllegalArgumentException("Versión no soportada");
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
            return new Model(2, json.get("enabled").getAsBoolean(), Collections.unmodifiableMap(definitions));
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
        Model candidate = new Model(2, model.enabled(), Collections.unmodifiableMap(next));
        save(candidate, actor, trainer + " " + operation); model = candidate;
    }
    public synchronized void enabled(boolean enabled) throws IOException { enabled(enabled, Actor.CONSOLE); }
    public synchronized void enabled(boolean enabled, Actor actor) throws IOException {
        Model candidate = new Model(2, enabled, model.trainers());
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
        catch (IOException | RuntimeException error) { try { history.discard(backup); } catch (IOException ignored) {} throw error; }
        record(actor, summary);
    }
    private void record(Actor actor, String summary) {
        try { history.record(actor.id(), actor.name(), "rewards", summary); }
        catch (IOException | RuntimeException error) { warn.accept("No se pudo anotar el cambio de recompensas en el registro", error); }
    }
    /** Deshacer el último cambio: restaura la copia más reciente y la consume. False si no hay copia. */
    public synchronized boolean undo(Actor actor) throws IOException {
        byte[] previous = history.latest();
        if (previous == null) return false;
        Model restored;
        try { restored = parse(com.google.gson.JsonParser.parseString(new String(previous, java.nio.charset.StandardCharsets.UTF_8))); }
        catch (RuntimeException error) { throw new IOException("La copia más reciente no es válida; no se restauró nada", error); }
        history.undoLast();
        model = restored;
        record(actor, "- undo");
        return true;
    }
    public synchronized void reload() throws IOException { model = parse(RewardFiles.read(path, 1048576)); }
    record Model(int schemaVersion, boolean enabled, Map<String, RewardDefinition> trainers) {}
}
