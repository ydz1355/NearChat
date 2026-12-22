package chat.near.lan;

import java.util.Arrays;
import java.util.Random;
import java.lang.reflect.Field;

public final class PartyTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    private static String state(Party p){
        StringBuilder s=new StringBuilder(p.status()).append('|').append(p.turn).append('|').append(p.result).append('|').append(p.dice).append('|').append(p.top());
        for(int i=0;i<2;i++){
            s.append(Arrays.toString(p.cards(i)));
            for(int j=0;j<4;j++)s.append(':').append(p.position(i,j));
        }
        return s.toString();
    }
    private static void flightEdges()throws Exception{
        Party p=new Party(true,0);
        Field f=Party.class.getDeclaredField("distance");f.setAccessible(true);
        int[][] d=(int[][])f.get(p);
        check(p.allowed(4)&&!p.move(0)&&p.position(0,0)==-1);
        p.dice=6;check(p.move(0)&&p.position(0,0)==0&&p.turn==0);
        d[1][0]=d[1][1]=22;
        p.dice=4;check(p.move(0)&&p.position(0,0)==6&&d[1][0]==-1&&d[1][1]==-1);
        p.dice=5;check(p.move(1)&&p.position(1,1)==16&&p.turn==0);
        d[0][0]=31;d[1][1]=32;p.dice=1;
        check(p.move(0)&&p.position(0,0)==32&&p.position(1,1)==32);
        d[1][1]=35;p.dice=3;check(p.move(1)&&p.position(1,1)==34);
        Arrays.fill(d[0],36);d[0][0]=35;p.dice=1;
        check(!p.move(1)&&p.move(0)&&p.position(0,0)==999&&p.result==0&&!p.move(4));
    }
    private static void simulate(boolean flight,long seed){
        Party a=new Party(flight,seed),b=new Party(flight,seed);
        Random r=new Random(981+seed);
        int[] options=new int[50];
        if(!flight){
            int[] cards=a.cards(0);cards[0]=-1;check(a.cards(0)[0]>=0);
            check(a.cards(0).length==6&&a.cards(1).length==6);
            check(a.top()>=0&&a.top()<44);
        }
        for(int t=0;t<5000;t++){
            String snapshot=state(a);check(snapshot.equals(state(b)));
            check(!a.move(-1)&&!a.move(Integer.MAX_VALUE)&&snapshot.equals(state(a)));
            int count=0,limit=flight?5:a.cards(a.turn).length;
            for(int j=0;j<limit;j++){
                check(a.allowed(j)==b.allowed(j));
                if(a.allowed(j))options[count++]=j;else check(!a.move(j));
            }
            if(a.allowed(99)){check(!flight&&count==0);options[count++]=99;}
            if(a.result!=-1){check(count==0&&a.result>=0&&a.result<=2);return;}
            check(count>0);
            int move=options[r.nextInt(count)],choice=r.nextInt(4);check(a.move(move,choice)&&b.move(move,choice));
            if(!flight&&move!=99){check(a.color(a.top())>=0&&a.color(a.top())<=3);check(!a.cardName(a.top()).isEmpty());}
        }
        throw new AssertionError("No result: "+seed);
    }
    public static void main(String[] args)throws Exception{
        flightEdges();
        for(int i=0;i<300;i++){simulate(true,i);simulate(false,i);}
        System.out.println("Party: flight edges + 300 flight and 300 card deterministic replays passed");
    }
}
