package tv.luma;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ProgrammeTest {
    @Test public void sortsMixedTimesAndExcludesFinishedProgrammes() throws Exception {
        JSONObject data=new JSONObject("{epg:[{title:'Later',start:1700003600},{title:'Finished',start:1699999900,end:1700000000},{title:'Current',start:'2023-11-14T22:13:20Z',end:1700001000000,thumbnail:'frame'},{title:'Soon',start:1700001000}]}");
        Programme p=Programme.read(data,1700000000000L);
        assertTrue(p.now.endsWith("Current"));
        assertEquals("frame",p.art);
        assertTrue(p.next.endsWith("Soon"));
    }
    @Test public void noInventedCurrentSlot() throws Exception {
        assertEquals("",Programme.read(new JSONObject("{videos:[{title:'Old',start:100}]}"),1700000000000L).now);
        Programme p=Programme.read(new JSONObject("{epg:{now:{name:'News'},next:{title:'Sport'}}}"),1700000000000L);
        assertEquals("News",p.now);
        assertEquals("Sport",p.next);
    }
}
