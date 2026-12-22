package chat.near.lan;

import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

public final class FileTest implements Lan.Events {
    final BlockingQueue<String> results=new LinkedBlockingQueue<>();
    volatile String savedName;volatile long savedSize;volatile long completedId;
    public void count(int n){}
    public void message(String name,String text){}
    public void image(String name,String mime,byte[] data){}
    public void status(long id,String label){}
    public void fileOffer(String name,long peerId,long id,long size,String fileName){results.add("offer:"+name+":"+peerId+":"+id+":"+size+":"+fileName);}
    public void fileTransfer(long id,String label,boolean done){if(done){completedId=id;results.add("done:"+id+":"+label);}}
    String await(String prefix)throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(12);while(System.nanoTime()<end){String s=results.poll(300,TimeUnit.MILLISECONDS);if(s!=null&&s.startsWith(prefix)){System.out.println(s);return s;}}throw new AssertionError("timeout: "+prefix);}
    void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    void run()throws Exception{
        InetAddress a=InetAddress.getByName("127.0.0.1"),b=InetAddress.getByName("127.0.0.2");
        Lan live=new Lan(a,b,new Lan.Bind(){public void bind(DatagramSocket s){}public void bind(Socket s)throws IOException{s.bind(new InetSocketAddress(a,0));}},"sender",this);
        Lan peer=new Lan(b,a,new Lan.Bind(){public void bind(DatagramSocket s){}public void bind(Socket s)throws IOException{s.bind(new InetSocketAddress(b,0));}},"receiver",this);
        long now=System.nanoTime()/1_000_000;Lan.Peer receiving=new Lan.Peer();receiving.ip=b;receiving.time=now;live.peers.put(peer.self,receiving);
        Lan.Peer sending=new Lan.Peer();sending.ip=a;sending.time=now;peer.peers.put(live.self,sending);
        Random random=new Random(42);byte[] source=new byte[3*1024*1024+321];random.nextBytes(source);long id=90210;
        try{
            live.start();long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);while(live.server==null&&System.nanoTime()<deadline)Thread.sleep(20);check(live.server!=null,"listener failed");
            live.sendFile(id,"中文 大文件.bin",source.length,()->new ByteArrayInputStream(source));
            check(live.sharedFiles.containsKey(id),"file descriptor absent");
            Lan.FileEntry parsed=Lan.parseOffer(live.self,"\u0001NEARFILE1|"+source.length+"|"+java.util.Base64.getUrlEncoder().withoutPadding().encodeToString("中文 大文件.bin".getBytes("UTF-8")),id);
            check(parsed!=null&&parsed.size==source.length&&parsed.name.equals("中文 大文件.bin"),"offer encode/decode failed");
            ByteArrayOutputStream output=new ByteArrayOutputStream();peer.requestFile(live.self,id,source.length,parsed.name,()->output);
            Set<String> completions=new HashSet<>();long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(12);
            while(completions.size()<2&&System.nanoTime()<end){String result=results.poll(300,TimeUnit.MILLISECONDS);if(result!=null&&result.startsWith("done:"+id+":")){completions.add(result);System.out.println(result);}}
            check(completions.size()==2,"both peers did not report completion");
            byte[] destination=output.toByteArray();check(Arrays.equals(source,destination),"stream bytes differ");
            check(Arrays.equals(MessageDigest.getInstance("SHA-256").digest(source),MessageDigest.getInstance("SHA-256").digest(destination)),"SHA-256 mismatch");
            System.out.println("verified bytes="+destination.length+" sha256=match");
            long emptyId=90211;live.sendFile(emptyId,"空文件.dat",0,()->new ByteArrayInputStream(new byte[0]));
            check(live.sharedFiles.containsKey(emptyId),"zero-length file is not advertised");
            ByteArrayOutputStream emptyOutput=new ByteArrayOutputStream();peer.requestFile(live.self,emptyId,0,"空文件.dat",()->emptyOutput);
            Set<String> emptyResults=new HashSet<>();long emptyDeadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(12);
            while(emptyResults.size()<2&&System.nanoTime()<emptyDeadline){String result=results.poll(300,TimeUnit.MILLISECONDS);if(result!=null&&result.startsWith("done:"+emptyId+":")){emptyResults.add(result);System.out.println(result);}}
            check(emptyResults.size()==2&&emptyOutput.size()==0,"zero-length transfer failed");
        }finally{peer.shutdown();live.shutdown();live.join(2000);}
    }
    public static void main(String[] args)throws Exception{new FileTest().run();}
}
