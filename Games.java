package chat.near.lan;

import android.app.*;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import java.util.*;
import static chat.near.lan.Chat.*;

/** Foreground-only games. All state changes run on the activity's UI thread. */
final class Games {
    final Chat c;
    Games(Chat chat){c=chat;}
    Match.Room room;
    Dialog dialog;
    LinearLayout body;
    int selected=-1;
    final Random random=new Random();
    final LinkedHashMap<Long,Invite> invitations=new LinkedHashMap<>();
    static class Invite {long host,time,lastPeer;int kind,lastPly;String name,lastMove;TextView card;boolean closed;}
    long now(){return SystemClock.elapsedRealtime();}
    void toast(String t){Toast.makeText(c,t,Toast.LENGTH_SHORT).show();}
    void menu(){
        if(room!=null){open();return;}
        new AlertDialog.Builder(c).setTitle("双人游戏").setItems(Match.NAMES,(d,k)->{
            if(c.lan==null||c.others<1){toast("请让朋友连上同一 Wi-Fi 并打开新版近聊");return;}
            new AlertDialog.Builder(c).setTitle(Match.NAMES[k]).setMessage("向当前群聊发出邀请，第一位加入的朋友与你对局。请双方保持近聊在前台。\n\n"+rules(k)).setNegativeButton("取消",null).setPositiveButton("发出邀请",(a,b)->invite(k)).show();
        }).setNegativeButton("关闭",null).show();
    }
    String rules(int k){
        if(k==0)return "黑先白后，点交叉点落子。横、竖、斜任一方向连成五子或更多即胜。";
        if(k==1)return "红先黑后。点选棋子，再点标出的落点。将死或困毙对方获胜。";
        if(k==2)return "白先黑后。点选棋子，再点标出的落点。易位时点王和王的目的格；兵到达底线可选择升变。";
        return new Party(k==3,0).rules();
    }
    void invite(int k){
        if(room!=null||c.lan==null||c.others<1){toast("暂时无法邀请");return;}
        long id=random.nextLong()|1L;
        addInvite(id,0,"你",k);start(id);
    }
    void addInvite(long id,long from,String name,int kind){
        if(invitations.size()>=32){for(Invite old:new ArrayList<>(invitations.values()))if(old.closed){invitations.values().remove(old);break;}}
        if(invitations.size()>=32){if(from==0)toast("当前邀请太多，请稍后再试");return;}
        Invite i=new Invite();i.host=from;i.name=name;i.kind=kind;i.time=now();invitations.put(id,i);
        TextView t=i.card=c.label(name+" 邀请你玩「"+Match.NAMES[kind]+"」\n点击加入  ·  双人对局",15,INK);
        t.setLineSpacing(c.dp(5),1);t.setMaxWidth((int)(c.getResources().getDisplayMetrics().widthPixels*.82));c.rippleBg(t,HIGH,20);c.pad(t,18,13);
        t.setOnClickListener(v->{if(room!=null&&room.id==id){open();return;}if(room!=null){toast("请先结束当前对局");return;}if(!i.closed&&i.host!=0&&now()-i.time<90000)start(id);else closeCard(id,"邀请已过期");});
        LinearLayout row=c.box(false);row.setGravity(from==0?Gravity.RIGHT:Gravity.LEFT);c.pad(row,0,8);row.addView(t,-2,-2);
        c.emptyPanel.setVisibility(View.GONE);c.history.addView(row,-1,-2);c.trimHistory();c.animateIn(row,190);
        if(from==0||c.followBottom)c.bottom();else c.newMessages.setVisibility(View.VISIBLE);
        c.ui.postDelayed(()->{if(!i.closed&&(room==null||room.id!=id))closeCard(id,"邀请已过期");},90000);
    }
    void closeCard(long id,String reason){Invite i=invitations.get(id);if(i==null)return;i.closed=true;i.card.setOnClickListener(null);i.card.setText(Match.NAMES[i.kind]+"  ·  "+reason);i.card.setAlpha(.72f);}
    void start(long id){
        Invite i=invitations.get(id);if(i==null||i.closed||room!=null||c.lan==null)return;
        room=new Match.Room(c.lan::game,id,i.kind,i.host,i.name,random.nextLong(),now());
        selected=-1;refresh();tick.run();open();
    }
    void receive(long from,String name,long id,String msg){
        if(msg.matches("I:([0-3]|4b)")){
            if(!invitations.containsKey(id)&&room==null)c.preserveComposerForIncoming(()->addInvite(id,from,name,msg.charAt(2)-'0'));
            return;
        }
        Invite i=invitations.get(id);
        if(room==null||room.id!=id){
            if(i!=null&&i.host==from&&(msg.equals("X")||msg.equals("F")))closeCard(id,msg.equals("F")?"已有玩家加入":"已取消");
            if(msg.equals("J")&&c.lan!=null)c.lan.game(from,id,"B");
            if(i!=null&&i.closed&&i.lastPeer==from&&msg.equals(i.lastMove)&&c.lan!=null)c.lan.game(from,id,"A:"+i.lastPly);
            return;
        }
        int before=room.match==null?-1:room.match.ply;String previous=room.waiting;
        room.receive(from,name,msg,now());
        if(room.ended!=null){finish(room.ended);return;}
        if(before!=(room.match==null?-1:room.match.ply)||!Objects.equals(previous,room.waiting)){
            if(i!=null&&msg.startsWith("M:")&&room.match.result>=0){i.lastMove=msg;i.lastPeer=from;i.lastPly=room.match.ply;}
            selected=-1;refresh();
        }
    }
    final Runnable tick=new Runnable(){public void run(){
        if(room==null)return;room.tick(now());if(room.ended!=null){finish(room.ended);return;}
        c.ui.postDelayed(this,450);
    }};
    void disconnect(){if(room!=null)finish("连接已断开");for(long id:invitations.keySet())if(!invitations.get(id).closed)closeCard(id,"已失效");}
    void finish(String reason){
        if(room==null)return;closeCard(room.id,reason);room=null;c.ui.removeCallbacks(tick);
        if(dialog!=null)dialog.dismiss();dialog=null;body=null;toast(reason);
    }
    void leave(){
        Match.Room r=room;if(r==null)return;
        if(r.match!=null&&r.match.result>=0&&r.waiting==null){finish(outcome(r));return;}
        new AlertDialog.Builder(c).setMessage(r.match==null?"取消这次邀请或加入请求？":"退出后本局将结束。仅返回聊天请点「收起」。").setNegativeButton("继续",null).setPositiveButton("退出",(d,w)->{
            if(room!=r)return;r.send("X");for(int delay:new int[]{400,950})c.ui.postDelayed(()->r.send("X"),delay);finish("已退出");
        }).show();
    }
    String outcome(Match.Room r){return r.match.result==2?"平局":r.match.result==r.me?"你赢了":"对方获胜";}
    TextView button(String caption,Runnable run,boolean active){
        TextView v=c.label(caption,14,active?WHITE:INK);v.setGravity(Gravity.CENTER);c.pad(v,10,9);v.setMinHeight(c.dp(46));c.rippleBg(v,active?GREEN:HIGH,17);
        v.setOnClickListener(x->run.run());return v;
    }
    void slot(LinearLayout row,View child){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(c.dp(2),c.dp(3),c.dp(2),c.dp(3));row.addView(child,p);}
    void open(){
        if(room==null||dialog!=null)return;
        Dialog d=dialog=new Dialog(c,android.R.style.Theme_DeviceDefault_NoActionBar);LinearLayout root=c.box(true);root.setBackgroundColor(c.col(BG));c.pad(root,12,10);
        LinearLayout nav=c.box(false);slot(nav,button("收起",d::dismiss,false));int k=room.kind;
        slot(nav,button("玩法",()->new AlertDialog.Builder(c).setTitle(Match.NAMES[k]).setMessage(rules(k)).setPositiveButton("知道了",null).show(),false));slot(nav,button("结束",this::leave,false));root.addView(nav,-1,-2);
        ScrollView sc=new ScrollView(c);body=c.box(true);body.setGravity(Gravity.CENTER_HORIZONTAL);sc.addView(body,-1,-2);root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        d.setContentView(root);d.setOnDismissListener(x->{if(dialog==d){dialog=null;body=null;}});d.show();d.getWindow().setLayout(-1,-1);refresh();
    }
    void note(String text,int size,int color){TextView t=c.label(text,size,color);t.setGravity(Gravity.CENTER);c.pad(t,3,6);t.setLineSpacing(c.dp(3),1);body.addView(t,-1,-2);}
    void refresh(){
        Match.Room r=room;if(r==null)return;Match m=r.match;
        String status=m==null?(r.me==0?"等待朋友加入…":"正在加入…"):m.result!=-1?outcome(r):r.waiting!=null?"同步中…":r.ready()?"轮到你了":"等待对方";
        invitations.get(r.id).card.setText(Match.NAMES[r.kind]+"  ·  "+status+"\n点击返回对局");
        if(body==null)return;body.removeAllViews();note(Match.NAMES[r.kind],23,INK);
        if(m==null){note(status,17,GREEN);note("请双方保持近聊在前台，可收起对局继续聊天。",14,MUTED);return;}
        String side=r.kind==0?(r.me==0?"黑子":"白子"):r.kind==1?(r.me==0?"红方":"黑方"):r.kind==2?(r.me==0?"白方":"黑方"):(r.me==0?"一方":"二方");
        note("你 · "+side+"    对手 · "+r.other,14,MUTED);
        note(status+(m.chess!=null&&m.result==-1&&m.chess.check()?"  ·  将军":""),18,INK);
        if(m.party!=null)note(m.party.status(),14,MUTED);
        if(r.kind<4)body.addView(new Board(r),-1,-2);
        if(r.kind==3){
            Party p=m.party;LinearLayout planes=c.box(false);
            for(int n=0;n<4;n++){int action=n,pos=p.position(r.me,n);String loc=pos<0?"基地":pos==999?"抵达":pos>=p.track?"终点道"+(pos-31):"第"+pos+"格";
                TextView b=action((n+1)+" 号\n"+loc,action);slot(planes,b);}
            body.addView(planes,-1,-2);body.addView(action(p.dice==0?"掷骰子":"选择飞机",4),-1,-2);
        }else if(r.kind==4)cards(r);
        else note(m.ply+" 手  ·  "+(r.kind==0?"点交叉点落子":"点选棋子后，点高亮位置走棋"),13,MUTED);
    }
    TextView action(String text,int a){boolean ok=room.ready()&&room.match.party.allowed(a);TextView b=button(text,()->move(a,0,0),ok);b.setEnabled(ok);b.setAlpha(ok?1:.62f);return b;}
    final int[] colors={0xffaf3952,0xff285bb1,0xff087765,0xff7951a6};
    void cards(Match.Room r){Party p=r.match.party;int top=p.top();
        TextView face=c.label(p.cardName(top),24,INK);face.setTextColor(Color.WHITE);face.setGravity(Gravity.CENTER);face.setBackground(c.pill(colors[p.color(top)],19));body.addView(face,c.dp(128),c.dp(96));
        note("你的手牌 · 点亮色牌打出",14,INK);int[] hand=p.cards(r.me);LinearLayout row=null;
        for(int i=0;i<hand.length;i++){
            if(i%4==0){row=c.box(false);body.addView(row,-1,-2);}
            final int index=i,ply=r.match.ply;
            TextView card=action(p.cardName(hand[i]),i);card.setTextColor(Color.WHITE);
            if(p.wild(hand[i])){
                card.setBackground(c.pill(0xff303544,12));
                card.setOnClickListener(v->new AlertDialog.Builder(c).setTitle("选择下一种颜色").setItems(new String[]{"红","蓝","绿","紫"},(d,k)->{if(room==r&&r.match.ply==ply)move(index,k,0);}).setNegativeButton("取消",null).show());
            }else card.setBackground(c.pill(colors[p.color(hand[i])],12));
            card.setMinHeight(c.dp(68));card.setAlpha(card.isEnabled()?1f:.38f);slot(row,card);
        }
        body.addView(action("摸一张",99),-1,-2);
    }
    void move(int a,int b,int p){if(room!=null&&room.play(a,b,p)){selected=-1;refresh();}}
    final class Board extends View {
        final Match.Room r;final Match m;final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        final int w,h;float step,ox,oy;
        Board(Match.Room r){super(c);this.r=r;m=r.match;w=m.chess==null?(r.kind==0?15:9):m.chess.w;h=m.chess==null?w:m.chess.h;setContentDescription(Match.NAMES[r.kind]+"棋盘");setClickable(true);}
        protected void onMeasure(int ws,int hs){int width=MeasureSpec.getSize(ws);setMeasuredDimension(width,Math.min(c.dp(520),width*h/w));}
        void circle(Canvas g,float x,float y,float radius,int color){pen.setColor(color);g.drawCircle(x,y,radius,pen);}
        void text(Canvas g,String t,float x,float y,float size,int color){pen.setColor(color);pen.setTextAlign(Paint.Align.CENTER);pen.setTextSize(size);g.drawText(t,x,y-(pen.ascent()+pen.descent())/2,pen);}
        int index(int i){return r.me==1&&m.chess!=null?w*h-1-i:i;}
        float x(int i){return ox+step*(i%w+.5f);}float y(int i){return oy+step*(i/w+.5f);}
        protected void onDraw(Canvas g){
            step=Math.min(getWidth()/(float)w,getHeight()/(float)h);ox=(getWidth()-step*w)/2;oy=(getHeight()-step*h)/2;
            if(r.kind==3){flight(g);return;}
            int dark=0xff34291e,accent=0xff05765e;
            pen.setColor(0xfff3d39f);g.drawRoundRect(ox,oy,ox+step*w,oy+step*h,12,12,pen);
            if(r.kind!=2){pen.setColor(0xff916533);pen.setStrokeWidth(Math.max(1,step*.024f));
                for(int i=0;i<w;i++)g.drawLine(x(i),y(0),x(i),y(w*h-1),pen);
                for(int i=0;i<h;i++)g.drawLine(x(0),y(i*w),x(w-1),y(i*w),pen);
                if(r.kind==1){pen.setColor(0xfff3d39f);g.drawRect(x(0)+2,y(36)+2,x(8)-2,y(45)-2,pen);text(g,"楚 河                 汉 界",x(4),oy+step*5,step*.39f,dark);pen.setColor(0xff916533);for(int i:new int[]{0,63}){g.drawLine(x(3),y(i),x(5),y(i+18),pen);g.drawLine(x(5),y(i),x(3),y(i+18),pen);}}
                else for(int a:new int[]{3,7,11})for(int b:new int[]{3,7,11})circle(g,x(a),y(b*w),step*.105f,dark);
            }
            for(int j=0;j<w*h;j++){
                int i=index(j);float x=x(j),y=y(j);
                if(r.kind==0){if(m.stones[i]!=0){circle(g,x,y,step*.45f,m.stones[i]==1?0xff222330:0xfffffcf3);if(i==m.last||m.line.contains(i))circle(g,x,y,step*.14f,0xfff45d42);}continue;}
                if(r.kind==2){pen.setColor((j%w+j/w)%2==0?0xfff3e8cf:0xff8dab98);g.drawRect(x-step/2,y-step/2,x+step/2+.5f,y+step/2+.5f,pen);}
                if(i==m.last||i==m.origin||i==selected)circle(g,x,y,.50f*step,i==selected?accent:0xffe9ab32);
                int player=m.chess.owner(i);
                if(player!=-1){
                    circle(g,x,y,step*.42f,r.kind==2&&player==1?0xff26333b:0xfffff7df);
                    text(g,m.chess.piece(i),x,y,step*(r.kind==1?.57f:.72f),r.kind==1?(player==0?0xffaf2a21:dark):(player==0?dark:Color.WHITE));
                }
                if(selected>=0&&m.chess.legal(selected,i))circle(g,x,y+(player<0?0:step*.32f),step*.14f,accent);
            }
        }
        int tile(int p){return p<8?p:p<16?8+9*(p-8):p<24?80-(p-16):72-9*(p-24);}
        void flight(Canvas g){Party p=m.party;
            for(int i=0;i<32;i++){int j=tile(i);circle(g,x(j),y(j),step*.45f,i%8==4?0xffffd27c:0xffe0e6ee);text(g,""+i,x(j),y(j),step*.32f,0xff27354a);}
            for(int side=0;side<2;side++){
                int color=colors[side];
                for(int j=0;j<4;j++){int t=side==0?10+9*j:70-9*j;circle(g,x(t),y(t),step*.38f,(color&0xffffff)|0x55000000);}
                text(g,(side==0?"一方 · 红":"二方 · 蓝"),x(side==0?5:3),y(side==0?18:54),step*.42f,c.col(INK));
                for(int j=0;j<4;j++){int v=p.position(side,j);if(v<0||v==999)continue;int t=v<32?tile(v):side==0?10+9*(v-32):70-9*(v-32);
                    int count=0;for(int a=0;a<4;a++)if(p.position(side,a)==v)count++;
                    circle(g,x(t),y(t),step*.46f,color);text(g,count>1?"×"+count:""+(j+1),x(t),y(t),step*.46f,Color.WHITE);
                }
            }
        }
        public boolean onTouchEvent(MotionEvent e){
            if(e.getAction()!=MotionEvent.ACTION_UP||!r.ready()||room!=r||r.kind==3||step<=0)return true;
            performClick();int a=(int)Math.floor((e.getX()-ox)/step),b=(int)Math.floor((e.getY()-oy)/step);if(a<0||b<0||a>=w||b>=h)return true;
            int i=index(b*w+a);if(r.kind==0){move(i,0,0);return true;}
            if(m.chess.owner(i)==r.me){selected=selected==i?-1:i;invalidate();return true;}
            int start=selected;if(start<0||!m.chess.legal(start,i))return true;
            if(m.chess.promotes(start,i))new AlertDialog.Builder(c).setTitle("兵升变").setItems(new String[]{"后","车","象","马"},(d,p)->{if(room==r)move(start,i,p);}).show();else move(start,i,0);
            return true;
        }
        public boolean performClick(){super.performClick();return true;}
    }
}
