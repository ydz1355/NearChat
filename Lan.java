package chat.near.lan;

import java.net.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.security.*;

final class Lan extends Thread {
    interface Events {
        void count(int n);
        void message(String name,String text);
        default void game(long from,String nickname,long room,String packet){}
        void image(String name,String mime,byte[] data);
        void status(long id,String label);
        void fileOffer(String name,long peerId,long id,long size,String fileName);
        void fileTransfer(long id,String label,boolean done);
    }
    interface Bind {
        void bind(DatagramSocket s) throws IOException;
        default void bind(Socket s) throws IOException {}
    }
    static final int PORT=39672, IMAGE_PORT=39673, MAGIC=0x4e434801, MAX_IMAGE=900000;
    static final long MAX_FILE=4L*1024*1024*1024;
    static final String FILE_MARKER="\u0001NEARFILE1|";
    final long self=new Random().nextLong();
    final InetAddress local,broadcast;
    final Bind binder;
    final Events events;
    volatile String name;
    volatile DatagramSocket socket;
    volatile ServerSocket server;
    volatile boolean stopped;
    final Map<Long,Peer> peers=new ConcurrentHashMap<>();
    final LinkedHashSet<String> seen=new LinkedHashSet<>();
    final Queue<Pending> queue=new ConcurrentLinkedQueue<>();
    final Queue<Receipt> receipts=new ConcurrentLinkedQueue<>();
    final List<Pending> active=new ArrayList<>();
    final Semaphore imageWorkers=new Semaphore(2);
    final Map<Long,FileSource> files=new ConcurrentHashMap<>();
    final Map<Long,SharedFile> sharedFiles=new ConcurrentHashMap<>();
    final Queue<Long> fileOrder=new ConcurrentLinkedQueue<>();
    interface FileSource { InputStream open() throws IOException; }
    interface FileSink { OutputStream open() throws IOException; }
    static class SharedFile { final String name;final long size;final FileSource source;SharedFile(String name,long size,FileSource source){this.name=name;this.size=size;this.source=source;} }
    static class FileEntry { final long peer,id;final String name;final long size;FileEntry(long peer,long id,String name,long size){this.peer=peer;this.id=id;this.name=name;this.size=size;} }
    final ThreadPoolExecutor outgoing=new ThreadPoolExecutor(3,3,0,TimeUnit.SECONDS,new ArrayBlockingQueue<Runnable>(24),new ThreadPoolExecutor.DiscardPolicy());
    static class Peer { volatile InetAddress ip; volatile long time; }
    static class Pending {
        long id,next; String text,mime; byte[] data; int tries,total;
        Map<Long,InetAddress> waiting=new HashMap<>();
    }
    static class Receipt { long id,peer; Receipt(long id,long peer){this.id=id;this.peer=peer;} }
    Lan(InetAddress local,InetAddress broadcast,Bind binder,String name,Events events){
        this.local=local; this.broadcast=broadcast; this.binder=binder; this.name=name; this.events=events;
    }
    void send(long id,String text){Pending p=new Pending();p.id=id;p.text=text;queue.add(p);}
    void sendImage(long id,byte[] data){Pending p=new Pending();p.id=id;p.data=data;p.mime="image/jpeg";queue.add(p);}
    void sendFile(long id,String fileName,long size,FileSource source){
        if(size<0||size>MAX_FILE||source==null)return;
        String safeName=fileName.replaceAll("[\\p{Cntrl}/\\\\]","_").trim();byte[] nameBytes=safeName.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if(safeName.isEmpty()||nameBytes.length>120)return;
        files.put(id,source);sharedFiles.put(id,new SharedFile(safeName,size,source));fileOrder.add(id);while(files.size()>24){Long old=fileOrder.poll();if(old==null)break;files.remove(old);sharedFiles.remove(old);}
        String encoded=java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(nameBytes);
        String offer=FILE_MARKER+size+"|"+encoded;Pending p=new Pending();p.id=id;p.text=offer;queue.add(p);
    }
    static FileEntry parseOffer(long peer,String text,long id){
        try{if(!text.startsWith(FILE_MARKER))return null;String[] parts=text.substring(FILE_MARKER.length()).split("\\|",2);if(parts.length!=2)return null;long size=Long.parseLong(parts[0]);if(size<0||size>MAX_FILE)return null;String name=new String(java.util.Base64.getUrlDecoder().decode(parts[1]),java.nio.charset.StandardCharsets.UTF_8);name=name.replaceAll("[\\p{Cntrl}/\\\\]","_").trim();if(name.isEmpty()||name.length()>180)return null;return new FileEntry(peer,id,name,size);}catch(Exception invalid){return null;}
    }
    void shutdown(){stopped=true;outgoing.shutdownNow();DatagramSocket s=socket;if(s!=null)s.close();ServerSocket x=server;if(x!=null)try{x.close();}catch(IOException ignored){}}
    final Queue<Runnable> gameQueue=new ConcurrentLinkedQueue<>();
    void game(long target,long room,String packet){
        if(stopped||packet.length()>120||gameQueue.size()>128)return;
        gameQueue.add(()->{
            for(Map.Entry<Long,Peer> entry:peers.entrySet()){
                if(target==0||target==entry.getKey())emit(9,room,packet,entry.getValue().ip);
            }
        });
    }
    void emit(int type,long id,String text,InetAddress ip){
        try{
            ByteArrayOutputStream b=new ByteArrayOutputStream();DataOutputStream d=new DataOutputStream(b);
            d.writeInt(MAGIC);d.writeByte(type);d.writeLong(self);d.writeLong(id);d.writeUTF(name);d.writeUTF(text);
            byte[] bytes=b.toByteArray();socket.send(new DatagramPacket(bytes,bytes.length,ip,PORT));
        }catch(IOException ignored){}
    }
    synchronized boolean markSeen(long peer,long id){
        String key=peer+":"+id;if(!seen.add(key))return false;
        if(seen.size()>1024)seen.remove(seen.iterator().next());return true;
    }
    void accept(DatagramPacket pkt,long now) throws IOException {
        if(pkt.getPort()!=PORT || !(pkt.getAddress() instanceof Inet4Address))return;
        DataInputStream d=new DataInputStream(new ByteArrayInputStream(pkt.getData(),0,pkt.getLength()));
        if(d.readInt()!=MAGIC)return;
        int type=d.readUnsignedByte();long from=d.readLong(), id=d.readLong();
        if(from==self || (type>3&&type!=9))return;
        String nick=d.readUTF(),text=d.readUTF();
        if(nick.length()>16||nick.trim().isEmpty()||text.length()>350||d.available()!=0)return;
        InetAddress ip=pkt.getAddress();
        Peer peer=peers.get(from);
        if(type==9){
            if(peer!=null&&ip.equals(peer.ip)&&text.length()<=120&&id!=0&&from!=0)
                events.game(from,nick.replaceAll("[\\p{Cntrl}\\p{Cf}]",""),id,text);
            return;
        }
        if(peer==null){if(peers.size()>=100)return;Peer candidate=new Peer();candidate.ip=ip;Peer old=peers.putIfAbsent(from,candidate);peer=old==null?candidate:old;if(old==null)events.count(peers.size());}
        peer.ip=ip;peer.time=now;
        if(type==0)emit(1,0,"",ip);
        if(type==2 && !text.trim().isEmpty()){
            FileEntry candidate=parseOffer(from,text,id);
            if(candidate!=null&&!peers.containsKey(from))return;
            emit(3,id,"",ip);
            if(markSeen(from,id)){String safe=nick.replaceAll("[\\p{Cntrl}\\p{Cf}]","");if(candidate!=null)events.fileOffer(safe,from,id,candidate.size,candidate.name);else events.message(safe,text);}
        }
            if(type==3)for(Pending p:active)if(p.id==id && ip.equals(p.waiting.get(from)))p.waiting.remove(from);
    }
    void receiveConnection(Socket conn){
        try(Socket c=conn){
            c.setSoTimeout(30*60*1000);DataInputStream d=new DataInputStream(new BufferedInputStream(c.getInputStream()));
            if(d.readInt()!=MAGIC)return;int type=d.readUnsignedByte();
            if(type==4){receiveImage(c,d);return;}
            if(type==6){serveFile(c,d);return;}
        }catch(IOException ignored){}finally{imageWorkers.release();}
    }
    void receiveImage(Socket c,DataInputStream d){
        try{
            c.setSoTimeout(30000);InetAddress ip=c.getInetAddress();long now=System.nanoTime()/1000000;
            long sender;long id;String nick,mime;int length;byte[] data;
            sender=d.readLong();id=d.readLong();nick=d.readUTF();mime=d.readUTF();length=d.readInt();
            Peer peer=peers.get(sender);
            if(peer==null||!peer.ip.equals(ip)||now-peer.time>15000||nick.length()>16||nick.trim().isEmpty()||!"image/jpeg".equals(mime)||length<1||length>MAX_IMAGE)return;
            data=new byte[length];d.readFully(data);
            if(markSeen(sender,id))events.image(nick.replaceAll("[\\p{Cntrl}\\p{Cf}]",""),mime,data);
            DataOutputStream out=new DataOutputStream(c.getOutputStream());out.writeInt(MAGIC);out.writeByte(5);out.writeLong(id);out.flush();
        }catch(IOException ignored){}
    }
    void receiveImages(){
        try(ServerSocket s=new ServerSocket()){
            s.setReuseAddress(true);s.bind(new InetSocketAddress(local,IMAGE_PORT),16);s.setSoTimeout(600);server=s;
            while(!stopped){
                Socket c;try{c=s.accept();}catch(SocketTimeoutException idle){continue;}
                if(!imageWorkers.tryAcquire()){try{c.close();}catch(IOException ignored){}continue;}
                new Thread(()->receiveConnection(c),"near-transfer-in").start();
            }
        }catch(IOException error){if(!stopped){events.count(-1);shutdown();}}
    }
    void transfer(long peerId,InetAddress ip,long id,byte[] data,String nick){
        try(Socket c=new Socket()){
            binder.bind(c);c.connect(new InetSocketAddress(ip,IMAGE_PORT),4500);c.setSoTimeout(5500);
            DataOutputStream out=new DataOutputStream(new BufferedOutputStream(c.getOutputStream()));
            out.writeInt(MAGIC);out.writeByte(4);out.writeLong(self);out.writeLong(id);out.writeUTF(nick);out.writeUTF("image/jpeg");out.writeInt(data.length);out.write(data);out.flush();
            DataInputStream in=new DataInputStream(new BufferedInputStream(c.getInputStream()));
            if(in.readInt()==MAGIC&&in.readUnsignedByte()==5&&in.readLong()==id)receipts.add(new Receipt(id,peerId));
        }catch(IOException ignored){}
    }
    void serveFile(Socket c,DataInputStream in)throws IOException{
        long requester=in.readLong(),id=in.readLong(),now=System.nanoTime()/1000000;
        Peer peer=peers.get(requester);SharedFile file=sharedFiles.get(id);
        if(peer==null||!peer.ip.equals(c.getInetAddress())||now-peer.time>15000||file==null)return;
        DataOutputStream out=new DataOutputStream(new BufferedOutputStream(c.getOutputStream()));out.writeInt(MAGIC);out.writeByte(7);out.writeLong(self);out.writeLong(id);out.writeUTF(name);out.writeUTF(file.name);out.writeLong(file.size);out.flush();
        MessageDigest digest;
        try{digest=MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException impossible){throw new IOException(impossible);}
        long sent=0;byte[] buffer=new byte[256*1024];
        try(InputStream source=file.source.open()){
            if(source==null)throw new IOException("source unavailable");int count;
            while(sent<file.size){int n=source.read(buffer,0,(int)Math.min(buffer.length,file.size-sent));if(n<0)throw new EOFException("source shortened");if(n==0)continue;out.write(buffer,0,n);digest.update(buffer,0,n);sent+=n;if((sent&0x7fffffL)<buffer.length)events.fileTransfer(id,"发送中 · "+percent(sent,file.size)+"%",false);}
            out.write(digest.digest());out.flush();
        }catch(IOException failure){events.fileTransfer(id,"发送失败",true);return;}
        try{DataInputStream ack=new DataInputStream(new BufferedInputStream(c.getInputStream()));if(ack.readInt()==MAGIC&&ack.readUnsignedByte()==8&&ack.readLong()==id&&ack.readBoolean())events.fileTransfer(id,"已发送",true);else events.fileTransfer(id,"接收未确认",true);}catch(IOException disconnected){events.fileTransfer(id,"已发送，等待确认超时",true);}
    }
    static int percent(long progress,long total){return total<=0?0:(int)Math.min(100,(progress*100.0)/total);}
    void requestFile(long peerId,long id,long expectedSize,String fileName,FileSink sink){
        Peer peer=peers.get(peerId);if(peer==null){events.fileTransfer(id,"同伴已离线",true);return;}
        InetAddress address=peer.ip;String targetName=fileName;
        outgoing.execute(()->receiveFile(peerId,address,id,expectedSize,targetName,sink));
    }
    void receiveFile(long peerId,InetAddress ip,long id,long expectedSize,String expectedName,FileSink sink){
        try(Socket c=new Socket()){
            binder.bind(c);c.connect(new InetSocketAddress(ip,IMAGE_PORT),5000);c.setSoTimeout(30*60*1000);
            DataOutputStream request=new DataOutputStream(new BufferedOutputStream(c.getOutputStream()));request.writeInt(MAGIC);request.writeByte(6);request.writeLong(self);request.writeLong(id);request.flush();
            DataInputStream in=new DataInputStream(new BufferedInputStream(c.getInputStream()));
            if(in.readInt()!=MAGIC||in.readUnsignedByte()!=7){events.fileTransfer(id,"发送方未找到文件",true);return;}
            long sender=in.readLong(),receivedId=in.readLong();String nick=in.readUTF(),name=in.readUTF();long size=in.readLong();
            Peer senderPeer=peers.get(sender);long now=System.nanoTime()/1000000;
            if(senderPeer==null||!senderPeer.ip.equals(ip)||now-senderPeer.time>15000||receivedId!=id||size<0||size>MAX_FILE||size!=expectedSize||!name.equals(expectedName)){events.fileTransfer(id,"文件信息不匹配",true);return;}
            MessageDigest digest=MessageDigest.getInstance("SHA-256");byte[] buffer=new byte[256*1024];long got=0;
            try(OutputStream output=sink.open()){
                if(output==null)throw new IOException("destination unavailable");
                while(got<size){int n=in.read(buffer,0,(int)Math.min(buffer.length,size-got));if(n<0)throw new EOFException("truncated transfer");if(n==0)continue;output.write(buffer,0,n);digest.update(buffer,0,n);got+=n;if((got&0x7fffffL)<buffer.length)events.fileTransfer(id,"接收中 · "+percent(got,size)+"%",false);}
                output.flush();byte[] actual=digest.digest(),expected=new byte[32];in.readFully(expected);boolean valid=MessageDigest.isEqual(actual,expected);
                DataOutputStream ack=new DataOutputStream(new BufferedOutputStream(c.getOutputStream()));ack.writeInt(MAGIC);ack.writeByte(8);ack.writeLong(id);ack.writeBoolean(valid);ack.flush();
                events.fileTransfer(id,valid?"已保存":"校验失败，文件不可信",true);
            }catch(IOException failure){events.fileTransfer(id,"传输中断，目标文件可能不完整",true);}
        }catch(Exception failure){events.fileTransfer(id,"传输失败，请重试",true);}
    }
    void flush(long now){
        for(int n=0;n<32;n++){Runnable task=gameQueue.poll();if(task==null)break;task.run();}
        Receipt receipt;while((receipt=receipts.poll())!=null)for(Pending p:active)if(p.id==receipt.id)p.waiting.remove(receipt.peer);
        Pending next;
        while((next=queue.poll())!=null){
            for(Map.Entry<Long,Peer> e:peers.entrySet())next.waiting.put(e.getKey(),e.getValue().ip);
            next.total=next.waiting.size();active.add(next);
        }
        for(Iterator<Pending> i=active.iterator();i.hasNext();){
            Pending p=i.next();
            if(p.waiting.isEmpty() || (now>=p.next && p.tries>=4)){
                int received=p.total-p.waiting.size();
                events.status(p.id,received==0?"未确认送达":received==p.total?"已送达":received+"/"+p.total+" 已送达");i.remove();
            }else if(now>=p.next){
                if(p.data==null){for(InetAddress ip:p.waiting.values())emit(2,p.id,p.text,ip);}
                else for(Map.Entry<Long,InetAddress> e:p.waiting.entrySet()){
                    long peer=e.getKey();InetAddress ip=e.getValue();byte[] image=p.data;String sender=name;
                    outgoing.execute(()->transfer(peer,ip,p.id,image,sender));
                }
                p.tries++;p.next=now+(p.data==null?650:5500);
            }
        }
    }
    public void run(){
        try(MulticastSocket s=new MulticastSocket(null)){
            socket=s;if(stopped)return;
            s.setReuseAddress(true);binder.bind(s);s.bind(new InetSocketAddress(PORT));s.setBroadcast(true);s.setSoTimeout(180);
            InetAddress group=InetAddress.getByName("239.192.76.28");
            boolean joined=false;
            try{NetworkInterface ni=NetworkInterface.getByInetAddress(local);s.setNetworkInterface(ni);s.setTimeToLive(1);s.joinGroup(new InetSocketAddress(group,PORT),ni);joined=true;}catch(Exception ignored){}
            new Thread(this::receiveImages,"near-image-listener").start();
            long hello=Long.MIN_VALUE;byte[] buf=new byte[1400];events.count(0);
            while(!stopped){
                long now=System.nanoTime()/1000000;
                if(now>=hello){
                    if(peers.values().removeIf(peer->now-peer.time>10500))events.count(peers.size());
                    emit(0,0,"",broadcast);if(joined)emit(0,0,"",group);hello=now+3000;
                }
                flush(now);
                DatagramPacket pkt=new DatagramPacket(buf,buf.length);
                try{s.receive(pkt);}catch(SocketTimeoutException timeout){continue;}
                try{accept(pkt,now);}catch(IOException malformed){}
            }
        }catch(Exception error){if(!stopped)events.count(-1);}finally{shutdown();}
    }
}
