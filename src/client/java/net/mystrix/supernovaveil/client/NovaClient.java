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
 // Reused shader array buffers: no allocations per frame.
 private static java.util.List<EventState> stars=java.util.List.of();
 private static final Vector4f[] STAR_DIR=createBuffer();
 private static final Vector4f[] STAR_PHASE=createBuffer();
 private static final Vector4f[] STAR_PROJECTION=createBuffer();
 private static Vector4f[] createBuffer(){
  Vector4f[] result=new Vector4f[NovaPacket.MAX_STARS];
  for(int i=0;i<result.length;i++)result[i]=new Vector4f();
  return result;
 }
 // Server snapshots are scoped to the currently rendered ClientLevel instance.
 // Multiverse-based worlds may expose aliases that differ from server dimension IDs.
 private static ClientLevel eventWorld;
 private static long localTicks,anchorLocal,anchorServer;
 // Small server/client tick drift is corrected gradually; no 5-second animation jumps.
 private static double clockSlew,clockTarget;
 // A high-resolution animation clock avoids freezes if render frames outpace delayed ticks.
 private static double visualClock=Double.NaN;
 private static long visualClockNanos;
 private static final boolean TRACE_FRAMES=Boolean.getBoolean("supernovaveil.traceFrames");
 private static long traceStartNanos;
 private static int traceFrames;
 private static boolean collapsed,blasted,shaderReported,preSilent,echoOne,echoTwo;
 private static NovaShake shake;
 private static final ResourceLocation ID=ResourceLocation.fromNamespaceAndPath("supernovaveil","nova");
 private static final Matrix4f INV_PROJ=new Matrix4f(),INV_VIEW=new Matrix4f();
 private static final Vector4f SOURCE_CLIP=new Vector4f();
 private static final float FLASH_SCALE=setting("supernovaveil.flash",1.0f);
 private static final float SHAKE_SCALE=setting("supernovaveil.shake",1.0f);
 private static final float CAMERA_FX_STRENGTH=setting("supernovaveil.cameraFx",1.0f);
 // Blast-only detail; 5 octaves + 6 gas steps restores the previous full-quality mode.
 private static final int BLAST_OCTAVES=detail("supernovaveil.blastOctaves",4,3,5);
 private static final int GAS_STEPS=detail("supernovaveil.gasSteps",5,3,6);
 private static final float BLAST_SCALE=(float)(0.96875/(1.0-Math.pow(0.5,BLAST_OCTAVES)));
 private static int detail(String property,int fallback,int min,int max){
  try{return Math.clamp(Integer.parseInt(System.getProperty(property,Integer.toString(fallback))),min,max);}
  catch(NumberFormatException exception){return fallback;}
 }
 private static float setting(String property,float fallback){try{return Math.clamp(Float.parseFloat(System.getProperty(property,Float.toString(fallback))),0.0f,1.0f);}catch(NumberFormatException e){return fallback;}}
 public void onInitializeClient(){
  ClientPlayNetworking.registerGlobalReceiver(NovaPacket.TYPE,(p,c)->c.client().execute(()->apply(p)));
  ClientPlayConnectionEvents.DISCONNECT.register((h,c)->clear());
  ClientTickEvents.END_CLIENT_TICK.register(mc->{if(mc.level==null){if(state!=null)clear();return;}if(mc.isPaused())return;localTicks++;if(state!=null){clockSlew+=Math.clamp(clockTarget-clockSlew,-0.12,0.12);}if(state!=null&&eventWorld!=mc.level){clear();return;}tickSounds();NovaAudit.tick(mc);});
  WorldRenderEvents.START.register(ctx->NovaLighting.update(ctx.tickCounter().getGameTimeDeltaPartialTick(false)));
  // Execute Veil composition at the final Fabric world-render hook, after custom skies.
  WorldRenderEvents.END.register(NovaClient::render);
  HudRenderCallback.EVENT.register((graphics,delta)->NovaAudit.frame());
 }
 public static void apply(NovaPacket packet){
  var updated=packet.states();
  if(updated.isEmpty()){clear();return;}
  // Keep the currently brightest/oldest source during overlapping fade-ins.
  // Most recent detonation still drives the global cinematic audio/lighting.
  EventState focus=updated.get(updated.size()-1);
  for(EventState e:updated)
   if(e.collapse()>=0&&(focus.collapse()<0||e.collapse()>focus.collapse()))focus=e;
  ClientLevel currentWorld=Minecraft.getInstance().level;
  boolean newWorld=state==null||eventWorld!=currentWorld;
  boolean focusChanged=state==null||state.id()!=focus.id();
  if(newWorld)clear();
  else if(focusChanged){
   // Switching the audio source must NOT destroy and recreate Veil light.
   NovaAudio.stopAll();
   if(shake!=null){shake.remove();VeilRenderSystem.renderer().getScreenShakeManager().removeScreenShake(shake);shake=null;}
  }
  if(focusChanged){collapsed=false;blasted=false;preSilent=false;echoOne=false;echoTwo=false;}
  stars=updated;
  state=focus;
  eventWorld=currentWorld;
  if(newWorld){
   anchorServer=packet.clock();
   anchorLocal=localTicks;
   clockSlew=0.0;
   clockTarget=0.0;
   visualClock=Double.NaN;
   visualClockNanos=0L;
  }else{
   // Resync only the clock target, not the rendered time itself.
   double error=Math.clamp(packet.clock()-now(0),-12.0,12.0);
   clockTarget=clockSlew+error;
  }
  if(eventWorld!=null&&!focus.dimension().equals(eventWorld.dimension().location().toString()))
   LoggerFactory.getLogger("supernovaveil").debug("Server world id {} differs from local dimension {}; binding to active snapshot",focus.dimension(),eventWorld.dimension().location());
  if(focusChanged&&focus.collapse()<0)NovaAudio.play("idle_hum",true,0.26f);
 }
 public static double now(float partial){return anchorServer+(localTicks-anchorLocal)+clockSlew+(Minecraft.getInstance().isPaused()?0:partial);}
 // Advance procedural visuals by elapsed render time, not just uneven 20 Hz callbacks.
 // Follow authoritative server ticks with bounded correction; freeze normally on pause.
 public static double visualNow(float partial){
  double target=now(partial);
  long nanos=System.nanoTime();
  if(Double.isNaN(visualClock)||visualClockNanos==0L){visualClock=target;}
  else if(!Minecraft.getInstance().isPaused()){
   double elapsedTicks=Math.clamp((nanos-visualClockNanos)/50_000_000.0,0.0,3.0);
   double drift=target-visualClock;
   // Frame-rate-independent phase lock: speed up or slow down slightly to resync.
   // Never run the visual clock backwards during ordinary heartbeat corrections.
   if(Math.abs(drift)>20.0)visualClock=target;
   else visualClock+=elapsedTicks*Math.clamp(1.0+drift*0.10,0.75,1.25);
  }
  visualClockNanos=nanos;
  return visualClock;
 }
 public static float strength(){if(state==null)return 0;double t=Double.isNaN(visualClock)?now(0):visualClock,c=state.countdown(t),b=state.blastAge(t);if(c<0)return 0;if(b<0)return (float)((0.025+0.095*EventState.smooth(c/state.collapseTicks()))*SHAKE_SCALE);double shock=0.50*Math.exp(-b/34)+0.06*Math.exp(-b/220);
  shock+=0.13*Math.exp(-Math.pow((b-8)/7.0,2.0));
  shock+=0.065*Math.exp(-Math.pow((b-24)/10.0,2.0));
  return (float)(shock*state.fade(t)*SHAKE_SCALE);}
 private static void tickSounds(){
  if(state==null)return;double t=now(0),c=state.countdown(t),b=state.blastAge(t);
  if(state.expired((long)t))return; // await authoritative snapshot of remaining stars
  if(c>=0&&!collapsed){collapsed=true;NovaAudio.stop("idle_hum");if(b<0){NovaAudio.play("colapso",false,0.82f);ensureShake();}}
  // Brief silence immediately before ignition makes the impact more dramatic.
  if(c>=0&&b<0&&c>=state.collapseTicks()-6&&!preSilent){preSilent=true;NovaAudio.stop("colapso");}
  if(b>=0&&!blasted){blasted=true;NovaAudio.stop("colapso");if(b<20)NovaAudio.play("explosion",false,0.93f);NovaAudio.play("music",false,0.64f);ensureShake();LoggerFactory.getLogger("supernovaveil").info("SUPERNOVA_BLAST event={} age={} explosion+music+shake",state.id(),b);}
  if(b>=7&&b<21&&!echoOne){echoOne=true;NovaAudio.playLayer("echo_one","explosion",false,0.23f,0.78f);}
  if(b>=21&&b<35&&!echoTwo){echoTwo=true;NovaAudio.playLayer("echo_two","explosion",false,0.13f,0.61f);}
 }
 private static void ensureShake(){if(shake==null){shake=new NovaShake();VeilRenderSystem.renderer().getScreenShakeManager().addScreenShake(shake);}}
 public static boolean activeIn(ClientLevel world){return state!=null&&world!=null&&eventWorld==world;}
 public static void clear(){state=null;stars=java.util.List.of();eventWorld=null;clockSlew=0.0;clockTarget=0.0;visualClock=Double.NaN;visualClockNanos=0L;traceStartNanos=0L;traceFrames=0;shaderReported=false;NovaLighting.clear();NovaAudio.stopAll();if(shake!=null){shake.remove();VeilRenderSystem.renderer().getScreenShakeManager().removeScreenShake(shake);shake=null;}}
 private static void render(WorldRenderContext ctx){
  if(!activeIn(ctx.world()))return;
  var renderer=VeilRenderSystem.renderer();
  var shader=renderer.getShaderManager().getShader(ID);
  var pipeline=renderer.getPostProcessingManager().getPipeline(ID);
  if(shader==null||pipeline==null||!shader.isValid())return;
  if(!shaderReported){
   for(String u:new String[]{"InverseProjection","InverseView","CameraWorldPosition","Time",
     "Charge","BlastAge","EventFade","Shake","StarScreenX","StarScreenY",
     "FlashScale","CameraFxStrength","StarCount","NovaGasSteps","NovaBlastOctaves","NovaBlastFbmScale"})
    if(!shader.hasUniform(u)){LoggerFactory.getLogger("supernovaveil").error("Missing supernova uniform {}",u);return;}
   shaderReported=true;
   LoggerFactory.getLogger("supernovaveil").info("SUPERNOVA_SHADER_READY one_pass=true stars={} blastOctaves={} gasSteps={}",stars.size(),BLAST_OCTAVES,GAS_STEPS);
  }
  float partial=ctx.tickCounter().getGameTimeDeltaPartialTick(false);
  double t=visualNow(partial),c=state.countdown(t),b=state.blastAge(t);
  SOURCE_CLIP.set((float)state.x(),(float)state.y(),(float)state.z(),0.0f)
    .mul(ctx.positionMatrix()).mul(ctx.projectionMatrix());
  float sourceX=-2.0f,sourceY=-2.0f;
  if(SOURCE_CLIP.w>0.0001f){
   sourceX=0.5f+0.5f*SOURCE_CLIP.x/SOURCE_CLIP.w;
   sourceY=0.5f+0.5f*SOURCE_CLIP.y/SOURCE_CLIP.w;
  }
  shader.getUniform("StarScreenX").setFloat(sourceX);
  shader.getUniform("StarScreenY").setFloat(sourceY);
  shader.getUniform("FlashScale").setFloat(FLASH_SCALE);
  shader.getUniform("CameraFxStrength").setFloat(CAMERA_FX_STRENGTH);
  shader.getUniform("InverseProjection").setMatrix(INV_PROJ.set(ctx.projectionMatrix()).invert());
  shader.getUniform("InverseView").setMatrix(INV_VIEW.set(ctx.positionMatrix()).invert());
  var cameraPos=ctx.camera().getPosition();
  shader.getUniform("CameraWorldPosition").setVector((float)cameraPos.x,(float)cameraPos.y,(float)cameraPos.z);
  shader.getUniform("Time").setFloat((float)(state.age(t)/20.0));
  shader.getUniform("Charge").setFloat((float)(c<0?0:Math.clamp(c/state.collapseTicks(),0,1)));
  shader.getUniform("BlastAge").setFloat(b<0?-1:(float)(b/20.0));
  shader.getUniform("EventFade").setFloat(state.fade(t));
  shader.getUniform("Shake").setFloat(strength());
  shader.getUniform("NovaGasSteps").setInt(GAS_STEPS);
  shader.getUniform("NovaBlastOctaves").setInt(BLAST_OCTAVES);
  shader.getUniform("NovaBlastFbmScale").setFloat(BLAST_SCALE);

  // One Veil pipeline for every star, and one costly plasma evaluation per pixel.
  int count=Math.min(stars.size(),NovaPacket.MAX_STARS);
  for(int index=0;index<count;index++){
   EventState e=stars.get(index);
   double ec=e.countdown(t),eb=e.blastAge(t);
   float ang=(float)Math.toRadians(e.angle());
   STAR_DIR[index].set((float)e.x(),(float)e.y(),(float)e.z(),ang);
   STAR_PHASE[index].set((float)(e.age(t)/20.0),
     (float)(ec<0?0:Math.clamp(ec/e.collapseTicks(),0,1)),
     eb<0?-1.0f:(float)(eb/20.0),e.fade(t));
   SOURCE_CLIP.set((float)e.x(),(float)e.y(),(float)e.z(),0.0f)
     .mul(ctx.positionMatrix()).mul(ctx.projectionMatrix());
   float px=-2.0f,py=-2.0f;
   if(SOURCE_CLIP.w>0.0001f){
    px=0.5f+0.5f*SOURCE_CLIP.x/SOURCE_CLIP.w;
    py=0.5f+0.5f*SOURCE_CLIP.y/SOURCE_CLIP.w;
   }
   // Keep the previous long soft shafts, but reject distant pixels early.
   float reach=(float)(eb>=0?1.50:Math.min(1.50,Math.max(1.10,ang*4.4)));
   STAR_PROJECTION[index].set(px,py,(float)Math.cos(reach),0.0f);
  }
  // OpenGL reports active uniform arrays by their [0] element.
  var dirs=shader.getUniform("StarDirRadius[0]");
  var phases=shader.getUniform("StarPhase[0]");
  var projections=shader.getUniform("StarProjection[0]");
  if(dirs==null)dirs=shader.getUniform("StarDirRadius");
  if(phases==null)phases=shader.getUniform("StarPhase");
  if(projections==null)projections=shader.getUniform("StarProjection");
  if(dirs==null||phases==null||projections==null){
   shaderReported=false;
   return;
  }
  dirs.setVectors(STAR_DIR);
  phases.setVectors(STAR_PHASE);
  projections.setVectors(STAR_PROJECTION);
  shader.getUniform("StarCount").setInt(count);
  renderer.getPostProcessingManager().runPipeline(pipeline);
  if(TRACE_FRAMES){
   long nanos=System.nanoTime();
   if(traceStartNanos==0L)traceStartNanos=nanos;
   traceFrames++;
   if(nanos-traceStartNanos>=3_000_000_000L){
    LoggerFactory.getLogger("supernovaveil").info("SUPERNOVA_FRAME_TRACE id={} frames={} visualTick={} gameTick={} blastTick={} paused={}",
     state.id(),traceFrames,t,now(0),b,Minecraft.getInstance().isPaused());
    traceStartNanos=nanos;traceFrames=0;
   }
  }
 }
 private static final class NovaShake extends ScreenShakeType {
  NovaShake(){super(RandomSource.create(),Integer.MAX_VALUE);}
  protected float getStrength(){return strength();}
 }
}
