package chat.near.lan;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;

/** Material-style interactive HSV square and hue rail. */
final class ColorPickerView extends View {
    interface Listener { void changed(int color); }
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF sv=new RectF(),hue=new RectF();
    private float h=158,s=.60f,v=.42f;
    private Listener listener;
    private boolean touchingHue;
    private int border=0xff8a918b;
    ColorPickerView(Context context){super(context);setMinimumHeight(dp(190));setContentDescription("颜色调色盘。上方区域调整饱和度和明度，下方色带调整色相。");setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);}
    private int dp(float value){return (int)(value*getResources().getDisplayMetrics().density+.5f);}
    void setListener(Listener l){listener=l;}
    void setColor(int color,boolean notify){float[] hsv=new float[3];Color.colorToHSV(color,hsv);h=hsv[0];s=hsv[1];v=hsv[2];invalidate();if(notify&&listener!=null)listener.changed(Color.HSVToColor(new float[]{h,s,v}));}
    @Override protected void onSizeChanged(int width,int height,int oldWidth,int oldHeight){float pad=dp(2);sv.set(pad,pad,width-pad,height-dp(43));hue.set(pad,height-dp(33),width-pad,height-dp(13));}
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        float radius=dp(13);int chosen=Color.HSVToColor(new float[]{h,1,1});
        paint.setShader(null);paint.setColor(chosen);canvas.drawRoundRect(sv,radius,radius,paint);
        paint.setShader(new LinearGradient(sv.left,sv.top,sv.right,sv.top,Color.WHITE,Color.TRANSPARENT,Shader.TileMode.CLAMP));canvas.drawRoundRect(sv,radius,radius,paint);
        paint.setShader(new LinearGradient(0,sv.top,0,sv.bottom,Color.TRANSPARENT,Color.BLACK,Shader.TileMode.CLAMP));canvas.drawRoundRect(sv,radius,radius,paint);paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(1));paint.setColor(border);canvas.drawRoundRect(sv,radius,radius,paint);paint.setStyle(Paint.Style.FILL);
        int steps=72;float width=hue.width()/steps;for(int i=0;i<steps;i++){paint.setColor(Color.HSVToColor(new float[]{i*360f/steps,1,1}));canvas.drawRect(hue.left+i*width,hue.top,hue.left+(i+1)*width+.5f,hue.bottom,paint);}
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(1.5f));paint.setColor(border);canvas.drawRoundRect(hue,dp(8),dp(8),paint);
        float x=sv.left+s*sv.width(),y=sv.bottom-v*sv.height();paint.setColor(Color.WHITE);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(3));canvas.drawCircle(x,y,dp(8),paint);paint.setStyle(Paint.Style.FILL);paint.setColor(Color.BLACK);canvas.drawCircle(x,y,dp(5),paint);paint.setStyle(Paint.Style.STROKE);paint.setColor(Color.WHITE);paint.setStrokeWidth(dp(1.5f));canvas.drawCircle(x,y,dp(4),paint);paint.setStyle(Paint.Style.FILL);
        float hx=hue.left+(h/360f)*hue.width();paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(2.5f));paint.setColor(Color.WHITE);canvas.drawCircle(hx,hue.centerY(),dp(9),paint);paint.setStyle(Paint.Style.FILL);paint.setColor(Color.BLACK);canvas.drawCircle(hx,hue.centerY(),dp(5),paint);paint.setStyle(Paint.Style.STROKE);paint.setColor(Color.WHITE);paint.setStrokeWidth(dp(1));canvas.drawCircle(hx,hue.centerY(),dp(4),paint);paint.setStyle(Paint.Style.FILL);
    }
    @Override public boolean onTouchEvent(MotionEvent event){
        float x=Math.max(0,Math.min(getWidth(),event.getX())),y=event.getY();
        switch(event.getActionMasked()){
            case MotionEvent.ACTION_DOWN:touchingHue=hue.contains(x,y);getParent().requestDisallowInterceptTouchEvent(true);setFromTouch(x,y);return true;
            case MotionEvent.ACTION_MOVE:if(touchingHue||sv.contains(x,y))setFromTouch(x,y);return true;
            case MotionEvent.ACTION_UP:if(touchingHue||sv.contains(x,y)){setFromTouch(x,y);performClick();}getParent().requestDisallowInterceptTouchEvent(false);return true;
            case MotionEvent.ACTION_CANCEL:getParent().requestDisallowInterceptTouchEvent(false);return true;
            default:return true;
        }
    }
    private void setFromTouch(float x,float y){
        if(touchingHue){h=Math.max(0,Math.min(359.9f,(x-hue.left)/Math.max(1,hue.width())*360));}
        else if(sv.contains(x,y)){s=Math.max(0,Math.min(1,(x-sv.left)/Math.max(1,sv.width())));v=1-Math.max(0,Math.min(1,(y-sv.top)/Math.max(1,sv.height())));}
        invalidate();if(listener!=null)listener.changed(Color.HSVToColor(new float[]{h,s,v}));
    }
    @Override public boolean performClick(){super.performClick();return true;}
}
