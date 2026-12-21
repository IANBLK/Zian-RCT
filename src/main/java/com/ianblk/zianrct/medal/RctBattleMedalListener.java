package com.ianblk.zianrct.medal;

import com.gitlab.srcmc.rctapi.api.RCTApi;
import com.gitlab.srcmc.rctapi.api.battle.BattleState;
import com.gitlab.srcmc.rctapi.api.events.Event;
import com.gitlab.srcmc.rctapi.api.events.EventListener;
import com.gitlab.srcmc.rctapi.api.events.Events;
import com.ianblk.zianrct.creator.IndependentTrainerMob;
import com.ianblk.zianrct.ZianRCT;
import com.ianblk.zianrct.config.ConfigState;
import com.ianblk.zianrct.config.ZianRctConfig;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class RctBattleMedalListener {
    private static final String RCT_INSTANCE_ID = "zianrct";

    private final MedalService medalService;
    private final com.ianblk.zianrct.reward.TrainerRewardService rewardService;
    private final EventListener<BattleState> battleEndedListener = this::onBattleEnded;
    private RCTApi registeredApi;

    public RctBattleMedalListener(MedalService medalService, com.ianblk.zianrct.reward.TrainerRewardService rewardService) {
        this.medalService = medalService;
        this.rewardService = rewardService;
    }

    public void registerIfAvailable() {
        List<Map.Entry<String, RCTApi>> instances = RCTApi.getInstances().toList();
        ZianRCT.LOGGER.info(
                "RCTApi instances available for Zian RCT: {}",
                instances.stream().map(Map.Entry::getKey).toList()
        );

        RCTApi api = instances.stream()
                .filter(entry -> RCT_INSTANCE_ID.equals(entry.getKey()))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse(null);
        if (api == null) {
            ZianRCT.LOGGER.error(
                    "RCTApi instance '{}' is not available; Zian RCT medals will not listen for battle victories.",
                    RCT_INSTANCE_ID
            );
            return;
        }

        if (registeredApi == api) {
            return;
        }
        if (registeredApi != null) {
            registeredApi.getEventContext().unregister(Events.BATTLE_ENDED, battleEndedListener);
        }

        api.getEventContext().register(Events.BATTLE_ENDED, battleEndedListener);
        registeredApi = api;
        ZianRCT.LOGGER.info(
                "Registered Zian RCT BATTLE_ENDED listener on RCTApi instance '{}'.",
                RCT_INSTANCE_ID
        );
    }

    public void resetRegistration() {
        if (registeredApi != null) {
            registeredApi.getEventContext().unregister(Events.BATTLE_ENDED, battleEndedListener);
            registeredApi = null;
        }
    }

    private void onBattleEnded(Event<BattleState> event) {
        BattleState state = event == null ? null : event.getValue();
        if (state == null || state.isEndForced()) {
            return;
        }

        Set<ServerPlayer> winners = new LinkedHashSet<>();
        state.getWinners().forEach(trainer -> {
            if (trainer.getEntity() instanceof ServerPlayer player) {
                winners.add(player);
            }
        });
        if (winners.isEmpty()) {
            return;
        }

        Set<String> defeatedTrainerIds = new LinkedHashSet<>();
        List<ZianRctConfig.ChainEntry> chain = ConfigState.current().activeProfileConfig().chain();
        state.getLosers().forEach(trainer -> {
            if (trainer.getEntity() instanceof IndependentTrainerMob trainerMob) {
                String trainerId = ConfiguredTrainerIds.configuredTrainerId(trainerMob.getTrainerId(), chain);
                if (trainerId == null && rewardService.interested(trainerMob.getTrainerId())) trainerId = trainerMob.getTrainerId();
                if (trainerId != null) {
                    defeatedTrainerIds.add(trainerId);
                }
            }
        });
        if (defeatedTrainerIds.isEmpty()) {
            return;
        }

        for (ServerPlayer winner : winners) {
            MinecraftServer server = winner.serverLevel().getServer();
            Runnable grant = () -> defeatedTrainerIds.forEach(trainerId -> {
                try {
                    var progress=com.ianblk.zianrct.standalone.StandaloneRuntime.getInstance().getData(winner);int capBefore=progress.getLevelCap();
                    if(state.getBattle()==null || !progress.ledger().record(state.getBattle().getBattleId(),trainerId,true,chain.stream().anyMatch(e->e.trainer().equals(trainerId))))return;
                    int capAfter=progress.getLevelCap();
                    /* el aviso nunca debe bloquear los premios */
                    if(capAfter>capBefore)try{winner.sendSystemMessage(com.ianblk.zianrct.Messages.format(net.minecraft.network.chat.Component.literal(ConfigState.current().messages().capUnlocked().replace("{cap}",Integer.toString(capAfter)))));}catch(RuntimeException noticeError){ZianRCT.LOGGER.warn("Cap unlocked notice failed",noticeError);}
                } catch(Exception error) { ZianRCT.LOGGER.error("Victory progress not saved; awards blocked",error); return; }
                    /* un fallo en la medalla no debe impedir el premio, ni al revés, ni cortar a los demás entrenadores */
                    try {
                        medalService.medalForTrainer(trainerId).ifPresent(medal ->
                                medalService.grantIfAbsent(winner, medal.id(), MedalOrigin.BATTLE)
                        );
                    } catch (RuntimeException error) { ZianRCT.LOGGER.error("Medal grant failed for {} / {}", winner.getUUID(), trainerId, error); }
                    try {
                        rewardService.won(winner, trainerId,state.getBattle()==null?null:state.getBattle().getBattleId());
                    } catch (RuntimeException error) { ZianRCT.LOGGER.error("Trainer reward failed for {} / {}", winner.getUUID(), trainerId, error); }
            });
            if (server.isSameThread()) {
                grant.run();
            } else {
                server.execute(grant);
            }
        }
    }

}
