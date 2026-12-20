package local.wecall;
import java.util.*;
class Times {
 static String fmt(int t){return String.format(Locale.ROOT,"%02d:%02d",t/60,t%60);}
 static boolean in(int now,int a,int b){return a<b?now>=a&&now<b:a>b&&(now>=a||now<b);}
 static boolean active(Set<String> slots,int now){
  for(String s:slots){String[] v=s.split("-");if(in(now,Integer.parseInt(v[0]),Integer.parseInt(v[1])))return true;}return false;
 }
}
