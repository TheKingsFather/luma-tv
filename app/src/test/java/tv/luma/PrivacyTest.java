package tv.luma;

import java.io.IOException;
import java.util.*;
import java.net.*;
import org.json.*;
import org.junit.*;
import static org.junit.Assert.*;
import static tv.luma.Models.*;

public class PrivacyTest {
    @After public void clear(){NetworkPrivacy.observe(false);}

    @Test public void accountAndMetadataRejectUntrustedDestinationsBeforeContact(){
        NetworkPrivacy.observe(true);
        assertThrows(IOException.class,()->NetworkPrivacy.open("https://elsewhere.invalid/api/",true,false));
        assertThrows(IOException.class,()->NetworkPrivacy.open("http://example.invalid/catalog",false,false));
        assertThrows(IOException.class,()->NetworkPrivacy.open("http://127.0.0.1/image",false,true));
        assertThrows(IOException.class,()->NetworkPrivacy.open("https://user:secret@host.invalid/",false,true));
        assertTrue(NetworkPrivacy.hosts().isEmpty());
    }

    @Test public void onlyExplicitLegacyModeAllowsPlainVideo()throws Exception{
        JSONArray links=new JSONArray();
        for(String url:Arrays.asList("https://video.invalid/movie","http://legacy.invalid/file","https://name:secret@example.invalid/file"))
            links.put(new JSONObject().put("url",url));
        StremioClient api=new StremioClient();
        Title title=new Title(new JSONObject().put("id","movie"));
        try{
            StreamResult secure=api.streams(Collections.emptyList(),title,"movie",links);
            assertEquals(2,secure.blocked);
            assertEquals(1,secure.streams.size());
            api.legacyVideo=true;
            StreamResult legacy=api.streams(Collections.emptyList(),title,"movie",links);
            assertEquals(1,legacy.blocked);
            assertEquals(2,legacy.streams.size());
        }finally{api.close();}
    }

    @Test public void legacyVideoDoesNotRelaxSubtitleProtection()throws Exception{
        Addon addon=new Addon(new JSONObject().put("manifest",new JSONObject().put("resources",new JSONArray().put("subtitles"))));
        JSONArray tracks=new JSONArray();
        for(String url:Arrays.asList("file:///local","http://sub.invalid/a","https://sub.invalid/b"))
            tracks.put(new JSONObject().put("url",url));
        StremioClient api=new StremioClient((url,body)->new JSONObject().put("subtitles",tracks));
        try{
            api.legacyVideo=true;
            List<JSONObject> result=api.subtitles(Collections.singletonList(addon),"movie","movie");
            assertEquals(1,result.size());
            assertEquals("https://sub.invalid/b",result.get(0).getString("url"));
        }finally{api.close();}
    }

    @Test public void providerHeadersStayAtTheOriginalSecureOrigin()throws Exception{
        Map<String,String> input=new HashMap<>();
        for(String name:Arrays.asList("Authorization","Cookie","X-Provider","Host","X-Forwarded-For","Range","Proxy-Authorization"))
            input.put(name,"fixture");
        input.put("X-Bad","bad\nheader");
        PlaybackHttp policy=new PlaybackHttp("https://media.invalid/master.m3u8",input,true);
        HttpURLConnection sent=policy.open(new URL("https://media.invalid:443/part"),false);
        assertEquals("fixture",sent.getRequestProperty("X-Provider"));
        assertNull(sent.getRequestProperty("Range"));
        assertNull(sent.getRequestProperty("X-Bad"));
        assertFalse(sent.getInstanceFollowRedirects());
        for(String url:Arrays.asList("https://other.invalid/a","https://media.invalid:444/a","https://cdn.media.invalid/a")){
            HttpURLConnection next=policy.open(new URL(url),true);
            assertNull(next.getRequestProperty("X-Provider"));
            assertFalse(next.getInstanceFollowRedirects());
        }
    }

    @Test public void securePlaylistCanNeverLoadPlaintextSegments()throws Exception{
        URL plain=new URL("http://media.invalid/video");
        PlaybackHttp secure=new PlaybackHttp("https://media.invalid/main.m3u8",Collections.emptyMap(),true);
        assertThrows(IOException.class,()->secure.open(plain,false));
        assertThrows(IOException.class,()->secure.open(new URL("https://name:password@media.invalid/"),true));
        assertThrows(IOException.class,()->secure.open(new URL("file:///local"),false));
        PlaybackHttp legacy=new PlaybackHttp(plain.toString(),Collections.singletonMap("X-Provider","fixture"),true);
        assertNull(legacy.open(plain,false).getRequestProperty("X-Provider"));
        assertThrows(IOException.class,()->legacy.open(plain,true));
    }

    @Test public void hostMonitorIsOptionalBoundedAndCleared(){
        NetworkPrivacy.contact("discard.invalid");
        assertTrue(NetworkPrivacy.hosts().isEmpty());
        NetworkPrivacy.observe(true);
        for(int i=0;i<60;i++){NetworkPrivacy.contact("a.invalid");NetworkPrivacy.contact(i+".invalid");}
        assertEquals(32,NetworkPrivacy.hosts().size());
        assertEquals("a.invalid",NetworkPrivacy.hosts().get(0));
        NetworkPrivacy.observe(false);
        assertTrue(NetworkPrivacy.hosts().isEmpty());
    }

    @Test public void settingsAndProviderLabelsDoNotDisplayCredentials()throws Exception{
        String link="https://addon.invalid/secret/manifest.json";
        Addon addon=new Addon(new JSONObject().put("transportUrl",link));
        assertFalse(addon.searchKey().contains("secret"));
        assertEquals(addon.searchKey(),new Addon(addon.descriptor).searchKey());
        String label=NetworkPrivacy.display("HD "+link+"\nAuthorization: Bearer secret\napi_key=secret");
        assertFalse(label.contains("secret"));
        assertTrue(label.startsWith("HD "));
    }
}
