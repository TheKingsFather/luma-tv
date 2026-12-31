package tv.luma;

import org.json.JSONObject;
import java.util.*;
import static tv.luma.Models.*;

/** One pass over the local library. Never reorder the provider's own catalog. */
final class PersonalRows {
    final List<Title> continuing=new ArrayList<>(), watchlist=new ArrayList<>();

    PersonalRows(Collection<JSONObject> library,String page){
        for(JSONObject item:library){
            String type=text(item,"type");
            if(item.optBoolean("removed")||!onDemand(type))continue;
            if(!("Home".equals(page)||"Movies".equals(page)&&"movie".equals(type)
                    ||"Series".equals(page)&&"series".equals(type)))continue;
            if(inProgress(item))continuing.add(new Title(item));
            else if(unstarted(item))watchlist.add(new Title(item));
        }
        continuing.sort(Comparator.comparing((Title t)->text(t.json.optJSONObject("state"),"lastWatched")).reversed());
        watchlist.sort(Comparator.comparing((Title t)->text(t.json,"_ctime")).reversed());
    }

    static boolean unstarted(JSONObject item){
        if(item.optBoolean("removed")||item.optBoolean("temp")||!onDemand(text(item,"type")))return false;
        JSONObject state=item.optJSONObject("state");
        return state==null||state.optLong("timeOffset")==0&&state.optInt("timesWatched")==0
                &&state.optInt("flaggedWatched")==0&&!state.optBoolean("flaggedWatched")
                &&state.optLong("overallTimeWatched")==0&&state.optLong("timeWatched")==0;
    }
}
