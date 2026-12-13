package tv.luma;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.*;
import java.util.regex.Pattern;

/** Shared by metadata, artwork and playback. Never retain URLs, queries or tokens. */
final class NetworkPrivacy {
    static final String PRIVATE="privateViewing", LEGACY="legacyVideo", LOOKUP="ratingLookup";
    static final String PREFETCH="prefetchSubtitles";
    private static final Pattern LINK=Pattern.compile("(?i)\\b(?:https?|ftp)://\\S+");
    private static final Pattern SECRET=Pattern.compile("(?i)\\b(?:bearer\\s+|(?:authorization|cookie|authkey|api[_-]?key|(?:access[_-]?)?token|password)\\s*[:=]\\s*).*");
    private static final Set<String> domains=new LinkedHashSet<>();
    private static volatile boolean observing;
    static boolean allowLocalFixtures;
    private NetworkPrivacy(){}

    static String display(String text){
        if(text==null||text.isEmpty())return "";
        return SECRET.matcher(LINK.matcher(text).replaceAll("[link hidden]")).replaceAll("[private]");
    }
    static boolean observing(){return observing;}
    static synchronized void observe(boolean enabled){domains.clear();observing=enabled;}
    static void contact(String host){
        if(!observing)return;
        synchronized(NetworkPrivacy.class){
            if(observing&&domains.size()<32)domains.add(host);
        }
    }
    static synchronized List<String> hosts(){return new ArrayList<>(domains);}

    static boolean https(String address){return validMediaAddress(address,false);}
    static boolean validMediaAddress(String address,boolean legacy){
        if(address==null||(!address.startsWith("https://")&&!(legacy&&address.startsWith("http://"))))return false;
        try{return validDestination(new URL(address),legacy);}
        catch(IOException invalid){return false;}
    }
    static boolean validDestination(URL url,boolean legacy){
        return ("https".equals(url.getProtocol())||legacy&&"http".equals(url.getProtocol()))
                &&!url.getHost().isEmpty()&&url.getUserInfo()==null&&url.getHost().indexOf(' ')==-1
                &&url.getPort()<=65535&&url.getPort()!=0&&url.getAuthority().indexOf('\\')<0;
    }

    // The public API has no need for authenticated redirects. Reject them before resending a body.
    static HttpURLConnection open(String address,boolean post,boolean artwork)throws IOException{
        URL url=new URL(address);
        boolean local=allowLocalFixtures&&!post&&"http".equals(url.getProtocol())&&"127.0.0.1".equals(url.getHost());
        if(post&&!address.startsWith(StremioClient.API))throw new IOException("Invalid account service");
        boolean fixed=post||address.startsWith(StremioClient.LINK)||local;
        for(int step=0;step<6;step++){
            if(!validDestination(url,local))throw new IOException("HTTPS required");
            contact(url.getHost());
            HttpURLConnection c=(HttpURLConnection)url.openConnection();
            boolean keep=false;
            try{
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(artwork?5000:10000);
                c.setReadTimeout(artwork?7000:15000);
                c.setRequestProperty("User-Agent",artwork?"LumaTV/0.3":"LumaTV/0.3 (Android TV)");
                if(!artwork)c.setRequestProperty("Accept","application/json");
                if(!post){
                    int code=c.getResponseCode();
                    if(!fixed&&(code==301||code==302||code==303||code==307||code==308)){
                        String location=c.getHeaderField("Location");
                        if(location==null)throw new IOException("Missing redirect destination");
                        url=new URL(url,location);
                        continue;
                    }
                    if(code<200||code>=300)throw new IOException("HTTP "+code);
                }
                keep=true;
                return c;
            }finally{if(!keep)c.disconnect();}
        }
        throw new IOException("Too many redirects");
    }
}
