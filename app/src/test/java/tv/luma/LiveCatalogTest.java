package tv.luma;

import org.json.*;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
import static tv.luma.Models.*;

public class LiveCatalogTest {
    @Test public void onlyMoviesAndSeriesCanResumeOutsideLive()throws Exception{
        JSONObject state=new JSONObject().put("timeOffset",30).put("duration",100);
        JSONObject item=new JSONObject().put("state",state).put("temp",true);
        assertFalse(continueWatching(item));
        for(String type:LIVE_TYPES){
            item.put("type",type);
            assertTrue(inProgress(item));
            assertFalse(type,continueWatching(item));
        }
        assertFalse(continueWatching(item.put("type","other")));
        assertTrue(continueWatching(item.put("type","movie")));
        assertTrue(continueWatching(item.put("type","series")));
        assertFalse(continueWatching(item.put("removed",true)));
        item.put("removed",false);
        state.put("timeOffset",95);
        assertFalse(continueWatching(item));
        state.put("timeOffset",0);
        assertFalse(continueWatching(item));
    }
    private Addon addon()throws Exception{return new Addon(new JSONObject().put("transportUrl","https://fixture.invalid/config/manifest.json").put("manifest",new JSONObject()));}
    private Catalog catalog(String type,String id,String name)throws Exception{return new Catalog(addon(),new JSONObject().put("type",type).put("id",id).put("name",name));}
    @Test public void everySupportedLiveTypeIsIncluded()throws Exception{for(String type:LIVE_TYPES)assertTrue(type,catalog(type,"all","Watch now").matches("Live"));}
    @Test public void animeAndGenericLibrariesAreExcluded()throws Exception{for(String type:Arrays.asList("anime","other","movie","series","downloads"))assertFalse(type,catalog(type,"all","Live anime").matches("Live"));}
    @Test public void sportsReplaysAndHighlightsAreExcluded()throws Exception{for(String label:Arrays.asList("Replays","Highlights","Catchup","VOD","Archive","Archives","Replay"))assertFalse(label,catalog("sports",label,"Football").isLive());}
    @Test public void liveFilterUsesWholeWordsAndIgnoresCase()throws Exception{assertTrue(catalog("TV","all","Live channels").isLive());assertTrue(catalog("sports","highlighted","Live football").isLive());}
    @Test public void requiredSearchIsNotBrowseableEvenWhenLive()throws Exception{Catalog c=new Catalog(addon(),new JSONObject("{\"type\":\"tv\",\"id\":\"search\",\"extraRequired\":[\"search\"]}"));assertFalse(c.matches("Live"));}
    @Test public void liveCatalogInventoryHasNoTwelveRowCutoff()throws Exception{JSONArray catalogs=new JSONArray();for(int i=0;i<24;i++)catalogs.put(new JSONObject().put("type","tv").put("id","live"+i));Addon a=new Addon(new JSONObject().put("transportUrl","https://fixture.invalid/manifest.json").put("manifest",new JSONObject().put("catalogs",catalogs)));StremioClient client=new StremioClient();try{assertEquals(24,client.catalogs(Collections.singletonList(a)).stream().filter(c->c.matches("Live")).count());}finally{client.close();}}
    @Test public void landscapeCardsChooseTheBestAvailableArtwork()throws Exception{
        JSONObject movie=new JSONObject().put("type","movie").put("poster","portrait").put("background","backdrop");
        assertEquals("backdrop",new Title(movie).landscapeArtwork());
        movie.put("landscapePoster","wide");
        assertEquals("wide",new Title(movie).landscapeArtwork());
        assertEquals("wide-poster",new Title(new JSONObject().put("type","tv").put("poster","wide-poster").put("background","backdrop")).landscapeArtwork());
        assertEquals("portrait",new Title(new JSONObject().put("poster","portrait")).landscapeArtwork());
    }
    @Test public void missingTypesInheritCatalogWithoutMutatingProviderJson()throws Exception{JSONObject row=new JSONObject().put("id","channel-1");List<Title> titles=StremioClient.titles(new JSONArray().put(row),"tv");assertEquals("tv",titles.get(0).type);assertFalse(row.has("type"));}
    @Test public void explicitItemTypeWinsOverCatalogDefault()throws Exception{Title t=StremioClient.titles(new JSONArray("[{\"id\":\"tt1\",\"type\":\"series\"}]"),"tv").get(0);assertEquals("series",t.type);}
}
