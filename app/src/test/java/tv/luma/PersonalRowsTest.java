package tv.luma;

import org.json.JSONObject;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class PersonalRowsTest {
    private JSONObject title(String id,String type,int date)throws Exception{
        return new JSONObject().put("_id",id).put("type",type).put("_ctime","2026-12-"+date);
    }
    @Test public void watchlistMatchesTabAndNewestSaveComesFirst()throws Exception{
        List<JSONObject> items=Arrays.asList(title("a","movie",10),title("b","series",15),
                title("c","tv",16),title("d","movie",17).put("removed",true),
                title("e","movie",18).put("temp",true));
        PersonalRows home=new PersonalRows(items,"Home");
        assertEquals(2,home.watchlist.size());
        assertEquals("b",home.watchlist.get(0).id);
        assertEquals("a",new PersonalRows(items,"Movies").watchlist.get(0).id);
        assertEquals(1,new PersonalRows(items,"Series").watchlist.size());
        assertTrue(new PersonalRows(items,"Live").watchlist.isEmpty());
    }
    @Test public void unfinishedAndFinishedStayOutOfWatchlist()throws Exception{
        List<JSONObject> items=new ArrayList<>();
        for(int n=10;n<12;n++)items.add(title(""+n,"movie",10).put("temp",true).put("state",
                new JSONObject().put("lastWatched","2026-12-"+n).put("timeOffset",30)));
        for(String key:new String[]{"timesWatched","flaggedWatched","overallTimeWatched","timeWatched"})
            items.add(title(key,"movie",10).put("state",new JSONObject().put(key,1)));
        items.add(title("done","series",10).put("state",new JSONObject().put("duration",100).put("timeOffset",95)));
        PersonalRows home=new PersonalRows(items,"Home");
        assertTrue(home.watchlist.isEmpty());
        assertEquals(2,home.continuing.size());
        assertEquals("11",home.continuing.get(0).id);
        assertTrue(new PersonalRows(items,"Series").continuing.isEmpty());
    }
    @Test public void remainingUsesMinutesAndHidesMissingOrFinishedPlayback()throws Exception{
        JSONObject state=new JSONObject().put("timeOffset",60000);
        assertEquals("",PosterInfo.remaining(state));
        assertEquals("1h 1m left",PosterInfo.remaining(state.put("duration",3660001)));
        assertEquals("1h left",PosterInfo.remaining(state.put("duration",3660000)));
        assertEquals("1 min left",PosterInfo.remaining(state.put("duration",91000)));
        assertEquals("",PosterInfo.remaining(state.put("duration",61000)));
    }
}
