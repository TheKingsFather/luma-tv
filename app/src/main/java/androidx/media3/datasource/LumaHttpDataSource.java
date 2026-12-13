package androidx.media3.datasource;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Media3 1.3.1 exposes its per-hop connection hook only inside this package.
 * Keep the override checked by javac and retest redirects when updating Media3.
 * The player still handles ranges, seeking, buffering and transfers as before.
 */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
public final class LumaHttpDataSource extends DefaultHttpDataSource {
    public interface Connections {
        HttpURLConnection open(URL url,boolean secureHopSeen)throws IOException;
    }
    private final Connections connections;
    private boolean secureHopSeen;

    @SuppressWarnings("deprecation")
    public LumaHttpDataSource(Connections connections){
        // true makes Media3 follow redirects itself, calling openConnection for each hop.
        // No shared request properties. Credentials are attached per connection.
        super("LumaTV/0.3",12000,15000,true,null);
        this.connections=connections;
    }

    @Override public long open(DataSpec spec)throws HttpDataSourceException{
        secureHopSeen=false;
        return super.open(spec);
    }

    @Override HttpURLConnection openConnection(URL url)throws IOException{
        HttpURLConnection connection=connections.open(url,secureHopSeen);
        secureHopSeen|="https".equals(url.getProtocol());
        return connection;
    }
}
