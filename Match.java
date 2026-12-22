package chat.near.lan;

import java.util.*;

/** Main-thread turn log. Only an acknowledged turn may be followed by another local action. */
final class Match {
    static final String[] NAMES={"五子棋","中国象棋","国际象棋","飞行棋","流光接力"};
    final int kind;
    final Chess chess;
    final Party party;
    final int[] stones=new int[225];
    final Set<Integer> line=new HashSet<>();
    int turn,result=-1,ply,last=-1,origin=-1;
    Match(int kind,long seed){
        if(kind<0||kind>=NAMES.length)throw new IllegalArgumentException();
        this.kind=kind;chess=kind==1||kind==2?new Chess(kind==1):null;
        party=kind>=3?new Party(kind==3,seed):null;
        if(party!=null)turn=party.turn;
    }
    boolean play(int side,int a,int b,int promo){
        if(turn!=side||result!=-1)return false;
        if(chess!=null){
            int size=chess.w*chess.h;
            if(a<0||a>=size||b<0||b>=size||promo<0||promo>3||!chess.move(a,b,promo))return false;
            origin=a;last=b;result=chess.result;turn=chess.turn;
        }else if(party!=null){
            if(a<0||a>99||!party.move(a,b))return false;
            result=party.result;turn=party.turn;
        }else{
            if(a<0||a>=225||stones[a]!=0)return false;
            stones[a]=side+1;last=a;
            for(int[] dir:new int[][]{{0,1},{1,0},{1,1},{1,-1}}){
                line.clear();line.add(a);
                for(int sign:new int[]{1,-1})for(int step=1;step<=14;step++){
                    int x=a%15+step*sign*dir[0],y=a/15+step*sign*dir[1];
                    if(x<0||x>=15||y<0||y>=15||stones[x+y*15]!=side+1)break;
                    line.add(x+y*15);
                }
                if(line.size()>=5){result=side;break;}
            }
            if(result<0){line.clear();if(ply==224)result=2;}
            turn=1-turn;
        }
        ply++;return true;
    }
    interface Wire {void send(long target,long room,String text);}
    static final class Room {
        final Wire wire; final long id,created; final int kind,me; final long seed;
        long peer,heard,retry,heartbeat;String other="",waiting,ended;
        Match match;
        Room(Wire w,long room,int game,long host,String nick,long random,long now){
            wire=w;id=room;kind=game;peer=host;me=host==0?0:1;other=nick;seed=random;created=heard=now;
            waiting=me==0?(kind==4?"I:4b":"I:"+kind):"J";
        }
        void send(String msg){wire.send(peer,id,msg);}
        boolean ready(){return match!=null&&match.result<0&&ended==null&&waiting==null&&match.turn==me;}
        boolean play(int a,int b,int p){
            if(!ready()||!match.play(me,a,b,p))return false;
            waiting="M:"+match.ply+":"+a+":"+b+":"+p;send(waiting);return true;
        }
        void tick(long now){
            if(ended!=null)return;
            if(match==null&&now-created> (me==0?90000:12000)){ended=me==0?"邀请已过期":"加入超时";return;}
            if(match!=null&&match.result>=0&&waiting==null)return;
            if(match!=null&&now-heard>24000){ended="对方已断开";return;}
            if(waiting!=null&&now>=retry){send(waiting);retry=now+(peer==0?2600:850);}
            if(match!=null&&now>=heartbeat){send("H");heartbeat=now+3500;}
        }
        void receive(long from,String nick,String packet,long now){
            if(from==0||ended!=null)return;
            if(packet.equals("J")&&me==0){
                if(peer!=0&&from!=peer){wire.send(from,id,"B");return;}
                if(peer==0){peer=from;other=nick;heard=now;match=new Match(kind,seed);waiting="S:"+kind+":"+seed;wire.send(0,id,"F");}
                if(match.ply==0)send("S:"+kind+":"+seed);return;
            }
            if(peer!=from)return;
            if(packet.equals("X")){if(match==null||match.result<0)ended="对方已退出";return;}
            if(packet.equals("B")&&match==null){ended="邀请已结束";return;}
            String[] t=packet.split(":",-1);
            try{
                if(me==1&&t.length==3&&t[0].equals("S")&&Integer.parseInt(t[1])==kind){
                    if(match==null){match=new Match(kind,Long.parseLong(t[2]));waiting=null;}
                    heard=now;send("A:0");return;
                }
                if(match==null)return;
                if(packet.equals("H")){heard=now;return;}
                if(t.length==2&&t[0].equals("A")&&Integer.parseInt(t[1])==match.ply){waiting=null;heard=now;return;}
                if(t.length!=5||!t[0].equals("M"))return;
                int seq=Integer.parseInt(t[1]);
                if(seq==match.ply+1&&match.play(1-me,Integer.parseInt(t[2]),Integer.parseInt(t[3]),Integer.parseInt(t[4])))waiting=null;
                if(seq==match.ply){heard=now;send("A:"+seq);}
            }catch(NumberFormatException ignore){}
        }
    }
}
