package net.mystrix.supernovaveil.client;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import java.util.*;
final class NovaAudio {
 // The sound event name "music" does not imply Minecraft's MUSIC slider.
 // All four tracks and echoes use MASTER so the event has one volume control.
 private static final SoundSource EVENT_CHANNEL=SoundSource.MASTER;
 private static final Map<String,Track> TRACKS=new HashMap<>();
 static void play(String name,boolean loop,float volume){playLayer(name,name,loop,volume,1.0f);}
 static void playLayer(String key,String resource,boolean loop,float volume,float pitch){stop(key);var s=NovaClient.state;if(s==null)return;Track track=new Track(resource,s.id(),loop,volume,pitch);TRACKS.put(key,track);Minecraft.getInstance().getSoundManager().play(track);}
 static void stop(String name){var t=TRACKS.remove(name);if(t!=null)Minecraft.getInstance().getSoundManager().stop(t);}
 static void stopAll(){for(var t:TRACKS.values())Minecraft.getInstance().getSoundManager().stop(t);TRACKS.clear();}
 private static final class Track extends AbstractTickableSoundInstance {
  private final long event;private final float gain;private int age;
  Track(String name,long id,boolean loop,float gain,float pitch){super(SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("supernovaveil",name)),EVENT_CHANNEL,RandomSource.create());this.event=id;this.gain=gain;this.looping=loop;this.delay=0;this.relative=true;this.attenuation=SoundInstance.Attenuation.NONE;this.volume=gain;this.pitch=pitch;}
  public void tick(){var s=NovaClient.state;if(s==null||s.id()!=event){stop();return;}age++;this.volume=gain*s.fade(NovaClient.now(0))*Math.min(1,age/8f);}
 }
}
