package com.ianblk.zianrct.reward;

import java.io.IOException;
import java.nio.file.Path;

/** Apertura de la configuración y del diario; cualquier fallo se propaga para que el servicio bloquee los combates con premio. */
final class RewardStartup {
    private RewardStartup() {}
    record Opened(TrainerRewardConfig config, RewardJournal journal, RewardStorageMaintenance.Result migrated) {}

    static Opened open(Path configFile, Path ledger) throws IOException { return open(configFile, ledger, java.util.List.of()); }
    static Opened open(Path configFile, Path ledger, java.util.List<String> leagueChain) throws IOException {
        var config = TrainerRewardConfig.open(configFile, leagueChain);
        var migrated = RewardStorageMaintenance.migrateIfNeeded(ledger);
        return new Opened(config, RewardJournal.open(ledger), migrated);
    }
}
