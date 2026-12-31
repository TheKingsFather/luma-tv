package tv.luma;

import org.json.*;
import org.junit.Test;
import java.util.*;
import static tv.luma.Models.*;
import static org.junit.Assert.*;

public class ChannelIndexTest {
    private Title channel(String name,String now,String next)throws Exception{
        return new Title(new JSONObject().put("id",name).put("type","tv").put("name",name)
                .put("now",new JSONObject().put("title",now)).put("next",new JSONObject().put("title",next)));
    }
    @Test public void matchesNamesNumbersAndProgrammesWithoutRenumbering()throws Exception{
        ChannelIndex index=new ChannelIndex(Arrays.asList(channel("Sport 2","Evening news","Film"),
                channel("Café News","Live","Cricket"),channel("Cinema","Sport","Fun")));
        assertEquals(Arrays.asList(1,0),index.search("  NEWS ",1000));
        assertEquals(Arrays.asList(1,0),index.search("2",1000));
        assertEquals(Collections.singletonList(1),index.search("Cafe",1000));
        assertEquals(Collections.singletonList(1),index.search("cricket",1000));
        assertEquals(Arrays.asList(0,1,2),index.search("",1000));
        assertTrue(index.search("no-such-name",1000).isEmpty());
    }
    @Test public void recentSkipsMissingAndRepeatedItems()throws Exception{
        Title a=channel("A","",""),b=channel("B","","");
        assertEquals(Arrays.asList(1,0),new ChannelIndex(Arrays.asList(a,b))
                .recent(Arrays.asList("gone",LiveGuide.id(b),LiveGuide.id(a),LiveGuide.id(b))));
    }
}
