package tv.luma;

import org.json.JSONObject;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import static tv.luma.Models.*;

/** Display only provider-supplied programme times, using the TV's time zone. */
final class Programme {
    private static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("HH:mm");
    final String now,next,art;
    final float progress;
    private Programme(JSONObject current,JSONObject upcoming,long at){
        long begin=current==null?0:start(current);
        long end=current==null?0:time(current,"end","stop","endTime","endAt");
        if(end==0&&upcoming!=null)end=start(upcoming);
        progress=begin>0&&begin<=at&&at<end?(float)(at-begin)/(end-begin):-1f;
        now=label(current);
        next=label(upcoming);
        art=first(current,"thumbnail","image","background","poster");
    }
    static String first(JSONObject o,String... keys){
        if(o!=null)for(String key:keys){
            Object value=o.opt(key);
            if(value instanceof String&&!((String)value).trim().isEmpty())return ((String)value).trim();
        }
        return "";
    }
    private static long time(JSONObject o,String... keys){
        for(String key:keys){
            String raw=text(o,key);
            if(raw.isEmpty())continue;
            try{
                long stamp=Long.parseLong(raw);
                if(stamp>0&&stamp<10000000000000L)return stamp<100000000000L?stamp*1000:stamp;
            }catch(NumberFormatException e){
                try{return Instant.parse(raw).toEpochMilli();}
                catch(DateTimeException|ArithmeticException ignored){}
            }
        }
        return 0;
    }
    private static long start(JSONObject o){return time(o,"start","startTime","startAt","released");}
    private static String label(JSONObject o){
        String name=first(o,"title","name");
        if(name.isEmpty())return "";
        long start=start(o);
        return start>0?TIME.format(Instant.ofEpochMilli(start).atZone(ZoneId.systemDefault()))+"  "+name:name;
    }
    static Programme read(JSONObject channel,long at){
        JSONObject current=null,next=null;
        JSONObject guide=channel.optJSONObject("epg");
        if(guide==null)guide=channel;
        for(JSONObject data:new JSONObject[]{guide,channel}){
            if(current==null)current=data.optJSONObject("now");
            if(current==null)current=data.optJSONObject("current");
            if(next==null)next=data.optJSONObject("next");
            for(String field:new String[]{"epg","programmes","programs","schedule","videos"}){
                for(JSONObject o:objects(data.optJSONArray(field))){
                    long s=start(o),e=time(o,"end","stop","endTime","endAt");
                    if(s<=0||first(o,"title","name").isEmpty())continue;
                    if(s>at&&(next==null||s<start(next)))next=o;
                    if(s<=at&&at<e&&(current==null||s>start(current)))current=o;
                }
            }
            if(data==channel)break;
        }
        return new Programme(current,next,at);
    }
}
