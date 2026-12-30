package local.pitv;
public class ReconnectTest {
 public static void main(String[] args){
 LiveReconnect w=new LiveReconnect();
 for(int i=0;i<50;i++)assert !w.stalled(i*1000,100*(i/10),30*i,20*i,false);
 assert !w.stalled(50000,400,1470,980,false);
 assert !w.stalled(51000,400,1470,980,false);
 assert w.stalled(52000,400,1470,980,false);
 w.reset();
 assert !w.stalled(70000,0,0,0,true);
 assert !w.stalled(74000,0,0,0,true);
 assert !w.stalled(75000,300,20,10,true);
 assert !w.stalled(77000,300,20,10,true);
 assert w.stalled(78000,300,20,10,true);
 int[] expected={-1,500,2000,5000,10000,15000,-1};
 for(int i=0;i<expected.length;i++)assert LiveReconnect.delay(i)==expected[i];
 System.out.println("PASS healthy playback during bursty arrivals, frozen A/V, input stall, reset and retry cap");
 }
}
