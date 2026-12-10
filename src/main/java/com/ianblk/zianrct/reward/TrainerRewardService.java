package com.ianblk.zianrct.reward;
import com.ianblk.zianrct.LocalizedException;
import com.ianblk.zianrct.storage.StorageFiles;

import com.ianblk.zianrct.standalone.StandaloneRuntime;
import com.ianblk.zianrct.ZianRCT;
import net.minecraft.nbt.TagParser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.loading.FMLPaths;
import java.io.IOException;
import java.util.*;
import java.nio.file.Path;

public final class TrainerRewardService {
    private static TrainerRewardService instance;
    public static void actorOf(ServerPlayer player){if(instance!=null)instance.actor(player);}
    public static Component battleBlock(ServerPlayer player,String trainer){return instance==null?Component.translatableWithFallback("zianrct.reward.not_available","Premios aún no disponibles"):instance.blocked(player,trainer);}
    private com.ianblk.zianrct.rct.RctPackController packs;
    public void attach(com.ianblk.zianrct.rct.RctPackController packs){this.packs=packs;}
    public TrainerRewardService(){
        instance=this;
        new com.ianblk.zianrct.legendary.LegendaryTrials();
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST,this::onInteract);
    }
    private void onInteract(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract event){
        if(event.getEntity() instanceof ServerPlayer player && event.getTarget() instanceof com.ianblk.zianrct.creator.IndependentTrainerMob npc){
            if(player.isShiftKeyDown() && configured(npc.getTrainerId())){
                event.setCanceled(true);event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
                player.sendSystemMessage(com.ianblk.zianrct.Messages.format(com.ianblk.zianrct.npc.NpcDialogueFormat.line(name(npc.getTrainerId()),next(player,npc.getTrainerId()))));
                return;
            }
            Component reason=blocked(player,npc.getTrainerId());
            if(reason!=null){event.setCanceled(true);event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
                player.sendSystemMessage(com.ianblk.zianrct.Messages.format(com.ianblk.zianrct.npc.NpcDialogueFormat.line(name(npc.getTrainerId()),reason)));}
        }
    }
    public Component blocked(ServerPlayer player,String trainer){
        if(startFailed)return Component.translatableWithFallback("zianrct.reward.journal_unavailable","El registro de premios no está disponible. Consulta al administrador.");
        if(!StandaloneRuntime.getInstance().isCurrent(trainer))return Component.translatableWithFallback("zianrct.reward.definition_mismatch","La definición no coincide con el equipo cargado. Consulta al administrador y recarga los entrenadores.");
        Component trialBlocked=com.ianblk.zianrct.legendary.LegendaryTrials.blocked(player,trainer);
        if(trialBlocked!=null)return trialBlocked;
        if(packs!=null && packs.isBusy())return Component.translatableWithFallback("zianrct.reward.reloading","Se está recargando la configuración de entrenadores. Espera un momento.");
        String requested=com.ianblk.zianrct.rct.RctTrainerOptions.formats().get(trainer);
        try{
            if(requested!=null && !requested.equals(StandaloneRuntime.getInstance().getTrainerManager().getData(trainer).getTrainerTeam().getBattleFormat().name()))
                return Component.translatableWithFallback("zianrct.reward.format_unverified","El formato de este entrenador aún no se ha verificado. Consulta al administrador.");
            if(config==null || !config.enabled())return null;
            var definition=config.definition(trainer);
            if(definition==null || definition.empty())return null;
            if(journal==null)return Component.translatableWithFallback("zianrct.reward.journal_unavailable","El registro de premios no está disponible. Consulta al administrador.");
            journal.ensureHealthy();
            if(definition.mode()!=RewardDefinition.Mode.REPEAT)return null;
            if(StandaloneRuntime.getInstance().getTrainerManager().getData(trainer).getMaxTrainerDefeats()!=-1
                    || StandaloneRuntime.getInstance().getTrainerManager().getData(trainer).getMaxTrainerWins()!=-1)
                return Component.translatableWithFallback("zianrct.reward.rematch_unverified","La revancha aún no se ha verificado. Consulta al administrador.");
            long remaining=journal.remaining(player.getUUID(),trainer,definition,System.currentTimeMillis());
            if(remaining==-2)return Component.translatableWithFallback("zianrct.reward.resolve_previous","Reclama o resuelve el premio anterior antes de repetir este desafío. /zianrct reward pending");
            if(remaining>0)return Component.translatableWithFallback("zianrct.reward.available_in","Este desafío vuelve a estar disponible en %s.",waitText(remaining));
            return null;
        }catch(Exception error){com.ianblk.zianrct.OpAlerts.warnLimited("reward-verify","Reward verification failed for "+trainer,error);return Component.translatableWithFallback("zianrct.reward.verify_failed","No se pudo verificar este desafío. Consulta al administrador.");}
    }
    private static Component waitText(long millis){
        return com.ianblk.zianrct.Messages.c(RewardMessages.waitFor(millis));
    }
    public static String name(String trainer){
        try{
            var text=StandaloneRuntime.getInstance().getTrainerManager().getData(trainer).getTrainerTeam().getName();
            String value=text.getComponent().getString();
            if(!value.isBlank())return value.toLowerCase(Locale.ROOT).startsWith("líder ")?value.substring(6):value;
        }catch(RuntimeException ignored){}
        String value=trainer.replace("rassvet_leader_","").replace("rassvet_master_","").replaceAll("_[0-9a-f]{4}$","").replace('_',' ');
        return value.isEmpty()?trainer:Character.toUpperCase(value.charAt(0))+value.substring(1);
    }
    private volatile boolean startFailed;
    private volatile TrainerRewardConfig config;
    private RewardJournal journal;
    private AvecoinsWallet wallet;
    private MinecraftServer server;
    private String walletStatus = "";
    private final Map<UUID, Long> lastClaim = new HashMap<>();
    public void start(MinecraftServer server) {
        com.ianblk.zianrct.legendary.LegendaryTrials.start(server);
        this.server = server;
        config=null;journal=null;wallet=null;startFailed=false;
        try {
            var opened = RewardStartup.open(FMLPaths.CONFIGDIR.get().resolve("zianrct-rewards.json"),
                    server.getWorldPath(LevelResource.ROOT).resolve("data/zianrct-rewards.json"),LeagueRewardDefaults.activeChain());
            config = opened.config();
            if(config.migrationNote()!=null)ZianRCT.LOGGER.info("[ZIAN-AUDIT] action=reward_config_migrated detail={}",config.migrationNote());
            if(config.deferredNote()!=null)ZianRCT.LOGGER.warn(config.deferredNote());
            config.onWarn((message, error) -> ZianRCT.LOGGER.warn(message, error));
            journal = opened.journal();
            if (opened.migrated() != null)
                ZianRCT.LOGGER.warn("[ZIAN-AUDIT] action=reward_journal_migrated_v3 players={} claims={} archive={}", opened.migrated().players(), opened.migrated().claims(), opened.migrated().archive());
            com.ianblk.zianrct.OpAlerts.clear("reward-start");
            bindWallet();
            ZianRCT.LOGGER.info("Zian RCT trainer rewards ready: {} definitions, {}", config.definitions().size(), walletStatus);
        } catch (Exception error) {
            journal = null;wallet=null;startFailed=true;
            ZianRCT.LOGGER.error("Trainer rewards disabled; invalid configuration/journal preserved", error);
            com.ianblk.zianrct.OpAlerts.raise("reward-start",Component.translatableWithFallback("zianrct.alert.reward_start_failed","Los premios de entrenadores están bloqueados y no se puede combatir contra entrenadores hasta resolverlo (%s). Los archivos originales se conservan; revisa el log.",String.valueOf(error.getMessage())));
        }
    }
    public void stop() { references=null;startFailed=false; com.ianblk.zianrct.legendary.LegendaryTrials.stop();config = null; journal = null; wallet = null; server = null; lastClaim.clear(); }
    private void bindWallet() {
        wallet = null;
        try { wallet = AvecoinsWallet.bind(); walletStatus = "AVECOINS compatible"; }
        catch (RuntimeException | LinkageError error) { walletStatus = error.getMessage() == null ? "AVECOINS no disponible" : error.getMessage(); }
    }
    private void ready() {
        if (config == null || journal == null || server == null) throw new IllegalStateException("Recompensas no disponibles; revisa el log");
        if (!server.isSameThread()) throw new IllegalStateException("La operación requiere el hilo del servidor");
    }
    public boolean configured(String trainer) {
        TrainerRewardConfig active = config;
        return active != null && active.enabled() && active.definition(trainer) != null;
    }
    public boolean interested(String trainer){return configured(trainer)||com.ianblk.zianrct.legendary.LegendaryTrials.interested(trainer);}
    public void won(ServerPlayer player, String trainer, UUID battle) {
        com.ianblk.zianrct.legendary.LegendaryTrials.won(player,trainer,battle);
        try {
            ready();
            if (!config.enabled()) return;
            RewardDefinition definition = config.definition(trainer);
            if (definition == null || definition.empty()) return;
            // Reserve independently from medals; historical reconciliation and admin medal grants never call this.
            if (!journal.reserveAt(player.getUUID(), trainer, definition,System.currentTimeMillis(),battle)) {
                if(definition.mode()==RewardDefinition.Mode.REPEAT)player.sendSystemMessage(com.ianblk.zianrct.Messages.format(next(player,trainer)));
                return;
            }
            RewardClaim claim=journal.latest(player.getUUID(),trainer);
            ZianRCT.LOGGER.info("[ZIAN-AUDIT] action=trainer_reward_reserve playerUuid={} trainer={} operation={}",
                    player.getUUID(), trainer, claim.id());
            deliver(player, claim.id());
        } catch (Exception error) {
            ZianRCT.LOGGER.error("Trainer reward could not be completed for {} / {}", player.getUUID(), trainer, error);
            player.sendSystemMessage(com.ianblk.zianrct.Messages.format(Component.translatableWithFallback("zianrct.reward.needs_review","La recompensa del entrenador necesita revisión. No repitas pagos manualmente sin revisar el registro.")));
        }
    }
    private HumanReferences references;
    private HumanReferences references(){ready();if(references==null)try{references=new HumanReferences(server.getWorldPath(LevelResource.ROOT).resolve("data/zianrct-references.json"),"RCT");}catch(IOException e){throw new IllegalStateException(e);}return references;}
    public String reference(UUID owner,UUID id){return references().reference(id,owner,server.getProfileCache().get(owner).map(com.mojang.authlib.GameProfile::getName).orElse("JUGADOR"));}
    public UUID resolveReference(UUID owner,String value){return references().resolve(value,owner);}
    public List<RewardClaim> claims(UUID player) { ready(); return journal.forPlayer(player); }
    public void notifyPending(ServerPlayer player) {
        if (journal == null) return;
        long count = journal.forPlayer(player.getUUID()).stream().filter(c -> !c.complete()).count();
        if (count > 0) player.sendSystemMessage(com.ianblk.zianrct.Messages.format(Component.translatableWithFallback("zianrct.reward.pending_notice","Tienes %s recompensa(s) de entrenadores pendiente(s). Usa /zianrct reward pending.",count)));
    }
    public Map<String, RewardDefinition> definitions() { ready(); return config.definitions(); }
    public Component next(ServerPlayer player,String trainer){
        ready();var definition=config.definition(trainer);
        if(!config.enabled())return Component.translatableWithFallback("zianrct.reward.next.disabled","Recompensas nuevas desactivadas; los premios reservados siguen reclamables.");
        if(definition==null || definition.empty())return Component.translatableWithFallback("zianrct.reward.next.none","Sin premio configurado.");
        long remaining=journal.remaining(player.getUUID(),trainer,definition,System.currentTimeMillis());
        if(remaining==-1)return Component.translatableWithFallback("zianrct.reward.next.unique_done","Premio único ya obtenido.");
        if(remaining==-2)return Component.translatableWithFallback("zianrct.reward.next.previous_pending","Premio anterior pendiente; reclámalo o pide revisión.");
        return remaining==0?Component.translatableWithFallback("zianrct.reward.next.available","Premio disponible al ganar."):Component.translatableWithFallback("zianrct.reward.next.in","Próximo premio en %s.",waitText(remaining));
    }
    private void noBattle(String trainer){
        if(StandaloneRuntime.getInstance().getTrainerSpawner().getSpawns().stream().anyMatch(n->trainer.equals(n.getTrainerId()) && n.isInBattle()))
            throw new LocalizedException.State("zianrct.err.wait_battles_trainer","Espera a que terminen los combates contra este entrenador.");
        if(packs==null || packs.isBusy())throw new LocalizedException.State("zianrct.err.reload_running","Ya hay una recarga de entrenadores en curso.");
    }
    public static final long MIN_REPEAT_MINUTES=10;
    public void policy(String trainer,RewardDefinition.Mode mode,long minutes) throws IOException {
        if(mode==RewardDefinition.Mode.REPEAT && minutes<MIN_REPEAT_MINUTES)throw new LocalizedException.Argument("zianrct.reward.cmd.repeat_min","El tiempo mínimo para un premio repetible es de %s minutos.",MIN_REPEAT_MINUTES);
        trainer(trainer);noBattle(trainer);
        if(mode==RewardDefinition.Mode.REPEAT){packs.requireTrainerSource(server,trainer,true);packs.requireTrainerSource(server,trainer,false);}
        RewardDefinition previous=config.definition(trainer);
        if(previous==null)previous=new RewardDefinition("",0,List.of());
        config.set(trainer,new RewardDefinition(previous.currency(),previous.coins(),previous.items(),mode,mode==RewardDefinition.Mode.UNIQUE?0:minutes),actor,"policy "+mode+(mode==RewardDefinition.Mode.REPEAT?" "+minutes+"min":""));
        com.ianblk.zianrct.rct.RctTrainerOptions.rewardConfig(config.definitions());
        packs.regenerate(server,"reward policy changed");
    }
    public void format(String trainer,String format) throws IOException {
        trainer(trainer);noBattle(trainer);
        packs.requireTrainerSource(server,trainer,false);
        var own=com.ianblk.zianrct.creator.CustomTrainerStore.get(trainer);
        if(own!=null)com.ianblk.zianrct.creator.CustomTrainerStore.save(own.format(format));
        else com.ianblk.zianrct.rct.RctTrainerOptions.format(trainer,format);
        packs.regenerate(server,"trainer battle format changed");
    }
    public String format(String trainer){
        var own=com.ianblk.zianrct.creator.CustomTrainerStore.get(trainer);
        if(own!=null)return own.format();
        String configured=com.ianblk.zianrct.rct.RctTrainerOptions.formats().get(trainer);
        if(configured!=null)return configured;
        try{return StandaloneRuntime.getInstance().getTrainerManager().getData(trainer).getTrainerTeam().getBattleFormat().name();}
        catch(RuntimeException error){return "GEN_9_SINGLES";}
    }
    public String status() { return config == null ? "Recompensas desactivadas por error" : "enabled=" + config.enabled() + "; " + walletStatus; }
    public void saveCustom(com.ianblk.zianrct.creator.CustomTrainer definition) throws IOException {
        definition=com.ianblk.zianrct.creator.AutomaticTrainerMoves.prepare(definition);
        com.ianblk.zianrct.legendary.LegendaryTrials.validate(definition);
        ready();noBattle(definition.id());com.ianblk.zianrct.creator.CustomTrainerValidation.validate(definition);
        com.ianblk.zianrct.creator.CustomTrainerStore.save(definition);
        packs.regenerate(server,"custom trainer definition saved");
        com.ianblk.zianrct.creator.CustomTrainerSkins.sync(server);
        ZianRCT.LOGGER.info("[ZIAN-AUDIT] action=custom_trainer_save id={} name={}",definition.id(),definition.name());
    }
    public String describe(ServerPlayer player, RewardClaim.Part part) {
        if (part.kind() == RewardClaim.Kind.COINS) return part.amount() + " " + part.data();
        try {
            ItemStack stack = item(player, part.data());
            return stack.isEmpty() ? "Objeto no disponible" : stack.getCount() + " x " + stack.getHoverName().getString();
        } catch (Exception error) { com.ianblk.zianrct.OpAlerts.warnLimited("reward-describe","Reward item could not be described",error); return "Objeto no disponible"; }
    }
    public void claim(ServerPlayer player, UUID id) throws IOException {
        ready();
        long now = System.nanoTime();
        Long before = lastClaim.get(player.getUUID());
        if (before != null && now - before < 1_000_000_000L) throw new LocalizedException.State("zianrct.err.claim_wait","Espera un segundo antes de reclamar otra vez");
        lastClaim.put(player.getUUID(), now);
        deliver(player, id);
    }
    private void deliver(ServerPlayer player, UUID id) throws IOException {
        ready();
        RewardClaim before=journal.get(player.getUUID(),id);
        if(before!=null && before.player().equals(player.getUUID()) && before.complete()){
            player.sendSystemMessage(com.ianblk.zianrct.Messages.format(Component.translatableWithFallback("zianrct.reward.already_delivered","Esta recompensa ya fue entregada. %s",next(player,before.trainer()))));return;
        }
        RewardDelivery.deliver(journal, player.getUUID(), id, new RewardDelivery.Port() {
            public String unavailable(RewardClaim.Part part) {
                if (!player.isAlive() || player.isRemoved()) return "player_not_alive";
                if (part.kind() == RewardClaim.Kind.COINS)
                    return wallet == null ? "avecoins_unavailable" : !wallet.currency(part.data()) ? "unsupported_currency" : null;
                try {
                    ItemStack item = item(player, part.data());
                    return item.isEmpty() || item.getCount() > item.getMaxStackSize()
                            ? "configured_item_unavailable" : !fits(player, item) ? "inventory_full" : null;
                } catch (Exception error) { com.ianblk.zianrct.OpAlerts.warnLimited("reward-item","Configured reward item is invalid: "+part.data(),error); return "configured_item_invalid"; }
            }
            public RewardDelivery.Result apply(RewardClaim.Part part) throws Exception {
                if (part.kind() == RewardClaim.Kind.COINS) return wallet.credit(player.getUUID(), part.data(), part.amount());
                ItemStack item = item(player, part.data());
                player.getInventory().add(item);
                if (!item.isEmpty()) return RewardDelivery.Result.UNCERTAIN;
                player.getInventory().setChanged();
                player.inventoryMenu.broadcastChanges();
                // Persist the inventory before closing the external delivery intent.
                var expected = player.saveWithoutId(new CompoundTag()).get("Inventory");
                server.getPlayerList().save(player);
                Path saved = server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(player.getUUID() + ".dat");
                try (var channel = java.nio.channels.FileChannel.open(saved, java.nio.file.StandardOpenOption.WRITE)) {
                    channel.force(true);
                }
                var persisted = net.minecraft.nbt.NbtIo.readCompressed(saved, net.minecraft.nbt.NbtAccounter.create(8L * 1024 * 1024));
                if (expected == null || !expected.equals(persisted.get("Inventory"))) return RewardDelivery.Result.UNCERTAIN;
                return RewardDelivery.Result.APPLIED;
            }
        });
        RewardClaim result = journal.get(player.getUUID(),id);
        player.sendSystemMessage(com.ianblk.zianrct.Messages.format((result.complete() ? com.ianblk.zianrct.Messages.c(RewardMessages.delivered(name(result.trainer()),Math.max(0,result.nextEligibleAt()-System.currentTimeMillis()),result.cooldownMinutes()>0))
                : result.review() ? Component.translatableWithFallback("zianrct.reward.claim_review","Recompensa %s pendiente de revisión administrativa.",id.toString())
                : Component.translatableWithFallback("zianrct.reward.claim_pending","Recompensa %s pendiente. Libera espacio o revisa la cartera y usa /zianrct reward claim %s",id.toString(),id.toString()))));
        ZianRCT.LOGGER.info("[ZIAN-AUDIT] action=trainer_reward_claim playerUuid={} trainer={} operation={} result={}",
                player.getUUID(), result.trainer(), id, result.complete() ? "DELIVERED" : result.review() ? "REVIEW" : "PENDING");
    }
    private static ItemStack item(ServerPlayer player, String data) throws Exception {
        return ItemStack.parseOptional(player.registryAccess(), TagParser.parseTag(data));
    }
    private static boolean fits(ServerPlayer player, ItemStack prize) {
        int capacity = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack slot = player.getInventory().getItem(i);
            if (slot.isEmpty()) capacity += Math.min(prize.getMaxStackSize(), player.getInventory().getMaxStackSize());
            else if (ItemStack.isSameItemSameComponents(slot, prize))
                capacity += Math.max(0, Math.min(slot.getMaxStackSize(), player.getInventory().getMaxStackSize()) - slot.getCount());
            if (capacity >= prize.getCount()) return true;
        }
        return false;
    }
    private void trainer(String trainer) {
        ready(); TrainerRewardConfig.validId(trainer);
        if (!StandaloneRuntime.getInstance().getTrainerManager().isValidId(trainer)) throw new LocalizedException.Argument("zianrct.err.rct_trainer_missing","Entrenador RCT inexistente: %s",trainer);
    }
    public void coins(String trainer, String currency, long amount) throws IOException {
        trainer(trainer);
        if (wallet != null && amount > 0 && !wallet.currency(currency)) throw new LocalizedException.Argument("zianrct.err.currency_unmanaged","Moneda no gestionada por AVECOINS");
        RewardDefinition previous = config.definition(trainer);
        if(previous==null)previous=new RewardDefinition("",0,List.of());
        config.set(trainer, previous.prize(currency, amount, previous.items()),actor,"coins "+amount+" "+currency);
    }
    public void addItem(String trainer, ServerPlayer admin) throws IOException {
        trainer(trainer);
        ItemStack stack = admin.getMainHandItem();
        if (stack.isEmpty() || stack.getCount() > stack.getMaxStackSize()) throw new LocalizedException.Argument("zianrct.err.hold_item","Sostén un objeto válido en la mano principal");
        var saved = stack.copy().save(admin.registryAccess());
        if (!(saved instanceof CompoundTag tag)) throw new LocalizedException.Argument("zianrct.err.item_save_failed","No se pudo guardar el objeto");
        RewardDefinition previous = config.definition(trainer);
        List<String> items = new ArrayList<>(previous == null ? List.of() : previous.items());
        items.add(tag.toString());
        if(previous==null)previous=new RewardDefinition("",0,List.of());
        config.set(trainer, previous.prize(previous.currency(),previous.coins(),items),actor,"add_item");
    }
    public void clearItems(String trainer) throws IOException {
        trainer(trainer); RewardDefinition previous = config.definition(trainer);
        if (previous != null) config.set(trainer, previous.prize(previous.currency(), previous.coins(), List.of()),actor,"clear_items");
    }
    public void remove(String trainer) throws IOException { ready();noBattle(trainer);config.set(trainer,null,actor,"remove_reward");
        com.ianblk.zianrct.rct.RctTrainerOptions.rewardConfig(config.definitions());packs.regenerate(server,"reward removed"); }
    public void enabled(boolean enabled) throws IOException { ready(); config.enabled(enabled,actor); }
    private volatile TrainerRewardConfig.Actor actor=TrainerRewardConfig.Actor.CONSOLE;
    /** Quién hace los cambios siguientes (para el registro); null = consola. Todo ocurre en el hilo del servidor. */
    public void actor(ServerPlayer player){actor=player==null?TrainerRewardConfig.Actor.CONSOLE:new TrainerRewardConfig.Actor(player.getUUID(),player.getGameProfile().getName());}
    /** Deshace el último cambio de zianrct-rewards.json y vuelve a aplicar la configuración de RCT. */
    public boolean undo() throws IOException {
        ready();
        if(StandaloneRuntime.getInstance().getTrainerSpawner().getSpawns().stream().anyMatch(n->n.isInBattle()))
            throw new LocalizedException.State("zianrct.err.wait_battles_any","Espera a que terminen los combates en curso.");
        if(packs==null || packs.isBusy())throw new LocalizedException.State("zianrct.err.reload_running","Ya hay una recarga de entrenadores en curso.");
        for(String id:config.undoNewRepeats()){packs.requireTrainerSource(server,id,true);packs.requireTrainerSource(server,id,false);}
        if(!config.undo(actor))throw new LocalizedException.State("zianrct.err.nothing_to_undo","No hay ningún cambio de premios que deshacer.");
        com.ianblk.zianrct.rct.RctTrainerOptions.rewardConfig(config.definitions());return packs.regenerate(server,"reward change undone");
    }
    public void reload() throws IOException { ready();if(packs.isBusy())throw new IOException("Recarga en curso");
        if(StandaloneRuntime.getInstance().getTrainerSpawner().getSpawns().stream().anyMatch(n->n.isInBattle()))throw new IOException("Espera a que terminen los combates");
        config.reload();bindWallet();com.ianblk.zianrct.rct.RctTrainerOptions.rewardConfig(config.definitions());packs.regenerate(server,"reward config reload"); }
    public void resolve(UUID player, UUID id, int component, UUID admin, String decision, String evidence) throws IOException {
        ready(); journal.resolve(player, id, component, admin, decision, evidence);
        ZianRCT.LOGGER.warn("[ZIAN-AUDIT] action=trainer_reward_resolve admin={} playerUuid={} operation={} component={} decision={} evidence={}",
                admin, player, id, component + 1, decision, evidence);
    }
}
