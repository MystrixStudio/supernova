package net.mystrix.supernovaveil;
/** Authoritative angular sky event. All ages subtract longs before converting to double. */
public record EventState(long id,String dimension,double x,double y,double z,float angle,long born,long collapse,int collapseTicks,int blastTicks) {
 public EventState { double n=x*x+y*y+z*z; if(id<=0||dimension.length()>128||!Double.isFinite(n)||Math.abs(n-1)>0.01||!Float.isFinite(angle)||angle<1||angle>30||collapseTicks<20||collapseTicks>1200||blastTicks<100||blastTicks>3600)throw new IllegalArgumentException("Invalid supernova state"); }
 public double age(double now){return Math.max(0,now-born);}
 public double countdown(double now){return collapse<0?-1:now-collapse;}
 public double blastAge(double now){return collapse<0?-1:now-collapse-collapseTicks;}
 public boolean expired(long now){return collapse>=0&&now-collapse>=collapseTicks+blastTicks;}
 public EventState detonate(long tick){return new EventState(id,dimension,x,y,z,angle,born,tick,collapseTicks,blastTicks);}
 public static double smooth(double v){v=Math.clamp(v,0,1);return v*v*(3-2*v);}
 public float fade(double now){double b=blastAge(now);return (float)(b<0?Math.min(1,age(now)/30):1-smooth((b-blastTicks*0.78)/(blastTicks*0.22)));}
}
