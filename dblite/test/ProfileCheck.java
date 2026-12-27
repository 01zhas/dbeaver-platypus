import dev.olzhas.dblite.Profile;
import java.util.*;
public class ProfileCheck {
  static void eq(Object a, Object e, String n){ if(!Objects.equals(a,e)) throw new AssertionError(n+": "+a); System.out.println("ok "+n); }
  public static void main(String[] x){
    Map<String,String> p=new HashMap<>();
    eq(Profile.plan(p::get).size(),2,"fresh defaults: auto-fetch and big-script limit are proposed");
    p.put(Profile.MAX_ROWS,"100000"); p.put(Profile.ROW_COUNT,"true"); p.put(Profile.AUTO_FETCH,"true");
    var plan=Profile.plan(p::get); eq(plan.size(),4,"costly values: four changes");
    Map<String,String> before=Profile.apply(plan,p::get,p::put);
    eq(before.get(Profile.MAX_ROWS),"100000","snapshot keeps old rows");
    eq(p.get(Profile.MAX_ROWS),"2000","rows capped"); eq(p.get(Profile.AUTO_FETCH),"false","auto fetch off");
    eq(Profile.plan(p::get).size(),0,"nothing left to change");
    p.put(Profile.MAX_ROWS,"500"); p.put(Profile.AUTO_FETCH,"false"); p.put(Profile.BIG_FILE,"100000");
    eq(Profile.plan(p::get).size(),0,"values already cheaper are left alone");
  }}
