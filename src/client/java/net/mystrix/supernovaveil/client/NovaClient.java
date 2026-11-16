package net.mystrix.supernovaveil.client;
import foundry.veil.api.client.render.VeilRenderSystem;
import foundry.veil.api.screenshake.type.ScreenShakeType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.mystrix.supernovaveil.*;
import org.joml.Matrix4f;
import org.slf4j.LoggerFactory;
public final class NovaClient implements ClientModInitializer {
 public static EventState state;
 private static long localTicks,anchorLocal,anchorServer;
 private static boolean collapsed,blasted,shaderReported;
 private static NovaShake shake;
 private static final ResourceLocation ID=ResourceLocation.fromNamespaceAndPath("supernovaveil","nova");
 private static final Matrix4f INV_PROJ=new Matrix4f(),INV_VIEW=new Matrix4f();
 public void onInitializeClient(){
  ClientPlayNetworking.registerGlobalReceiver(NovaPacket.TYPE,(p,c)->c.client().execute(()->apply(p)));
  ClientPlayConnectionEvents.DISCONNECT.register((h,c)->clear());
  ClientTickEvents.END_CLIENT_TICK.register(mc->{if(mc.level==null){if(state!=null)clear();return;}if(mc.isPaused())return;localTicks++;if(state!=null&&!state.dimension().equals(mc.level.dimension().location().toString())){clear();return;}tickSounds();NovaAudit.tick(mc);});
  WorldRenderEvents.START.register(ctx->NovaLighting.update(ctx.tickCounter().getGameTimeDeltaPartialTick(false)));
  WorldRenderEvents.LAST.register(NovaClient::render);
  HudRenderCallback.EVENT.register((graphics,delta)->NovaAudit.frame());
 }
 public static void apply(NovaPacket packet){
  var next=packet.state();if(next==null){clear();return;}boolean fresh=state==null||state.id()!=next.id();
  if(fresh){clear();collapsed=false;blasted=false;}state=next;anchorServer=packet.clock();anchorLocal=localTicks;
  if(fresh&&next.collapse()<0)NovaAudio.play("idle_hum",true,0.26f);
 }
 public static double now(float partial){return anchorServer+(localTicks-anchorLocal)+(Minecraft.getInstance().isPaused()?0:partial);}
 public static float strength(){if(state==null)return 0;double t=now(0),c=state.countdown(t),b=state.blastAge(t);if(c<0)return 0;if(b<0)return (float)(0.025+0.095*EventState.smooth(c/state.collapseTicks()));return (float)((0.50*Math.exp(-b/34)+0.06*Math.exp(-b/220))*state.fade(t));}
 private static void tickSounds(){
  if(state==null)return;double t=now(0),c=state.countdown(t),b=state.blastAge(t);
  if(state.expired((long)t)){clear();return;}
  if(c>=0&&!collapsed){collapsed=true;NovaAudio.stop("idle_hum");if(b<0){NovaAudio.play("colapso",false,0.82f);ensureShake();}}
  if(b>=0&&!blasted){blasted=true;NovaAudio.stop("colapso");if(b<20)NovaAudio.play("explosion",false,0.93f);NovaAudio.play("music",false,0.64f);ensureShake();LoggerFactory.getLogger("supernovaveil").info("SUPERNOVA_BLAST event={} age={} explosion+music+shake",state.id(),b);}
 }
 private static void ensureShake(){if(shake==null){shake=new NovaShake();VeilRenderSystem.renderer().getScreenShakeManager().addScreenShake(shake);}}
 public static void clear(){state=null;NovaLighting.clear();NovaAudio.stopAll();if(shake!=null){shake.remove();VeilRenderSystem.renderer().getScreenShakeManager().removeScreenShake(shake);shake=null;}}
 private static void render(WorldRenderContext ctx){
  if(state==null||!state.dimension().equals(ctx.world().dimension().location().toString()))return;
  var renderer=VeilRenderSystem.renderer();var shader=renderer.getShaderManager().getShader(ID);var pipeline=renderer.getPostProcessingManager().getPipeline(ID);
  if(shader==null||pipeline==null||!shader.isValid())return;
  if(!shaderReported){for(String u:new String[]{"InverseProjection","InverseView","StarDirection","Time","Charge","BlastAge","EventFade","AngularRadius","Shake"})if(!shader.hasUniform(u)){LoggerFactory.getLogger("supernovaveil").error("Missing supernova uniform {}",u);return;}shaderReported=true;LoggerFactory.getLogger("supernovaveil").info("SUPERNOVA_SHADER_READY valid=true");}
  float partial=ctx.tickCounter().getGameTimeDeltaPartialTick(false);double t=now(partial),c=state.countdown(t),b=state.blastAge(t);
  shader.getUniform("InverseProjection").setMatrix(INV_PROJ.set(ctx.projectionMatrix()).invert());
  shader.getUniform("InverseView").setMatrix(INV_VIEW.set(ctx.positionMatrix()).invert());
  shader.getUniform("StarDirection").setVector((float)state.x(),(float)state.y(),(float)state.z());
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
