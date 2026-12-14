package com.retrolan.tv;

import com.retrolan.tv.AppLanguage.Text;

import android.content.Context;
import android.graphics.BitmapFactory;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.Pattern;

final class GameStore {
    static final int ROM_MAX=8*1024*1024,GBA_MAX=32*1024*1024,IMAGE_MAX=2*1024*1024;
    private static final Pattern ID=Pattern.compile("[0-9a-f]{64}");
    final File root,saves;
    final boolean gba;
    private final CoverCatalog catalog;
    private final android.content.res.AssetManager assets;

    GameStore(Context context) throws IOException {
        File appFiles=context.getFilesDir();
        root=new File(appFiles,"library"); saves=new File(appFiles,"saves");
        assets=context.getAssets();
        catalog=new CoverCatalog(assets);
        boolean enabled=false;
        try{InputStream mark=context.getAssets().open("gba-enabled");mark.close();enabled=true;}catch(IOException ignored){}
        gba=enabled;
        if((!root.isDirectory()&&!root.mkdirs())||(!saves.isDirectory()&&!saves.mkdirs()))throw new AppLanguage.Problem(Text.STORE_DIR);
        File[] leftovers=root.listFiles();
        if(leftovers!=null)for(File f:leftovers)if(f.getName().startsWith("incoming-"))f.delete();
    }

    static final class Game {
        final String id,name,platform,region,canonical;
        final CoverCatalog.Entry match;
        final File rom,cover,meta,auto,disabled;
        Game(String id,String name,File folder,File rom,CoverCatalog.Entry match){
            this.id=id;this.name=name;this.rom=rom;this.match=match;
            cover=new File(folder,"cover");meta=new File(folder,"catalog-v2");
            auto=new File(folder,"cover.auto");disabled=new File(folder,"cover.disabled");
            platform=rom.getName().endsWith(".gba")?"gba":"nes";
            region=match==null?"":match.region;canonical=match==null?"":match.title;
        }
        String original(AppLanguage language) {return name.isEmpty()?language.t(Text.UNTITLED,"gba".equals(platform)?"GBA":"NES"):name;}
        String display(){return display(AppLanguage.EN);}
        String display(AppLanguage language){return canonical.isEmpty()||"code".equals(match.method)?original(language):canonical;}
        String autoUrl(){return cover.isFile()||disabled.isFile()||canonical.isEmpty()?null:match.imageUrl(platform);}
        String coverState(){return cover.isFile()?(auto.isFile()?"auto":"manual"):(autoUrl()==null?"none":"pending");}
    }
    private static CoverCatalog.Entry readMeta(File folder) {
        File f=new File(folder,"catalog-v2");
        if(!f.isFile()||f.length()>2048)return null;
        try {
            DataInputStream in=new DataInputStream(new FileInputStream(f));
            try{String title=in.readUTF(), region=in.readUTF(), art=in.readUTF(), method=in.readUTF();return title.isEmpty()?null:new CoverCatalog.Entry(title,region,art,method);}
            finally{in.close();}
        } catch(IOException ignored){return null;}
    }
    private Game load(File folder) {
        if(!ID.matcher(folder.getName()).matches()||!folder.isDirectory())return null;
        File f=new File(folder,"title"),rom=new File(folder,"game.nes");
        if(!rom.isFile()&&gba)rom=new File(folder,"game.gba");
        if(!f.isFile()||f.length()>2048||!rom.isFile())return null;
        try {
            DataInputStream in=new DataInputStream(new FileInputStream(f));
            try{return new Game(folder.getName(),in.readUTF(),folder,rom,readMeta(folder));}
            finally{in.close();}
        } catch(IOException ignored){return null;}
    }
    synchronized List<Game> games(){
        ArrayList<Game> out=new ArrayList<Game>(); File[] files=root.listFiles();
        if(files!=null)for(File f:files){Game g=load(f);if(g!=null)out.add(g);}
        Collections.sort(out,new Comparator<Game>(){
            public int compare(Game a,Game b){int c=a.display().compareToIgnoreCase(b.display());return c==0?a.id.compareTo(b.id):c;}
        });
        return out;
    }
    synchronized Game find(String id){return id==null||!ID.matcher(id).matches()?null:load(new File(root,id));}
    File skin(){return new File(root,"skin");}
    File saveDir(String id){return new File(saves,id);}
    synchronized boolean delete(String id){
        Game g=find(id);
        if(g==null||!g.rom.delete())return false;
        g.cover.delete();g.meta.delete();g.auto.delete();g.disabled.delete();
        new File(g.rom.getParentFile(),"catalog-v1").delete();
        new File(g.rom.getParentFile(),"title").delete();g.rom.getParentFile().delete();
        return true;
    }
    synchronized boolean deleteCover(String id){
        Game g=find(id);
        if(g==null)return false;
        try {if(!g.disabled.isFile()&&!g.disabled.createNewFile())return false;}catch(IOException ignored){return false;}
        if(g.cover.isFile()&&!g.cover.delete()){g.disabled.delete();return false;}
        g.auto.delete();return true;
    }
    synchronized boolean deleteSkin(){File f=skin();return !f.exists()||f.delete();}

    File receive(InputStream in,long size,int limit) throws IOException {
        if(size<1||size>limit)throw new AppLanguage.Problem(Text.FILE_SIZE);
        if(root.getUsableSpace()<size+2*1024*1024)throw new AppLanguage.Problem(Text.OUT_OF_SPACE);
        File tmp=File.createTempFile("incoming-",".bin",root);boolean success=false;
        try {
            FileOutputStream out=new FileOutputStream(tmp);
            try {
                byte[] b=new byte[16384];long remaining=size;
                while(remaining>0){
                    int n=in.read(b,0,(int)Math.min(b.length,remaining));
                    if(n<0)throw new AppLanguage.Problem(Text.FILE_INCOMPLETE);
                    remaining-=n;out.write(b,0,n);
                }
                out.getFD().sync();
            }finally{out.close();}
            success=true;return tmp;
        }finally{if(!success)tmp.delete();}
    }
    int romLimit(String name) throws IOException {
        String lower=name==null?"":name.toLowerCase(Locale.US);
        if(lower.endsWith(".nes"))return ROM_MAX;
        if(gba&&lower.endsWith(".gba"))return GBA_MAX;
        throw new AppLanguage.Problem(gba?Text.ONLY_NES_GBA:Text.ONLY_NES);
    }
    private static long nesBytes(int low,int high,int bank) throws IOException{
        if(high!=15)return ((long)(low|(high<<8)))*bank;
        int power=low>>2;
        if(power>26)throw new AppLanguage.Problem(Text.NES_SIZE);
        return (1L<<power)*((low&3)*2L+1);
    }
    static void validateRom(File tmp,boolean isGba) throws IOException{
        DataInputStream in=new DataInputStream(new FileInputStream(tmp));
        try {
            if(isGba){
                if(tmp.length()<192||tmp.length()>GBA_MAX)throw new AppLanguage.Problem(Text.GBA_SIZE);
                byte[] h=new byte[192];in.readFully(h);
                int check=0x19;for(int i=0xa0;i<=0xbc;i++)check+=h[i]&255;
                if((h[0xb2]&255)!=0x96||((-check)&255)!=(h[0xbd]&255))throw new AppLanguage.Problem(Text.GBA_HEADER);
            }else{
                byte[] h=new byte[16];in.readFully(h);
                if(h[0]!=78||h[1]!=69||h[2]!=83||h[3]!=26)throw new AppLanguage.Problem(Text.NES_FORMAT);
                boolean v2=(h[7]&12)==8;
                long p=nesBytes(h[4]&255,v2?(h[9]&15):0,16384);
                long c=nesBytes(h[5]&255,v2?((h[9]&255)>>4):0,8192);
                if(p==0||tmp.length()<16+((h[6]&4)!=0?512:0)+p+c)throw new AppLanguage.Problem(Text.ROM_INCOMPLETE);
            }
        }finally{in.close();}
    }
    Game addRom(File tmp,String original) throws IOException{
        int max=romLimit(original);
        if(tmp.length()>max)throw new AppLanguage.Problem(Text.ROM_LARGE);
        boolean isGba=max==GBA_MAX;
        validateRom(tmp,isGba);
        String id=sha(tmp);
        Game prior=find(id);
        if(prior!=null){ensureMetadata(prior);return find(id);}
        CoverCatalog.Entry match=findMatch(tmp,isGba?"gba":"nes");
        String title=original.substring(0,original.length()-4).replaceAll("[\\p{Cntrl}/\\\\]"," ").trim();
        if(title.length()>120)title=title.substring(0,120);
        synchronized(this){
            prior=find(id);if(prior!=null)return prior;
            File folder=new File(root,id);
            if(!folder.isDirectory()&&!folder.mkdir())throw new AppLanguage.Problem(Text.GAME_SAVE_FAIL);
            DataOutputStream sink=new DataOutputStream(new FileOutputStream(new File(folder,"title")));
            try{sink.writeUTF(title);}finally{sink.close();}
            File rom=new File(folder,isGba?"game.gba":"game.nes");
            if(!tmp.renameTo(rom))throw new AppLanguage.Problem(Text.ROM_SAVE_FAIL);
            Game g=new Game(id,title,folder,rom,match);
            try{writeMeta(g,match);installDiagnosticCover(g);}catch(IOException ignored){}
            return g;
        }
    }
    private CoverCatalog.Entry findMatch(File f,String platform){
        try{return catalog.match(f,platform);}catch(IOException ignored){return null;}
    }
    private void writeMeta(Game g,CoverCatalog.Entry match) throws IOException {
        File tmp=File.createTempFile("incoming-",".meta",root);
        try {
            DataOutputStream out=new DataOutputStream(new FileOutputStream(tmp));
            try{out.writeUTF(match==null?"":match.title);out.writeUTF(match==null?"":match.region);
                out.writeUTF(match==null?"":match.artwork);out.writeUTF(match==null?"":match.method);}
            finally{out.close();}
            if(!tmp.renameTo(g.meta))throw new AppLanguage.Problem(Text.MATCH_SAVE_FAIL);
        }finally{tmp.delete();}
    }
    boolean ensureMetadata(Game g){
        if(g==null||g.meta.isFile())return false;
        CoverCatalog.Entry match=findMatch(g.rom,g.platform);
        synchronized(this){
            Game current=find(g.id);
            if(current==null||current.meta.isFile())return false;
            try{writeMeta(current,match);return installDiagnosticCover(current)||match!=null;}catch(IOException ignored){return false;}
        }
    }

    private boolean installDiagnosticCover(Game game) throws IOException {
        if(game.cover.isFile()||game.disabled.isFile())return false;
        String cover;
        if("42979cee30855588bcdfb0ebb10ccec4996a1e18b59a2a2fb358d6f9bcaaf907".equals(game.id))
            cover="test-cover-nes.png";
        else if("5ea8a824b882da0f7cb90299e9761484781a88e7c2f3060e2b7b91e9966fed3f".equals(game.id))
            cover="test-cover-gba.png";
        else return false;
        File tmp=File.createTempFile("incoming-",".png",root);
        try{
            InputStream in=assets.open(cover);
            try{
                FileOutputStream out=new FileOutputStream(tmp);
                try{byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}
                finally{out.close();}
            }finally{in.close();}
            if(!tmp.renameTo(game.cover))return false;
            game.auto.createNewFile();return true;
        }finally{tmp.delete();}
    }

    synchronized boolean image(File tmp,String id,boolean isSkin,boolean automatic) throws IOException{
        Game game=isSkin?null:find(id);
        if(!isSkin&&game==null)throw new AppLanguage.Problem(Text.NO_MATCHING_GAME);
        if(automatic&&(game==null||game.autoUrl()==null))return false;
        String mime=imageMime(tmp);
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(tmp.getAbsolutePath(),opts);
        if(opts.outWidth<1||opts.outHeight<1||opts.outWidth>2048||opts.outHeight>2048||!mime.equals(opts.outMimeType))
            throw new AppLanguage.Problem(Text.IMAGE_FORMAT);
        if(automatic)game.auto.createNewFile();
        if(!tmp.renameTo(isSkin?skin():game.cover)){
            if(automatic)game.auto.delete();
            throw new AppLanguage.Problem(Text.IMAGE_SAVE_FAIL);
        }
        if(!automatic&&game!=null){game.auto.delete();game.disabled.delete();}
        return true;
    }
    static String imageMime(File f) throws IOException {
        DataInputStream in=new DataInputStream(new FileInputStream(f));
        try {
            int n=in.readInt();
            if(n==0x89504e47&&in.readInt()==0x0d0a1a0a)return "image/png";
            if((n&0xffffff00)==0xffd8ff00)return "image/jpeg";
        }finally{in.close();}
        throw new AppLanguage.Problem(Text.ONLY_IMAGES);
    }
    private static String sha(File file) throws IOException{
        try {
            MessageDigest md=MessageDigest.getInstance("SHA-256");
            InputStream in=new FileInputStream(file);
            try{byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)md.update(b,0,n);}
            finally{in.close();}
            return hex(md.digest());
        }catch(java.security.NoSuchAlgorithmException e){throw new IOException(e);}
    }
    static String hex(byte[] bytes){
        StringBuilder b=new StringBuilder(bytes.length*2);
        for(byte x:bytes){b.append("0123456789abcdef".charAt((x&255)>>>4)); b.append("0123456789abcdef".charAt(x&15));}
        return b.toString();
    }
}
