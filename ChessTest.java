package chat.near.lan;

import java.util.Arrays;
import static chat.near.lan.Chess.*;

public final class ChessTest {
    private static void ok(boolean condition,String label){if(!condition)throw new AssertionError(label);}
    private static Chess setup(boolean cn,int... pairs){
        Chess game=new Chess(cn);Arrays.fill(game.board,0);game.rights=0;
        for(int i=0;i<pairs.length;i+=2)game.board[pairs[i]]=pairs[i+1];
        return game;
    }
    private static void play(Chess game,int... moves){
        for(int i=0;i<moves.length;i+=2)ok(game.move(moves[i],moves[i+1],0),"illegal: "+moves[i]+" -> "+moves[i+1]);
    }
    private static int mobility(Chess game){
        int total=0;
        for(int a=0;a<game.w*game.h;a++)for(int b=0;b<game.w*game.h;b++)if(game.legal(a,b))total++;
        return total;
    }
    private static void western(){
        Chess g=new Chess(false);int[] initial=g.board.clone();
        ok(g.w==8&&g.h==8&&g.turn==0&&g.result==-1&&g.owner(56)==0&&g.owner(0)==1&&g.owner(32)==-1,"western layout");
        ok(g.piece(60).equals("♚")&&g.piece(4).equals("♚")&&g.piece(32).isEmpty(),"glyphs");
        ok(!g.legal(-1,0)&&!g.legal(48,64)&&!g.move(8,16,0)&&!g.legal(56,56),"bounds and turns");
        ok(mobility(g)==20&&Arrays.equals(initial,g.board)&&g.rights==15,"initial mobility / rollback");
        play(g,53,45,12,28,54,38,3,39);
        ok(g.check()&&g.result==1&&!g.move(48,40,0),"Fool's mate");
        g=new Chess(false);play(g,52,36,8,16,36,28,11,27);
        ok(g.legal(28,19)&&g.board[27]==-PAWN,"en passant preview");play(g,28,19);
        ok(g.board[27]==0&&g.board[19]==PAWN,"en passant capture");
        g=new Chess(false);play(g,52,36,8,16,36,28,11,27,48,40,9,17);ok(!g.legal(28,19),"en passant expires");
        g=setup(false,60,KING,4,-ROOK,0,-KING,28,PAWN,27,-PAWN);g.ep=19;
        ok(!g.legal(28,19),"en passant cannot expose king");
        g=setup(false,60,KING,63,ROOK,56,ROOK,4,-KING,0,-ROOK);g.rights=15;
        ok(g.legal(60,62)&&g.legal(60,58),"castling preview");play(g,60,62,4,2);
        ok(g.board[61]==ROOK&&g.board[3]==-ROOK&&g.rights==0,"both castling directions");
        g=setup(false,60,KING,63,ROOK,5,-ROOK,0,-KING);g.rights=3;
        ok(!g.legal(60,62),"castle through check");g.board[5]=0;g.board[4]=-ROOK;
        ok(g.check()&&!g.legal(60,62),"castle while checked");g.board[4]=0;g.board[6]=-ROOK;
        ok(!g.legal(60,62),"castle into check");
        g=setup(false,60,KING,63,ROOK,0,-KING);g.rights=2;play(g,63,55,0,8,55,63,8,0);
        ok(!g.legal(60,62),"rook return does not restore rights");
        for(int p=0;p<4;p++){
            g=setup(false,60,KING,7,-KING,8,PAWN);
            ok(g.promotes(8,0)&&g.move(8,0,p)&&g.board[0]==QUEEN+p,"promotion "+p);
            if(p>=2)ok(g.result==2,"lone minor draw");
        }
        g=setup(false,0,-KING,18,KING,26,QUEEN);play(g,26,17);
        ok(!g.check()&&g.result==2,"western stalemate");
        g=new Chess(false);for(int i=0;i<2;i++)play(g,62,45,6,21,45,62,21,6);
        ok(g.result==2,"threefold draw");
    }
    private static void eastern(){
        Chess g=new Chess(true);int[] initial=g.board.clone();
        ok(g.w==9&&g.h==10&&g.piece(85).equals("帅")&&g.piece(4).equals("将"),"Chinese layout");
        ok(mobility(g)==44&&Arrays.equals(initial,g.board),"Chinese opening mobility");
        ok(g.legal(64,1)&&!g.legal(64,19)&&g.legal(64,55),"cannon jump and slide");
        ok(!g.legal(54,55)&&g.legal(54,45)&&!g.legal(54,63),"pawn before crossing");
        ok(g.legal(83,63)&&g.legal(83,67),"elephant diagonal");
        g.board[75]=PAWN;ok(!g.legal(83,67),"elephant eye");g.board[75]=0;
        ok(g.legal(84,76)&&!g.legal(84,74),"advisor palace");
        ok(!g.legal(85,67)&&g.legal(85,76),"general one step");
        g=setup(true,85,KING,4,-KING,49,ROOK);
        ok(!g.check()&&!g.legal(49,48)&&g.legal(49,40)&&!g.legal(49,4),"facing generals and no king captures");
        g.board[49]=0;ok(g.check()&&g.legal(85,84),"flying general check");
        g=setup(true,85,KING,3,-KING,40,PAWN,47,BISHOP,82,KNIGHT,73,PAWN);
        ok(g.legal(40,39)&&!g.legal(40,49),"crossed pawn");
        ok(!g.legal(47,27),"elephant river");
        ok(!g.legal(82,63),"horse leg");g.board[73]=0;ok(g.legal(82,63),"horse leg open");
        g=setup(true,85,KING,4,-KING,40,PAWN,18,ROOK,21,ROOK,23,ROOK);
        play(g,18,9);ok(!g.check()&&g.result==0,"Chinese stalemate loses");
        g=setup(true,85,KING,4,-KING,40,PAWN,18,ROOK,12,ROOK,14,ROOK);
        play(g,18,0);ok(g.check()&&g.result==0,"Chinese mate");
    }
    public static void main(String[] args){western();eastern();System.out.println("ChessTest OK: western and Chinese chess");}
}
