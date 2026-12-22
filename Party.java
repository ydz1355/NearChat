package chat.near.lan;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Random;

/** Both peers construct the same seed and replay only accepted actions. */
final class Party {
    final int track=32, home=4;
    int turn=0, result=-1, dice=0;
    private final boolean flight;
    private final Random random;
    // Distance from this player's start. 36 is landed, 32..35 are private.
    private final int[][] distance=new int[2][4];
    private final ArrayList<Integer> first=new ArrayList<>(), second=new ArrayList<>();
    private final int[] deck=new int[48];
    private int remaining, face=-1, activeColor=-1;
    private final ArrayList<Integer> spent=new ArrayList<>();
    private String last="";
    private static final String[] COLORS={"红","蓝","绿","紫"};

    Party(boolean flight,long seed){
        this.flight=flight;
        random=new Random(seed);
        for(int[] row:distance) Arrays.fill(row,-1);
        if(flight)return;
        for(int i=0;i<48;i++)deck[i]=i;
        remaining=deck.length;shuffle();
        for(int i=0;i<6;i++){first.add(draw());second.add(draw());}
        int i=remaining-1;while(deck[i]>=44)i--;
        face=deck[i];deck[i]=deck[--remaining];activeColor=color(face);
    }

    String rules(){
        return flight?"双方各有 4 架飞机，从相距半圈的起点沿编号递增飞行。掷 5 或 6 可从基地起飞到起点，也可移动已有飞机。绕一圈后进入专属 4 格终点道，再走一步抵达；超出终点向后折返。落在距本方起点 4、12、20、28 格处自动跳 2 格。最终落点的敌机全回基地，己方可叠放。无可选飞机自动跳过，掷 6 再掷一次。先全部抵达者胜。"
             :"每人 6 张，首牌不触发效果。接同色、同数字或同符号；无法接牌时摸一张并交棒。\n\n跳过、反转：双人局均由你继续。\n+2：对方摸两张并跳过。\n变色：任选下一种颜色。\n+4：没有当前色手牌时才能打出，选色后对方摸四张并跳过。罚牌不能叠加。\n\n先出完者胜。牌堆用尽时洗回旧弃牌，若仍不足则只摸剩余牌；无牌可摸且双方都不能出时，手牌少者胜，同数平局。";
    }

    String status(){
        String state=result==2?"平局":result>=0?side(result)+"获胜":side(turn)+(flight?(dice==0?"掷骰":"掷出 "+dice+"，请选择飞机"):allowed(99)?"摸牌":"接牌");
        String score=flight?"抵达 "+landed(0)+" : "+landed(1):"当前色："+COLORS[activeColor]+" · 余牌 "+remaining+" · 手牌 "+first.size()+" : "+second.size();
        return state+"\n"+score+(last.isEmpty()?"":"\n"+last);
    }
    private String side(int p){return p==0?"一方":"二方";}

    boolean allowed(int action){
        if(result!=-1)return false;
        if(flight){
            if(dice==0)return action==4;
            if(action<0||action>=4)return false;
            int d=distance[turn][action];
            return d<0?dice>=5:d<track+home;
        }
        if(action==99)return canDraw()&&!hasPlay(turn);
        return action>=0&&action<hand(turn).size()&&matches(turn,hand(turn).get(action));
    }

    boolean move(int action){
        return move(action,0);
    }
    boolean move(int action,int choice){
        if(!allowed(action)||choice<0||choice>3)return false;
        if(flight)fly(action);else play(action,choice);
        return true;
    }

    int position(int player,int plane){
        int d=distance[player][plane];
        if(d==track+home)return 999;
        return d<0||d>=track?d:(d+player*track/2)%track;
    }
    private int landed(int p){int n=0;for(int d:distance[p])if(d==track+home)n++;return n;}
    private void fly(int action){
        if(action==4){
            dice=random.nextInt(6)+1;
            for(int i=0;i<4;i++)if(allowed(i))return;
            last=side(turn)+"掷出 "+dice+"，无法起飞";
            dice=0;turn^=1;return;
        }
        int start=distance[turn][action],end=track+home;
        int d=start<0?0:start+dice;
        if(d>end)d=end-(d-end);
        boolean jump=d<track&&d%8==4;
        if(jump)d+=2;
        distance[turn][action]=d;
        int hits=0;
        if(d<track){
            int target=position(turn,action);
            for(int i=0;i<4;i++)if(position(1-turn,i)==target){
                distance[1-turn][i]=-1;hits++;
            }
        }
        last=side(turn)+(action+1)+" 号机"+(start<0?"起飞":d==end?"抵达":"移动 "+dice+" 格")
            +(jump?"，跳跃 2 格":"")+(hits>0?"，撞回 "+hits+" 架":"");
        if(landed(turn)==4)result=turn;
        else if(dice!=6)turn^=1;
        else last+="，再掷一次";
        dice=0;
    }

    private ArrayList<Integer> hand(int p){return p==0?first:second;}
    int[] cards(int player){
        ArrayList<Integer> h=hand(player);int[] copy=new int[h.size()];
        for(int i=0;i<copy.length;i++)copy[i]=h.get(i);
        return copy;
    }
    int top(){return face;}
    int color(int card){return card>=44?activeColor:card/11;}
    boolean wild(int card){return card>=44;}
    String cardName(int card){
        if(wild(card))return card<46?"变色":"+4";
        int t=card%11;return COLORS[color(card)]+(t==8?"跳过":t==9?"反转":t==10?"+2":""+t);
    }
    private boolean canDraw(){return remaining>0||!spent.isEmpty();}
    private int draw(){
        if(remaining==0){for(int v:spent)deck[remaining++]=v;spent.clear();shuffle();}
        return deck[--remaining];
    }
    private void shuffle(){for(int j=remaining-1;j>0;j--){int q=random.nextInt(j+1),v=deck[j];deck[j]=deck[q];deck[q]=v;}}
    private boolean matches(int player,int card){
        if(!wild(card))return color(card)==activeColor||(!wild(face)&&card%11==face%11);
        if(card>=46)for(int x:hand(player))if(!wild(x)&&color(x)==activeColor)return false;
        return true;
    }
    private boolean hasPlay(int p){for(int card:hand(p))if(matches(p,card))return true;return false;}
    private void play(int action,int choice){
        ArrayList<Integer> h=hand(turn);
        if(action==99){h.add(draw());last=side(turn)+"摸了一张";turn^=1;}
        else{
            spent.add(face);face=h.remove(action);activeColor=wild(face)?choice:color(face);
            last=side(turn)+"打出"+cardName(face)+(wild(face)?"，选"+COLORS[choice]+"色":"");
            int t=wild(face)?(face>=46?12:11):face%11;
            int n=t==12?4:t==10?2:0,count=0;
            while(count<n&&canDraw()){hand(turn^1).add(draw());count++;}
            if(n>0)last+="，对方摸"+count+"张";
            if(h.isEmpty()){result=turn;return;}
            if(t<8||t==11)turn^=1;else last+="，继续出牌";
        }
        if(!canDraw()&&!hasPlay(turn)){
            turn^=1;if(!hasPlay(turn))result=first.size()==second.size()?2:first.size()<second.size()?0:1;
        }
    }
}
