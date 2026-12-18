package tv.luma;

import java.util.Locale;

final class PlayerReadout {
    static String stats(String codec, String mime, int bitrate, float frameRate) {
        StringBuilder label=new StringBuilder();
        if(codec!=null&&!codec.isEmpty())label.append(codec.split("[.,]",2)[0].toUpperCase(Locale.ROOT));
        else if(mime!=null)label.append(mime.replace("video/","").toUpperCase(Locale.ROOT));
        if(bitrate>0)append(label,String.format(Locale.US,"%.2f Mbps",bitrate/1000000.0));
        if(frameRate>0)append(label,String.format(Locale.US,"%.2f fps",frameRate));
        return label.toString();
    }
    private static void append(StringBuilder label,String value){
        if(label.length()>0)label.append("   ·   ");
        label.append(value);
    }
    static int countdown(long remaining,float speed){
        if(remaining<=0||speed<=0)return 0;
        int seconds=(int)Math.ceil(remaining/(1000.0*speed));
        return seconds<=10?seconds:0;
    }
}
