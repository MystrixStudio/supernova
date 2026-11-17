package net.mystrix.supernovaveil.client;
import foundry.veil.api.client.render.VeilRenderSystem;
import foundry.veil.api.screenshake.type.ScreenShakeType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.mystrix.supernovaveil.*;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.slf4j.LoggerFactory;
public final class NovaClient implements ClientModInitializer {
 public static EventState state;
 // Server snapshots are scoped to the currently rendered ClientLevel instance.
 // Multiverse-based worlds may expose aliases that differ from server dimension IDs.
 private static ClientLevel eventWorld;
 private static long localTicks,anchorLocal,anchorServer;
 private static boolean collapsed,blasted,shaderReported,preSilent,echoOne,echoTwo;
 private static NovaShake shake;
 private static final ResourceLocation ID=ResourceLocation.fromNamespaceAndPath("supernovaveil","nova");
 private static final Matrix4f INV_PROJ=new Matrix4f(),INV_VIEW=new Matrix4f();
 private static final Vector4f SOURCE_CLIP=new Vector4f();
 private static final float FLASH_SCALE=setting("supernovaveil.flash",1.0f);
 private static final float SHAKE_SCALE=setting("supernovaveil.shake",1.0f);
 private static final float WORLD_FX_STRENGTH=setting("supernovaveil.worldShader",1.0f);
 private static float setting(String property,float fallback){try{return Math.clamp(Float.parseFloat(System.getProperty(property,Float.toString(fallback))),0.0f,1.0f);}catch(NumberFormatException e){return fallback;}}
 public void onInitializeClient(){
  ClientPlayNetworking.registerGlobalReceiver(NovaPacket.TYPE,(p,c)->c.client().execute(()->apply(p)));
  ClientPlayConnectionEvents.DISCONNECT.register((h,c)->clear());
  ClientTickEvents.END_CLIENT_TICK.register(mc->{if(mc.level==null){if(state!=null)clear();return;}if(mc.isPaused())return;localTicks++;if(state!=null&&eventWorld!=mc.level){clear();return;}tickSounds();NovaWorldEffects.tick(mc);NovaAudit.tick(mc);});
  WorldRenderEvents.START.register(ctx->NovaLighting.update(ctx.tickCounter().getGameTimeDeltaPartialTick(false)));
  // Execute Veil composition at the final Fabric world-render hook, after custom skies.
  WorldRenderEvents.END.register(NovaClient::render);
  HudRenderCallback.EVENT.register((graphics,delta)->NovaAudit.frame());
 }
 public static void apply(NovaPacket packet){
  var next=packet.state();if(next==null){clear();return;}boolean fresh=state==null||state.id()!=next.id();
  if(fresh){clear();collapsed=false;blasted=false;preSilent=false;echoOne=false;echoTwo=false;}state=next;eventWorld=Minecraft.getInstance().level;anchorServer=packet.clock();anchorLocal=localTicks;
  if(eventWorld!=null&&!next.dimension().equals(eventWorld.dimension().location().toString()))LoggerFactory.getLogger("supernovaveil").debug("Server world id {} differs from local dimension {}; binding to active world snapshot",next.dimension(),eventWorld.dimension().location());
  if(fresh&&next.collapse()<0)NovaAudio.play("idle_hum",true,0.26f);
 }
 public static double now(float partial){return anchorServer+(localTicks-anchorLocal)+(Minecraft.getInstance().isPaused()?0:partial);}
 public static float strength(){if(state==null)return 0;double t=now(0),c=state.countdown(t),b=state.blastAge(t);if(c<0)return 0;if(b<0)return (float)((0.025+0.095*EventState.smooth(c/state.collapseTicks()))*SHAKE_SCALE);double shock=0.50*Math.exp(-b/34)+0.06*Math.exp(-b/220);
  shock+=0.13*Math.exp(-Math.pow((b-8)/7.0,2.0));
  shock+=0.065*Math.exp(-Math.pow((b-24)/10.0,2.0));
  return (float)(shock*state.fade(t)*SHAKE_SCALE);}
 private static void tickSounds(){
  if(state==null)return;double t=now(0),c=state.countdown(t),b=state.blastAge(t);
  if(state.expired((long)t)){clear();return;}
  if(c>=0&&!collapsed){collapsed=true;NovaAudio.stop("idle_hum");if(b<0){NovaAudio.play("colapso",false,0.82f);ensureShake();}}
  // Brief silence immediately before ignition makes the impact more dramatic.
  if(c>=0&&b<0&&c>=state.collapseTicks()-6&&!preSilent){preSilent=true;NovaAudio.stop("colapso");}
  if(b>=0&&!blasted){blasted=true;NovaAudio.stop("colapso");if(b<20)NovaAudio.play("explosion",false,0.93f);NovaAudio.play("music",false,0.64f);ensureShake();LoggerFactory.getLogger("supernovaveil").info("SUPERNOVA_BLAST event={} age={} explosion+music+shake",state.id(),b);}
  if(b>=7&&b<21&&!echoOne){echoOne=true;NovaAudio.playLayer("echo_one","explosion",false,0.23f,0.78f);}
  if(b>=21&&b<35&&!echoTwo){echoTwo=true;NovaAudio.playLayer("echo_two","explosion",false,0.13f,0.61f);}
 }
 private static void ensureShake(){if(shake==null){shake=new NovaShake();VeilRenderSystem.renderer().getScreenShakeManager().addScreenShake(shake);}}
 public static boolean activeIn(ClientLevel world){return state!=null&&world!=null&&eventWorld==world;}
 public static void clear(){state=null;eventWorld=null;shaderReported=false;NovaWorldEffects.reset();NovaLighting.clear();NovaAudio.stopAll();if(shake!=null){shake.remove();VeilRenderSystem.renderer().getScreenShakeManager().removeScreenShake(shake);shake=null;}}
 private static void render(WorldRenderContext ctx){
  if(!activeIn(ctx.world()))return;
  var renderer=VeilRenderSystem.renderer();var shader=renderer.getShaderManager().getShader(ID);var pipeline=renderer.getPostProcessingManager().getPipeline(ID);
  if(shader==null||pipeline==null||!shader.isValid())return;
  if(!shaderReported){for(String u:new String[]{"InverseProjection","InverseView","StarDirection","CameraWorldPosition","Time","Charge","BlastAge","EventFade","AngularRadius","Shake","StarScreenX","StarScreenY","FlashScale","WorldFxStrength"})if(!shader.hasUniform(u)){LoggerFactory.getLogger("supernovaveil").error("Missing supernova uniform {}",u);return;}shaderReported=true;LoggerFactory.getLogger("supernovaveil").info("SUPERNOVA_SHADER_READY valid=true");}
  float partial=ctx.tickCounter().getGameTimeDeltaPartialTick(false);double t=now(partial),c=state.countdown(t),b=state.blastAge(t);
  SOURCE_CLIP.set((float)state.x(),(float)state.y(),(float)state.z(),0.0f).mul(ctx.positionMatrix()).mul(ctx.projectionMatrix());
  float sourceX=-2.0f,sourceY=-2.0f;
  if(SOURCE_CLIP.w>0.0001f){sourceX=0.5f+0.5f*SOURCE_CLIP.x/SOURCE_CLIP.w;sourceY=0.5f+0.5f*SOURCE_CLIP.y/SOURCE_CLIP.w;}
  shader.getUniform("StarScreenX").setFloat(sourceX);
  shader.getUniform("StarScreenY").setFloat(sourceY);
  shader.getUniform("FlashScale").setFloat(FLASH_SCALE);
  shader.getUniform("WorldFxStrength").setFloat(WORLD_FX_STRENGTH);
  shader.getUniform("InverseProjection").setMatrix(INV_PROJ.set(ctx.projectionMatrix()).invert());
  shader.getUniform("InverseView").setMatrix(INV_VIEW.set(ctx.positionMatrix()).invert());
  shader.getUniform("StarDirection").setVector((float)state.x(),(float)state.y(),(float)state.z());
  var cameraPos=ctx.camera().getPosition();
  shader.getUniform("CameraWorldPosition").setVector((float)cameraPos.x,(float)cameraPos.y,(float)cameraPos.z);
  shader.getUniform("Time").setFloat((float)(state.age(t)/20.0));
  shader.getUniform("Charge").setFloat((float)(c<0?0:Math.clamp(c/state.collapseTicks(),0,1)));
  shader.getUniform("BlastAge").setFloat(b<0?-1:(float)(b/20.0));
  shader.getUniform("EventFade").setFloat(state.fade(t));
  shader.getUniform("AngularRadius").setFloat((float)Math.toRadians(state.angle()));
  shader.getUniform("Shake").setFloat(strength());
  renderer.getPostProcessingManager().runPipeline(pipeline);
 }
 private static final class NovaShake extends ScreenShakeType {
  NovaShake(){super(RandomSource.create(),Integer.MAX_VALUE);}
  protected float getStrength(){return strength();}
 }
}
