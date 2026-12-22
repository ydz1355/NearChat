package chat.near.lan;
import java.util.*;
import java.net.*;
import java.lang.reflect.*;
public class MatchTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static void exercise(int kind){
        Queue<String> sent=new ArrayDeque<>();Match.Wire wire=(to,id,msg)->sent.add(to+" "+msg);
        Match.Room a=new Match.Room(wire,42,kind,0,"",2637,0),b=new Match.Room(wire,42,kind,1,"甲",0,0);
        a.tick(1);b.tick(1);check(sent.remove().equals("0 I:"+kind+(kind==4?"b":""))&&sent.remove().equals("1 J"));
        a.receive(2,"乙","J",2);a.receive(3,"丙","J",2);check(sent.contains("3 B")&&a.peer==2);sent.clear();
        a.tick(3000);String seed="S:"+kind+":2637";check(sent.contains("2 "+seed));b.receive(1,"甲",seed,3001);a.receive(2,"乙","A:0",3002);
        check(a.ready()&&!b.ready());int[] five={0,15,1,16,2,17,3,18,4};
        for(int i=0;i<600&&a.match.result<0;i++){
            Match.Room x=a.ready()?a:b,y=x==a?b:a;check(x.ready()&&!y.ready());int s=0,t=0;
            if(kind==0)s=five[i];else if(kind<=2){Chess f=x.match.chess;int n=f.w*f.h;while(s<n&&!f.legal(s,t)){if(++t==n){t=0;s++;}}check(s<n);}else{while(s<100&&!x.match.party.allowed(s))s++;check(s<100);}
            check(x.play(s,t,0));String packet=x.waiting;check(!x.play(s,t,0));sent.clear();x.tick(4000+i*1000);check(sent.contains((y.me+1)+" "+packet));
            y.receive(3,"丙",packet,4000+i*1000);check(y.match.ply==i);
            y.receive(x.me+1,"",packet,4000+i*1000);y.receive(x.me+1,"",packet,4000+i*1000);check(y.match.ply==i+1);
            check(sent.contains((x.me+1)+" A:"+(i+1)));x.receive(y.me+1,"","A:"+(i+1),4000+i*1000);
            check(a.match.turn==b.match.turn&&a.match.result==b.match.result);
            if(kind==0)check(Arrays.equals(a.match.stones,b.match.stones));else if(kind<3)check(Arrays.equals(a.match.chess.board,b.match.chess.board));else check(a.match.party.status().equals(b.match.party.status()));
        }
        if(kind==0)check(a.match.result==0&&b.match.line.size()==5);
        System.out.println(Match.NAMES[kind]+" turns="+a.match.ply+" result="+a.match.result);
    }
    public static void main(String[] args)throws Exception{
        for(int k=0;k<5;k++)exercise(k);
        InetAddress a=InetAddress.getByName("127.0.0.1"),b=InetAddress.getByName("127.0.0.2");
        List<String> received=new ArrayList<>();Lan.Events ev=(Lan.Events)java.lang.reflect.Proxy.newProxyInstance(MatchTest.class.getClassLoader(),new Class<?>[]{Lan.Events.class},(proxy,m,v)->{received.add(m.getName()+":"+v[v.length-1]);return null;});
        Lan x=new Lan(a,b,s->{},"甲",ev),y=new Lan(b,a,s->{},"乙",ev);
        try(DatagramSocket first=new DatagramSocket(Lan.PORT,a);DatagramSocket second=new DatagramSocket(Lan.PORT,b)){
            first.setSoTimeout(1500);second.setSoTimeout(1500);x.socket=first;y.socket=second;
            DatagramPacket p=new DatagramPacket(new byte[1400],1400);x.emit(0,0,"",b);second.receive(p);y.accept(p,1);p.setLength(1400);first.receive(p);x.accept(p,1);
            x.game(0,42,"I:2");x.flush(20);p.setLength(1400);second.receive(p);y.accept(p,20);check(received.contains("game:I:2"));
            y.game(x.self,42,"J");y.flush(30);p.setLength(1400);first.receive(p);x.accept(p,30);check(received.contains("game:J"));System.out.println("UDP invite/join passed");
        }finally{x.shutdown();y.shutdown();}
    }
}
