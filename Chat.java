package chat.near.lan;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.*;
import android.net.wifi.WifiManager;
import android.content.pm.ShortcutInfo;
import android.graphics.drawable.Icon;
import android.text.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.text.SimpleDateFormat;

public class Chat extends Activity {
    final Games games=new Games(this);
    static final int GREEN=R.color.md3_primary, INK=R.color.md3_on_surface, MUTED=R.color.md3_on_surface_variant;
    static final int BG=R.color.md3_surface, CONTAINER=R.color.md3_surface_low, HIGH=R.color.md3_surface_high, WHITE=R.color.md3_on_primary;
    static final int RADIUS_CARD=26, RADIUS_BUBBLE=22;
    static final long DURATION_MESSAGE=190,DURATION_STATUS=140;
    final Handler ui=new Handler(Looper.getMainLooper());
    final Map<Long,TextView> pending=new HashMap<>();
    final Map<TextView,String> messageBase=new HashMap<>();
    boolean followBottom=true;
    static final int PICK_IMAGE=81,PICK_ICON=82;
    static final int PICK_FILE_TO_SEND=83,SAVE_INCOMING_FILE=84,PICK_WALLPAPER=85;
    LinearLayout history;ScrollView scroll; TextView state,nick,empty,send,newMessages;EditText input;View picture,emptyPanel;
    String name,route; Lan lan; int others;long seq=new Random().nextLong();
    static final class IncomingFile {final long peer,id,size;final String sender,name;IncomingFile(long peer,long id,long size,String sender,String name){this.peer=peer;this.id=id;this.size=size;this.sender=sender;this.name=name;}}
    final Map<Long,IncomingFile> incomingFiles=new HashMap<>();
    final Map<Long,TextView> fileStatuses=new HashMap<>();
    long pendingSaveId;
    FrameLayout chatBody;
    ImageView wallpaperView;
    android.graphics.drawable.Drawable wallpaper;
    static final String WALLPAPER_FILE="near-chat-wallpaper.jpg";
    WifiManager.MulticastLock lock;
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    int col(int id){
        boolean night=(getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;
        if(id==R.color.md3_primary)return night?ThemePalette.darkPrimary():ThemePalette.primary;
        if(id==R.color.md3_on_primary)return night?ThemePalette.darkOnPrimary():ThemePalette.onPrimary;
        if(id==R.color.md3_ripple)return ThemePalette.primary&0x00ffffff|0x33000000;
        int base=getColor(id);
        if(id==R.color.md3_surface_low||id==R.color.md3_surface_high||id==R.color.md3_surface_highest)return tint(base,col(R.color.md3_primary),night?.13:.065);
        return base;
    }
    int tint(int base,int accent,double amount){return Color.rgb((int)(Color.red(base)*(1-amount)+Color.red(accent)*amount),(int)(Color.green(base)*(1-amount)+Color.green(accent)*amount),(int)(Color.blue(base)*(1-amount)+Color.blue(accent)*amount));}
    LinearLayout box(boolean vertical){LinearLayout b=new LinearLayout(this);b.setOrientation(vertical?1:0);return b;}
    TextView label(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(col(color));t.setTag(R.id.palette_text_role,color);return t;}
    GradientDrawable pill(int color,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;}
    GradientDrawable shape(int color,int radius){GradientDrawable g=pill(col(color),radius);return g;}
    RippleDrawable ripple(int color,int radius){return new RippleDrawable(android.content.res.ColorStateList.valueOf(col(R.color.md3_ripple)),shape(color,radius),pill(Color.WHITE,radius));}
    void bg(View v,int role,int radius){v.setTag(R.id.palette_background_role,role);v.setTag(R.id.palette_background_radius,radius);v.setBackground(shape(role,radius));}
    void rippleBg(View v,int role,int radius){v.setTag(R.id.palette_ripple,Boolean.TRUE);bg(v,role,radius);v.setBackground(ripple(role,radius));}
    void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    boolean reduceMotion(){try{return android.provider.Settings.Global.getFloat(getContentResolver(),"animator_duration_scale",1f)==0f;}catch(Exception ignored){return false;}}
    void animateIn(View view,long duration){if(reduceMotion())return;view.setAlpha(0f);view.setTranslationY(dp(8));view.animate().alpha(1f).translationY(0).setDuration(duration).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();}
    void animateStatus(TextView view,String value){String base=messageBase.get(view);if(base==null){view.setText(value);return;}view.setText(base+"  ·  "+value);if(!reduceMotion()){view.setAlpha(.65f);view.animate().alpha(1f).setDuration(150).start();}}
    boolean composerImeVisible(){
        if(android.os.Build.VERSION.SDK_INT>=30){android.view.WindowInsets insets=getWindow().getDecorView().getRootWindowInsets();if(insets!=null)return insets.isVisible(android.view.WindowInsets.Type.ime());}
        android.graphics.Rect visible=new android.graphics.Rect();getWindow().getDecorView().getWindowVisibleDisplayFrame(visible);return getResources().getDisplayMetrics().heightPixels-visible.bottom>dp(160);
    }
    void preserveComposerForIncoming(Runnable updateUi){
        boolean focused=input!=null&&input.hasFocus();boolean showIme=focused&&composerImeVisible();updateUi.run();if(!focused)return;
        View decor=getWindow().getDecorView();decor.post(()->{if(isFinishing()||isDestroyed()||input==null||input.getWindowToken()==null||!decor.hasWindowFocus())return;if(!input.hasFocus())input.requestFocus();if(showIme){InputMethodManager manager=(InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);if(manager!=null)manager.showSoftInput(input,InputMethodManager.SHOW_IMPLICIT);}});
    }
    AlertDialog confirm;
    View rootView;
    EditText hexValue;
    void update(){boolean ok=others>0;boolean text=ok&&!input.getText().toString().trim().isEmpty();send.setEnabled(text);send.setAlpha(text?1f:0.44f);picture.setEnabled(ok);picture.setAlpha(ok?1f:0.44f);if(confirm!=null&&confirm.isShowing())confirm.getButton(-1).setEnabled(ok);}
    void showState(int n){
        String next=n==-2?"请连接 Wi-Fi":n<0?"连接失败，正在重试":n==0?"正在寻找同伴…":"局域网群聊  ·  "+(n+1)+" 人在线";
        boolean changed=state==null||!next.contentEquals(state.getText());others=n;update();state.setTextColor(col(n>0?GREEN:MUTED));state.setText(next);if(changed&&state!=null&&!reduceMotion()){state.setAlpha(.78f);state.animate().alpha(1f).setDuration(DURATION_STATUS).start();}
        empty.setText(n>0?"已在同一个聊天室\n发条消息，打个招呼吧":"让朋友连上同一 Wi-Fi 并打开近聊\n这里的消息仅在前台收发");
        if(statusDot!=null){statusDot.setBackground(pill(col(n>0?GREEN:n<0?R.color.md3_error:R.color.md3_outline),12));if(changed&&!reduceMotion())statusDot.animate().scaleX(1.22f).scaleY(1.22f).setDuration(140).withEndAction(()->statusDot.animate().scaleX(1f).scaleY(1f).setDuration(140).start()).start();}
    }
    View statusDot;
    public void onCreate(Bundle saved){
        super.onCreate(saved);
        ThemePalette.load(this);
        boolean dark=(getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;
        getWindow().setStatusBarColor(col(BG));getWindow().setNavigationBarColor(col(BG));
        getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        name=getPreferences(0).getString("nick","小岛"+(1000+new Random().nextInt(9000)));save();
        FrameLayout rootFrame=new FrameLayout(this);rootFrame.setBackgroundColor(col(BG));rootFrame.setTag(R.id.palette_background_role,BG);LinearLayout root=box(true);root.setBackgroundColor(Color.TRANSPARENT);rootFrame.addView(root,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout bar=box(false),titles=box(true);bar.setBackgroundColor(col(BG));bar.setTag(R.id.palette_background_role,BG);bar.setGravity(Gravity.CENTER_VERTICAL);pad(bar,20,10);bar.setElevation(dp(1));
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.ic_chat);logo.setTag(R.id.palette_icon_role,Boolean.TRUE);logo.setColorFilter(col(GREEN));logo.setContentDescription("近聊");LinearLayout.LayoutParams logoLp=new LinearLayout.LayoutParams(dp(42),dp(42));logoLp.rightMargin=dp(12);bar.addView(logo,logoLp);
        TextView title=label("近聊",24,INK);title.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));titles.addView(title);
        LinearLayout online=box(false);online.setGravity(Gravity.CENTER_VERTICAL);statusDot=new View(this);statusDot.setTag(R.id.palette_status_dot,Boolean.TRUE);statusDot.setBackground(pill(col(R.color.md3_outline),12));LinearLayout.LayoutParams dot=new LinearLayout.LayoutParams(dp(7),dp(7));dot.rightMargin=dp(6);online.addView(statusDot,dot);state=label("",12,MUTED);online.addView(state);titles.addView(online);
        LinearLayout actions=box(false);actions.setGravity(Gravity.CENTER_VERTICAL);
        TextView play=label("游戏",14,GREEN);play.setGravity(Gravity.CENTER);rippleBg(play,CONTAINER,24);play.setOnClickListener(v->games.menu());actions.addView(play,dp(48),dp(48));
        FrameLayout settings=new FrameLayout(this);settings.setFocusable(false);settings.setFocusableInTouchMode(false);rippleBg(settings,CONTAINER,24);settings.setContentDescription("外观设置：主题配色、壁纸和快捷方式图标");settings.setOnClickListener(v->appearance());ImageView settingsGlyph=new ImageView(this);settingsGlyph.setTag(R.id.palette_icon_role,Boolean.TRUE);settingsGlyph.setImageResource(R.drawable.ic_settings);settingsGlyph.setColorFilter(col(GREEN));settingsGlyph.setScaleType(ImageView.ScaleType.CENTER_INSIDE);FrameLayout.LayoutParams settingsIconLp=new FrameLayout.LayoutParams(-1,-1);settingsIconLp.setMargins(dp(12),dp(12),dp(12),dp(12));settings.addView(settingsGlyph,settingsIconLp);actions.addView(settings,new LinearLayout.LayoutParams(dp(48),dp(48)));
        nick=label(name+"  ›",14,GREEN);nick.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));rippleBg(nick,CONTAINER,24);pad(nick,12,0);nick.setGravity(Gravity.CENTER);nick.setMinimumHeight(dp(48));nick.setMinWidth(dp(48));nick.setMaxWidth(dp(134));nick.setSingleLine();nick.setEllipsize(TextUtils.TruncateAt.END);nick.setOnClickListener(v->rename());nick.setContentDescription("我的昵称："+name+"，点按修改");actions.addView(nick);
        bar.removeView(logo);nick.setMaxWidth(dp(92));state.setSingleLine();state.setEllipsize(TextUtils.TruncateAt.END);pad(bar,14,10);
        bar.addView(titles,new LinearLayout.LayoutParams(0,-2,1));bar.addView(actions);root.addView(bar,-1,-2);
        FrameLayout body=new FrameLayout(this);body.setBackgroundColor(Color.TRANSPARENT);chatBody=body;loadWallpaper();
        LinearLayout placeholder=box(true);placeholder.setGravity(Gravity.CENTER);bg(placeholder,CONTAINER,RADIUS_CARD);pad(placeholder,30,28);placeholder.setElevation(dp(1));emptyPanel=placeholder;
        ImageView chatIcon=new ImageView(this);chatIcon.setImageResource(R.drawable.ic_chat);chatIcon.setTag(R.id.palette_icon_role,Boolean.TRUE);chatIcon.setColorFilter(col(GREEN));LinearLayout.LayoutParams iconLp=new LinearLayout.LayoutParams(dp(52),dp(52));iconLp.bottomMargin=dp(16);placeholder.addView(chatIcon,iconLp);
        TextView welcome=label("附近的人，开始聊天",18,INK);welcome.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));welcome.setGravity(Gravity.CENTER);placeholder.addView(welcome);
        empty=label("",14,MUTED);empty.setGravity(Gravity.CENTER);empty.setLineSpacing(dp(5),1.1f);LinearLayout.LayoutParams emptyLp=new LinearLayout.LayoutParams(-1,-2);emptyLp.topMargin=dp(8);placeholder.addView(empty,emptyLp);
        FrameLayout.LayoutParams placeholderLp=new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER);placeholderLp.setMargins(dp(24),dp(18),dp(24),dp(18));body.addView(placeholder,placeholderLp);
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);scroll.setBackgroundColor(Color.TRANSPARENT);history=box(true);pad(history,18,16);scroll.addView(history,-1,-2);body.addView(scroll,-1,-1);root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        scroll.setOnScrollChangeListener((View v,int x,int y,int oldX,int oldY)->{followBottom=scroll.getChildAt(0).getBottom()-scroll.getHeight()-y<=dp(52);if(followBottom&&newMessages!=null)newMessages.setVisibility(View.GONE);});
        newMessages=label("↓  新消息",13,GREEN);newMessages.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));newMessages.setGravity(Gravity.CENTER);newMessages.setBackground(ripple(CONTAINER,24));newMessages.setPadding(dp(14),dp(8),dp(14),dp(8));newMessages.setVisibility(View.GONE);newMessages.setElevation(dp(5));newMessages.setOnClickListener(v->{newMessages.setVisibility(View.GONE);followBottom=true;bottom();});FrameLayout.LayoutParams newMessagesLp=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);newMessagesLp.bottomMargin=dp(14);body.addView(newMessages,newMessagesLp);
        LinearLayout row=box(false);row.setGravity(Gravity.CENTER_VERTICAL);row.setBackgroundColor(col(BG));row.setTag(R.id.palette_background_role,BG);pad(row,12,8);
        FrameLayout fileButton=new FrameLayout(this);fileButton.setFocusable(false);fileButton.setFocusableInTouchMode(false);rippleBg(fileButton,CONTAINER,24);fileButton.setContentDescription("发送文件，最大约 4 GB");fileButton.setOnClickListener(v->pickFileToSend());ImageView fileGlyph=new ImageView(this);fileGlyph.setImageResource(android.R.drawable.ic_menu_save);fileGlyph.setColorFilter(col(GREEN));fileGlyph.setScaleType(ImageView.ScaleType.CENTER_INSIDE);FrameLayout.LayoutParams fileGlyphLp=new FrameLayout.LayoutParams(-1,-1);fileGlyphLp.setMargins(dp(13),dp(13),dp(13),dp(13));fileButton.addView(fileGlyph,fileGlyphLp);LinearLayout.LayoutParams fileButtonLp=new LinearLayout.LayoutParams(dp(46),dp(48));fileButtonLp.rightMargin=dp(3);row.addView(fileButton,fileButtonLp);
        FrameLayout photoButton=new FrameLayout(this);photoButton.setFocusable(false);photoButton.setFocusableInTouchMode(false);rippleBg(photoButton,CONTAINER,26);photoButton.setContentDescription("选择图片");photoButton.setOnClickListener(v->pickImage());picture=photoButton;ImageView photoGlyph=new ImageView(this);photoGlyph.setImageResource(R.drawable.ic_photo);photoGlyph.setTag(R.id.palette_icon_role,Boolean.TRUE);photoGlyph.setColorFilter(col(GREEN));photoGlyph.setScaleType(ImageView.ScaleType.CENTER_INSIDE);FrameLayout.LayoutParams glyphLp=new FrameLayout.LayoutParams(-1,-1);glyphLp.setMargins(dp(13),dp(13),dp(13),dp(13));photoButton.addView(photoGlyph,glyphLp);LinearLayout.LayoutParams pick=new LinearLayout.LayoutParams(dp(46),dp(48));pick.rightMargin=dp(3);row.addView(photoButton,pick);
        LinearLayout field=box(false);field.setFocusable(false);field.setFocusableInTouchMode(false);field.setGravity(Gravity.CENTER_VERTICAL);bg(field,HIGH,28);
        input=new EditText(this);input.setTextSize(16);input.setTextColor(col(INK));input.setHintTextColor(col(MUTED));input.setTag(R.id.palette_text_role,INK);input.setHint("输入消息…");input.setBackgroundColor(Color.TRANSPARENT);input.setSelectAllOnFocus(false);input.setLongClickable(true);pad(input,16,0);input.setMaxLines(4);input.setMinHeight(dp(52));input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(350)});
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);input.setOnEditorActionListener((v,id,e)->{if(id==EditorInfo.IME_ACTION_SEND){submit();return true;}return false;});
        field.addView(input,new LinearLayout.LayoutParams(0,-2,1));row.addView(field,new LinearLayout.LayoutParams(0,-2,1));
         send=label("发送",14,WHITE);send.setFocusable(false);send.setFocusableInTouchMode(false);send.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));send.setGravity(Gravity.CENTER);rippleBg(send,GREEN,24);send.setOnClickListener(v->submit());LinearLayout.LayoutParams btn=new LinearLayout.LayoutParams(dp(62),dp(48));btn.leftMargin=dp(4);row.addView(send,btn);root.addView(row,-1,-2);
        input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int b,int c){} public void onTextChanged(CharSequence s,int a,int b,int c){update();} public void afterTextChanged(Editable e){}});
        showState(-2);rootView=rootFrame;chatBody=body;setContentView(rootFrame);applyWallpaperView();animateIn(rootFrame,260);
    }
    void save(){getPreferences(0).edit().putString("nick",name).apply();}
    void rename(){
        EditText field=new EditText(this);field.setSingleLine();field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(12)});field.setText(name);field.selectAll();
        LinearLayout wrap=box(true);pad(wrap,22,6);wrap.addView(field,-1,-2);
        new AlertDialog.Builder(this).setTitle("我的昵称").setView(wrap).setNegativeButton("取消",null).setPositiveButton("保存",(dialog,i)->{String s=field.getText().toString().trim();if(!s.isEmpty()){name=s;save();nick.setText(s+"  ›");if(lan!=null)lan.name=s;}}).show();
    }
    void openIconPicker(){Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.setType("image/*");intent.addCategory(Intent.CATEGORY_OPENABLE);intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivityForResult(intent,PICK_ICON);}
    void openWallpaperPicker(){Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.setType("image/*");intent.addCategory(Intent.CATEGORY_OPENABLE);intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivityForResult(intent,PICK_WALLPAPER);}
    java.io.File wallpaperFile(){return new java.io.File(getFilesDir(),WALLPAPER_FILE);}
    void loadWallpaper(){try{java.io.File file=wallpaperFile();if(file.isFile())wallpaper=android.graphics.drawable.Drawable.createFromPath(file.getAbsolutePath());}catch(Exception ignored){wallpaper=null;}}
    void applyWallpaperView(){if(chatBody==null)return;if(wallpaperView==null){wallpaperView=new ImageView(this);wallpaperView.setTag(R.id.wallpaper_view,R.id.wallpaper_view);wallpaperView.setScaleType(ImageView.ScaleType.CENTER_CROP);wallpaperView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);chatBody.addView(wallpaperView,0,new FrameLayout.LayoutParams(-1,-1));}wallpaperView.setImageDrawable(wallpaper);wallpaperView.setVisibility(wallpaper==null?View.GONE:View.VISIBLE);wallpaperView.setAlpha(isNight()?0.30f:0.55f);}
    boolean isNight(){return (getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;}
    void clearChatWallpaper(){wallpaper=null;try{wallpaperFile().delete();}catch(Exception ignored){}applyWallpaperView();}
    void dialogWallpaperHint(){Toast.makeText(this,"聊天壁纸已清除",Toast.LENGTH_SHORT).show();}
    void importWallpaper(Uri uri){
        new Thread(()->{try{byte[] bytes=prepareWallpaper(uri);if(bytes==null)throw new IOException("图片无法处理");java.io.File dest=wallpaperFile(),temp=new java.io.File(getFilesDir(),WALLPAPER_FILE+".tmp");try(FileOutputStream output=new FileOutputStream(temp)){output.write(bytes);output.getFD().sync();}if(dest.exists()&&!dest.delete())throw new IOException("无法更新壁纸");if(!temp.renameTo(dest)){temp.delete();throw new IOException("无法保存壁纸");}Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length);runOnUiThread(()->{wallpaper=bitmap==null?null:new android.graphics.drawable.BitmapDrawable(getResources(),bitmap);applyWallpaperView();Toast.makeText(this,"聊天壁纸已更新",Toast.LENGTH_SHORT).show();});}
            catch(Exception failure){runOnUiThread(()->Toast.makeText(this,"壁纸设置失败，请换一张图片",Toast.LENGTH_LONG).show());}},"near-wallpaper-decode").start();
    }
    byte[] prepareWallpaper(Uri uri)throws IOException{
        BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("open failed");BitmapFactory.decodeStream(in,null,bounds);}
        if(bounds.outWidth<1||bounds.outHeight<1)return null;int sample=1;while(Math.max(bounds.outWidth,bounds.outHeight)/sample>2200)sample*=2;BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=sample;Bitmap source;
        try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("open failed");source=BitmapFactory.decodeStream(in,null,options);}if(source==null)return null;
        try(InputStream in=getContentResolver().openInputStream(uri)){if(in!=null){int orientation=new android.media.ExifInterface(in).getAttributeInt("Orientation",1);Matrix rotation=new Matrix();if(orientation==3||orientation==4)rotation.setRotate(180);else if(orientation==6||orientation==5)rotation.setRotate(90);else if(orientation==8||orientation==7)rotation.setRotate(-90);if(orientation==2||orientation==4||orientation==5||orientation==7)rotation.postScale(-1,1);if(!rotation.isIdentity()){Bitmap corrected=Bitmap.createBitmap(source,0,0,source.getWidth(),source.getHeight(),rotation,true);if(corrected!=source){source.recycle();source=corrected;}}}}catch(IOException ignored){}
        try{float scale=Math.min(1f,2200f/Math.max(source.getWidth(),source.getHeight()));Bitmap fitted=source;if(scale<1)fitted=Bitmap.createScaledBitmap(source,Math.max(1,(int)(source.getWidth()*scale)),Math.max(1,(int)(source.getHeight()*scale)),true);try{ByteArrayOutputStream out=new ByteArrayOutputStream();if(!fitted.compress(Bitmap.CompressFormat.JPEG,87,out))throw new IOException("wallpaper encode failed");return out.toByteArray();}finally{if(fitted!=source)fitted.recycle();}}finally{source.recycle();}
    }
    void appearance(){
        LinearLayout panel=box(true);panel.setPadding(dp(22),dp(8),dp(22),dp(8));
        TextView label=label("主题主色",14,INK);label.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));LinearLayout.LayoutParams heading=new LinearLayout.LayoutParams(-1,-2);heading.bottomMargin=dp(8);panel.addView(label,heading);
        LinearLayout swatches=box(false);swatches.setGravity(Gravity.CENTER_VERTICAL);swatches.setPadding(0,0,0,dp(12));
        ColorPickerView picker=new ColorPickerView(this);picker.setColor(ThemePalette.primary,false);
        int selected=ThemePalette.primary;
        for(int i=0;i<ThemePalette.COLORS.length;i++){
            final int color=ThemePalette.COLORS[i];TextView chip=label("",1,INK);chip.setTag(R.id.palette_chip_color,color);chip.setContentDescription(ThemePalette.NAMES[i]);chip.setMinimumWidth(dp(42));chip.setMinimumHeight(dp(42));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(42),1);lp.setMargins(dp(3),dp(4),dp(3),dp(4));GradientDrawable swatch=pill(color,24);swatch.setStroke(color==selected?dp(3):dp(1),col(color==selected?INK:R.color.md3_outline));chip.setBackground(swatch);
            chip.setOnClickListener(v->{ThemePalette.primary=color;ThemePalette.onPrimary=ThemePalette.contrast(color);hexValue.setText(ThemePalette.hex());picker.setColor(color,false);refreshChips(swatches);applyPalette();});swatches.addView(chip,lp);
        }
        panel.addView(swatches);
        TextView customTitle=label("自定义颜色",13,INK);customTitle.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));LinearLayout.LayoutParams customLp=new LinearLayout.LayoutParams(-1,-2);customLp.bottomMargin=dp(5);panel.addView(customTitle,customLp);
        LinearLayout.LayoutParams pickerLp=new LinearLayout.LayoutParams(-1,dp(205));pickerLp.bottomMargin=dp(8);panel.addView(picker,pickerLp);
        EditText hex=new EditText(this);hexValue=hex;hex.setSingleLine(true);hex.setHint("颜色值，例如 #7656A8");hex.setText(ThemePalette.hex());hex.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);hex.setFilters(new InputFilter[]{new InputFilter.LengthFilter(9)});hex.setTag(R.id.palette_text_role,INK);bg(hex,HIGH,16);pad(hex,14,0);hex.setMinHeight(dp(48));LinearLayout.LayoutParams hexLp=new LinearLayout.LayoutParams(-1,-2);hexLp.bottomMargin=dp(14);panel.addView(hex,hexLp);
        picker.setListener(color->{ThemePalette.primary=color;ThemePalette.onPrimary=ThemePalette.contrast(color);String value=ThemePalette.hex();if(!value.equals(hexValue.getText().toString()))hexValue.setText(value);refreshChips(swatches);applyPalette();});
        hex.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){int color=ThemePalette.parse(s.toString(),Integer.MIN_VALUE);if(color!=Integer.MIN_VALUE){ThemePalette.primary=color;ThemePalette.onPrimary=ThemePalette.contrast(color);picker.setColor(color,false);refreshChips(swatches);applyPalette();}}public void afterTextChanged(Editable e){}});
        TextView wallpaperTitle=label("聊天壁纸",14,INK);wallpaperTitle.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));LinearLayout.LayoutParams wallpaperTitleLp=new LinearLayout.LayoutParams(-1,-2);wallpaperTitleLp.topMargin=dp(8);panel.addView(wallpaperTitle,wallpaperTitleLp);
        TextView wallpaperNote=label("壁纸保存在本机，只铺在聊天内容区域；可以随时更换或清除。",12,MUTED);wallpaperNote.setPadding(0,dp(3),0,dp(5));panel.addView(wallpaperNote);
        LinearLayout wallpaperActions=box(false);wallpaperActions.setGravity(Gravity.CENTER_VERTICAL);TextView chooseWallpaper=label("选择壁纸",14,GREEN);chooseWallpaper.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));chooseWallpaper.setGravity(Gravity.CENTER);rippleBg(chooseWallpaper,CONTAINER,18);chooseWallpaper.setMinHeight(dp(48));chooseWallpaper.setOnClickListener(v->openWallpaperPicker());LinearLayout.LayoutParams chooseLp=new LinearLayout.LayoutParams(0,dp(48),1);chooseLp.rightMargin=dp(8);wallpaperActions.addView(chooseWallpaper,chooseLp);TextView clearWallpaper=label("清除",14,GREEN);clearWallpaper.setGravity(Gravity.CENTER);rippleBg(clearWallpaper,CONTAINER,18);clearWallpaper.setMinHeight(dp(48));clearWallpaper.setOnClickListener(v->{clearChatWallpaper();dialogWallpaperHint();});wallpaperActions.addView(clearWallpaper,new LinearLayout.LayoutParams(dp(68),dp(48)));panel.addView(wallpaperActions);
        TextView iconNote=label("安装图标由系统管理。上传图片后，可生成使用自定义图片的桌面快捷方式。",12,MUTED);iconNote.setPadding(0,dp(10),0,dp(5));panel.addView(iconNote);
        TextView upload=label("上传自定义快捷方式图标",14,GREEN);upload.setGravity(Gravity.CENTER);upload.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));rippleBg(upload,CONTAINER,18);upload.setMinHeight(dp(48));upload.setOnClickListener(v->openIconPicker());panel.addView(upload,new LinearLayout.LayoutParams(-1,dp(48)));
        android.widget.ScrollView scrollPanel=new android.widget.ScrollView(this);scrollPanel.setFillViewport(false);scrollPanel.addView(panel);
        int savedColor=ThemePalette.primary;
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("设置外观").setView(scrollPanel).setNegativeButton("取消",null).setNeutralButton("恢复默认",null).setPositiveButton("保存",null).create();
        dialog.setOnDismissListener(d->{if(!appearanceCommitted){ThemePalette.primary=savedColor;ThemePalette.onPrimary=ThemePalette.contrast(savedColor);applyPalette();}appearanceCommitted=false;});
        dialog.setOnShowListener(d->{appearanceCommitted=false;dialog.getButton(-1).setTextColor(col(GREEN));dialog.getButton(-2).setTextColor(col(GREEN));dialog.getButton(-3).setTextColor(col(GREEN));dialog.getButton(-1).setOnClickListener(v->{int chosen=ThemePalette.parse(hex.getText().toString(),Integer.MIN_VALUE);if(chosen==Integer.MIN_VALUE){hex.setError("请输入有效颜色，例如 #7656A8");return;}ThemePalette.save(this,chosen);applyPalette();appearanceCommitted=true;dialog.dismiss();});dialog.getButton(-3).setOnClickListener(v->{ThemePalette.primary=ThemePalette.COLORS[0];ThemePalette.onPrimary=ThemePalette.contrast(ThemePalette.primary);hex.setText(ThemePalette.hex());picker.setColor(ThemePalette.primary,false);refreshChips(swatches);applyPalette();});});
        dialog.show();android.view.Window window=dialog.getWindow();if(window!=null)window.setLayout(Math.min(getResources().getDisplayMetrics().widthPixels-dp(24),dp(460)),getResources().getDisplayMetrics().heightPixels-dp(96));
    }
    boolean appearanceCommitted;
    void refreshChips(LinearLayout row){for(int i=0;i<row.getChildCount();i++){View view=row.getChildAt(i);Object color=view.getTag(R.id.palette_chip_color);if(!(color instanceof Integer))continue;int c=(Integer)color;GradientDrawable chip=pill(c,24);chip.setStroke(c==ThemePalette.primary?dp(3):dp(1),col(c==ThemePalette.primary?INK:R.color.md3_outline));view.setBackground(chip);}}
    void applyPalette(){
        if(isFinishing()||rootView==null)return;
        getWindow().setStatusBarColor(col(BG));getWindow().setNavigationBarColor(col(BG));
        recolor(rootView);
    }
    void recolor(View view){
        Object text=view.getTag(R.id.palette_text_role);if(text instanceof Integer&&view instanceof TextView){((TextView)view).setTextColor(col((Integer)text));if(view instanceof EditText)((EditText)view).setHintTextColor(col(MUTED));}
        Object background=view.getTag(R.id.palette_background_role);
        if(background instanceof Integer){int role=(Integer)background;Object radius=view.getTag(R.id.palette_background_radius);int r=radius instanceof Integer?(Integer)radius:0;view.setBackground(shape(role,r));if(Boolean.TRUE.equals(view.getTag(R.id.palette_ripple)))view.setBackground(ripple(role,r));}
        if(Boolean.TRUE.equals(view.getTag(R.id.palette_status_dot)))view.setBackground(pill(col(others>0?GREEN:others<0?R.color.md3_error:R.color.md3_outline),12));
        if(view instanceof ImageView&&Boolean.TRUE.equals(view.getTag(R.id.palette_icon_role)))((ImageView)view).setColorFilter(col(GREEN));
        if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++)recolor(group.getChildAt(i));}
    }
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(req==PICK_WALLPAPER&&result==RESULT_OK&&data!=null&&data.getData()!=null){importWallpaper(data.getData());return;}
        if(req==PICK_ICON&&result==RESULT_OK&&data!=null&&data.getData()!=null){Uri uri=data.getData();new Thread(()->{try{byte[] image=prepareShortcutIcon(uri);runOnUiThread(()->previewCustomIcon(image));}catch(Exception error){runOnUiThread(()->Toast.makeText(this,"图片读取失败，请换一张再试",Toast.LENGTH_LONG).show());}},"near-shortcut-image").start();return;}
        if(req==PICK_FILE_TO_SEND&&result==RESULT_OK&&data!=null&&data.getData()!=null){Uri uri=data.getData();try{getContentResolver().takePersistableUriPermission(uri,data.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}prepareFileToSend(uri);return;}
        if(req==SAVE_INCOMING_FILE&&result==RESULT_OK&&data!=null&&data.getData()!=null){Uri uri=data.getData();try{getContentResolver().takePersistableUriPermission(uri,data.getFlags()&Intent.FLAG_GRANT_WRITE_URI_PERMISSION);}catch(Exception ignored){}saveIncomingTo(uri);return;}
        if(req==PICK_IMAGE&&result==RESULT_OK&&data!=null&&data.getData()!=null){Uri uri=data.getData();new Thread(()->{try{byte[] bytes=prepare(uri);runOnUiThread(()->preview(bytes));}catch(Exception e){runOnUiThread(()->Toast.makeText(this,"图片读取失败，请换一张再试",Toast.LENGTH_LONG).show());}},"near-image-prepare").start();}
    }
    byte[] prepareShortcutIcon(Uri uri)throws IOException{
        BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
        try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("无法打开图片");BitmapFactory.decodeStream(in,null,options);}
        if(options.outWidth<=0||options.outHeight<=0)throw new IOException("无法识别图片");
        int sample=1;while(Math.max(options.outWidth,options.outHeight)/sample>1400)sample*=2;BitmapFactory.Options decoded=new BitmapFactory.Options();decoded.inSampleSize=sample;
        Bitmap original;try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("无法打开图片");original=BitmapFactory.decodeStream(in,null,decoded);}
        if(original==null)throw new IOException("无法解码图片");
        try{int side=Math.min(original.getWidth(),original.getHeight());int x=(original.getWidth()-side)/2;int y=Math.max(0,Math.min(original.getHeight()-side,(int)(original.getHeight()*.055f)));Bitmap crop=Bitmap.createBitmap(original,x,y,side,side);try{Bitmap icon=Bitmap.createScaledBitmap(crop,512,512,true);try{ByteArrayOutputStream out=new ByteArrayOutputStream();if(!icon.compress(Bitmap.CompressFormat.PNG,100,out)||out.size()>4*1024*1024)throw new IOException("图片过大");return out.toByteArray();}finally{if(icon!=crop)icon.recycle();}}finally{if(crop!=original)crop.recycle();}}finally{original.recycle();}
    }
    Bitmap customIconBitmap(byte[] data){BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=1;Bitmap bitmap=BitmapFactory.decodeByteArray(data,0,data.length,options);if(bitmap==null)return null;if(bitmap.getWidth()>512||bitmap.getHeight()>512){Bitmap scaled=Bitmap.createScaledBitmap(bitmap,512,512,true);if(scaled!=bitmap)bitmap.recycle();return scaled;}return bitmap;}
    void previewCustomIcon(byte[] image){
        if(isFinishing()||isDestroyed())return;Bitmap bitmap=customIconBitmap(image);if(bitmap==null){Toast.makeText(this,"这张图片无法显示",Toast.LENGTH_LONG).show();return;}
        ImageView view=new ImageView(this);view.setImageBitmap(bitmap);view.setScaleType(ImageView.ScaleType.CENTER_CROP);view.setBackground(pill(col(R.color.md3_surface_low),24));view.setClipToOutline(true);FrameLayout frame=new FrameLayout(this);frame.addView(view,new FrameLayout.LayoutParams(dp(208),dp(208),Gravity.CENTER));
        new AlertDialog.Builder(this).setTitle("预览桌面快捷方式").setMessage("图片已按上部构图裁成方形，只会作为桌面快捷方式图标，不会替换系统管理的应用图标。点按创建后，请按系统提示确认添加。")
            .setView(frame).setNegativeButton("取消",null).setPositiveButton("创建快捷方式",(d,w)->addCustomShortcut(image)).show();
    }
    void addCustomShortcut(byte[] image){
        try{Bitmap bitmap=customIconBitmap(image);if(bitmap==null)throw new IOException("图片无法显示");Intent launch=new Intent(this,Chat.class);launch.setAction(Intent.ACTION_VIEW);launch.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
            String id="near-custom-"+Integer.toHexString(Arrays.hashCode(image));ShortcutInfo shortcut=new ShortcutInfo.Builder(this,id).setShortLabel("近聊").setLongLabel("近聊（自定义图标）").setIcon(Icon.createWithBitmap(bitmap)).setIntent(launch).build();
            android.content.pm.ShortcutManager manager=getSystemService(android.content.pm.ShortcutManager.class);
            if(manager==null||!manager.isRequestPinShortcutSupported()){Toast.makeText(this,"当前桌面暂不支持添加固定快捷方式；图片仍可在外观设置中重新选择",Toast.LENGTH_LONG).show();return;}
            if(manager.requestPinShortcut(shortcut,null)){Toast.makeText(this,"已向桌面发出添加请求，请在系统提示中确认",Toast.LENGTH_LONG).show();}
            else Toast.makeText(this,"系统未接受添加请求，请稍后重试",Toast.LENGTH_LONG).show();
        }catch(Exception e){Toast.makeText(this,"无法创建快捷方式，请重新选择图片",Toast.LENGTH_LONG).show();}
    }
    void bottom(){followBottom=true;if(newMessages!=null)newMessages.setVisibility(View.GONE);scroll.post(()->scroll.scrollTo(0,history.getHeight()));}
    void pickFileToSend(){if(others<1)return;Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.setType("*/*");intent.addCategory(Intent.CATEGORY_OPENABLE);intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(intent,PICK_FILE_TO_SEND);}
    void withLanReady(Runnable operation){waitLanReady(operation,SystemClock.uptimeMillis()+20000);}
    void waitLanReady(Runnable operation,long deadline){
        if(isFinishing()||isDestroyed())return;
        if(lan!=null&&lan.isAlive()&&others>0){operation.run();return;}
        if(SystemClock.uptimeMillis()>=deadline){Toast.makeText(this,"局域网连接尚未恢复，请连接 Wi-Fi 后重试",Toast.LENGTH_LONG).show();return;}
        ui.postDelayed(()->waitLanReady(operation,deadline),200);
    }
    long uriSize(Uri uri){try(android.database.Cursor c=getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.SIZE},null,null,null)){if(c!=null&&c.moveToFirst()&&!c.isNull(0))return c.getLong(0);}catch(Exception ignored){}return -1;}
    String uriName(Uri uri){String result="未命名文件";try(android.database.Cursor c=getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst()&&!c.isNull(0))result=c.getString(0);}catch(Exception ignored){}if(result.length()>180)result=result.substring(0,180);return result;}
    void prepareFileToSend(Uri uri){long size=uriSize(uri);if(size<0){Toast.makeText(this,"无法读取文件大小，请换一个本地文件",Toast.LENGTH_LONG).show();return;}if(size>Lan.MAX_FILE){Toast.makeText(this,"单个文件上限为 4 GiB",Toast.LENGTH_LONG).show();return;}String fileName=uriName(uri);if(fileName.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>120){Toast.makeText(this,"文件名太长，请先重命名后再发送",Toast.LENGTH_LONG).show();return;}try(InputStream stream=getContentResolver().openInputStream(uri)){if(stream==null){Toast.makeText(this,"文件无法读取",Toast.LENGTH_LONG).show();return;}}catch(IOException e){Toast.makeText(this,"无法读取该文件",Toast.LENGTH_LONG).show();return;}new AlertDialog.Builder(this).setTitle("发送文件？").setMessage(fileName+"\n"+formatSize(size)+"\n通过局域网发送，单文件上限 4 GiB。文件内容不会一次性载入内存。")
            .setNegativeButton("取消",null).setPositiveButton("发送",(dialog,which)->{long id=++seq;TextView status=addFile(null,fileName,size,"正在邀请同伴");fileStatuses.put(id,status);withLanReady(()->{if(lan==null){status.setText(status.getText()+" · 连接中断");return;}lan.sendFile(id,fileName,size,()->getContentResolver().openInputStream(uri));});}).show();}
    void saveIncomingTo(Uri destination){IncomingFile file=incomingFiles.get(pendingSaveId);if(file==null){Toast.makeText(this,"找不到这个文件传输",Toast.LENGTH_SHORT).show();return;}TextView status=fileStatuses.get(file.id);if(status==null)status=addFile(file.sender,file.name,file.size,"准备接收");TextView row=status;row.setOnClickListener(null);row.setText(file.sender+"  ·  "+file.name+"  ·  "+formatSize(file.size)+"  ·  正在连接");long id=file.id;fileStatuses.put(id,row);withLanReady(()->{if(lan==null){row.setText(row.getText()+" · 连接失败");return;}lan.requestFile(file.peer,id,file.size,file.name,()->getContentResolver().openOutputStream(destination,"wt"));});}
    static String formatSize(long bytes){if(bytes>=1024L*1024*1024)return String.format(Locale.ROOT,"%.2f GiB",bytes/(1024.0*1024*1024));if(bytes>=1024L*1024)return String.format(Locale.ROOT,"%.1f MiB",bytes/(1024.0*1024));if(bytes>=1024)return String.format(Locale.ROOT,"%.1f KiB",bytes/1024.0);return bytes+" B";}
    void offerFile(String sender,long peer,long id,long size,String fileName){IncomingFile file=new IncomingFile(peer,id,size,sender,fileName);incomingFiles.put(id,file);TextView row=addFile(sender,fileName,size,"等待接收");fileStatuses.put(id,row);row.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("接收文件？").setMessage(sender+" 发来文件：\n"+fileName+"\n"+formatSize(size)+"\n请选择保存位置；接收时将流式写入磁盘并校验完整性。")
            .setNegativeButton("拒绝",(d,w)->{incomingFiles.remove(id);row.setText(sender+"  ·  "+fileName+"  ·  已拒绝");}).setPositiveButton("选择保存位置",(d,w)->{pendingSaveId=id;Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("application/octet-stream");intent.putExtra(Intent.EXTRA_TITLE,fileName);startActivityForResult(intent,SAVE_INCOMING_FILE);}).show());}
    TextView addFile(String sender,String fileName,long size,String initial){boolean mine=sender==null;boolean follow=mine||followBottom;LinearLayout item=box(true);item.setGravity(mine?Gravity.RIGHT:Gravity.LEFT);pad(item,0,5);TextView status=label((mine?"你":""+sender)+"  ·  "+fileName+"  ·  "+formatSize(size)+"  ·  "+initial,13,MUTED);status.setMaxWidth((int)(getResources().getDisplayMetrics().widthPixels*.84));status.setBackground(shape(CONTAINER,16));pad(status,14,10);status.setTextIsSelectable(false);item.addView(status);history.addView(item,-1,-2);emptyPanel.setVisibility(View.GONE);trimHistory();animateIn(item,DURATION_MESSAGE);if(follow)bottom();else if(newMessages!=null)newMessages.setVisibility(View.VISIBLE);return status;}
    void pickImage(){if(others<1)return;Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.setType("image/*");intent.addCategory(Intent.CATEGORY_OPENABLE);intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivityForResult(intent,PICK_IMAGE);}
    void preview(byte[] bytes){
        if(isFinishing()||isDestroyed())return;
        ImageView view=new ImageView(this);view.setAdjustViewBounds(true);view.setMaxHeight(dp(320));view.setImageBitmap(decode(bytes,720));
        confirm=new AlertDialog.Builder(this).setTitle("发送到局域网群聊？").setView(view).setNegativeButton("取消",null).setPositiveButton("发送",(d,w)->{
            if(lan==null||others<1)return;long id=++seq;pending.put(id,addImage(null,bytes));lan.sendImage(id,bytes);
        }).show();confirm.setOnDismissListener(d->confirm=null);update();
    }
    byte[] prepare(Uri uri)throws Exception{
        android.content.ContentResolver resolver=getContentResolver();
        BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
        try(InputStream in=resolver.openInputStream(uri)){if(in==null)throw new IOException("无法打开图片");BitmapFactory.decodeStream(in,null,bounds);}
        if(bounds.outWidth<1||bounds.outHeight<1)throw new IOException("不支持此图片格式");
        BitmapFactory.Options options=new BitmapFactory.Options();int sample=1;while(Math.max(bounds.outWidth,bounds.outHeight)/sample>1600)sample*=2;options.inSampleSize=sample;
        Bitmap bmp;try(InputStream in=resolver.openInputStream(uri)){if(in==null)throw new IOException("无法打开图片");bmp=BitmapFactory.decodeStream(in,null,options);}
        if(bmp==null)throw new IOException("无法解码图片");
        try(InputStream in=resolver.openInputStream(uri)){
            int orientation=new android.media.ExifInterface(in).getAttributeInt("Orientation",1);
            Matrix matrix=new Matrix();
            if(orientation==3||orientation==4)matrix.setRotate(180);
            if(orientation==6||orientation==5)matrix.setRotate(90);
            if(orientation==8||orientation==7)matrix.setRotate(-90);
            if(orientation==2||orientation==4||orientation==5||orientation==7)matrix.postScale(-1,1);
            if(!matrix.isIdentity())bmp=Bitmap.createBitmap(bmp,0,0,bmp.getWidth(),bmp.getHeight(),matrix,true);
        }catch(IOException ignored){}
        try{for(int quality=84;quality>=44;quality-=10){ByteArrayOutputStream out=new ByteArrayOutputStream();if(bmp.compress(Bitmap.CompressFormat.JPEG,quality,out)&&out.size()<=Lan.MAX_IMAGE)return out.toByteArray();}throw new IOException("图片过大");}finally{bmp.recycle();}
    }
    void submit(){if(!send.isEnabled()||lan==null)return;String text=input.getText().toString().trim();if(text.isEmpty())return;long id=++seq;pending.put(id,add(null,text));input.setText("");Lan engine=lan;engine.send(id,text);input.requestFocus();input.postDelayed(()->{if(!isFinishing()&&input!=null){input.requestFocus();android.view.inputmethod.InputMethodManager manager=(android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);if(manager!=null)manager.showSoftInput(input,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);}},120);}
    TextView add(String who,String text){
        boolean mine=who==null;boolean follow=mine||followBottom;
        emptyPanel.setVisibility(View.GONE);LinearLayout item=box(true);item.setGravity(mine?Gravity.RIGHT:Gravity.LEFT);pad(item,0,5);
        String time=new SimpleDateFormat("HH:mm",Locale.CHINA).format(new Date());TextView meta=label(mine?time+"  ·  发送中":who+"  ·  "+time,12,MUTED);pad(meta,4,4);item.addView(meta);
        TextView bubble=label(text,16,mine?WHITE:INK);bubble.setTag(R.id.palette_text_role,mine?WHITE:INK);bubble.setMaxWidth((int)(getResources().getDisplayMetrics().widthPixels*.78));bg(bubble,mine?GREEN:CONTAINER,RADIUS_BUBBLE);pad(bubble,16,12);bubble.setTextIsSelectable(true);item.addView(bubble,-2,-2);history.addView(item,-1,-2);messageBase.put(meta,mine?time+"  ·  发送中":who+"  ·  "+time);trimHistory();animateIn(item,DURATION_MESSAGE);if(follow)bottom();else if(newMessages!=null)newMessages.setVisibility(View.VISIBLE);return meta;
    }
    Bitmap decode(byte[] data,int limit){
        BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(data,0,data.length,opt);
        int side=Math.max(opt.outWidth,opt.outHeight);
        if(side>1601||side<1||!"image/jpeg".equals(opt.outMimeType))return null;
        opt.inJustDecodeBounds=false;opt.inSampleSize=1;
        while(side/opt.inSampleSize>limit)opt.inSampleSize*=2;
        return BitmapFactory.decodeByteArray(data,0,data.length,opt);
    }
    TextView addImage(String who,byte[] bytes){
        boolean mine=who==null,follow=mine||followBottom;emptyPanel.setVisibility(View.GONE);
        LinearLayout item=box(true);item.setGravity(mine?Gravity.RIGHT:Gravity.LEFT);pad(item,0,6);
        String time=new SimpleDateFormat("HH:mm",Locale.CHINA).format(new Date());TextView meta=label(mine?time+"  ·  发送中":who+"  ·  "+time,12,MUTED);pad(meta,4,4);item.addView(meta);
        Bitmap bmp=decode(bytes,480);if(bmp==null)return add(who,"[图片无法显示]");
        ImageView image=new ImageView(this);image.setImageBitmap(bmp);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int maxW=(int)(getResources().getDisplayMetrics().widthPixels*.62);float scale=Math.min((float)maxW/bmp.getWidth(),(float)dp(260)/bmp.getHeight());
        LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(Math.max(dp(100),(int)(bmp.getWidth()*scale)),Math.max(dp(100),(int)(bmp.getHeight()*scale)));
        bg(image,CONTAINER,16);image.setClipToOutline(true);image.setContentDescription("查看图片");image.setOnClickListener(v->{ImageView big=new ImageView(this);big.setImageBitmap(decode(bytes,1601));big.setAdjustViewBounds(true);big.setScaleType(ImageView.ScaleType.FIT_CENTER);new AlertDialog.Builder(this).setView(big).setPositiveButton("关闭",null).show();});item.addView(image,size);
        item.setTag("photo");history.addView(item,-1,-2);int photos=0;
        for(int i=history.getChildCount()-1;i>=0;i--)if("photo".equals(history.getChildAt(i).getTag())&&++photos>16)history.removeViewAt(i);
        trimHistory();animateIn(item,DURATION_MESSAGE);if(follow)bottom();else if(newMessages!=null)newMessages.setVisibility(View.VISIBLE);return meta;
    }
    void trimHistory(){while(history.getChildCount()>250)history.removeViewAt(0);}
    void disconnect(){if(lan!=null){games.disconnect();lan.shutdown();}lan=null;route=null;if(lock!=null && lock.isHeld())lock.release();lock=null;for(TextView t:pending.values())t.setText("未确认送达");pending.clear();showState(-2);}
    final Runnable check=new Runnable(){public void run(){try{connect();}catch(Exception e){disconnect();showState(-1);}ui.postDelayed(this,2500);}};
    void connect() throws Exception {
        ConnectivityManager cm=getSystemService(ConnectivityManager.class);
        for(Network network:cm.getAllNetworks()){
            NetworkCapabilities cap=cm.getNetworkCapabilities(network);LinkProperties props=cm.getLinkProperties(network);
            if(cap==null||props==null||!cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))continue;
            for(LinkAddress a:props.getLinkAddresses()){
                if(!(a.getAddress() instanceof Inet4Address)||a.getPrefixLength()>30)continue;
                String key=network+"/"+a;if(key.equals(route)&&lan!=null&&lan.isAlive())return;
                disconnect();route=key;byte[] bytes=a.getAddress().getAddress();for(int i=a.getPrefixLength();i<32;i++)bytes[i/8]|=1<<(7-i%8);
                try{lock=getApplicationContext().getSystemService(WifiManager.class).createMulticastLock("near");lock.acquire();}catch(Exception ignored){lock=null;}
                Lan created=new Lan(a.getAddress(),InetAddress.getByAddress(bytes),new Lan.Bind(){public void bind(java.net.DatagramSocket s)throws java.io.IOException{network.bindSocket(s);}public void bind(java.net.Socket s)throws java.io.IOException{network.bindSocket(s);}},name,new Lan.Events(){
                    void post(Runnable r){ui.post(()->{if(lan!=null&&lan.events==this)r.run();});}
                    public void count(int n){post(()->showState(n));}
                    public void game(long from,String nick,long room,String packet){post(()->games.receive(from,nick,room,packet));}
                    public void message(String name,String text){post(()->preserveComposerForIncoming(()->add(name,text)));}
                    public void image(String name,String mime,byte[] bytes){post(()->preserveComposerForIncoming(()->addImage(name,bytes)));}
                    public void status(long id,String label){post(()->preserveComposerForIncoming(()->{TextView t=pending.remove(id);if(t!=null)t.setText(t.getText().subSequence(0,5)+"  ·  "+label);TextView fileRow=fileStatuses.get(id);if(fileRow!=null){String current=fileRow.getText().toString();int split=current.lastIndexOf("  ·  ");String prefix=split<0?current:current.substring(0,split);if("已送达".equals(label))fileRow.setText(prefix+"  ·  等待对方接收");else if("未确认送达".equals(label))fileRow.setText(prefix+"  ·  邀请未送达");else if(label.endsWith("已送达"))fileRow.setText(prefix+"  ·  "+label);}}));}
                    public void fileOffer(String sender,long peerId,long id,long size,String fileName){post(()->preserveComposerForIncoming(()->offerFile(sender,peerId,id,size,fileName)));}
                    public void fileTransfer(long id,String label,boolean done){post(()->preserveComposerForIncoming(()->{TextView row=fileStatuses.get(id);if(row!=null){String prefix=row.getText().toString();int end=prefix.lastIndexOf("  ·  ");row.setText((end<0?prefix:prefix.substring(0,end))+"  ·  "+label);}if(done)fileStatuses.remove(id);}));}
                });lan=created;lan.start();return;
            }
        }
        disconnect();
    }
    protected void onStart(){super.onStart();check.run();}
    protected void onStop(){ui.removeCallbacks(check);disconnect();super.onStop();}
}
