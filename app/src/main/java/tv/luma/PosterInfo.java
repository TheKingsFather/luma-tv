package tv.luma;

import org.json.JSONObject;
import java.util.regex.Pattern;

/** Only use explicit provider metadata, never infer capabilities from poster pixels. */
final class PosterInfo {
    private static final Pattern UHD=Pattern.compile("(?i)\\b(?:4k|uhd|2160p|3840x2160)\\b");
    private static final Pattern DV=Pattern.compile("(?i)\\b(?:dv|dolby[ ._-]?vision|dovi)\\b");
    private static final Pattern HDR=Pattern.compile("(?i)\\b(?:hdr|hdr10|hlg)\\b");
    static String formats(JSONObject json){
        String metadata=json.optString("quality")+" "+json.optString("resolution")+" "+
                json.optString("videoQuality")+" "+json.optString("dynamicRange")+" "+json.optString("hdr");
        boolean ultra=json.optInt("height")>=2160||UHD.matcher(metadata).find();
        boolean vision=json.optBoolean("dolbyVision")||DV.matcher(metadata).find();
        boolean hdr=json.optBoolean("hdr")||HDR.matcher(metadata).find();
        String range=vision?"Dolby Vision":hdr?"HDR":"";
        return ultra?(range.isEmpty()?"4K":"4K  ·  "+range):range;
    }

    static String remaining(JSONObject state){
        float fraction=progress(state);
        if(fraction<=0||fraction>=1)return "";
        long minutes=1+(state.optLong("duration")-state.optLong("timeOffset")-1)/60000;
        if(minutes<60)return minutes+" min left";
        return minutes/60+"h"+(minutes%60==0?"":" "+minutes%60+"m")+" left";
    }

    // 1 denotes a completed title or the last watched episode. Prefer a current rewatch position.
    static float progress(JSONObject state){
        if(state==null)return 0;
        long duration=state.optLong("duration"),offset=state.optLong("timeOffset");
        if(duration>0&&offset>0)return offset>=duration*.95?1f:(float)offset/duration;
        return state.optInt("flaggedWatched")>0||state.optBoolean("flaggedWatched")?1f:0f;
    }
}
