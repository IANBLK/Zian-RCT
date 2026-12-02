package com.ianblk.zianrct.reward;
import com.ianblk.zianrct.storage.StorageFiles;

import com.google.gson.*;
import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;

/** Explicit offline migration; complete backups and every legacy receipt are retained. */
public final class RewardStorageMaintenance {
  enum Point {
    SHARDS_PREPARED,
    MANIFEST_COMMITTED
  }

  @FunctionalInterface
  interface Fault {
    void at(Point point) throws IOException;
  }

  public record Result(int players, int claims, Path directory, Path archive) {}

  private static final String MARKER_PREFIX = "Offline rewards migration; directory=";

  /**
   * Arranque del servidor: pasa un registro v1/v2 (o ausente) al formato v3 por jugador. Idempotente:
   * un v3 no se toca y una migración interrumpida se recupera. El original queda en .archive-*.
   */
  public static Result migrateIfNeeded(Path path) throws IOException {
    return migrateIfNeeded(path, p -> {});
  }

  static Result migrateIfNeeded(Path path, Fault fault) throws IOException {
    path = path.toAbsolutePath().normalize();
    recoverInterrupted(path);
    if (StorageFiles.exists(path)) {
      int version = version(path);
      if (version == 3 || version > 3) return null;
    }
    var result = migrateOffline(path, fault);
    if (!(RewardJournal.open(path) instanceof ShardedRewardJournal))
      throw new IOException("Migrated rewards ledger did not reopen as v3; original preserved");
    return result;
  }

  private static int version(Path path) throws IOException {
    try {
      return RewardFiles.read(path, 16777216).getAsJsonObject().get("schemaVersion").getAsBigDecimal().intValueExact();
    } catch (RuntimeException error) {
      throw new IOException("Unreadable rewards ledger; original preserved", error);
    }
  }

  /** Un marcador huérfano (caída a mitad) se retira solo si el original sigue intacto o el v3 ya apunta a su directorio. */
  private static void recoverInterrupted(Path path) throws IOException {
    Path marker = path.resolveSibling(path.getFileName() + ".maintenance");
    if (!StorageFiles.exists(marker)) return;
    String text = StorageFiles.readString(marker);
    if (!text.startsWith(MARKER_PREFIX)) throw new IOException("Reward storage maintenance in progress");
    String name = text.substring(MARKER_PREFIX.length()).trim();
    if (StorageFiles.exists(path)) {
      var json = RewardFiles.read(path, 16777216).getAsJsonObject();
      int version = json.get("schemaVersion").getAsBigDecimal().intValueExact();
      if (version == 3 && !json.get("directory").getAsString().equals(name))
        throw new IOException("Reward maintenance marker does not match the ledger; review manually");
      if (version > 3) throw new IOException("Unsupported rewards ledger version; original preserved");
    }
    StorageFiles.deleteIfExists(marker);
    forceDirectory(path.getParent());
  }

  public static Result migrateOffline(Path path) throws IOException {
    return migrateOffline(path, p -> {});
  }

  static Result migrateOffline(Path path, Fault fault) throws IOException {
    path = path.toAbsolutePath().normalize();
    if (StorageFiles.isSymbolicLink(path)) throw new IOException("Symlink ledger refused");
    boolean existed = StorageFiles.exists(path);
    if (existed && StorageFiles.size(path) > 16777216) throw new IOException("Oversized rewards ledger; original preserved");
    byte[] before = existed ? StorageFiles.readAllBytes(path) : null;
    var original = RewardJournal.open(path);
    var claims = original.allForMaintenance(); // refuses migration of an already-sharded ledger
    if (existed && !Arrays.equals(before, StorageFiles.readAllBytes(path)))
      throw new IOException("Ledger changed during validation");
    var model =
        existed
            ? JsonParser.parseString(new String(before, java.nio.charset.StandardCharsets.UTF_8))
                .getAsJsonObject()
            : new JsonObject();
    if (!existed) {
      model.addProperty("schemaVersion", 2);
      model.add("claims", new JsonArray());
    }
    Map<UUID, JsonArray> groups = new LinkedHashMap<>();
    for (var entry : model.getAsJsonArray("claims")) {
      UUID owner = UUID.fromString(entry.getAsJsonObject().get("player").getAsString());
      groups.computeIfAbsent(owner, p -> new JsonArray()).add(entry.deepCopy());
    }
    Path parent = path.getParent();
    StorageFiles.createDirectories(parent);
    String token = UUID.randomUUID().toString();
    String name = path.getFileName() + ".players-" + token;
    Path stage = parent.resolve(name + ".staging"), directory = parent.resolve(name);
    Path archive = existed ? parent.resolve(path.getFileName() + ".archive-" + token) : null;
    Path marker = path.resolveSibling(path.getFileName() + ".maintenance");
    boolean ownsMarker = false;
    try {
      StorageFiles.writeString(
          marker, MARKER_PREFIX + name, StandardOpenOption.CREATE_NEW);
      ownsMarker = true;
      forceFile(marker);
      forceDirectory(parent);
      StorageFiles.createDirectory(stage);
      for (var entry : groups.entrySet()) {
        var shard = new JsonObject();
        shard.addProperty("schemaVersion", 2);
        shard.add("claims", entry.getValue());
        Path target = stage.resolve(entry.getKey() + ".json");
        RewardFiles.write(target, shard);
        var verified = RewardJournal.open(target);
        if (!verified.allForMaintenance().equals(original.forPlayer(entry.getKey())))
          throw new IOException("Owner receipt verification failed");
      }
      forceDirectory(stage);
      if (existed) {
        if (!Arrays.equals(before, StorageFiles.readAllBytes(path)))
          throw new IOException("Ledger changed; server must be offline");
        StorageFiles.write(archive, before, StandardOpenOption.CREATE_NEW);
        forceFile(archive);
        if (!Arrays.equals(before, StorageFiles.readAllBytes(archive)))
          throw new IOException("Backup verification failed");
      } else if (StorageFiles.exists(path))
        throw new IOException("Ledger appeared; server must be offline");
      forceDirectory(parent);
      fault.at(Point.SHARDS_PREPARED);
      StorageFiles.move(stage, directory, StandardCopyOption.ATOMIC_MOVE);
      forceDirectory(parent);
      var manifest = new JsonObject();
      manifest.addProperty("schemaVersion", 3);
      manifest.addProperty("layout", "per-player-v1");
      manifest.addProperty("directory", name);
      manifest.addProperty("cacheLimit", 32);
      RewardFiles.write(path, manifest);
      fault.at(Point.MANIFEST_COMMITTED);
    } finally {
      // Interrupted staging directories/backups are evidence, never deleted automatically.
      if (ownsMarker) {
        StorageFiles.deleteIfExists(marker);
        forceDirectory(parent);
      }
    }
    return new Result(groups.size(), claims.size(), directory, archive);
  }

  private static void forceFile(Path path) throws IOException {
    try (var file = StorageFiles.channel(path, StandardOpenOption.WRITE)) {
      file.force(true);
    }
  }

  private static void forceDirectory(Path path) throws IOException {
    if (!System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("windows"))
      try (var directory = StorageFiles.channel(path, StandardOpenOption.READ)) {
        directory.force(true);
      }
  }

  public static void main(String[] args) throws Exception {
    if (args.length != 2 || !args[0].equals("migrate-offline"))
      throw new IllegalArgumentException(
          "Usage: migrate-offline <rewards.json>; stop server and disable restart first");
    var result = migrateOffline(Path.of(args[1]));
    var json = new JsonObject();
    json.addProperty("players", result.players());
    json.addProperty("claims", result.claims());
    json.addProperty("directory", result.directory().toString());
    json.addProperty("archive", result.archive() == null ? "" : result.archive().toString());
    System.out.println(json);
  }
}
