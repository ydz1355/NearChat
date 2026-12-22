package chat.near.lan;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;

final class ThemePalette {
    static final String[] IDS={"teal","blue","violet","rose","amber"};
    static final String[] NAMES={"海盐青","晴空蓝","薰衣草紫","莓果粉","暖阳橙"};
    static final int[] COLORS={0xff2b6b5c,0xff315d9e,0xff684b95,0xffa33d68,0xff895400};
    static int primary=COLORS[0];
    static int onPrimary=Color.WHITE;
    private ThemePalette(){}
    static void load(Context c){SharedPreferences p=c.getSharedPreferences("appearance",Context.MODE_PRIVATE);String hex=p.getString("accent","");primary=parse(hex,COLORS[0]);onPrimary=contrast(primary);}
    static int parse(String hex,int fallback){try{String s=hex.trim().replace("#","");if(s.length()==6)s="ff"+s;if(s.length()!=8)return fallback;long value=Long.parseLong(s,16);if(((value>>24)&255)<128)return fallback;return (int)value;}catch(Exception e){return fallback;}}
    static int contrast(int c){double l=(.2126*linear(Color.red(c))+.7152*linear(Color.green(c))+.0722*linear(Color.blue(c)));return l>.179?0xff17201c:Color.WHITE;}
    static double linear(int value){double x=value/255.0;return x<=.04045?x/12.92:Math.pow((x+.055)/1.055,2.4);}
    static void save(Context c,int color){primary=color;onPrimary=contrast(color);c.getSharedPreferences("appearance",Context.MODE_PRIVATE).edit().putString("accent",String.format(java.util.Locale.ROOT,"#%06X",color&0xffffff)).apply();}
    static String hex(){return String.format(java.util.Locale.ROOT,"#%06X",primary&0xffffff);}
    static void preset(Context c,int index){save(c,COLORS[index]);c.getSharedPreferences("appearance",Context.MODE_PRIVATE).edit().putString("preset",IDS[index]).apply();}
    static String activePreset(Context c){return c.getSharedPreferences("appearance",Context.MODE_PRIVATE).getString("preset","");}
    static int darkPrimary(){return blend(primary,Color.WHITE,0.28);}
    static int darkOnPrimary(){return contrast(darkPrimary());}
    static int surfaceTint(int base,int accent){return blend(base,accent,.055);}
    private static int blend(int a,int b,double amount){return Color.rgb((int)(Color.red(a)*(1-amount)+Color.red(b)*amount),(int)(Color.green(a)*(1-amount)+Color.green(b)*amount),(int)(Color.blue(a)*(1-amount)+Color.blue(b)*amount));}
}
