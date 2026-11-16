package net.mystrix.supernovaveil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
public record NovaPacket(EventState state,long clock) implements CustomPacketPayload {
 public static final Type<NovaPacket> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("supernovaveil","state_v1"));
 public static final StreamCodec<RegistryFriendlyByteBuf,NovaPacket> CODEC=StreamCodec.ofMember((p,b)->{b.writeLong(p.clock);b.writeBoolean(p.state!=null);if(p.state!=null){var s=p.state;b.writeLong(s.id());b.writeUtf(s.dimension(),128);b.writeDouble(s.x());b.writeDouble(s.y());b.writeDouble(s.z());b.writeFloat(s.angle());b.writeLong(s.born());b.writeLong(s.collapse());b.writeVarInt(s.collapseTicks());b.writeVarInt(s.blastTicks());}},b->{long clock=b.readLong();return new NovaPacket(b.readBoolean()?new EventState(b.readLong(),b.readUtf(128),b.readDouble(),b.readDouble(),b.readDouble(),b.readFloat(),b.readLong(),b.readLong(),b.readVarInt(),b.readVarInt()):null,clock);});
 public Type<? extends CustomPacketPayload> type(){return TYPE;}
}
