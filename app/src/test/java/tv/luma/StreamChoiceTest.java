package tv.luma;

import java.util.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static tv.luma.Models.*;

public class StreamChoiceTest {
    private Stream link(String name)throws Exception{
        return new Stream(new JSONObject().put("name",name).put("url","https://example.test/"+name.hashCode()),"Example");
    }
    @Test public void lastSourceWinsEvenIfProviderOrderOrTokensChange()throws Exception{
        Stream last=link("Release 1080p"),other=link("Alternative 1080p");
        Stream fresh=new Stream(new JSONObject().put("name",last.name).put("url","https://media.test/new?key=secret"),last.provider);
        String stored=StreamChoice.fingerprint(last);
        assertFalse(stored.contains(last.url));
        assertFalse(stored.contains(last.name));
        StreamChoice choice=new StreamChoice(0,"",false,stored);
        List<Stream> items=Arrays.asList(other,fresh,last);
        choice.rank(items);
        assertEquals(Arrays.asList(last,fresh,other),items);
        assertTrue(choice.score(other)>0);
        assertEquals(0,choice.score(last));
        assertEquals(0,new StreamChoice(0,"",true,stored).match(last));
        StreamChoice.failed(last);
        try{choice.rank(items);assertSame(fresh,items.get(0));}
        finally{StreamChoice.recovered(last);}
    }
    @Test public void qualityRankingIsStableAndPenaltiesReset()throws Exception{
        Stream uhd=link("2160p"),hd=link("1080p"),sd=link("720p");
        List<Stream> items=Arrays.asList(uhd,sd,hd);
        StreamChoice choice=new StreamChoice(1080,"",false);
        choice.rank(items);
        assertEquals(Arrays.asList(hd,sd,uhd),items);
        StreamChoice.failed(hd);StreamChoice.failed(hd);
        choice.rank(items);
        assertSame(sd,items.get(0));
        new StreamChoice(1080,"",true).rank(items);
        assertSame(hd,items.get(0));
        StreamChoice.recovered(hd);
        assertEquals(0,choice.score(hd));
    }
    @Test public void metadataAndProviderPreference()throws Exception{
        Stream rich=link("4K Dolby Vision TrueHD 12.5 GB");
        assertEquals("4K  ·  Dolby Vision  ·  TRUEHD  ·  12.5 GB",StreamChoice.badges(rich));
        assertEquals("",StreamChoice.badges(link("Movie")));
        Stream other=new Stream(rich.json,"Other");
        String preferred=UUID.nameUUIDFromBytes("Example".getBytes("UTF-8")).toString();
        List<Stream> items=Arrays.asList(other,rich);
        new StreamChoice(0,preferred,false).rank(items);
        assertSame(rich,items.get(0));
    }
}
