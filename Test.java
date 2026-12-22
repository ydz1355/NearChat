package chat.near.lan;
import java.net.*;
import java.util.concurrent.*;
public class Test implements Lan.Events {
    BlockingQueue<String> events=new LinkedBlockingQueue<>();
    public void count(int n){events.add("count"+n);}
    public void status(long id,String label){events.add(label);}
    public void message(String name,String text){events.add(name+text);}
    byte[] image=new byte[899999];
    public void image(String name,String mime,byte[] bytes){events.add(name+mime+java.util.Arrays.equals(image,bytes));}
    public void fileOffer(String name,long peer,long id,long size,String fileName){events.add("offer:"+fileName+":"+size+":"+peer+":"+id);}
    public void fileTransfer(long id,String label,boolean done){events.add("file:"+id+":"+label+":"+done);}
    void expect(String s)throws Exception{String got;long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);do{long left=end-System.nanoTime();got=left>0?events.poll(left,TimeUnit.NANOSECONDS):null;if(got==null)throw new AssertionError("timed out waiting for "+s);if(s.equals(got)){System.out.println(got);return;}if((s.equals("count1")&&got.equals("count2"))||(s.equals("甲收到")&&(got.startsWith("count")||got.equals("已送达")||got.equals("未确认送达"))))continue;throw new AssertionError(s+" vs "+got);}while(true);}
    void test()throws Exception{
        InetAddress a=InetAddress.getByName("127.0.0.1"),b=InetAddress.getByName("127.0.0.2");
        Lan live=new Lan(a,b,new Lan.Bind(){public void bind(DatagramSocket s){}public void bind(Socket s)throws java.io.IOException{s.bind(new InetSocketAddress(a,0));}},"甲",this),peer=new Lan(b,a,new Lan.Bind(){public void bind(DatagramSocket s){}public void bind(Socket s)throws java.io.IOException{s.bind(new InetSocketAddress(b,0));}},"乙",this);
        try(DatagramSocket other=new DatagramSocket(null)){
            other.setReuseAddress(true);other.bind(new InetSocketAddress(b,Lan.PORT));
            peer.socket=other;other.setSoTimeout(4000);live.start();
            DatagramPacket pkt=new DatagramPacket(new byte[1400],1400);other.receive(pkt);peer.accept(pkt,0);expect("count0");expect("count1");expect("count1");
            peer.emit(2,52,"你好🙂",a);peer.emit(2,52,"你好🙂",a);expect("乙你好🙂");
            live.send(85,"收到");int copies=0;
            while(copies<2){pkt.setLength(1400);other.receive(pkt);if(pkt.getData()[4]==2 && ++copies==1)continue;peer.accept(pkt,0);}
            expect("甲收到");expect("已送达");
            new java.util.Random().nextBytes(image);peer.transfer(live.self,a,99,image,"乙");peer.transfer(live.self,a,99,image,"乙");expect("乙image/jpegtrue");
            try(ServerSocket listener=new ServerSocket(Lan.IMAGE_PORT,2,b)){
                listener.setSoTimeout(5000);peer.peers.get(live.self).time=System.nanoTime()/1000000;
                live.sendImage(100,image);Socket imageConnection=listener.accept();peer.receiveConnection(imageConnection);expect("甲image/jpegtrue");expect("已送达");
            }
            live.send(86,"离线");expect("未确认送达");
        }finally{peer.shutdown();live.shutdown();live.join(2000);if(live.isAlive())throw new AssertionError();}
    }
    DatagramPacket receive(DatagramSocket socket)throws Exception{DatagramPacket p=new DatagramPacket(new byte[1400],1400);socket.receive(p);return p;}
    public static void main(String[] args)throws Exception{new Test().test();}
}
