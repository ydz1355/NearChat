package chat.near.lan;

import java.util.ArrayList;
import java.util.HashMap;

/** Row-major board. Positive pieces start at the bottom, negative at the top. */
final class Chess {
    static final int KING=1, QUEEN=2, ROOK=3, BISHOP=4, KNIGHT=5, PAWN=6, ADVISOR=7, CANNON=8;
    private static final String[] WEST={"","♚","♛","♜","♝","♞","♟"};
    private static final String[] RED={"","帅","","车","相","马","兵","仕","炮"};
    private static final String[] BLACK={"","将","","车","象","马","卒","士","炮"};
    final boolean chinese;
    final int w,h;
    int turn, result=-1;
    final int[] board;
    // Two bits per side: queenside then kingside.
    int rights, ep=-1, quiet;
    private final HashMap<String,Integer> counts=new HashMap<>();
    private final ArrayList<String> positions=new ArrayList<>();
    private final ArrayList<Boolean> checks=new ArrayList<>();

    Chess(boolean chinese){
        this.chinese=chinese;
        w=chinese?9:8; h=chinese?10:8; board=new int[w*h];
        rights=chinese?0:15;
        int[] back=chinese?new int[]{ROOK,KNIGHT,BISHOP,ADVISOR,KING,ADVISOR,BISHOP,KNIGHT,ROOK}
                          :new int[]{ROOK,KNIGHT,BISHOP,QUEEN,KING,BISHOP,KNIGHT,ROOK};
        for(int x=0;x<w;x++){
            board[x]=-back[x]; board[(h-1)*w+x]=back[x];
            if(!chinese || x%2==0){
                int row=chinese?3:1;
                board[row*w+x]=-PAWN; board[(h-1-row)*w+x]=PAWN;
            }
        }
        if(chinese){board[19]=board[25]=-CANNON; board[64]=board[70]=CANNON;}
        record(false);
    }

    private boolean inside(int p){return p>=0 && p<board.length;}
    int owner(int p){return !inside(p)||board[p]==0?-1:board[p]>0?0:1;}
    String piece(int p){
        if(!inside(p))return "";
        String[] glyphs=!chinese?WEST:board[p]>0?RED:BLACK;
        return glyphs[Math.abs(board[p])];
    }
    private static int sign(int side){return side==0?1:-1;}
    private int base(int side){return side==0?(h-1)*w:0;}
    private boolean homeHalf(int side,int row){return side==0?row>=5:row<=4;}
    private boolean palace(int side,int x,int y){return x>=3&&x<=5&&(side==0?y>=7:y<=2);}

    // Only called on distinct squares that are aligned on a rank, file or diagonal.
    private int screens(int a,int b){
        int step=Integer.signum(b%w-a%w)+w*Integer.signum(b/w-a/w), n=0;
        for(int i=a+step;i!=b;i+=step)if(board[i]!=0)n++;
        return n;
    }
    private boolean pattern(int a,int b,boolean threat){
        int x=a%w,y=a/w,u=b%w,v=b/w,dx=u-x,dy=v-y;
        int ax=Math.abs(dx),ay=Math.abs(dy),side=owner(a), dir=-sign(side);
        boolean line=ax==0||ay==0;
        switch(Math.abs(board[a])){
            case KING:
                if(chinese){
                    if(threat&&ax==0&&Math.abs(board[b])==KING)return screens(a,b)==0;
                    return ax+ay==1&&palace(side,u,v);
                }
                return Math.max(ax,ay)==1||(!threat&&ay==0&&ax==2&&castle(a,b,side));
            case ADVISOR: return ax==1&&ay==1&&palace(side,u,v);
            case CANNON: return line&&screens(a,b)==(board[b]==0?0:1);
            case QUEEN: return (line||ax==ay)&&screens(a,b)==0;
            case ROOK: return line&&screens(a,b)==0;
            case BISHOP:
                if(chinese)return ax==2&&ay==2&&homeHalf(side,v)&&board[(a+b)/2]==0;
                return ax==ay&&screens(a,b)==0;
            case KNIGHT:
                if(ax*ay!=2)return false;
                return !chinese||board[a+dx/2+(dy/2)*w]==0;
            case PAWN:
                if(chinese)return (dx==0&&dy==dir)||(!homeHalf(side,y)&&ax==1&&dy==0);
                if(threat)return ax==1&&dy==dir;
                if(ax==1&&dy==dir)return board[b]!=0||(b==ep&&board[b-dir*w]==-sign(side)*PAWN);
                return ax==0&&board[b]==0&&(dy==dir||(dy==2*dir&&y==(side==0?6:1)&&board[a+dir*w]==0));
            default:return false;
        }
    }
    private boolean castle(int a,int b,int side){
        int start=base(side), step=b>a?1:-1, corner=start+(step>0?7:0);
        if(a!=start+4||(rights&castleBit(side,step>0))==0||board[corner]!=sign(side)*ROOK
                ||screens(a,corner)!=0||inCheck(side))return false;
        board[a+step]=board[a];board[a]=0;
        boolean safe=!inCheck(side);
        board[a]=board[a+step];board[a+step]=0;
        return safe; // final square tested with the rook moved in legal()
    }
    private int castleBit(int side,boolean right){return (right?2:1)<<(2*side);}
    private boolean inCheck(int side){
        int king=-1;
        for(int i=0;i<board.length;i++)if(board[i]==sign(side)*KING){king=i;break;}
        if(king<0)return true;
        for(int i=0;i<board.length;i++)if(owner(i)==1-side&&pattern(i,king,true))return true;
        return false;
    }
    boolean check(){return inCheck(turn);}
    private boolean lastRank(int a,int b){return !chinese&&Math.abs(board[a])==PAWN&&(b/w==0||b/w==h-1);}
    boolean promotes(int a,int b){return inside(a)&&inside(b)&&lastRank(a,b)&&legal(a,b);}
    boolean legal(int a,int b){
        if(result!=-1||!inside(b)||owner(a)!=turn||owner(b)==turn||Math.abs(board[b])==KING||!pattern(a,b,false))return false;
        int[] copy=board.clone();
        place(a,b,0);
        boolean safe=!inCheck(turn);
        System.arraycopy(copy,0,board,0,board.length);
        return safe;
    }
    private void place(int a,int b,int promotion){
        int p=board[a];
        if(!chinese&&Math.abs(p)==KING&&Math.abs(b-a)==2){
            int corner=base(turn)+(b>a?7:0);
            board[(a+b)/2]=board[corner];board[corner]=0;
        }
        if(!chinese&&Math.abs(p)==PAWN&&b==ep&&board[b]==0)board[b+w*sign(turn)]=0;
        board[b]=lastRank(a,b)?sign(turn)*(promotion>=1&&promotion<=3?QUEEN+promotion:QUEEN):p;
        board[a]=0;
    }
    private boolean mobile(){
        for(int a=0;a<board.length;a++)if(owner(a)==turn)
            for(int b=0;b<board.length;b++)if(legal(a,b))return true;
        return false;
    }
    boolean move(int a,int b,int promotion){
        if(!legal(a,b))return false;
        int kind=Math.abs(board[a]);
        if(!chinese){
            quiet=kind==PAWN||board[b]!=0?0:quiet+1;
            if(kind==KING)rights&=~(3<<(turn*2));
            for(int s=0;s<2;s++){
                if(a==base(s)||b==base(s))rights&=~castleBit(s,false);
                if(a==base(s)+7||b==base(s)+7)rights&=~castleBit(s,true);
            }
        }
        place(a,b,promotion);
        ep=!chinese&&kind==PAWN&&Math.abs(b-a)==2*w?(a+b)/2:-1;
        turn=1-turn;
        boolean checked=check();
        if(!mobile())result=chinese||checked?1-turn:2;
        else if(!chinese&&(quiet>=100||insufficient()))result=2;
        else record(checked);
        return true;
    }
    private boolean insufficient(){
        int knights=0,bishops=0,shade=-1;
        for(int i=0;i<board.length;i++)switch(Math.abs(board[i])){
            case 0:case KING:break;
            case KNIGHT:knights++;break;
            case BISHOP:
                int color=(i%w+i/w)&1;
                if(shade>=0&&shade!=color)return false;
                shade=color;bishops++;break;
            default:return false;
        }
        return knights==0||knights+bishops==1;
    }
    private boolean canTakeEp(){
        if(ep<0)return false;
        int adjacent=ep+w*sign(turn);
        for(int offset=-1;offset<=1;offset+=2){
            int from=adjacent+offset;
            if(from/w==adjacent/w&&board[from]==sign(turn)*PAWN&&legal(from,ep))return true;
        }
        return false;
    }
    private void record(boolean checked){
        StringBuilder s=new StringBuilder(board.length+3);
        for(int p:board)s.append((char)(p+10));
        String key=s.append((char)turn).append((char)rights).append((char)(canTakeEp()?ep+1:0)).toString();
        int n=counts.getOrDefault(key,0)+1;counts.put(key,n);
        if(chinese){
            int previous=positions.lastIndexOf(key);
            positions.add(key);checks.add(checked);
            if(n>=3){
                boolean[] always={true,true};
                for(int i=previous+1;i<positions.size();i++)if(!checks.get(i))always[(i-1)&1]=false;
                result=always[0]==always[1]?2:always[0]?1:0;
            }
        }else if(n>=3)result=2;
    }
}
