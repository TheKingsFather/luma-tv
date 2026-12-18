package tv.luma;

import org.junit.Test;
import static org.junit.Assert.*;

public class PlayerReadoutTest {
    @Test public void selectedTrackMetadata(){
        assertEquals("AVC1   ·   3.50 Mbps   ·   23.98 fps",PlayerReadout.stats("avc1.640028","video/avc",3500000,23.976f));
        assertEquals("HEVC",PlayerReadout.stats(null,"video/hevc",-1,-1f));
        assertEquals("",PlayerReadout.stats(null,null,-1,-1f));
    }
    @Test public void realTimeCountdown(){
        assertEquals(0,PlayerReadout.countdown(10001,1f));
        assertEquals(10,PlayerReadout.countdown(20000,2f));
        assertEquals(5,PlayerReadout.countdown(10000,2f));
        assertEquals(1,PlayerReadout.countdown(33,1f));
        assertEquals(0,PlayerReadout.countdown(-1,1f));
    }
}
