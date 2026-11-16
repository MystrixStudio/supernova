package net.mystrix.supernovaveil;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.commands.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import java.util.*;
public final class SupernovaVeil implements ModInitializer {
 private static final Map<ResourceKey<Level>,EventState> EVENTS=new HashMap<>();
 // Poll current player world keys as a fallback for world managers that bypass
 // Fabric's world-change event or do not enumerate their dynamic levels.
 private static final Map<UUID,ResourceKey<Level>> PLAYER_DIMENSIONS=new HashMap<>();
 private static int collapseTicks=200,blastTicks=1400;
 public void onInitialize(){
  PayloadTypeRegistry.playS2C().register(NovaPacket.TYPE,NovaPacket.CODEC);
  ServerLifecycleEvents.SERVER_STOPPED.register(s->{EVENTS.clear();PLAYER_DIMENSIONS.clear();});
  ServerPlayConnectionEvents.JOIN.register((h,sender,s)->{PLAYER_DIMENSIONS.put(h.player.getUUID(),h.player.serverLevel().dimension());sync(h.player);});
  ServerPlayConnectionEvents.DISCONNECT.register((h,s)->PLAYER_DIMENSIONS.remove(h.player.getUUID()));
  ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((p,a,b)->{PLAYER_DIMENSIONS.put(p.getUUID(),p.serverLevel().dimension());sync(p);});
  ServerTickEvents.END_SERVER_TICK.register(s->{
   int tick=s.getTickCount();
   if(tick%10!=0)return; // Up to 0.5 s transition fallback; no per-tick packets.
   for(var l:s.getAllLevels()){
    var e=EVENTS.get(l.dimension());
    if(e!=null&&e.expired(l.getGameTime())){EVENTS.remove(l.dimension());broadcast(l);}
   }
   for(var p:s.getPlayerList().getPlayers()){
    var level=p.serverLevel();
    var key=level.dimension();
    var e=EVENTS.get(key);
    if(e!=null&&e.expired(level.getGameTime())){EVENTS.remove(key);broadcast(level);}
    var previous=PLAYER_DIMENSIONS.put(p.getUUID(),key);
    // A custom world manager may not call AFTER_PLAYER_CHANGE_WORLD.
    // Re-send only on dimension changes and every five seconds while active.
    if(!key.equals(previous)||(tick%100==0&&EVENTS.containsKey(key)))sync(p);
   }
  });
  CommandRegistrationCallback.EVENT.register((d,a,e)->{
   var root=Commands.literal("supernova").requires(s->s.hasPermission(2)).executes(c->create(c.getSource(),7,false));
   for(String name:new String[]{"estrella","crear"})root.then(Commands.literal(name).executes(c->create(c.getSource(),7,false)).then(Commands.argument("grados",FloatArgumentType.floatArg(1,30)).executes(c->create(c.getSource(),FloatArgumentType.getFloat(c,"grados"),false))));
   root.then(Commands.literal("iniciar").executes(c->create(c.getSource(),7,true)).then(Commands.argument("grados",FloatArgumentType.floatArg(1,30)).executes(c->create(c.getSource(),FloatArgumentType.getFloat(c,"grados"),true))));
   root.then(Commands.literal("explotar").executes(c->{var s=c.getSource();var l=s.getLevel();var n=EVENTS.get(l.dimension());if(n==null||n.collapse()>=0){s.sendFailure(Component.literal("Crea una estrella primero con /supernova estrella."));return 0;}EVENTS.put(l.dimension(),n.detonate(l.getGameTime()+10));broadcast(l);s.sendSuccess(()->Component.literal("Colapso iniciado. Explosion y musica al terminar la cuenta."),true);return 1;}));
   for(String name:new String[]{"detener","eliminar","stop"})root.then(Commands.literal(name).executes(c->{var l=c.getSource().getLevel();EVENTS.remove(l.dimension());broadcast(l);c.getSource().sendSuccess(()->Component.literal("Supernova detenida en esta dimension."),true);return 1;}));
   root.then(Commands.literal("estado").executes(c->{var n=EVENTS.get(c.getSource().getLevel().dimension());c.getSource().sendSuccess(()->Component.literal(n==null?"Sin supernova activa.":"Supernova: "+(n.collapse()<0?"reposo":"secuencia activa")+", radio angular "+n.angle()+" grados; direccion "+String.format(Locale.ROOT,"%.3f %.3f %.3f",n.x(),n.y(),n.z())),false);return 1;}));
   root.then(Commands.literal("tiempos").then(Commands.argument("colapso_segundos",IntegerArgumentType.integer(1,60)).then(Commands.argument("explosion_segundos",IntegerArgumentType.integer(5,180)).executes(c->{collapseTicks=IntegerArgumentType.getInteger(c,"colapso_segundos")*20;blastTicks=IntegerArgumentType.getInteger(c,"explosion_segundos")*20;c.getSource().sendSuccess(()->Component.literal("Tiempos para nuevas estrellas: colapso "+collapseTicks/20+" s, explosion "+blastTicks/20+" s. El audio original de colapso dura unos 10 s."),true);return 1;}))));
   root.then(Commands.literal("ayuda").executes(c->{c.getSource().sendSuccess(()->Component.literal("Mira al lugar deseado: /supernova estrella [radio en grados 1..30]; /supernova explotar; /supernova iniciar [grados]; /supernova detener; /supernova tiempos <colapso 1..60> <explosion 5..180>. Efecto visual por dimension, sin dano ni destruccion."),false);return 1;}));
   var node=d.register(root);d.register(Commands.literal("supernovaveil").requires(s->s.hasPermission(2)).redirect(node));
  });
 }
 private static int create(CommandSourceStack s,float angle,boolean immediate){
  var p=s.getPlayer();if(p==null){s.sendFailure(Component.literal("Ejecuta este comando como jugador para usar tu mirada."));return 0;}
  var l=s.getLevel();Vec3 dir=p.getLookAngle().normalize();long now=l.getGameTime();long id=java.util.concurrent.ThreadLocalRandom.current().nextLong(1,Long.MAX_VALUE);
  EVENTS.put(l.dimension(),new EventState(id,l.dimension().location().toString(),dir.x,dir.y,dir.z,angle,now,immediate?now+10:-1,collapseTicks,blastTicks));broadcast(l);
  s.sendSuccess(()->Component.literal("Supernova fijada en tu mirada (radio "+angle+" grados). "+(immediate?"Colapso iniciado.":"Usa /supernova explotar.")),true);return 1;
 }
 private static void broadcast(net.minecraft.server.level.ServerLevel l){for(var p:l.players())sync(p);}
 private static void sync(ServerPlayer p){if(ServerPlayNetworking.canSend(p,NovaPacket.TYPE))ServerPlayNetworking.send(p,new NovaPacket(EVENTS.get(p.serverLevel().dimension()),p.serverLevel().getGameTime()));}
}
