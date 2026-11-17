package net.mystrix.supernovaveil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import java.util.ArrayList;
import java.util.List;

/** One dimension snapshot: avoids a separate network packet for every star. */
public record NovaPacket(List<EventState> states,long clock) implements CustomPacketPayload {
 public static final int MAX_STARS=16;
 public static final Type<NovaPacket> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("supernovaveil","state_v2"));
 public NovaPacket { states=List.copyOf(states);if(states.size()>MAX_STARS)throw new IllegalArgumentException("Too many stars"); }
 public static final StreamCodec<RegistryFriendlyByteBuf,NovaPacket> CODEC=StreamCodec.ofMember((packet,buffer)->{
  buffer.writeLong(packet.clock());
  buffer.writeVarInt(packet.states().size());
  for(EventState e:packet.states()){
   buffer.writeLong(e.id());buffer.writeUtf(e.dimension(),128);
   buffer.writeDouble(e.x());buffer.writeDouble(e.y());buffer.writeDouble(e.z());
   buffer.writeFloat(e.angle());buffer.writeLong(e.born());buffer.writeLong(e.collapse());
   buffer.writeVarInt(e.collapseTicks());buffer.writeVarInt(e.blastTicks());
  }
 },buffer->{
  long clock=buffer.readLong();
  int amount=buffer.readVarInt();
  if(amount<0||amount>MAX_STARS)throw new IllegalArgumentException("Invalid star count "+amount);
  List<EventState> stars=new ArrayList<>(amount);
  for(int i=0;i<amount;i++)stars.add(new EventState(
   buffer.readLong(),buffer.readUtf(128),buffer.readDouble(),buffer.readDouble(),buffer.readDouble(),
   buffer.readFloat(),buffer.readLong(),buffer.readLong(),buffer.readVarInt(),buffer.readVarInt()));
  return new NovaPacket(stars,clock);
 });
 public Type<? extends CustomPacketPayload> type(){return TYPE;}
}
