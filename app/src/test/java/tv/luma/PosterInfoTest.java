package tv.luma;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class PosterInfoTest {
    @Test public void formatsRequireMetadata() throws Exception{
        JSONObject title=new JSONObject().put("name","4K HDR movie");
        assertEquals("",PosterInfo.formats(title));
        assertEquals("4K",PosterInfo.formats(title.put("resolution","2160p")));
        assertEquals("4K  ·  HDR",PosterInfo.formats(title.put("hdr",true)));
        assertEquals("4K  ·  Dolby Vision",PosterInfo.formats(title.put("dynamicRange","Dolby Vision")));
    }
    @Test public void rewatchKeepsPosition() throws Exception{
        assertEquals(0f,PosterInfo.progress(null),0f);
        JSONObject state=new JSONObject().put("flaggedWatched",1).put("duration",100);
        assertEquals(1f,PosterInfo.progress(state),0f);
        assertEquals(.4f,PosterInfo.progress(state.put("timeOffset",40)),0f);
        assertEquals(1f,PosterInfo.progress(state.put("timeOffset",95)),0f);
    }
}
