package net.mystrix.supernovaveil.client;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import org.slf4j.LoggerFactory;
/** Opt-in lighting comparison in an isolated copied development world. */
final class NovaAudit {
 private static final boolean ENABLED=Boolean.getBoolean("supernovaveil.audit");
 private static int ticks;private static String shot;
 static void tick(Minecraft mc){if(!ENABLED||mc.player==null||mc.getConnection()==null)return;ticks++;
  // Keep the comparison camera stable while the audit is running; never used in ordinary play.
  if(ticks>=120&&ticks<800){mc.player.setYRot(0);mc.player.setXRot(8);}
  switch(ticks){
   case 40->command(mc,"gamemode spectator");
   case 42->command(mc,"time set 18000");
   case 44->command(mc,"gamerule doDaylightCycle false");
   case 46->command(mc,"weather clear");
   case 50->command(mc,"fill -12 -60 -4 12 -60 24 minecraft:gray_concrete");
   case 52->command(mc,"fill -2 -59 5 2 -55 9 minecraft:white_concrete");
   case 54->command(mc,"fill -7 -59 7 -5 -53 9 minecraft:gray_concrete");
   case 56->command(mc,"fill 4 -54 9 10 -54 17 minecraft:stone");
   case 58->command(mc,"fill 4 -60 9 10 -60 17 minecraft:white_concrete");
   case 60->command(mc,"summon minecraft:cow -4 -59 2 {NoAI:1b,Silent:1b,Invulnerable:1b}");
   case 80->command(mc,"tp @s 0 -56 -8 0 -30");
   case 100->{mc.options.hideGui=true;command(mc,"supernovaveil estrella 9");}
   case 120->command(mc,"tp @s 0 -56 -8 0 8");
   case 145->NovaLighting.auditEnabled=false;
   case 155->shot="01-sin-luz.png";
   case 165->NovaLighting.auditEnabled=true;
   case 185->shot="02-reposo-luz.png";
   case 200->command(mc,"supernovaveil explotar");
   case 350->shot="03-colapso-luz.png";
   case 400->shot="04-compresion-luz.png";
   case 430->shot="05-explosion-luz.png";
   case 530->shot="06-expansion-luz.png";
   case 690->NovaLighting.auditEnabled=false;
   case 710->shot="07-expansion-sin-luz.png";
   case 730->NovaLighting.auditEnabled=true;
   case 750->shot="08-expansion-con-luz.png";
   case 800->command(mc,"supernovaveil detener");
   case 850->shot="09-detenida.png";
   case 875->{if(NovaLighting.activeCount()!=0)throw new IllegalStateException("Supernova light leaked after stop");LoggerFactory.getLogger("supernovaveil").info("SUPERNOVA_LIGHT_AUDIT_COMPLETE lightsAfterStop={} ticks={}",NovaLighting.activeCount(),ticks);}
  }
 }
 private static void command(Minecraft mc,String text){mc.getConnection().sendCommand(text);LoggerFactory.getLogger("supernovaveil").info("SUPERNOVA_AUDIT_COMMAND {}",text);}
 static void frame(){if(shot!=null){var mc=Minecraft.getInstance();LoggerFactory.getLogger("supernovaveil").info("SUPERNOVA_LIGHT_CAPTURE {} lights={} brightness={}",shot,NovaLighting.activeCount(),NovaLighting.brightness);Screenshot.grab(mc.gameDirectory,shot,mc.getMainRenderTarget(),c->LoggerFactory.getLogger("supernovaveil").info("SUPERNOVA_CAPTURE {}",c.getString()));shot=null;}}
}
