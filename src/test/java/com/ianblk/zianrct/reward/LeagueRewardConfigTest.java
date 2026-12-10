package com.ianblk.zianrct.reward;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class LeagueRewardConfigTest {
    @TempDir Path temp;
    @org.junit.jupiter.api.AfterEach void cleanup() throws Exception { RewardTestFiles.cleanup(temp); }
    private static final List<String> CHAIN = List.of("rassvet_leader_novato","rassvet_leader_ferrum","rassvet_leader_aquila","rassvet_leader_voltar",
            "rassvet_leader_engranaje","rassvet_leader_bruma","rassvet_leader_cognitus","rassvet_leader_forjax","rassvet_leader_glacius","rassvet_master_aurelia");
    private static final String V2 = "{\"schemaVersion\":2,\"enabled\":true,\"trainers\":{\"rassvet_leader_novato\":{\"currency\":\"avecoins:coppercoin\",\"coins\":7,\"items\":[],\"mode\":\"UNIQUE\",\"cooldownMinutes\":0},"
            + "\"otro\":{\"currency\":\"\",\"coins\":0,\"items\":[],\"mode\":\"UNIQUE\",\"cooldownMinutes\":0}}}";
    private long backups() throws Exception {
        Path dir = temp.resolve("zianrct/config-backups");
        if (!Files.isDirectory(dir)) return 0;
        try (var s = Files.list(dir)) { return s.filter(p -> p.toString().endsWith(".bak")).count(); }
    }
    private RewardDefinition coins(long amount) { return new RewardDefinition("avecoins:coppercoin", amount, List.of()); }

    @Test void newFileGetsTenExamplesInChainOrder() throws Exception {
        Path path = temp.resolve("zianrct-rewards.json");
        var config = TrainerRewardConfig.open(path, CHAIN);
        assertEquals(10, config.definitions().size());
        long[] expected = {100,150,200,250,300,350,400,450,500,1000};
        for (int i = 0; i < 10; i++) {
            var d = config.definition(CHAIN.get(i));
            assertEquals(expected[i], d.coins()); assertEquals("avecoins:coppercoin", d.currency());
            assertEquals(RewardDefinition.Mode.UNIQUE, d.mode()); assertTrue(d.items().isEmpty());
            assertTrue(LeagueRewardDefaults.isExample(CHAIN, CHAIN.get(i), d));
        }
        assertNotNull(config.migrationNote());
        assertTrue(Files.readString(path).contains("\"schemaVersion\": 3"));
        assertEquals(0, TrainerRewardConfig.open(path, CHAIN).definitions().size() - 10);
    }
    @Test void emptyChainDoesNotBumpV2ToV3AndSeedsOnTheNextBoot() throws Exception {
        Path path = temp.resolve("zianrct-rewards.json");
        Files.writeString(path, V2);
        var config = TrainerRewardConfig.open(path, List.of());
        assertNotNull(config.deferredNote()); assertNull(config.migrationNote());
        assertEquals(V2, Files.readString(path)); assertEquals(2, config.definitions().size());
        assertEquals(0, backups());
        var next = TrainerRewardConfig.open(path, CHAIN);
        assertNotNull(next.migrationNote()); assertTrue(Files.readString(path).contains("\"schemaVersion\": 3"));
        assertNull(TrainerRewardConfig.open(temp.resolve("none.json"), List.of()).migrationNote());
        assertFalse(Files.exists(temp.resolve("none.json")));
    }
    @Test void v2MigrationSeedsOnlyMissingIdsAndKeepsExistingEntries() throws Exception {
        Path path = temp.resolve("zianrct-rewards.json");
        Files.writeString(path, V2);
        var config = TrainerRewardConfig.open(path, CHAIN);
        assertEquals(7, config.definition("rassvet_leader_novato").coins());
        assertFalse(LeagueRewardDefaults.isExample(CHAIN, "rassvet_leader_novato", config.definition("rassvet_leader_novato")));
        assertEquals(150, config.definition("rassvet_leader_ferrum").coins());
        assertEquals(1000, config.definition("rassvet_master_aurelia").coins());
        assertNotNull(config.definition("otro"));
        assertEquals(11, config.definitions().size());
        assertEquals(V2, Files.readString(temp.resolve("zianrct-rewards.json.v2.bak")));
        assertNotNull(config.migrationNote());
        var again = TrainerRewardConfig.open(path, CHAIN);
        assertNull(again.migrationNote()); assertEquals(11, again.definitions().size());
    }
    @Test void v1MigratesAndAFutureVersionIsRefusedUntouched() throws Exception {
        Path path = temp.resolve("zianrct-rewards.json");
        Files.writeString(path, "{\"schemaVersion\":1,\"enabled\":true,\"trainers\":{}}");
        assertEquals(10, TrainerRewardConfig.open(path, CHAIN).definitions().size());
        String future = "{\"schemaVersion\":4,\"enabled\":true,\"trainers\":{}}";
        Path other = temp.resolve("future.json");
        Files.writeString(other, future);
        assertThrows(java.io.IOException.class, () -> TrainerRewardConfig.open(other, CHAIN));
        assertEquals(future, Files.readString(other));
    }
    @Test void v3FileWithoutThePrizeIsNotSeededAgain() throws Exception {
        Path path = temp.resolve("zianrct-rewards.json");
        var config = TrainerRewardConfig.open(path, CHAIN);
        config.set("rassvet_leader_ferrum", null);
        var reopened = TrainerRewardConfig.open(path, CHAIN);
        assertNull(reopened.definition("rassvet_leader_ferrum")); assertEquals(9, reopened.definitions().size());
    }
    @Test void onlyTheTenLatestBackupsAreKept() throws Exception {
        var config = TrainerRewardConfig.open(temp.resolve("zianrct-rewards.json"));
        for (int i = 1; i <= 13; i++) config.set("t" + i, coins(i));
        assertEquals(10, backups());
    }
    @Test void undoRestoresThePreviousContentConsumesTheCopyAndLogsTheChange() throws Exception {
        Path path = temp.resolve("zianrct-rewards.json");
        var config = TrainerRewardConfig.open(path);
        var actor = new TrainerRewardConfig.Actor(UUID.randomUUID(), "Ian");
        config.set("a", coins(1), actor, "coins 1");
        String before = Files.readString(path);
        config.set("b", coins(2), actor, "coins 2");
        long copies = backups();
        assertTrue(config.undo(actor));
        assertEquals(before, Files.readString(path));
        assertNull(config.definition("b")); assertNotNull(config.definition("a"));
        assertEquals(copies - 1, backups());
        var log = Files.readAllLines(temp.resolve("zianrct/config-changes.jsonl"));
        assertTrue(log.get(0).contains(actor.id().toString()) && log.get(0).contains("\"module\":\"rewards\"") && log.get(0).contains("a coins 1"));
        assertTrue(log.get(log.size() - 1).contains("undo"));
        assertFalse(TrainerRewardConfig.open(temp.resolve("empty.json")).undo(actor));
    }
    @Test void aCorruptCurrentFileBlocksTheWriteAndKeepsItsContent() throws Exception {
        Path path = temp.resolve("zianrct-rewards.json");
        var config = TrainerRewardConfig.open(path);
        Files.writeString(path, "{corrupto");
        long copies = backups();
        assertThrows(IllegalStateException.class, () -> config.set("a", coins(1)));
        assertEquals("{corrupto", Files.readString(path));
        assertEquals(copies, backups()); assertNull(config.definition("a"));
    }
}
