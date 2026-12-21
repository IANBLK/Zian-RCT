package com.ianblk.zianrct.reward;

import com.ianblk.zianrct.storage.StorageFiles;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Copias rotativas, deshacer y registro de cambios de zianrct-rewards.json (adaptado de ConfigHistory de Zian-Utilities). */
public final class RewardConfigHistory {
    public static final int KEEP = 10;
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").withZone(ZoneOffset.UTC);
    private static final Pattern NAME = Pattern.compile("(\\d{8}-\\d{6}-\\d{3})(?:-(\\d{1,9}))?");
    private static final long MAX_LOG_BYTES = 1L << 20;
    private final Path file, backupDir, changeLog;
    private final int keep;
    private final Clock clock;

    public RewardConfigHistory(Path file, int keep, Clock clock) {
        Path dir = file.toAbsolutePath().getParent().resolve("zianrct");
        this.file = file; this.backupDir = dir.resolve("config-backups"); this.changeLog = dir.resolve("config-changes.jsonl");
        this.keep = keep; this.clock = clock;
    }

    /** Devuelve la copia creada, o null si no había archivo. Un archivo que existe y no se puede leer lanza IOException. */
    public Path backup() throws IOException {
        if (!StorageFiles.exists(file)) return null;
        byte[] data = StorageFiles.readAllBytes(file);
        StorageFiles.createDirectories(backupDir);
        String base = file.getFileName() + "." + STAMP.format(clock.instant());
        Path target = backupDir.resolve(base + ".bak");
        for (int i = 1; StorageFiles.exists(target); i++) target = backupDir.resolve(base + "-" + i + ".bak");
        atomicWrite(target, data, false);
        List<Path> all = backups();
        for (int i = 0; i < all.size() - keep; i++) StorageFiles.deleteIfExists(all.get(i));
        return target;
    }

    /** Descarta la copia de una escritura que falló. */
    public void discard(Path backup) throws IOException {
        if (backup != null) StorageFiles.deleteIfExists(backup);
    }

    /** Contenido de la copia más reciente, o null si no hay. */
    byte[] latest() throws IOException {
        List<Path> all = backups();
        return all.isEmpty() ? null : StorageFiles.readAllBytes(all.getLast());
    }

    /** Restaura la copia más reciente de forma atómica y la consume (no se puede rehacer). */
    boolean undoLast(java.util.function.BiConsumer<String, Throwable> warn) throws IOException {
        List<Path> all = backups();
        if (all.isEmpty()) return false;
        Path last = all.getLast();
        atomicWrite(file, StorageFiles.readAllBytes(last), true);
        try { StorageFiles.delete(last); }
        catch (IOException | RuntimeException error) { warn.accept("Se restauró la copia pero no se pudo borrar " + last.getFileName(), error); }
        return true;
    }

    void record(UUID actor, String actorName, String module, String summary) throws IOException {
        String line = "{\"at\":\"" + Instant.now(clock) + "\",\"actor\":\"" + actor + "\",\"actorName\":\"" + esc(actorName)
            + "\",\"module\":\"" + esc(module) + "\",\"summary\":\"" + esc(summary) + "\"}\n";
        StorageFiles.createDirectories(changeLog.getParent());
        if (StorageFiles.exists(changeLog) && StorageFiles.size(changeLog) > MAX_LOG_BYTES)
            StorageFiles.move(changeLog, changeLog.resolveSibling(changeLog.getFileName() + ".1"), StandardCopyOption.REPLACE_EXISTING);
        try (FileChannel c = StorageFiles.channel(changeLog, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND)) {
            c.write(ByteBuffer.wrap(line.getBytes(StandardCharsets.UTF_8)));
            c.force(true);
        }
    }

    public List<Path> backups() throws IOException {
        if (!StorageFiles.isDirectory(backupDir)) return List.of();
        String prefix = file.getFileName() + ".";
        try (var s = StorageFiles.list(backupDir)) {
            /* Los archivos ajenos (nombre no reconocido) se ignoran para no bloquear copia ni deshacer. */
            return s.filter(p -> key(p, prefix) != null).sorted(Comparator.comparing((Path p) -> key(p, prefix))).toList();
        }
    }

    private static String key(Path p, String prefix) {
        String n = p.getFileName().toString();
        if (!n.startsWith(prefix) || !n.endsWith(".bak") || n.length() < prefix.length() + 4) return null;
        Matcher m = NAME.matcher(n.substring(prefix.length(), n.length() - 4));
        if (!m.matches()) return null;
        return m.group(1) + String.format("-%09d", m.group(2) == null ? 0 : Integer.parseInt(m.group(2)));
    }

    private static void atomicWrite(Path target, byte[] data, boolean replace) throws IOException {
        Path dir = target.toAbsolutePath().getParent();
        StorageFiles.createDirectories(dir);
        Path temp = StorageFiles.createTempFile(dir, "cfg-", ".tmp");
        try {
            StorageFiles.write(temp, data);
            try (FileChannel c = StorageFiles.channel(temp, StandardOpenOption.WRITE)) { c.force(true); }
            if (replace) StorageFiles.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            else StorageFiles.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            StorageFiles.deleteIfExists(temp);
        }
    }

    private static String esc(String s) {
        StringBuilder b = new StringBuilder();
        for (char ch : s.toCharArray()) switch (ch) {
            case '"' -> b.append("\\\"");
            case '\\' -> b.append("\\\\");
            case '\n' -> b.append("\\n");
            case '\r' -> b.append("\\r");
            case '\t' -> b.append("\\t");
            default -> { if (ch < 0x20) b.append(String.format("\\u%04x", (int) ch)); else b.append(ch); }
        }
        return b.toString();
    }
}
