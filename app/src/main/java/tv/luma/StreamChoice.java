package tv.luma;

import java.util.*;
import java.util.regex.*;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;
import static tv.luma.Models.*;

/** Rank direct links using only supplied metadata. Never persist a URL or request headers. */
final class StreamChoice {
    static final String[] QUALITY={"Auto","4K","1080p","720p"};
    static final int[] HEIGHT={0,2160,1080,720};
    private static final Pattern RES=Pattern.compile("(?i)\\b(2160|1080|720|480|360)p?\\b");
    private static final Pattern AUDIO=Pattern.compile("(?i)\\b(Atmos|TrueHD|DTS(?:-HD)?|E-?AC-?3|AC-?3|AAC|FLAC|DDP(?:5\\.1)?)\\b");
    private static final Pattern SIZE=Pattern.compile("(?i)\\b\\d+(?:\\.\\d+)?\\s*[GM]i?B\\b");
    private static final Map<String,Integer> failures=Collections.synchronizedMap(new LinkedHashMap<String,Integer>(){
        protected boolean removeEldestEntry(Map.Entry<String,Integer> e){return size()>256;}
    });
    private final String last;
    final int height;
    private final String provider;
    private final boolean privateMode;
    StreamChoice(int height,String provider,boolean privateMode){
        this(height,provider,privateMode,"");
    }
    StreamChoice(int height,String provider,boolean privateMode,String last){
        this.last=privateMode?"":last;
        this.height=height;this.provider=provider;this.privateMode=privateMode;
    }
    static int quality(LumaApp app){return Math.min(3,Math.max(0,app.settings.getInt("quality",0)));}
    static StreamChoice forTitle(LumaApp app,Title title,boolean hidden){
        return forVideo(app,title,title.id,hidden);
    }
    static StreamChoice forVideo(LumaApp app,Title title,String video,boolean hidden){
        String last=!hidden&&app.connected()&&onDemand(title.type)
                ?app.settings.getString(videoKey(app,title,video),""):"";
        String pref=!hidden&&"series".equals(title.type)?app.settings.getString(seriesKey(app,title),""):"";
        return new StreamChoice(HEIGHT[quality(app)],pref,hidden,last);
    }
    private static String id(String value){return UUID.nameUUIDFromBytes(value.getBytes(StandardCharsets.UTF_8)).toString();}
    private static String seriesKey(LumaApp app,Title t){return "provider."+id(app.authKey+"|"+t.id);}
    private static String videoKey(LumaApp app,Title t,String video){
        return "source."+id(app.authKey+"|"+t.type+"|"+t.id+"|"+video);
    }
    static String fingerprint(Stream s){
        JSONObject hints=s.json.optJSONObject("behaviorHints");
        String file=hints==null?"":text(hints,"filename");
        String group=hints==null?"":text(hints,"bingeGroup");
        // Exact link, stable release metadata for renewed links, then provider.
        return link(s)+"|"+id(s.provider+"|"+s.name+"|"+file+"|"+group+"|"+badges(s)+"|"+s.description)+"|"+id(s.provider);
    }
    static void remember(LumaApp app,Title t,String video,Stream s){
        if(app.privateViewing()||!app.connected()||!onDemand(t.type))return;
        android.content.SharedPreferences.Editor edit=app.settings.edit();
        edit.putString(videoKey(app,t,video),fingerprint(s));
        if("series".equals(t.type))edit.putString(seriesKey(app,t),id(s.provider));
        edit.apply();
    }
    boolean hasLast(){return !last.isEmpty();}
    int match(Stream s){
        if(last.isEmpty()||failures.containsKey(link(s)))return 0;
        if(last.startsWith(link(s)+"|"))return 3;
        if(!last.endsWith("|"+id(s.provider)))return 0;
        String candidate=fingerprint(s);
        return last.endsWith(candidate.substring(candidate.indexOf('|')))?2:1;
    }
    static String data(Stream s){
        JSONObject j=s.json;
        return s.name+" "+s.description+" "+j.optString("quality")+" "+j.optString("resolution")+" "+j.optString("dynamicRange")+" "+j.optString("audioCodec");
    }
    static int resolution(Stream s){
        int h=s.json.optInt("height");
        if(h>0)return h;
        String meta=data(s);
        if(meta.matches("(?is).*\\b(4k|uhd|3840x2160)\\b.*"))return 2160;
        Matcher m=RES.matcher(meta);
        return m.find()?Integer.parseInt(m.group(1)):0;
    }
    static String badges(Stream s){
        List<String> bits=new ArrayList<>();
        String meta=data(s);
        int h=resolution(s);
        if(h>0)bits.add(h==2160?"4K":h+"p");
        if(s.json.optBoolean("dolbyVision")||meta.matches("(?is).*\\b(dv|dovi|dolby[ ._-]?vision)\\b.*"))bits.add("Dolby Vision");
        else if(s.json.optBoolean("hdr")||meta.matches("(?is).*\\b(hdr10|hdr|hlg)\\b.*"))bits.add("HDR");
        Matcher audio=AUDIO.matcher(meta),size=SIZE.matcher(meta);
        if(audio.find())bits.add(audio.group().toUpperCase(Locale.ROOT));
        JSONObject hints=s.json.optJSONObject("behaviorHints");
        long bytes=s.json.optLong("size",hints==null?0:hints.optLong("videoSize"));
        if(bytes>0)bits.add(String.format(Locale.US,"%.2f GB",bytes/1e9));
        else if(size.find())bits.add(size.group());
        return String.join("  ·  ",bits);
    }
    private static String link(Stream s){return id(s.provider+"|"+s.url);}
    static void failed(Stream s){failures.merge(link(s),1,Integer::sum);}
    static void recovered(Stream s){failures.remove(link(s));}
    int score(Stream s){
        if(hasLast()){
            int match=match(s);
            if(match==3)return 0;
            if(match==2)return 1;
        }
        int h=height==0?0:resolution(s);
        int penalty=height==0||height==h?0:h==0?3:h<height?1:2;
        if(!privateMode&&failures.getOrDefault(link(s),0)>=2)penalty+=10;
        if(hasLast())return 2+penalty*2+(last.endsWith("|"+id(s.provider))?0:1);
        return penalty*2+(!provider.isEmpty()&&!provider.equals(id(s.provider))?1:0);
    }
    void rank(List<Stream> links){
        Map<Stream,Integer> weights=new IdentityHashMap<>();
        for(Stream s:links)weights.put(s,score(s));
        links.sort(Comparator.comparingInt(weights::get));
    }
}
