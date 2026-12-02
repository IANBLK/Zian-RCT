package com.ianblk.zianrct.reward;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class RewardAutoMigrationTest {
  @TempDir Path root;
  @org.junit.jupiter.api.AfterEach void cleanup()throws Exception { RewardTestFiles.cleanup(root); }
  private RewardDefinition unique(){return new RewardDefinition("avecoins:coppercoin",1,List.of());}
  private Path marker(Path path){return path.resolveSibling(path.getFileName()+".maintenance");}

  @Test void startupMigrationIsIdempotentAndKeepsABackup()throws Exception {
    Path path=root.resolve("claims.json");UUID owner=UUID.randomUUID();
    var old=RewardJournal.open(path);old.reserve(owner,"one",unique());var expected=old.forPlayer(owner);byte[] before=Files.readAllBytes(path);
    var first=RewardStorageMaintenance.migrateIfNeeded(path);
    assertNotNull(first);assertArrayEquals(before,Files.readAllBytes(first.archive()));
    assertEquals(expected,RewardJournal.open(path).forPlayer(owner));
    assertNull(RewardStorageMaintenance.migrateIfNeeded(path));
    assertEquals(expected,RewardJournal.open(path).forPlayer(owner));
    assertFalse(Files.exists(marker(path)));
  }

  @Test void freshServerStartsDirectlyOnV3()throws Exception {
    Path path=root.resolve("claims.json");
    assertNotNull(RewardStorageMaintenance.migrateIfNeeded(path));
    assertTrue(RewardJournal.open(path) instanceof ShardedRewardJournal);
  }

  @Test void crashBeforeTheManifestLeavesTheV2IntactAndTheRetryFinishes()throws Exception {
    Path path=root.resolve("claims.json");UUID owner=UUID.randomUUID();
    var old=RewardJournal.open(path);old.reserve(owner,"one",unique());var expected=old.forPlayer(owner);byte[] before=Files.readAllBytes(path);
    assertThrows(java.io.IOException.class,()->RewardStorageMaintenance.migrateIfNeeded(path,p->{if(p==RewardStorageMaintenance.Point.SHARDS_PREPARED)throw new java.io.IOException("crash");}));
    assertArrayEquals(before,Files.readAllBytes(path));
    /* una caída real no ejecuta el finally: el marcador queda huérfano */
    Files.writeString(marker(path),"Offline rewards migration; directory=claims.json.players-"+UUID.randomUUID());
    assertNotNull(RewardStorageMaintenance.migrateIfNeeded(path));
    assertEquals(expected,RewardJournal.open(path).forPlayer(owner));
    assertFalse(Files.exists(marker(path)));
  }

  @Test void crashAfterTheManifestOnlyDropsTheOrphanMarker()throws Exception {
    Path path=root.resolve("claims.json");UUID owner=UUID.randomUUID();
    var old=RewardJournal.open(path);old.reserve(owner,"one",unique());var expected=old.forPlayer(owner);
    assertThrows(java.io.IOException.class,()->RewardStorageMaintenance.migrateIfNeeded(path,p->{if(p==RewardStorageMaintenance.Point.MANIFEST_COMMITTED)throw new java.io.IOException("crash");}));
    String directory=com.google.gson.JsonParser.parseString(Files.readString(path)).getAsJsonObject().get("directory").getAsString();
    Files.writeString(marker(path),"Offline rewards migration; directory="+directory);
    assertNull(RewardStorageMaintenance.migrateIfNeeded(path));
    assertFalse(Files.exists(marker(path)));
    assertEquals(expected,RewardJournal.open(path).forPlayer(owner));
  }

  @Test void foreignMarkerAndFutureVersionFailClosed()throws Exception {
    Path path=root.resolve("claims.json");
    Files.writeString(marker(path),"someone else");
    assertThrows(java.io.IOException.class,()->RewardStorageMaintenance.migrateIfNeeded(path));
    Files.delete(marker(path));
    Files.writeString(path,"{\"schemaVersion\":9,\"claims\":[]}");byte[] before=Files.readAllBytes(path);
    assertNull(RewardStorageMaintenance.migrateIfNeeded(path));
    assertArrayEquals(before,Files.readAllBytes(path));
    Files.writeString(path,"{ not json");
    assertThrows(java.io.IOException.class,()->RewardStorageMaintenance.migrateIfNeeded(path));
  }

  @Test void usageAlertsFireOnceAtFiftyAndEightyPercent() {
    assertEquals(0,com.ianblk.zianrct.UsageAlerts.check("t","x",100,1000));
    assertEquals(1,com.ianblk.zianrct.UsageAlerts.check("t","x",500,1000));
    assertEquals(0,com.ianblk.zianrct.UsageAlerts.check("t","x",600,1000));
    assertEquals(2,com.ianblk.zianrct.UsageAlerts.check("t","x",800,1000));
    assertEquals(0,com.ianblk.zianrct.UsageAlerts.check("t","x",999,1000));
  }
}
