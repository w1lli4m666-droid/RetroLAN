package com.retrolan.tv;

import android.content.res.AssetManager;
import java.io.*;
import java.net.URLEncoder;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/** Local, exact content match. Only the cover filename is sent to any image host. */
final class CoverCatalog {
    static final class Entry {
        final String title, region, artwork, method;
        Entry(String title,String region){this(title,region,"","exact");}
        Entry(String title,String region,String artwork,String method){
            this.title=title;this.region=region;this.artwork=artwork;this.method=method;
        }
        String imageUrl(String platform) {
            String folder;
            if("nes".equals(platform)) folder="Nintendo_-_Nintendo_Entertainment_System";
            else if("gba".equals(platform)) folder="Nintendo_-_Game_Boy_Advance";
            else return null;
            // The same replacement characters that Libretro specifies for its thumbnail names.
            String bad="&*/:`<>?\\|\"";
            StringBuilder normalized=new StringBuilder();
            for(int i=0;i<title.length();i++){char c=title.charAt(i);normalized.append(bad.indexOf(c)>=0?'_':c);}
            String safe=artwork.isEmpty()?normalized.toString():artwork;
            try {
                return "https://raw.githubusercontent.com/libretro-thumbnails/"+folder+"/master/Named_Boxarts/"+
                    URLEncoder.encode(safe,"UTF-8").replace("+","%20").replace("*","%2A")+".png";
            } catch(UnsupportedEncodingException impossible){throw new AssertionError(impossible);}
        }
    }
    interface CatalogFiles {InputStream open(String platform) throws IOException;}
    private final CatalogFiles files;
    private final Map<String,Map<String,Entry>> maps=new HashMap<String,Map<String,Entry>>();
    CoverCatalog(final AssetManager assets) {this(new CatalogFiles(){
        public InputStream open(String platform) throws IOException {return assets.open("catalog/"+platform+".tsv.gz");}
    });}
    CoverCatalog(CatalogFiles files){this.files=files;}
    private synchronized Map<String,Entry> index(String platform) throws IOException {
        Map<String,Entry> m=maps.get(platform);
        if(m!=null)return m;
        m=new HashMap<String,Entry>();
        InputStream raw=files.open(platform);
        try {
            BufferedReader reader=new BufferedReader(new InputStreamReader(new GZIPInputStream(raw),"UTF-8"),16384);
            String line;
            while((line=reader.readLine())!=null){
                String[] cols=line.split("\t",4);
                if(cols.length==4)m.put(cols[0]+":"+cols[1],new Entry(cols[3],cols[2]));
            }
            reader.close();
        } finally {raw.close();}
        maps.put(platform,m);
        return m;
    }
    private Map<String,String> gbaArtwork;
    private Map<String,Entry> gbaCodes;
    private synchronized Map<String,String> gbaArtwork() throws IOException {
        if(gbaArtwork!=null)return gbaArtwork;
        Map<String,String> rows=new HashMap<String,String>();
        BufferedReader in=new BufferedReader(new InputStreamReader(
            new GZIPInputStream(files.open("gba-art")),"UTF-8"),8192);
        try{
            for(String line;(line=in.readLine())!=null;){
                String[] f=line.split("\t",2);
                if(f.length==2)rows.put(f[0],f[1]);
            }
        }finally{in.close();}
        gbaArtwork=rows;return rows;
    }
    synchronized Entry byGbaCode(String code) throws IOException {
        if(code==null||!code.matches("[A-Z0-9]{4}"))return null;
        if(gbaCodes==null){
            Map<String,Entry> rows=new HashMap<String,Entry>();
            BufferedReader in=new BufferedReader(new InputStreamReader(
                new GZIPInputStream(files.open("gba-codes")),"UTF-8"),8192);
            try{
                for(String line;(line=in.readLine())!=null;){
                    String[] f=line.split("\t",4);
                    if(f.length==4)rows.put(f[0],new Entry(f[2],f[1],f[3],"code"));
                }
            }finally{in.close();}
            gbaCodes=rows;
        }
        return gbaCodes.get(code);
    }
    Entry byHash(String platform, String digest,long size) throws IOException {
        Entry e=index(platform).get(digest+":"+size);
        if(e==null||!"gba".equals(platform))return e;
        String art=gbaArtwork().get(e.title);
        return art==null?e:new Entry(e.title,e.region,art,"exact");
    }
    Entry match(File f,String platform) throws IOException {
        if(!"nes".equals(platform)&&!"gba".equals(platform))return null;
        boolean nes="nes".equals(platform);
        MessageDigest all=digest(), body=nes?digest():null, data=nes?digest():null;
        long offset=0;
        int afterTrainer=16;
        String gbaCode=null;
        InputStream in=new BufferedInputStream(new FileInputStream(f),32768);
        try {
            if(nes){
                byte[] header=new byte[16];
                new DataInputStream(in).readFully(header);
                if(header[0]!=78||header[1]!=69||header[2]!=83||header[3]!=26)return null;
                all.update(header);
                if((header[6]&4)!=0)afterTrainer+=512;
                offset=16;
            }else{
                byte[] header=new byte[192];
                new DataInputStream(in).readFully(header);
                int sum=0x19;
                for(int i=0xa0;i<=0xbc;i++)sum+=header[i]&255;
                if((header[0xb2]&255)!=0x96||((-sum)&255)!=(header[0xbd]&255))return null;
                all.update(header);
                gbaCode=new String(header,0xac,4,"US-ASCII");
                offset=192;
            }
            byte[] buffer=new byte[32768]; int n;
            while((n=in.read(buffer))!=-1){
                if(n==0)continue;
                all.update(buffer,0,n);
                if(nes){
                    body.update(buffer,0,n);
                    int skip=(int)Math.max(0,afterTrainer-offset);
                    if(n>skip)data.update(buffer,skip,n-skip);
                }
                offset+=n;
            }
        } finally {in.close();}
        Entry whole=byHash(platform,GameStore.hex(all.digest()),offset);
        if(whole!=null)return whole;
        if(!nes)return byGbaCode(gbaCode);
        Entry headerless=byHash(platform,GameStore.hex(body.digest()),offset-16);
        if(headerless!=null||afterTrainer==16)return headerless;
        return offset>afterTrainer?byHash(platform,GameStore.hex(data.digest()),offset-afterTrainer):null;
    }
    private static MessageDigest digest(){
        try{return MessageDigest.getInstance("SHA-1");}
        catch(NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}
    }
}
