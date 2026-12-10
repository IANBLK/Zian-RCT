package com.ianblk.zianrct.npc;
import com.ianblk.zianrct.LocalizedException;
import com.ianblk.zianrct.standalone.StandaloneRuntime;
import com.ianblk.zianrct.creator.IndependentTrainerMob;
import com.google.gson.Gson;
import com.ianblk.zianrct.permission.RctPermissions;
import com.ianblk.zianrct.reward.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.commands.*;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import java.util.*;

public final class NpcEditorService {
    private static NpcEditorService instance;
    private static final String FROZEN = "ZianRctEditorFrozen";
    private static final Gson GSON = new Gson();
    private static final int PAGE_SIZE = 5;
    private final TrainerRewardService rewards;
    private final NpcEditorSessions sessions = new NpcEditorSessions();
    public NpcEditorService(TrainerRewardService rewards) {
        this.rewards = rewards; instance = this;
        NeoForge.EVENT_BUS.addListener(this::registerCommands);
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> sessions.remove(e.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> sessions.clear());
    }
    public static void receive(ServerPlayer player, NpcEditorAction action) {
        if (instance != null) instance.action(player, action);
    }
    public static void saveCustom(ServerPlayer player,com.ianblk.zianrct.creator.CustomTrainerSave payload){
        if(instance!=null)instance.custom(player,payload);
    }
    private void custom(ServerPlayer player,com.ianblk.zianrct.creator.CustomTrainerSave payload){
        if(!allowed(player,"admin.npc.edit") || !allowed(player,"admin.trainer.create"))return;
        UUID token=nonce(payload.nonce());
        if(token==null)return;
        var session=sessions.take(player.getUUID(),token,System.currentTimeMillis());
        if(session==null){
            var active=sessions.peek(player.getUUID());
            if(active!=null && active.mode()==NpcEditorState.Mode.DESIGN && active.token().equals(token))
                send(player,null,active.trainer(),NpcEditorState.Mode.DESIGN,"",0,"",note("zianrct.npc.session_renewed","Sesión renovada. Tu borrador se conserva; pulsa Guardar de nuevo."));
            return;
        }
        if(session.mode()!=NpcEditorState.Mode.DESIGN)return;
        try{
            var definition=com.ianblk.zianrct.creator.CustomTrainerStore.decode(payload.json());
            var old=com.ianblk.zianrct.creator.CustomTrainerStore.get(definition.id());
            boolean trialChanged=!Objects.equals(definition.trial(),old==null?null:old.trial())
                || (definition.trial()!=null && old!=null && (!definition.team().equals(old.team()) || !definition.format().equals(old.format())));
            if(trialChanged && !allowed(player,"admin.legendary.configure"))throw new LocalizedException.Argument("zianrct.err.need_legendary_perm","Necesitas zianrct.admin.legendary.configure para cambiar una prueba.");
            if(!session.trainer().isEmpty() && !session.trainer().equals(definition.id()))throw new LocalizedException.Argument("zianrct.err.keep_id","No cambies el ID de una definición existente.");
            if(session.trainer().isEmpty() && (com.ianblk.zianrct.creator.CustomTrainerStore.get(definition.id())!=null
                    || StandaloneRuntime.getInstance().getTrainerManager().isValidId(definition.id())))throw new LocalizedException.Argument("zianrct.err.id_exists","Ya existe este ID. Edita su definición desde un NPC propio.");
            rewards.saveCustom(definition);
            send(player,null,definition.id(),NpcEditorState.Mode.CREATE,definition.id(),0,"",note("zianrct.npc.definition_saved","Definición guardada. Espera la recarga y crea el NPC seleccionado."));
        }catch(Exception error){
            String message=error.getMessage()==null?note("zianrct.npc.save_failed","No se pudo guardar"):com.ianblk.zianrct.Messages.encode(com.ianblk.zianrct.Messages.of(error));
            // Refresh the nonce, while the client preserves the submitted draft after a failed save.
            send(player,null,session.trainer(),NpcEditorState.Mode.DESIGN,"",0,"",message);
        }
    }
    private int command(net.minecraft.commands.CommandSourceStack source) {
        try { open(source.getPlayerOrException()); return 1; }
        catch (Exception e) { source.sendFailure(Component.translatableWithFallback("zianrct.cmd.error","%s",com.ianblk.zianrct.Messages.of(e))); return 0; }
    }
    private void registerCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("zianrct").requires(s -> true)
                .then(Commands.literal("npc").requires(s -> RctPermissions.allows(s,"admin.npc.edit",true))
                        .executes(c -> command(c.getSource()))
                        .then(Commands.literal("edit").executes(c -> command(c.getSource())))));
    }
    private boolean allowed(ServerPlayer player, String permission) {
        return RctPermissions.allows(player.createCommandSourceStack(), permission, true);
    }
    public void open(ServerPlayer player) {
        if (!allowed(player,"admin.npc.edit")) throw new LocalizedException.State("zianrct.err.no_edit_permission","No tienes permiso para editar NPC.");
        send(player,null,"",NpcEditorState.Mode.LIST,"",0,"","");
    }
    private List<String> search(String query) {
        return StandaloneRuntime.getInstance().getTrainerManager().getAllData().map(Map.Entry::getKey)
                .filter(id -> id.length() <= 128 && id.contains(query.toLowerCase(Locale.ROOT))).sorted().toList();
    }
    private List<IndependentTrainerMob> loaded(ServerPlayer player) {
        List<IndependentTrainerMob> result = new ArrayList<>();
        for (var entity : player.serverLevel().getAllEntities())
            if (entity instanceof IndependentTrainerMob npc && npc.isAlive() && !npc.isRemoved()) result.add(npc);
        result.sort(Comparator.comparingDouble((IndependentTrainerMob n) -> n.distanceToSqr(player)).thenComparing(n -> n.getUUID().toString()));
        return result;
    }
    /** Un nonce mal formado (cliente modificado) es una sesión inválida, no una excepción en el hilo de red. */
    private static UUID nonce(String value) {
        try { return UUID.fromString(value); } catch (RuntimeException invalid) { return null; }
    }
    private IndependentTrainerMob lookup(ServerPlayer player, UUID id) {
        var entity = player.serverLevel().getEntity(id);
        if (!(entity instanceof IndependentTrainerMob npc) || !npc.isAlive() || npc.isRemoved())
            throw new LocalizedException.State("zianrct.err.npc_not_loaded","El NPC ya no está cargado en tu dimensión. Actualiza la lista.");
        return npc;
    }
    private IndependentTrainerMob target(ServerPlayer player, NpcEditorSessions.Session session) {
        if (session.npc() == null) throw new LocalizedException.State("zianrct.err.select_modify","Selecciona Modificar en la lista de NPC.");
        IndependentTrainerMob npc = lookup(player,session.npc());
        if (!session.trainer().equals(npc.getTrainerId())) throw new LocalizedException.State("zianrct.err.trainer_changed","El entrenador cambió; selecciónalo de nuevo.");
        return npc;
    }
    /** Sin NPC cargado solo se editan premios de IDs de la cadena de la Liga. */
    private void leagueOrEditable(NpcEditorState.Mode mode,String trainer,IndependentTrainerMob npc) {
        if(npc!=null){editable(npc);return;}
        if(mode!=NpcEditorState.Mode.LEAGUE || !LeagueRewardDefaults.activeChain().contains(trainer))
            throw new LocalizedException.State("zianrct.err.select_modify","Selecciona Modificar en la lista de NPC.");
    }
    private void editable(IndependentTrainerMob npc) {
        if (npc.isInBattle()) throw new LocalizedException.State("zianrct.err.wait_battle","Espera a que termine el combate.");
    }
    public void action(ServerPlayer player, NpcEditorAction action) {
        if (!allowed(player,"admin.npc.edit")) return;
        UUID token = nonce(action.nonce());
        var session = token == null ? null : sessions.take(player.getUUID(),token,System.currentTimeMillis());
        if (session == null) {
            player.sendSystemMessage(com.ianblk.zianrct.Messages.format(Component.translatableWithFallback("zianrct.npc.session_expired","Sesión caducada o petición repetida. Abre /zianrct npc de nuevo.")));
            return;
        }
        var mode = session.mode();
        String selected=session.trainer(),query=session.query(),confirmation="";
        int page=session.page();
        IndependentTrainerMob npc=null;
        String notice="",operation=action.action();
        try {
            if (!NpcEditorProtocol.allowed(mode,session.confirmation(),action.action()))
                throw new LocalizedException.State("zianrct.err.action_unavailable","Acción no disponible en esta pantalla.");
            // Navigation never needs to resolve a stale entity.
            if (mode==NpcEditorState.Mode.EDIT && !Set.of("list","create","designer").contains(action.action())) npc=target(player,session);
            switch(action.action()) {
                case "list" -> {mode=NpcEditorState.Mode.LIST;npc=null;selected="";query="";page=0;}
                case "create" -> {mode=NpcEditorState.Mode.CREATE;npc=null;selected="";query="rassvet";page=0;}
                case "designer" -> {
                    require(player,"admin.trainer.create");
                    if(mode==NpcEditorState.Mode.EDIT && com.ianblk.zianrct.creator.CustomTrainerStore.get(selected)==null)
                        throw new LocalizedException.Argument("zianrct.err.own_only","Solo puedes editar definiciones propias; las de RCT se conservan.");
                    if(mode==NpcEditorState.Mode.CREATE)selected="";
                    mode=NpcEditorState.Mode.DESIGN;npc=null;query="";page=0;
                }
                case "league" -> {mode=NpcEditorState.Mode.LEAGUE;npc=null;selected="";query="";page=0;}
                case "league_select" -> {
                    if(!LeagueRewardDefaults.activeChain().contains(action.value()))throw new LocalizedException.Argument("zianrct.err.not_league_id","Ese ID no pertenece a la cadena de la Liga.");
                    selected=action.value();page=0;
                }
                case "search" -> {query=action.value();page=0;}
                case "choose_template" -> {
                    if (!StandaloneRuntime.getInstance().getTrainerManager().isValidId(action.value())) throw new LocalizedException.Argument("zianrct.err.trainer_id_missing","ID de entrenador inexistente.");
                    selected=action.value();
                }
                case "next" -> page++;
                case "previous" -> page--;
                case "select_npc", "select_delete" -> {
                    UUID id=UUID.fromString(action.value());
                    if (!session.visibleNpcs().contains(id)) throw new LocalizedException.Argument("zianrct.err.select_npc_page","Selecciona un NPC de la página actual.");
                    npc=lookup(player,id);selected=npc.getTrainerId();mode=NpcEditorState.Mode.EDIT;
                    if(action.action().equals("select_delete")){
                        require(player,"admin.npc.delete");editable(npc);confirmation="delete";
                    }
                }
                case "spawn_prompt" -> {
                    require(player,"admin.npc.spawn");
                    if(selected.isEmpty() || !StandaloneRuntime.getInstance().getTrainerManager().isValidId(selected))
                        throw new LocalizedException.Argument("zianrct.err.select_trainer_first","Selecciona primero un entrenador de la lista.");
                    confirmation="spawn";
                }
                case "spawn" -> {
                    require(player,"admin.npc.spawn");
                    if(!StandaloneRuntime.getInstance().getTrainerManager().isValidId(selected)) throw new LocalizedException.Argument("zianrct.err.trainer_unavailable","El entrenador ya no está disponible.");
                    String id=selected;
                    if(loaded(player).stream().anyMatch(n -> id.equals(n.getTrainerId()) && n.distanceToSqr(player)<=256))
                        throw new LocalizedException.State("zianrct.err.trainer_nearby","Ya existe este entrenador a menos de 16 bloques. Modifícalo desde la lista.");
                    if(player.serverLevel().getEntitiesOfClass(IndependentTrainerMob.class,player.getBoundingBox().inflate(32)).size()>=32)
                        throw new LocalizedException.State("zianrct.err.too_many_nearby","Demasiados entrenadores cercanos.");
                    Vec3 ahead=Vec3.directionFromRotation(0,player.getYRot()).scale(2);
                    Vec3 at=player.position().add(ahead);
                    IndependentTrainerMob created=com.ianblk.zianrct.creator.CustomTrainerStore.get(selected)!=null
                            ?com.ianblk.zianrct.creator.CustomTrainerEntities.TYPE.get().create(player.serverLevel())
                            :IndependentTrainerMob.getEntityType().create(player.serverLevel());
                    if(created==null) throw new LocalizedException.State("zianrct.err.create_failed","No se pudo crear el entrenador.");
                    created.setTrainerId(selected);created.moveTo(at.x,at.y,at.z,player.getYRot()+180,0);
                    created.setHomePos(BlockPos.containing(at));
                    if(!player.serverLevel().getChunkSource().hasChunk(created.blockPosition().getX()>>4,created.blockPosition().getZ()>>4)
                            || !player.serverLevel().noCollision(created)
                            || !player.serverLevel().getWorldBorder().isWithinBounds(created.getBoundingBox()))
                        throw new LocalizedException.State("zianrct.err.free_space","Libera espacio delante de ti.");
                    if(!player.serverLevel().addFreshEntity(created)) throw new LocalizedException.State("zianrct.err.add_failed","No se pudo añadir el NPC.");
                    npc=created;mode=NpcEditorState.Mode.EDIT;
                    var spawner=StandaloneRuntime.getInstance().getTrainerSpawner();
                    if(!spawner.isRegistered(created)) spawner.register(created);
                    created.setPersistent(true);freeze(created,true);
                    notice=note("zianrct.npc.created","NPC creado. Ahora estás modificando ese NPC.");
                }
                case "persistent" -> {editable(npc);npc.setPersistent(!npc.isPersistenceRequired());}
                case "movement" -> {editable(npc);freeze(npc,!(npc.isNoAi()||npc.getPersistentData().getBoolean(FROZEN)));}
                case "move" -> {require(player,"admin.npc.move");editable(npc);moveHere(player,npc);notice=note("zianrct.npc.moved","NPC movido a tu bloque y orientación.");}
                case "format" -> {
                    require(player,"admin.npc.configure");editable(npc);rewards.format(selected,action.value());
                    notice=note("zianrct.npc.format_saved","Formato guardado para este ID. Aplicando recarga de RCT.");
                }
                case "delete_prompt" -> {require(player,"admin.npc.delete");editable(npc);confirmation="delete";}
                case "delete" -> {
                    require(player,"admin.npc.delete");editable(npc);
                    com.ianblk.zianrct.ZianRCT.LOGGER.info("[ZIAN-AUDIT] action=npc_delete admin={} npc={} trainer={}",player.getUUID(),npc.getUUID(),selected);
                    npc.discard();npc=null;selected="";mode=NpcEditorState.Mode.LIST;page=0;notice=note("zianrct.npc.deleted","NPC eliminado. Medallas y recompensas conservadas.");
                }
                case "cancel", "refresh" -> {}
                case "undo_reward" -> {
                    require(player,"admin.rewards.configure");leagueOrEditable(mode,selected,npc);
                    if(session.confirmation().equals("undo")){
                        rewards.actor(player);
                        notice=rewards.undo()?note("zianrct.npc.undo_done","Último cambio de premios deshecho."):note("zianrct.npc.undo_regen_failed","Cambio deshecho en el archivo, pero RCT no pudo recargar los entrenadores: revisa el registro del servidor y usa la recarga.");
                    }else{confirmation="undo";operation="undo_reward_prompt";}
                }
                case "add_item","clear_items","money","remove_reward","policy" -> {
                    require(player,"admin.rewards.configure");leagueOrEditable(mode,selected,npc);rewards.actor(player);
                    String id=selected;
                    if(StandaloneRuntime.getInstance().getTrainerSpawner().getSpawns().stream()
                            .anyMatch(n -> n.isInBattle() && id.equals(n.getTrainerId())))
                        throw new LocalizedException.State("zianrct.err.wait_battles_id","Espera a que terminen los combates contra este ID.");
                    switch(action.action()){
                        case "add_item" -> rewards.addItem(selected,player);
                        case "clear_items" -> rewards.clearItems(selected);
                        case "money" -> rewards.coins(selected,action.value(),Long.parseLong(action.extra()));
                        case "remove_reward" -> rewards.remove(selected);
                        case "policy" -> rewards.policy(selected,RewardDefinition.Mode.valueOf(action.value()),Long.parseLong(action.extra()));
                    }
                    notice=action.action().equals("policy")?note("zianrct.npc.policy_saved","Tipo guardado. Aplicando revancha; premios previos conservados."):note("zianrct.npc.loot_saved","Loot guardado; premios reservados conservados.");
                }
            }
            com.ianblk.zianrct.ZianRCT.LOGGER.info("[ZIAN-AUDIT] action=npc_manager admin={} npc={} trainer={} operation={} result=APPLIED",
                    player.getUUID(),npc==null?"template":npc.getUUID(),selected,operation);
        } catch(Exception error) {
            String reason=error.getMessage()==null?error.getClass().getSimpleName():error.getMessage();
            com.ianblk.zianrct.ZianRCT.LOGGER.warn("[ZIAN-AUDIT] action=npc_manager admin={} trainer={} operation={} result=REJECTED reason={}",
                    player.getUUID(),selected,operation,reason.length()>200?reason.substring(0,200):reason);
            notice=error.getMessage()==null?note("zianrct.npc.apply_failed","No se pudo aplicar el cambio."):com.ianblk.zianrct.Messages.encode(com.ianblk.zianrct.Messages.of(error));
            if(mode==NpcEditorState.Mode.EDIT && npc==null){mode=NpcEditorState.Mode.LIST;selected="";}
        } finally { if(rewards!=null)rewards.actor(null); }
        send(player,npc,selected,mode,query,page,confirmation,notice);
    }
    private void require(ServerPlayer player,String permission){
        if(!allowed(player,permission))throw new LocalizedException.State("zianrct.err.no_permission","No tienes permiso: zianrct.%s",permission);
    }
    private void moveHere(ServerPlayer player,IndependentTrainerMob npc){
        var at=NpcPlacement.at(player.getX(),player.getY(),player.getZ(),player.getYRot());
        var box=npc.getBoundingBox().move(at.x()-npc.getX(),at.y()-npc.getY(),at.z()-npc.getZ());
        var level=player.serverLevel();
        if(at.y()<level.getMinBuildHeight() || box.maxY>level.getMaxBuildHeight()
                || !level.getWorldBorder().isWithinBounds(box) || level.getBlockCollisions(npc,box).iterator().hasNext()
                || !level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,box,
                        e -> e!=npc && e!=player && e.isAlive()).isEmpty())
            throw new LocalizedException.State("zianrct.err.block_no_space","Tu bloque no tiene espacio libre para el NPC.");
        boolean persistent=npc.isPersistenceRequired();
        // Release the old RCT persistence registration before relocation, then register the new location.
        if(persistent)npc.setPersistent(false);
        try{
            npc.getNavigation().stop();npc.setDeltaMovement(Vec3.ZERO);
            npc.teleportTo(at.x(),at.y(),at.z());npc.setYRot(at.yaw());npc.setYHeadRot(at.yaw());npc.setYBodyRot(at.yaw());npc.setXRot(0);
            npc.setHomePos(BlockPos.containing(at.x(),at.y(),at.z()));
            if(npc.getPersistentData().getBoolean(FROZEN)){
                var data=npc.getPersistentData();data.putDouble("ZianRctEditorX",at.x());data.putDouble("ZianRctEditorY",at.y());data.putDouble("ZianRctEditorZ",at.z());
            }
        }finally{if(persistent&&!npc.isRemoved())npc.setPersistent(true);}
    }
    private void freeze(IndependentTrainerMob npc, boolean frozen) {
        var data = npc.getPersistentData();
        boolean ownedFreeze = data.getBoolean(FROZEN);
        if (frozen && !data.getBoolean(FROZEN)) {
            data.putBoolean("ZianRctEditorPreviousGravity", npc.isNoGravity());
            data.putDouble("ZianRctEditorX", npc.getX()); data.putDouble("ZianRctEditorY", npc.getY()); data.putDouble("ZianRctEditorZ", npc.getZ());
        }
        data.putBoolean(FROZEN, frozen); npc.setNoAi(frozen);
        if (frozen || ownedFreeze) npc.setNoGravity(frozen || data.getBoolean("ZianRctEditorPreviousGravity"));
        npc.getNavigation().stop(); npc.setDeltaMovement(Vec3.ZERO);
    }
    private void tick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof IndependentTrainerMob npc) || npc.level().isClientSide() || npc.isRemoved() || !npc.isAlive()
                || npc.isInBattle() || !npc.getPersistentData().getBoolean(FROZEN)) return;
        var data = npc.getPersistentData();
        npc.getNavigation().stop(); npc.setDeltaMovement(Vec3.ZERO);
        double x = data.getDouble("ZianRctEditorX"), y = data.getDouble("ZianRctEditorY"), z = data.getDouble("ZianRctEditorZ");
        if (npc.position().distanceToSqr(new Vec3(x,y,z)) > 0.0001) npc.teleportTo(x,y,z);
    }
    private static String note(String key,String es){return com.ianblk.zianrct.Messages.encode(com.ianblk.zianrct.Messages.c(new com.ianblk.zianrct.Msg(key,es)));}
    private void send(ServerPlayer player,IndependentTrainerMob npc,String trainer,NpcEditorState.Mode mode,String query,int requestedPage,String confirmation,String notice){
        List<IndependentTrainerMob> all=mode==NpcEditorState.Mode.LIST?loaded(player):List.of();
        boolean leagueList=mode==NpcEditorState.Mode.LEAGUE && trainer.isEmpty();
        boolean rewardView=mode==NpcEditorState.Mode.EDIT || (mode==NpcEditorState.Mode.LEAGUE && !trainer.isEmpty());
        List<String> templates=mode==NpcEditorState.Mode.CREATE?search(query):leagueList?LeagueRewardDefaults.activeChain():List.of();
        int count=mode==NpcEditorState.Mode.LIST?all.size():templates.size();
        int pages=Math.max(1,(count+PAGE_SIZE-1)/PAGE_SIZE);
        int page=Math.max(0,Math.min(requestedPage,pages-1)),first=page*PAGE_SIZE,end=Math.min(count,first+PAGE_SIZE);
        List<String> matches=mode==NpcEditorState.Mode.CREATE || leagueList?templates.subList(first,end):List.of();
        List<NpcEditorState.NpcView> views=new ArrayList<>();
        if(mode==NpcEditorState.Mode.LIST)for(IndependentTrainerMob n:all.subList(first,end)){
            var pos=n.blockPosition();
            views.add(new NpcEditorState.NpcView(n.getUUID().toString(),n.getTrainerId(),pos.getX(),pos.getY(),pos.getZ(),(int)Math.sqrt(n.distanceToSqr(player))));
        }
        Set<UUID> visible=new HashSet<>();
        views.forEach(v -> visible.add(UUID.fromString(v.uuid())));
        var session=sessions.open(player.getUUID(),npc==null?null:npc.getUUID(),trainer,query,mode,confirmation,page,visible,System.currentTimeMillis());
        RewardDefinition definition=null;List<String> descriptions=new ArrayList<>();
        if(rewardView)try{
            definition=rewards.definitions().get(trainer);
            if(definition!=null)for(String item:definition.items())descriptions.add(rewards.describe(player,
                    new RewardClaim.Part(RewardClaim.Kind.ITEM,item,1,RewardClaim.Phase.PENDING,"")));
        }catch(Exception error){descriptions.add(note("zianrct.npc.rewards_unavailable_log","Recompensas no disponibles; revisa el log."));}
        descriptions=descriptions.stream().map(s -> s.length()>256?s.substring(0,256):s).toList();
        if(notice.length()>1024)notice=com.ianblk.zianrct.Messages.encode(Component.literal(com.ianblk.zianrct.Messages.decode(notice).getString().codePoints().limit(256).collect(StringBuilder::new,StringBuilder::appendCodePoint,StringBuilder::append).toString()));
        String next="";
        if(rewardView)try{next=com.ianblk.zianrct.Messages.encode(rewards.next(player,trainer));}catch(RuntimeException error){next=note("zianrct.npc.rewards_unavailable","Recompensas no disponibles.");}
        String draft="";
        if(mode==NpcEditorState.Mode.DESIGN){
            var own=com.ianblk.zianrct.creator.CustomTrainerStore.get(trainer);
            if(own!=null)draft=GSON.toJson(own);
        }
        List<NpcEditorState.LeagueView> league=new ArrayList<>();
        if(leagueList || rewardView && mode==NpcEditorState.Mode.LEAGUE){
            var chain=LeagueRewardDefaults.activeChain();Map<String,RewardDefinition> prizes=Map.of();
            boolean prizesOk=true;
            try{prizes=rewards.definitions();}catch(RuntimeException error){prizesOk=false;com.ianblk.zianrct.ZianRCT.LOGGER.warn("No se pudieron leer los premios de la Liga para el editor",error);notice=note("zianrct.npc.rewards_unavailable_league","Recompensas no disponibles: revisa el registro del servidor.");}
            if(prizesOk)for(String id:leagueList?matches:List.of(trainer)){
                var d=prizes.get(id);
                league.add(new NpcEditorState.LeagueView(id,com.ianblk.zianrct.Messages.encode(com.ianblk.zianrct.battle.LeagueBattlePromptService.trainerName(id)),
                        d==null?"":d.currency(),d==null?0:d.coins(),d==null?0:d.items().size(),d==null?"UNIQUE":d.mode().name(),LeagueRewardDefaults.isExample(chain,id,d),d!=null && !d.empty()));
            }
        }
        var state=new NpcEditorState(session.token().toString(),mode,trainer,npc==null?"":npc.getUUID().toString(),
                npc!=null && npc.isPersistenceRequired(),npc!=null && (npc.isNoAi()||npc.getPersistentData().getBoolean(FROZEN)),
                matches,views,descriptions,definition==null?"avecoins:coppercoin":definition.currency(),definition==null?0:definition.coins(),
                notice,query,page,pages,confirmation,definition==null?"UNIQUE":definition.mode().name(),
                definition==null?0:definition.cooldownMinutes(),next,mode==NpcEditorState.Mode.EDIT?rewards.format(trainer):"GEN_9_SINGLES",draft,league);
        PacketDistributor.sendToPlayer(player,new NpcEditorPayload(GSON.toJson(state)));
    }
}
