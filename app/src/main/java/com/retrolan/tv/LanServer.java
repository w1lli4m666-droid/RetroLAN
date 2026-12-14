package com.retrolan.tv;

import com.retrolan.tv.AppLanguage.Text;

import android.content.Context;
import android.os.SystemClock;
import fi.iki.elonen.NanoWSD;
import fi.iki.elonen.NanoWSD.WebSocketFrame.CloseCode;
import java.io.*;
import java.security.SecureRandom;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.*;

final class LanServer extends NanoWSD {
    private static final long PAIR_TTL=5*60*1000L, SESSION_TTL=8*60*60*1000L;
    private final String host, publishedHost, origin;
    private final GameStore store;
    private final Context app;
    private final AtomicInteger pad;
    private final AtomicBoolean uploading=new AtomicBoolean();
    private final Runnable changed;
    private final SecureRandom random=new SecureRandom();
    private final Timer timer=new Timer("pad-timeout",true);
    private long pairUntil, sessionUntil, seen;
    private String pair, token;
    private boolean rewindArmed;
    private PadSocket active;
    private static final class Playing {
        final GameStore.Game game;
        final NesView view;
        final long epoch;
        Playing(GameStore.Game game,NesView view,long epoch){this.game=game;this.view=view;this.epoch=epoch;}
    }
    private volatile Playing playing;
    private volatile long gameEpoch;
    private final AtomicBoolean stateBusy=new AtomicBoolean();
    private volatile boolean closed;
    LanServer(Context context,String ip,int port,String published,GameStore s,AtomicInteger p,Runnable changed) {
        super(port);
        app=context.getApplicationContext(); host=ip+":"+port; publishedHost=published==null?host:published; origin="http://"+publishedHost;
        store=s; pad=p; this.changed=changed;
        timer.scheduleAtFixedRate(new TimerTask(){public void run(){expire();}},100,100);
    }
    synchronized String newPairUrl() {
        pair=secret(); pairUntil=SystemClock.elapsedRealtime()+PAIR_TTL; return origin+"/?pair="+pair;
    }
    String origin() {return origin;}
    synchronized void setPlaying(GameStore.Game game,NesView view) {
        long epoch=++gameEpoch;
        playing=game==null?null:new Playing(game,view,epoch);rewindArmed=false;pad.set(0);
        final PadSocket socket=active;
        if(socket!=null&&!closed) {
            timer.schedule(new TimerTask(){public void run(){socket.sendPlatform();}},0);
        }
    }
    private JSONObject playingStatus() throws JSONException {
        Playing state=playing;
        GameStore.Game game=state==null?null:state.game;
        NesView view=state==null?null:state.view;
        return json().put("playing",game!=null)
            .put("activePlatform",game==null?JSONObject.NULL:game.platform)
            .put("activeGameId",game==null?JSONObject.NULL:game.id)
            .put("gameEpoch",state==null?gameEpoch:state.epoch)
            .put("activeRegion",game==null||game.region.isEmpty()?JSONObject.NULL:game.region)
            .put("stateSupported",view!=null&&view.supportsTimeline())
            .put("hasQuickSave",view!=null&&view.hasQuickSave())
            .put("rewindSeconds",view==null?0:view.rewindSeconds())
            .put("uiLanguage",LanguagePreference.current(app).tag);
    }
    private String secret() {byte[] b=new byte[16]; random.nextBytes(b); return GameStore.hex(b);}
    private synchronized void expire() {
        long now=SystemClock.elapsedRealtime();
        if(seen!=0 && (now-seen>500 || now>=sessionUntil)) pad.set(0);
    }
    private synchronized boolean authorized(String given) {
        return !closed && token!=null && token.equals(given) && SystemClock.elapsedRealtime()<sessionUntil;
    }
    void shutdown() {
        synchronized(this) {closed=true; pair=null; token=null; active=null; playing=null; pad.set(0);}
        timer.cancel(); stop();
    }
    static boolean isLocal(String peer) {
        if(peer==null || !peer.matches("[0-9.]{7,15}")) return false;
        try {
            java.net.InetAddress ip=java.net.InetAddress.getByName(peer);
            return ip.isSiteLocalAddress() || ip.isLoopbackAddress();
        } catch(java.net.UnknownHostException e) {return false;}
    }
    @Override public Response serve(IHTTPSession req) {
        String h=req.getHeaders().get("host"), from=req.getHeaders().get("origin");
        if (closed || !isLocal(req.getRemoteIpAddress()) || !(host.equals(h)||publishedHost.equals(h)) || (from!=null&&!from.equals("http://"+h)))
            return error(req,Response.Status.FORBIDDEN,Text.LAN_ONLY);
        if (isWebsocketRequested(req)) {
            if(!"/pad".equals(req.getUri())||!("http://"+h).equals(from)||!authorized(query(req,"token")))
                return error(req,Response.Status.UNAUTHORIZED,Text.RESCAN);
            synchronized(this) {
                if(active!=null && SystemClock.elapsedRealtime()-seen<1200)
                    return error(req,Response.Status.CONFLICT,Text.PAD_CONNECTED);
            }
            return super.serve(req);
        }
        return super.serve(req);
    }
    @Override protected Response serveHttp(IHTTPSession req) {
        String path=req.getUri();
        boolean get=req.getMethod()==Method.GET, post=req.getMethod()==Method.POST;
        if(get && "/".equals(path)) {
            try {return headers(newChunkedResponse(Response.Status.OK,"text/html; charset=utf-8",app.getAssets().open("index.html")));}
            catch(IOException e){return error(req,Response.Status.INTERNAL_ERROR,Text.PHONE_UNAVAILABLE);}
        }
        if(post && "/pair".equals(path)) return pair(req);
        String auth=req.getHeaders().get("authorization");
        String given=auth!=null&&auth.startsWith("Bearer ")?auth.substring(7):null;
        if(get && ("/skin".equals(path)||"/cover".equals(path))) {
            if(!authorized(given)&&!authorized(query(req,"token"))) return error(req,Response.Status.UNAUTHORIZED,Text.RESCAN);
            if("/skin".equals(path)) return image(req,store.skin());
            GameStore.Game g=store.find(query(req,"id"));
            return g==null?error(req,Response.Status.NOT_FOUND,Text.COVER_NOT_FOUND):image(req,g.cover);
        }
        if(!authorized(given)) return error(req,Response.Status.UNAUTHORIZED,Text.RESCAN);
        try {
            if(get && "/status".equals(path)) return ok(playingStatus());
            if(get && "/games".equals(path)) {
                JSONObject status=playingStatus();
                if("1".equals(query(req,"status")))return ok(status);
                JSONArray games=new JSONArray();
                AppLanguage language=requestLanguage(req);
                for(GameStore.Game g:store.games())games.put(json().put("id",g.id).put("name",g.display(language))
                    .put("platform",g.platform).put("region",g.region.isEmpty()?JSONObject.NULL:g.region).put("cover",g.cover.isFile()).put("coverState",g.coverState())
                    .put("coverRevision",g.cover.lastModified())
                    .put("coverMatch",g.match==null?JSONObject.NULL:g.match.method)
                    .put("autoCoverUrl",g.autoUrl()==null?JSONObject.NULL:g.autoUrl()));
                JSONArray platforms=new JSONArray().put("nes");
                if(store.gba)platforms.put("gba");
                return ok(status.put("games",games).put("skin",store.skin().isFile()).put("supportedPlatforms",platforms));
            }
            if(post && "/upload".equals(path)) return upload(req,given);
            if(post && "/pad-state".equals(path)) return httpPad(req,given);
            if(post && "/game-action".equals(path)) return gameAction(req,given);
        } catch(JSONException e){return error(req,Response.Status.INTERNAL_ERROR,Text.LIBRARY_READ_FAIL);}
        return error(req,Response.Status.NOT_FOUND,Text.NOT_FOUND);
    }
    private Response pair(IHTTPSession req) {
        if (length(req)!=32) return error(req,Response.Status.UNAUTHORIZED,Text.QR_INVALID);
        try {
            byte[] b=new byte[32]; new DataInputStream(req.getInputStream()).readFully(b);
            String key=new String(b,"US-ASCII"); String created;
            synchronized(this) {
                long now=SystemClock.elapsedRealtime();
                if(closed||pair==null||now>=pairUntil||!pair.equals(key)) return error(req,Response.Status.UNAUTHORIZED,Text.QR_EXPIRED);
                pair=null; token=secret(); created=token; sessionUntil=now+SESSION_TTL;
                active=null; seen=0; rewindArmed=false; pad.set(0);
            }
            return ok(json().put("token",created).put("uiLanguage",LanguagePreference.current(app).tag));
        } catch(Exception e) {return error(req,Response.Status.BAD_REQUEST,Text.PAIR_FAIL);}
    }
    private static int parsePad(String text) {
        if(text==null||text.length()<1||text.length()>4)return -1;
        int bits=0;
        for(int i=0;i<text.length();i++){
            int digit=text.charAt(i)-'0';
            if(digit<0||digit>9)return -1;
            bits=bits*10+digit;
        }
        return bits<=4095?bits:-1;
    }
    // Call only while holding the LanServer lock, so the TV can change platforms
    // atomically with the input state.
    private void setPad(int bits,long now) {
        int mask=1|4|8|16|32|64|128|256;
        Playing state=playing;
        if(state!=null){
            if("gba".equals(state.game.platform))mask|=1024|2048;
            if((bits&512)==0)rewindArmed=true;
            if(rewindArmed&&state.view!=null&&state.view.supportsTimeline())mask|=512;
        }
        seen=now;pad.set(bits&mask);
    }
    private Response httpPad(IHTTPSession req,String given) throws JSONException {
        long size=length(req);
        if(size<1||size>4)return error(req,Response.Status.BAD_REQUEST,Text.PAD_FORMAT);
        byte[] raw=new byte[(int)size];
        try{new DataInputStream(req.getInputStream()).readFully(raw);}
        catch(IOException e){return error(req,Response.Status.BAD_REQUEST,Text.PAD_INCOMPLETE);}
        int bits=parsePad(new String(raw,java.nio.charset.Charset.forName("US-ASCII")));
        if(bits<0)return error(req,Response.Status.BAD_REQUEST,Text.PAD_FORMAT);
        synchronized(this){
            if(!authorized(given))return error(req,Response.Status.UNAUTHORIZED,Text.RESCAN);
            long now=SystemClock.elapsedRealtime();
            if(active!=null&&now-seen<=650)return error(req,Response.Status.CONFLICT,Text.PAD_STILL_ONLINE);
            active=null;
            setPad(bits,now);
        }
        return ok(playingStatus().put("ok",true));
    }
    static Text stateKey(String result){
        if("saved".equals(result))return Text.STATE_SAVED;
        if("loaded".equals(result))return Text.STATE_LOADED;
        if("no_save".equals(result))return Text.STATE_EMPTY;
        if("unsupported".equals(result))return Text.STATE_UNSUPPORTED;
        if("busy".equals(result))return Text.STATE_BUSY;
        if("switched".equals(result))return Text.STATE_SWITCHED;
        if("closed".equals(result))return Text.STATE_CLOSED;
        if("invalid".equals(result))return Text.STATE_INVALID;
        return Text.STATE_FAIL;
    }
    private Response gameAction(IHTTPSession req,String given) throws JSONException {
        if(length(req)!=4)return error(req,Response.Status.BAD_REQUEST,Text.ACTION_FORMAT);
        byte[] b=new byte[4];
        try{new DataInputStream(req.getInputStream()).readFully(b);}
        catch(IOException e){return error(req,Response.Status.BAD_REQUEST,Text.ACTION_INCOMPLETE);}
        String command=new String(b,java.nio.charset.Charset.forName("US-ASCII"));
        if(!"save".equals(command)&&!"load".equals(command))return error(req,Response.Status.BAD_REQUEST,Text.ACTION_UNSUPPORTED);
        if(!authorized(given))return error(req,Response.Status.UNAUTHORIZED,Text.RESCAN);
        Playing state=playing;
        String expected=req.getHeaders().get("x-retro-game");
        String epoch=req.getHeaders().get("x-retro-epoch");
        boolean switched=state!=null&&((expected!=null&&!expected.equals(state.game.id))||
            (epoch!=null&&!epoch.equals(String.valueOf(state.epoch))));
        String result;
        if(switched)result="switched";
        else if(state==null||state.view==null)result="closed";
        else if((pad.get()&512)!=0||!stateBusy.compareAndSet(false,true))result="busy";
        else{
            try{
                if(playing!=state||!authorized(given))result="closed";
                else result=state.view.quickAction("load".equals(command));
            }finally{stateBusy.set(false);}
        }
        boolean success="saved".equals(result)||"loaded".equals(result);
        JSONObject info=playingStatus().put("ok",success).put("result",result==null?"failed":"switched".equals(result)?"closed":result);
        String message=requestLanguage(req).t(stateKey(result));
        info.put("message",message);
        if(!success)info.put("error",message);
        return ok(info);
    }
    private Response upload(IHTTPSession req,String given) throws JSONException {
        if(playing!=null) return error(req,Response.Status.CONFLICT,Text.LEAVE_GAME);
        String kind=query(req,"kind"), name=query(req,"name"), id=query(req,"id");
        boolean rom="rom".equals(kind), skin="skin".equals(kind), cover="cover".equals(kind), automatic="autocover".equals(kind);
        if(!rom&&!skin&&!cover&&!automatic) return error(req,Response.Status.BAD_REQUEST,Text.FILE_TYPE);
        long n=length(req); int max=GameStore.IMAGE_MAX;
        try{if(rom)max=store.romLimit(name);}
        catch(IOException e){return error(req,Response.Status.BAD_REQUEST,problem(e));}
        if(automatic){
            GameStore.Game g=store.find(id);
            if(g==null||g.autoUrl()==null)return error(req,Response.Status.CONFLICT,Text.NO_PENDING_COVER);
        }
        if(n<=0||n>max) return error(req,Response.Status.PAYLOAD_TOO_LARGE,Text.FILE_SIZE);
        if(!uploading.compareAndSet(false,true)) return error(req,Response.Status.CONFLICT,Text.UPLOAD_BUSY);
        File tmp=null;
        try {
            tmp=store.receive(req.getInputStream(),n,max);
            if(playing!=null||!authorized(given)) return error(req,Response.Status.CONFLICT,Text.UPLOAD_CHANGED);
            JSONObject data=json().put("ok",true);
            if(rom) {
                GameStore.Game game=store.addRom(tmp,name);
                data.put("id",game.id).put("name",game.display(requestLanguage(req))).put("platform",game.platform);
            } else if(!store.image(tmp,id,skin,automatic))return error(req,Response.Status.CONFLICT,Text.NO_PENDING_COVER);
            changed.run();
            return ok(data);
        } catch(IOException e){
            return error(req,Response.Status.BAD_REQUEST,problem(e));
        } finally { if(tmp!=null) tmp.delete(); uploading.set(false);}
    }
    @Override protected WebSocket openWebSocket(IHTTPSession req) {return new PadSocket(req,query(req,"token"));}
    private final class PadSocket extends WebSocket {
        private final String given;
        PadSocket(IHTTPSession req,String key){super(req); given=key;}
        @Override protected void onOpen(){
            boolean accepted;
            synchronized(LanServer.this){
                accepted=authorized(given)&&(active==null||SystemClock.elapsedRealtime()-seen>=1200);
                if(accepted){active=this; seen=SystemClock.elapsedRealtime(); pad.set(0);}
            }
            if(!accepted)try{close(CloseCode.PolicyViolation,"Controller already connected",false);}catch(IOException ignored){}
            else sendPlatform();
        }
        void sendPlatform(){
            synchronized(LanServer.this){if(active!=this||!authorized(given))return;}
            try{
                JSONObject info=playingStatus();
                info.put("platform",info.get("activePlatform")).put("region",info.get("activeRegion"));
                send(info.toString());
            }catch(Exception ignored){}
        }
        @Override protected void onClose(CloseCode c,String r,boolean byRemote){clear();}
        @Override protected void onException(IOException e){clear();}
        @Override protected void onPong(WebSocketFrame p){}
        @Override protected void onMessage(WebSocketFrame message){
            if(message.getOpCode()!=WebSocketFrame.OpCode.Text) return;
            int bits=parsePad(message.getTextPayload());
            if(bits<0)return;
            synchronized(LanServer.this){
                if(active==this&&authorized(given))setPad(bits,SystemClock.elapsedRealtime());
            }
        }
        private void clear(){synchronized(LanServer.this){if(active==this){active=null;pad.set(0);}}}
    }
    @SuppressWarnings("deprecation")
    private static String query(IHTTPSession r,String key){return r.getParms().get(key);}
    private static long length(IHTTPSession r) {
        try{return Long.parseLong(r.getHeaders().get("content-length"));}catch(Exception e){return -1;}
    }
    private static JSONObject json(){return new JSONObject();}
    private static Response ok(JSONObject j) {return headers(newFixedLengthResponse(Response.Status.OK,"application/json; charset=utf-8",j.toString()));}
    private AppLanguage requestLanguage(IHTTPSession req) {
        AppLanguage header=AppLanguage.explicit(req.getHeaders().get("x-retro-language"));
        return header==null?LanguagePreference.current(app):header;
    }
    private static Text problem(IOException e) {
        return e instanceof AppLanguage.Problem ? ((AppLanguage.Problem)e).key
             : e instanceof EOFException ? Text.FILE_INCOMPLETE : Text.FILE_SAVE_FAIL;
    }
    private Response error(IHTTPSession req,Response.Status status,Text key) {
        String message=JSONObject.quote(requestLanguage(req).t(key));
        return headers(newFixedLengthResponse(status,"application/json; charset=utf-8",
            "{\"ok\":false,\"error\":"+message+",\"message\":"+message+"}"));
    }
    private static Response headers(Response r) {
        r.addHeader("Cache-Control","no-store");
        r.addHeader("Referrer-Policy","no-referrer");
        r.addHeader("X-Content-Type-Options","nosniff");
        r.addHeader("X-Frame-Options","DENY");
        r.closeConnection(true);
        return r;
    }
    private Response image(IHTTPSession req,File f) {
        if(!f.isFile()) return error(req,Response.Status.NOT_FOUND,Text.NO_IMAGE);
        try{return headers(newFixedLengthResponse(Response.Status.OK,GameStore.imageMime(f),new FileInputStream(f),f.length()));}
        catch(IOException e){return error(req,Response.Status.NOT_FOUND,Text.IMAGE_UNAVAILABLE);}
    }
}
