package tv.luma;

import java.io.IOException;
import java.net.*;
import java.util.*;
import java.util.regex.Pattern;

/** One immutable policy per stream. Each connection gets only its own headers. */
final class PlaybackHttp {
    private static final Set<String> RESERVED=new HashSet<>(Arrays.asList(
        "host","connection","content-length","transfer-encoding","te","trailer","upgrade","expect",
        "proxy-authorization","proxy-connection","accept-encoding","range","forwarded","via","user-agent"));
    private static final Pattern NAME=Pattern.compile("[a-z0-9_-]{1,80}");
    private final URL origin;
    private final boolean allowHttp;
    private final Map<String,String> headers=new LinkedHashMap<>();

    PlaybackHttp(String source,Map<String,String> supplied,boolean legacy){
        URL parsed;
        try{parsed=new URL(source);}catch(MalformedURLException invalid){parsed=null;}
        origin=parsed;
        allowHttp=legacy&&origin!=null&&"http".equals(origin.getProtocol());
        if(origin==null||!"https".equals(origin.getProtocol()))return;
        for(Map.Entry<String,String> entry:supplied.entrySet()){
            String name=entry.getKey().toLowerCase(Locale.US);
            if(RESERVED.contains(name)||name.startsWith("x-forwarded-")||name.startsWith("proxy-")
                    ||!NAME.matcher(name).matches())continue;
            String value=entry.getValue();
            if(value!=null&&value.chars().allMatch(c->c==9||c>=32&&c<127))headers.put(entry.getKey(),value);
        }
    }

    private static int port(URL url){return url.getPort()==-1?url.getDefaultPort():url.getPort();}

    HttpURLConnection open(URL url,boolean secureHopSeen)throws IOException{
        if(origin==null||!NetworkPrivacy.validDestination(url,allowHttp&&!secureHopSeen))
            throw new IOException("Insecure media URL");
        NetworkPrivacy.contact(url.getHost());
        HttpURLConnection connection=(HttpURLConnection)url.openConnection();
        connection.setInstanceFollowRedirects(false);
        if(!headers.isEmpty()&&"https".equals(url.getProtocol())
                &&origin.getHost().equalsIgnoreCase(url.getHost())&&port(origin)==port(url)){
            for(Map.Entry<String,String> entry:headers.entrySet())
                connection.setRequestProperty(entry.getKey(),entry.getValue());
        }
        return connection;
    }
}
