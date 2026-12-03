package com.ianblk.zianrct.reward;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

class RewardStartupTest {
  @TempDir Path root;
  @org.junit.jupiter.api.AfterEach void cleanup()throws Exception { RewardTestFiles.cleanup(root); }

  @Test void invalidConfigurationFailsStartupAndLeavesTheLedgerUntouched()throws Exception {
    Path config=root.resolve("zianrct-rewards.json"),ledger=root.resolve("data/claims.json");
    Files.writeString(config,"{ not json");
    assertThrows(java.io.IOException.class,()->RewardStartup.open(config,ledger));
    assertFalse(Files.exists(ledger));
    assertEquals("{ not json",Files.readString(config));
  }

  @Test void validFilesOpenAndMigrateTheLedger()throws Exception {
    Path config=root.resolve("zianrct-rewards.json"),ledger=root.resolve("data/claims.json");
    var opened=RewardStartup.open(config,ledger);
    assertNotNull(opened.config());assertNotNull(opened.migrated());
    assertTrue(RewardJournal.open(ledger) instanceof ShardedRewardJournal);
  }
}
