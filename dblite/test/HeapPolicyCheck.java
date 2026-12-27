import dev.olzhas.dblite.HeapPolicy;
public class HeapPolicyCheck {
  static void eq(boolean a, boolean e, String n){ if(a!=e) throw new AssertionError(n); System.out.println("ok "+n); }
  public static void main(String[] x){
    long MB=1<<20, max=4096*MB;
    eq(HeapPolicy.threshold(max)==2816*MB,true,"threshold 4GB = 2816MB");
    eq(HeapPolicy.shouldCollect(max,max,max-3000*MB,5000,60000,-1),true,"idle + above threshold");
    eq(HeapPolicy.shouldCollect(max,max,max-3000*MB,100,60000,-1),false,"user active");
    eq(HeapPolicy.shouldCollect(max,max,max-3000*MB,5000,1000,-1),false,"recent GC");
    eq(HeapPolicy.shouldCollect(max,max,max-1000*MB,5000,60000,-1),false,"below threshold");
    eq(HeapPolicy.shouldCollect(max,max,max-3000*MB,5000,600000,2900*MB),false,"GC did not help: live data, back off");
    eq(HeapPolicy.shouldCollect(max,max,max-3300*MB,5000,600000,2900*MB),true,"256MB new data since last GC");
  }}
