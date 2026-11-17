package net.mystrix.supernovaveil;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.commands.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/** Multiple independent events per dimension; all shader work remains client-side. */
public final class SupernovaVeil implements ModInitializer {
 private static final Map<ResourceKey<Level>,LinkedHashMap<Long,EventState>> EVENTS=new HashMap<>();
 private static final Map<UUID,ResourceKey<Level>> PLAYER_DIMENSIONS=new HashMap<>();
 private static int collapseTicks=200,blastTicks=1400;
 private static long nextStarId=1L;
 public void onInitialize(){
  PayloadTypeRegistry.playS2C().register(NovaPacket.TYPE,NovaPacket.CODEC);
  ServerLifecycleEvents.SERVER_STOPPED.register(s->{EVENTS.clear();PLAYER_DIMENSIONS.clear();nextStarId=1L;});
  ServerPlayConnectionEvents.JOIN.register((h,sender,s)->{PLAYER_DIMENSIONS.put(h.player.getUUID(),h.player.serverLevel().dimension());sync(h.player);});
  ServerPlayConnectionEvents.DISCONNECT.register((h,s)->PLAYER_DIMENSIONS.remove(h.player.getUUID()));
  ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((p,a,b)->{PLAYER_DIMENSIONS.put(p.getUUID(),p.serverLevel().dimension());sync(p);});
  ServerTickEvents.END_SERVER_TICK.register(s->{
   int tick=s.getTickCount();
   if(tick%10!=0)return; // no per-tick packet or per-tick shader work on server
   for(var level:s.getAllLevels())expire(level);
   for(var p:s.getPlayerList().getPlayers()){
    var level=p.serverLevel();
    expire(level);
    var key=level.dimension();
    var previous=PLAYER_DIMENSIONS.put(p.getUUID(),key);
    if(!key.equals(previous)||(tick%100==0&&EVENTS.containsKey(key)))sync(p);
   }
  });
  CommandRegistrationCallback.EVENT.register((dispatcher,access,environment)->{
   var root=Commands.literal("supernova").requires(s->s.hasPermission(2)).executes(c->create(c.getSource(),7,false));
   for(String name:new String[]{"estrella","crear"})
    root.then(Commands.literal(name).executes(c->create(c.getSource(),7,false))
     .then(Commands.argument("grados",FloatArgumentType.floatArg(1,30))
      .executes(c->create(c.getSource(),FloatArgumentType.getFloat(c,"grados"),false))));
   root.then(Commands.literal("iniciar").executes(c->create(c.getSource(),7,true))
    .then(Commands.argument("grados",FloatArgumentType.floatArg(1,30))
     .executes(c->create(c.getSource(),FloatArgumentType.getFloat(c,"grados"),true))));
   root.then(Commands.literal("explotar")
    .executes(c->detonate(c.getSource(),null))
    .then(Commands.argument("id",LongArgumentType.longArg(1))
     .executes(c->detonate(c.getSource(),LongArgumentType.getLong(c,"id")))));
   for(String name:new String[]{"detener","eliminar","stop"})
    root.then(Commands.literal(name)
     .executes(c->remove(c.getSource(),null))
     .then(Commands.argument("id",LongArgumentType.longArg(1))
      .executes(c->remove(c.getSource(),LongArgumentType.getLong(c,"id")))));
   root.then(Commands.literal("listar").executes(c->list(c.getSource())));
   root.then(Commands.literal("estado").executes(c->list(c.getSource())));
   root.then(Commands.literal("tiempos")
    .then(Commands.argument("colapso_segundos",IntegerArgumentType.integer(1,60))
     .then(Commands.argument("explosion_segundos",IntegerArgumentType.integer(5,180))
      .executes(c->{collapseTicks=IntegerArgumentType.getInteger(c,"colapso_segundos")*20;
       blastTicks=IntegerArgumentType.getInteger(c,"explosion_segundos")*20;
       c.getSource().sendSuccess(()->Component.literal("Nuevas estrellas: colapso "+collapseTicks/20+" s, explosion "+blastTicks/20+" s."),true);
       return 1;}))));
   root.then(Commands.literal("ayuda").executes(c->{c.getSource().sendSuccess(()->Component.literal(
    "/supernova estrella [grados] crea una estrella adicional; /supernova listar muestra los ID; /supernova explotar [id] detona una estrella; /supernova detener [id] elimina una o todas; /supernova iniciar [grados]; maximo "+NovaPacket.MAX_STARS+" por dimension."),false);return 1;}));
   var node=dispatcher.register(root);
   dispatcher.register(Commands.literal("supernovaveil").requires(s->s.hasPermission(2)).redirect(node));
  });
 }
 private static LinkedHashMap<Long,EventState> stars(ServerLevel level){
  return EVENTS.computeIfAbsent(level.dimension(),key->new LinkedHashMap<>());
 }
 private static EventState newestIdle(LinkedHashMap<Long,EventState> stars){
  EventState latest=null;
  for(var e:stars.values())if(e.collapse()<0)latest=e;
  return latest;
 }
 private static int create(CommandSourceStack source,float angle,boolean immediate){
  var player=source.getPlayer();
  if(player==null){source.sendFailure(Component.literal("Este comando requiere la mirada de un jugador."));return 0;}
  var level=source.getLevel();
  var map=stars(level);
  if(map.size()>=NovaPacket.MAX_STARS){source.sendFailure(Component.literal("Maximo "+NovaPacket.MAX_STARS+" estrellas por dimension. Elimina alguna con /supernova detener <id>."));return 0;}
  Vec3 dir=player.getLookAngle().normalize();
  long id=nextStarId++;
  long now=level.getGameTime();
  map.put(id,new EventState(id,level.dimension().location().toString(),dir.x,dir.y,dir.z,angle,now,immediate?now+10:-1,collapseTicks,blastTicks));
  broadcast(level);
  source.sendSuccess(()->Component.literal("Estrella #"+id+" creada (radio "+angle+" grados). "+(immediate?"Iniciando colapso.":"Para explotar: /supernova explotar "+id)),true);
  return 1;
 }
 private static int detonate(CommandSourceStack source,Long id){
  var level=source.getLevel();
  var map=EVENTS.get(level.dimension());
  EventState star=id==null?(map==null?null:newestIdle(map)):(map==null?null:map.get(id));
  if(star==null){source.sendFailure(Component.literal("No hay una estrella disponible. Usa /supernova listar."));return 0;}
  if(star.collapse()>=0){source.sendFailure(Component.literal("La estrella #"+star.id()+" ya esta explotando."));return 0;}
  map.put(star.id(),star.detonate(level.getGameTime()+10));
  broadcast(level);
  source.sendSuccess(()->Component.literal("Colapso iniciado para estrella #"+star.id()+"."),true);
  return 1;
 }
 private static int remove(CommandSourceStack source,Long id){
  var level=source.getLevel();
  var map=EVENTS.get(level.dimension());
  if(id==null){EVENTS.remove(level.dimension());broadcast(level);source.sendSuccess(()->Component.literal("Todas las estrellas eliminadas en esta dimension."),true);return 1;}
  if(map==null||map.remove(id)==null){source.sendFailure(Component.literal("No existe la estrella #"+id+" en esta dimension."));return 0;}
  if(map.isEmpty())EVENTS.remove(level.dimension());
  broadcast(level);
  source.sendSuccess(()->Component.literal("Estrella #"+id+" eliminada."),true);
  return 1;
 }
 private static int list(CommandSourceStack source){
  var map=EVENTS.get(source.getLevel().dimension());
  if(map==null||map.isEmpty()){source.sendSuccess(()->Component.literal("No hay estrellas en esta dimension."),false);return 1;}
  source.sendSuccess(()->Component.literal("Estrellas en esta dimension ("+map.size()+"/"+NovaPacket.MAX_STARS+"): "),false);
  for(EventState e:map.values()){
   String status=e.collapse()<0?"estable":"secuencia activa";
   source.sendSuccess(()->Component.literal("#"+e.id()+" | "+status+" | "+e.angle()+" grados | "+String.format(Locale.ROOT,"%.2f %.2f %.2f",e.x(),e.y(),e.z())),false);
  }
  return map.size();
 }
 private static void expire(ServerLevel level){
  var map=EVENTS.get(level.dimension());
  if(map==null||map.isEmpty())return;
  boolean changed=map.values().removeIf(e->e.expired(level.getGameTime()));
  if(changed){if(map.isEmpty())EVENTS.remove(level.dimension());broadcast(level);}
 }
 private static void broadcast(ServerLevel level){for(var p:level.players())sync(p);}
 private static void sync(ServerPlayer player){
  if(!ServerPlayNetworking.canSend(player,NovaPacket.TYPE))return;
  var map=EVENTS.get(player.serverLevel().dimension());
  var payload=map==null?List.<EventState>of():List.copyOf(map.values());
  ServerPlayNetworking.send(player,new NovaPacket(payload,player.serverLevel().getGameTime()));
 }
}
