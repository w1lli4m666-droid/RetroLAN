package com.retrolan.tv;

import com.retrolan.tv.AppLanguage.Text;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.*;
import android.widget.*;
import io.nayuki.qrcodegen.QrCode;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class MainActivity extends Activity {
    private static final int BG=0xff101820, PANEL=0xff192833, TEXT=0xfff4f7f5, DIM=0xffb3c5cc, MINT=0xffa1f2c0;
    private static final int HOME=0, REMOTE=1, PLAY=2;
    private final AtomicInteger pad=new AtomicInteger();
    private GameStore store;
    private LanServer lan;
    private NesView game;
    private int screen=HOME,page=0;
    private String lastGameId, pairing, publishedHost;
    private LinearLayout fileRows;
    private TextView pairHint, languageControl;
    private AppLanguage language;
    private String tr(Text key,Object... args){return language.t(key,args);}


    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        language=LanguagePreference.current(this);
        publishedHost=emulatorAlias(getIntent().getStringExtra("lan_host"));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        try {store=new GameStore(this); showHome(); migrateLibrary();}
        catch(IOException e){setContentView(label(tr(Text.LIBRARY_FAIL),22,TEXT));}
    }
    private void migrateLibrary(){
        new Thread(new Runnable(){public void run(){
            boolean updated=false;
            for(GameStore.Game g:store.games())updated|=store.ensureMetadata(g);
            if(updated)runOnUiThread(new Runnable(){public void run(){
                if(isFinishing())return;
                if(screen==HOME)showHome();else if(screen==REMOTE)refreshFiles();
            }});
        }},"RetroLAN-Catalog").start();
    }
    private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+0.5f);}
    private TextView label(String s,int size,int color){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);return v;
    }
    private GradientDrawable round(int fill,int edge){
        GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(12));
        if(edge!=0)d.setStroke(dp(2),edge);return d;
    }
    private void focusStyle(View v,int fill) {
        StateListDrawable bg=new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_pressed},round(0xff35564f,MINT));
        bg.addState(new int[]{android.R.attr.state_focused},round(0xff244541,MINT));
        bg.addState(new int[]{},round(fill,0));
        v.setBackground(bg);v.setFocusable(true);v.setId(View.generateViewId());
    }
    private TextView button(String s,final Runnable action) {
        TextView v=label(s,17,TEXT);v.setGravity(Gravity.CENTER);v.setMinHeight(dp(44));v.setPadding(dp(17),dp(4),dp(17),dp(4));
        focusStyle(v,PANEL);v.setOnClickListener(new View.OnClickListener(){public void onClick(View x){action.run();}});return v;
    }
    private LinearLayout vertical(){LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);return c;}
    private LinearLayout row(){LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.HORIZONTAL); return c;}
    private LinearLayout screenBase(){
        LinearLayout r=vertical();r.setBackgroundColor(BG);r.setPadding(dp(30),dp(16),dp(30),dp(13));return r;
    }
    private void gap(LinearLayout l,int height){ l.addView(new View(this),new LinearLayout.LayoutParams(1,dp(height))); }
    private TextView heading(String title) {TextView v=label(title,26,TEXT);v.setTypeface(null,Typeface.BOLD);return v;}
    private void showHome(){
        if(store==null)return;
        screen=HOME;fileRows=null;pairHint=null;
        LinearLayout root=screenBase(), top=row();
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout name=vertical();
        name.addView(heading("RetroLAN"));
        name.addView(label(tr(Text.LIBRARY)+(store.gba?"  /  NES · FC · GBA":"  /  NES · FC"),13,DIM));
        top.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        TextView remote=button(tr(Text.REMOTE)+"  ›",new Runnable(){public void run(){openRemote(false);}});
        top.addView(remote,new LinearLayout.LayoutParams(-2,-2));addLanguageButton(top,remote);root.addView(top);
        gap(root,8);
        List<GameStore.Game> games=store.games();
        int pages=Math.max(1,(games.size()+8)/9);
        page=Math.max(0,Math.min(page,pages-1));
        if(games.isEmpty()){
            LinearLayout empty=vertical();empty.setGravity(Gravity.CENTER);
            TextView headline=heading(tr(Text.NO_GAMES));empty.addView(headline);
            gap(empty,9);
            TextView info=label(tr(Text.ADD_HINT,store.gba?".nes / .gba":".nes"),17,DIM);
            info.setGravity(Gravity.CENTER);empty.addView(info);
            root.addView(empty,new LinearLayout.LayoutParams(-1,0,1));
            setContentView(root);remote.requestFocus();return;
        }
        ArrayList<View> cards=new ArrayList<View>();View focused=null;
        for(int y=0;y<3;y++){
            LinearLayout line=row();
            root.addView(line,new LinearLayout.LayoutParams(-1,0,1));
            for(int x=0;x<3;x++){
                int i=page*9+y*3+x;
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);
                lp.setMargins(x==0?0:dp(7),dp(3),x==2?0:dp(7),dp(3));
                if(i>=games.size()){line.addView(new View(this),lp);continue;}
                final GameStore.Game g=games.get(i);
                LinearLayout c=vertical();c.setPadding(dp(9),dp(5),dp(9),dp(4));
                focusStyle(c,PANEL);c.setContentDescription(g.display(language));
                if(g.cover.isFile()){
                    ImageView img=new ImageView(this);img.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    Bitmap cover=thumbnail(g.cover,320);if(cover!=null)img.setImageBitmap(cover);
                    img.setBackgroundColor(0xff101b25);
                    c.addView(img,new LinearLayout.LayoutParams(-1,0,1));
                }else{
                    TextView image=label("gba".equals(g.platform)?"GBA":"jp".equals(g.region)?"FC":"NES",19,MINT);image.setTypeface(Typeface.MONOSPACE,Typeface.BOLD);
                    image.setGravity(Gravity.CENTER);image.setBackground(round(0xff233641,0));
                    c.addView(image,new LinearLayout.LayoutParams(-1,0,1));
                }
                TextView title=label(g.display(language),14,TEXT);title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);
                c.addView(title,new LinearLayout.LayoutParams(-1,-2));
                c.setOnClickListener(new View.OnClickListener(){public void onClick(View v){play(g);}});
                line.addView(c,lp);cards.add(c);
                if(g.id.equals(lastGameId))focused=c;
            }
        }
        gap(root,4);
        LinearLayout bottom=row();bottom.setGravity(Gravity.CENTER_VERTICAL);
        TextView count=label(tr(Text.GAME_COUNT,games.size())+"   ·   "+(page+1)+"/"+pages,14,DIM);
        bottom.addView(count,new LinearLayout.LayoutParams(0,-2,1));
        if(page>0)bottom.addView(button(tr(Text.PREV),new Runnable(){public void run(){page--;lastGameId=null;showHome();}}));
        if(page+1<pages){
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);p.setMargins(dp(8),0,0,0);
            bottom.addView(button(tr(Text.NEXT),new Runnable(){public void run(){page++;lastGameId=null;showHome();}}),p);
        }
        root.addView(bottom);setContentView(root);
        remote.setNextFocusDownId(cards.get(Math.min(2,cards.size()-1)).getId());
        languageControl.setNextFocusDownId(cards.get(Math.min(2,cards.size()-1)).getId());
        for(int i=0;i<Math.min(3,cards.size());i++) cards.get(i).setNextFocusUpId(remote.getId());
        (focused==null?cards.get(0):focused).requestFocus();
    }
    private void badge(TextView label,AppLanguage which){
        LanguageFlag flag=new LanguageFlag(which);
        flag.setBounds(0,0,dp(26),dp(18));
        label.setCompoundDrawables(flag,null,null,null);
        label.setCompoundDrawablePadding(dp(8));
    }
    private void addLanguageButton(LinearLayout bar,TextView neighbor){
        TextView flag=button(language.label,new Runnable(){public void run(){showLanguagePicker();}});
        flag.setContentDescription(tr(Text.LANGUAGE)+": "+language.label);
        badge(flag,language);flag.setSingleLine(true);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);
        lp.setMargins(dp(8),0,0,0);
        bar.addView(flag,lp);
        flag.setNextFocusLeftId(neighbor.getId());neighbor.setNextFocusRightId(flag.getId());
        languageControl=flag;
    }
    private void showLanguagePicker(){
        final AppLanguage[] languages=AppLanguage.values();
        AppLanguage manual=LanguagePreference.manual(this);
        final int selected=manual==null?0:manual.ordinal()+1;
        String[] names=new String[languages.length+1];
        names[0]=tr(Text.SYSTEM);
        for(int i=0;i<languages.length;i++)names[i+1]=languages[i].label;
        ArrayAdapter<String> list=new ArrayAdapter<String>(this,android.R.layout.select_dialog_singlechoice,names){
            @Override public View getView(int position,View old,ViewGroup parent){
                TextView row=(TextView)super.getView(position,old,parent);
                badge(row,position==0?null:languages[position-1]);
                return row;
            }
        };
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(tr(Text.LANGUAGE))
            .setSingleChoiceItems(list,selected,new DialogInterface.OnClickListener(){
                @Override public void onClick(DialogInterface dlg,int choice){
                    LanguagePreference.select(MainActivity.this,choice==0?null:languages[choice-1]);
                    language=LanguagePreference.current(MainActivity.this);
                    dlg.dismiss();
                    if(screen==REMOTE)showRemote();else showHome();
                    if(languageControl!=null)languageControl.requestFocus();
                }
            }).setNegativeButton(tr(Text.CANCEL),null).create();
        dialog.show();
        dialog.getListView().requestFocus();dialog.getListView().setSelection(selected);
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration config){
        super.onConfigurationChanged(config);
        AppLanguage next=LanguagePreference.current(this);
        if(next!=language){
            language=next;
            if(screen==HOME)showHome();else if(screen==REMOTE)showRemote();
        }
    }
    private Bitmap thumbnail(File f,int max){
        BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(f.getAbsolutePath(),opt);int sample=1;
        while(Math.max(opt.outWidth,opt.outHeight)/sample>max)sample*=2;
        opt.inJustDecodeBounds=false;opt.inSampleSize=sample;opt.inPreferredConfig=Bitmap.Config.RGB_565;
        return BitmapFactory.decodeFile(f.getAbsolutePath(),opt);
    }
    private String emulatorAlias(String ip) {
        boolean emulator=Build.FINGERPRINT.startsWith("generic") || Build.HARDWARE.equals("ranchu")
            || Build.HARDWARE.equals("goldfish") || Build.MODEL.startsWith("Android SDK built for");
        if(!emulator||ip==null||!ip.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}")||ip.startsWith("127.")
           ||!LanServer.isLocal(ip))return null;
        return ip+":8765";
    }
    private String findLan(){
        try {
            Enumeration<NetworkInterface> interfaces=NetworkInterface.getNetworkInterfaces();
            while(interfaces!=null&&interfaces.hasMoreElements()){
                NetworkInterface ni=interfaces.nextElement();
                if(!ni.isUp()||ni.isLoopback()||ni.isVirtual())continue;
                String name=ni.getName();
                if(name.startsWith("tun") || name.startsWith("ppp") || name.startsWith("p2p") || name.startsWith("rmnet")) continue;
                Enumeration<InetAddress> addrs=ni.getInetAddresses();
                while(addrs.hasMoreElements()){InetAddress ip=addrs.nextElement();if(ip instanceof Inet4Address&&ip.isSiteLocalAddress())return ip.getHostAddress();}
            }
        }catch(SocketException ignored){}
        return null;
    }
    private void closeLan(){LanServer s=lan;lan=null;pairing=null;if(s!=null)s.shutdown();pad.set(0);}
    private void openRemote(boolean refreshNetwork){
        String ip=findLan();
        if(refreshNetwork)closeLan();
        if(lan==null && ip!=null){
            LanServer candidate=new LanServer(this,ip,8765,publishedHost,store,pad,new Runnable(){public void run(){runOnUiThread(new Runnable(){public void run(){
                if(screen==REMOTE)refreshFiles(); else if(screen==HOME)showHome();
            }});}});
            try{candidate.start(5000,true);lan=candidate;}
            catch(IOException e){candidate.shutdown();toast(tr(Text.LAN_START));}
        }
        pairing=lan==null?null:lan.newPairUrl();showRemote();
    }
    private void showRemote(){
        screen=REMOTE;LinearLayout root=screenBase();
        LinearLayout bar=row();bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(heading(tr(Text.REMOTE)),new LinearLayout.LayoutParams(0,-2,1));
        TextView back=button("‹ "+tr(Text.GAMES),new Runnable(){public void run(){showHome();}});bar.addView(back);addLanguageButton(bar,back);
        root.addView(bar);gap(root,8);
        LinearLayout qrRow=row();qrRow.setGravity(Gravity.CENTER_VERTICAL);
        if(pairing!=null){
            ImageView im=new ImageView(this);im.setBackgroundColor(Color.WHITE);im.setContentDescription(tr(Text.QR));
            im.setScaleType(ImageView.ScaleType.FIT_CENTER);im.setImageBitmap(qr(pairing));qrRow.addView(im,new LinearLayout.LayoutParams(dp(142),dp(142)));
        }
        LinearLayout instructions=vertical();instructions.setPadding(dp(15),0,0,0);
        instructions.addView(label(pairing==null?tr(Text.NO_NETWORK):publishedHost!=null?tr(Text.PC_LAN):tr(Text.SCAN),19,MINT));
        pairHint=label(pairing==null?tr(Text.NETWORK_HINT):tr(Text.PAIR_HINT),14,DIM);
        gap(instructions,4);instructions.addView(pairHint);
        if(pairing!=null){
            TextView addr=label(pairing,12,TEXT);addr.setMaxLines(2); instructions.addView(addr);
        }
        gap(instructions,5);instructions.addView(button(pairing==null?tr(Text.CHECK_NETWORK):tr(Text.NEW_QR),new Runnable(){
            public void run(){openRemote(lan==null);}
        }),new LinearLayout.LayoutParams(-2,-2));
        qrRow.addView(instructions,new LinearLayout.LayoutParams(0,-2,1));root.addView(qrRow);
        gap(root,9);root.addView(label(tr(Text.UPLOADS),18,TEXT));gap(root,4);
        ScrollView scroll=new ScrollView(this);fileRows=vertical();
        scroll.addView(fileRows,new ScrollView.LayoutParams(-1,-2));
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);refreshFiles();back.requestFocus();
    }
    private void refreshFiles(){
        if(fileRows==null)return;
        boolean hadFocus=fileRows.hasFocus();fileRows.removeAllViews();
        List<GameStore.Game> rows=store.games();
        if(rows.isEmpty()&&!store.skin().isFile())fileRows.addView(label(tr(Text.NO_FILES),14,DIM));
        for(final GameStore.Game g:rows){
            LinearLayout line=row();line.setGravity(Gravity.CENTER_VERTICAL);
            TextView text=label(g.display(language)+(g.cover.isFile()?"  ·  "+tr("auto".equals(g.coverState())?Text.AUTO_COVER:Text.CUSTOM_COVER):""),15,TEXT);
            text.setSingleLine();text.setEllipsize(android.text.TextUtils.TruncateAt.END);
            line.addView(text,new LinearLayout.LayoutParams(0,-2,1));
            if(g.cover.isFile())line.addView(button(tr(Text.DELETE_COVER),new Runnable(){public void run(){confirmDelete(tr(Text.DELETE_COVER_ASK,g.original(language)),new Runnable(){public void run(){if(!store.deleteCover(g.id))toast(tr(Text.DELETE_COVER_FAIL));refreshFiles();}});}}));
            line.addView(button(tr(Text.DELETE_GAME),new Runnable(){public void run(){confirmDelete(tr(Text.DELETE_GAME_ASK,g.original(language)),new Runnable(){
                public void run(){if(!store.delete(g.id))toast(tr(Text.DELETE_GAME_FAIL));refreshFiles();}
            });}}));fileRows.addView(line);
            if(hadFocus&&fileRows.getChildCount()==1)line.getChildAt(line.getChildCount()-1).requestFocus();
        }
        if(store.skin().isFile()){
            LinearLayout line=row();line.setGravity(Gravity.CENTER_VERTICAL);
            line.addView(label(tr(Text.CUSTOM_SKIN),15,TEXT),new LinearLayout.LayoutParams(0,-2,1));
            line.addView(button(tr(Text.DELETE_SKIN),new Runnable(){public void run(){confirmDelete(tr(Text.DELETE_SKIN_ASK),new Runnable(){public void run(){if(!store.deleteSkin())toast(tr(Text.DELETE_SKIN_FAIL));refreshFiles();}});}}));
            fileRows.addView(line);
        }
    }
    private void confirmDelete(String title,final Runnable f){
        AlertDialog d=new AlertDialog.Builder(this).setMessage(title).setNegativeButton(tr(Text.CANCEL),null)
            .setPositiveButton(tr(Text.DELETE),new DialogInterface.OnClickListener(){public void onClick(DialogInterface i,int n){f.run();}}).create();
        d.show();d.getButton(DialogInterface.BUTTON_NEGATIVE).requestFocus();
    }
    private Bitmap qr(String url){
        QrCode code=QrCode.encodeText(url,QrCode.Ecc.MEDIUM);
        int modules=code.size+8, scale=6, size=modules*scale;
        int[] pixels=new int[size*size];
        for(int y=0;y<size;y++)for(int x=0;x<size;x++)
            pixels[y*size+x]=code.getModule(x/scale-4,y/scale-4)?Color.BLACK:Color.WHITE;
        return Bitmap.createBitmap(pixels,size,size,Bitmap.Config.RGB_565);
    }
    private void play(GameStore.Game g){
        lastGameId=g.id;screen=PLAY;fileRows=null;pairHint=null;
        File dir=store.saveDir(g.id);
        if(!dir.isDirectory()&&!dir.mkdirs()){toast(tr(Text.SAVE_DIR));stopGame();return;}
        try {
            game=new NesView(this,g.rom,dir,pad,new Runnable(){public void run(){if(screen==PLAY)stopGame();}});
            if(lan!=null)lan.setPlaying(g,game);
            setContentView(game);game.requestFocus();
        }catch(RuntimeException e){toast(tr(Text.START_GAME_FAIL));stopGame();}
        catch(LinkageError e){toast(tr(Text.CORE_UNSUPPORTED));stopGame();}
    }
    private void stopGame(){
        NesView prior=game;game=null;if(prior!=null)prior.stop();
        pad.set(0);if(lan!=null)lan.setPlaying(null,null);showHome();
    }
    private void toast(String text){Toast.makeText(this,text,Toast.LENGTH_LONG).show();}
    private boolean tvStateBusy;
    private void stateMenu(){
        final NesView running=game;
        if(running==null||tvStateBusy)return;
        if(!running.supportsTimeline()){toast(tr(LanServer.stateKey("unsupported")));return;}
        final String[] items={tr(Text.QUICK_SAVE),running.hasQuickSave()?tr(Text.QUICK_LOAD):tr(Text.QUICK_LOAD_EMPTY),tr(Text.RESUME)};
        new AlertDialog.Builder(this).setTitle(tr(Text.GAME_MENU)).setItems(items,new DialogInterface.OnClickListener(){
            @Override public void onClick(DialogInterface d,int choice){
                if(choice>1)return;
                if(choice==1&&!running.hasQuickSave()){toast(tr(LanServer.stateKey("no_save")));return;}
                tvStateBusy=true;
                final boolean load=choice==1;
                new Thread(new Runnable(){public void run(){
                    String value;
                    try{value=running.quickAction(load);}catch(RuntimeException e){value="failed";}
                    final String result=value;
                    runOnUiThread(new Runnable(){public void run(){
                        tvStateBusy=false;
                        if(!isFinishing()&&game==running)toast(tr(LanServer.stateKey(result)));
                    }});
                }},"RetroLAN-TV-state").start();
            }
        }).show();
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        int key=e.getKeyCode();
        if(screen==PLAY&&(key==KeyEvent.KEYCODE_MENU||key==KeyEvent.KEYCODE_M)){
            if(e.getAction()==KeyEvent.ACTION_UP)stateMenu();
            return true;
        }
        return super.dispatchKeyEvent(e);
    }
    @Override public void onBackPressed(){
        if(screen==PLAY)stopGame();else if(screen==REMOTE)showHome();else super.onBackPressed();
    }
    @Override protected void onStop(){
        if(screen==PLAY)stopGame();
        closeLan();
        if(screen==REMOTE)showHome();
        super.onStop();
    }
    @Override protected void onDestroy(){closeLan();super.onDestroy();}
}
