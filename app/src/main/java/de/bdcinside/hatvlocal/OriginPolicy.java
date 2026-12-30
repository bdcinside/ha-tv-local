package de.bdcinside.hatvlocal;

import java.net.URI;
import java.net.InetAddress;
import java.net.Inet4Address;
import java.util.Locale;
import java.util.regex.Pattern;

/** Only a pinned RFC1918 IPv4 origin and an opt-in HTTPS Windy resource exception. */
final class OriginPolicy {
    private static final Pattern LABEL = Pattern.compile("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?");
    static final Pattern PANEL = Pattern.compile("/[a-zA-Z0-9][a-zA-Z0-9_-]{0,127}");
    private OriginPolicy() {}
    static String origin(String value) {
        try {
            URI u = new URI(value);
            String scheme = u.getScheme();
            if (scheme == null || u.getRawUserInfo() != null) return null;
            scheme = scheme.toLowerCase(Locale.ROOT);
            if (!scheme.equals("http") && !scheme.equals("https")) return null;
            String host = u.getHost();
            if (!privateIp(host)) return null;
            int port = u.getPort() < 0 ? (scheme.equals("https") ? 443 : 80) : u.getPort();
            if (port < 1 || port > 65535) return null;
            return scheme + "://" + host + ":" + port;
        } catch (Exception e) { return null; }
    }
    private static boolean privateIp(String host) {
        if (host == null) return false;
        String[] parts = host.split("\\.", -1);
        if (parts.length != 4) return false;
        int[] values = new int[4];
        try {
            for (int i=0;i<4;i++) {
                values[i] = Integer.parseInt(parts[i]);
                if (values[i]<0 || values[i]>255 || !parts[i].equals(Integer.toString(values[i]))) return false;
            }
        } catch (NumberFormatException e) { return false; }
        return values[0]==10 || values[0]==172 && values[1]>=16 && values[1]<=31 || values[0]==192 && values[1]==168;
    }
    static String candidate(String input, String inputPort, boolean tls) {
        try {
            String host=input.trim().toLowerCase(Locale.ROOT);
            int port=Integer.parseInt(inputPort.trim());
            if (port<1 || port>65535 || host.isEmpty() || host.length()>253 || !host.matches("[a-z0-9.-]+")) return null;
            String url=(tls?"https":"http")+"://"+host+":"+port;
            if (origin(url)!=null) return url;
            if (host.matches("[0-9.]+")) return null;
            String[] labels=host.split("\\.",-1);
            for (String label:labels) if (!LABEL.matcher(label).matches()) return null;
            if (labels.length!=1 && !host.endsWith(".local") && !host.endsWith(".lan")
                    && !host.endsWith(".home.arpa") && !host.endsWith(".fritz.box")) return null;
            return url;
        } catch (Exception e) { return null; }
    }
    /** DNS on background thread, then use a numeric address, never the resolved DNS name. */
    static String resolve(String candidate) {
        try {
            URI uri=new URI(candidate);
            if (uri.getRawUserInfo()!=null || uri.getRawQuery()!=null || uri.getRawFragment()!=null ||
                (uri.getRawPath()!=null && !uri.getRawPath().isEmpty() && !uri.getRawPath().equals("/"))) return null;
            String direct=origin(candidate);
            if (direct!=null) return direct;
            if (uri.getHost()==null || uri.getPort()<1 ||
                candidate(uri.getHost(),Integer.toString(uri.getPort()),"https".equals(uri.getScheme()))==null) return null;
            for (InetAddress a:InetAddress.getAllByName(uri.getHost())) {
                if (a instanceof Inet4Address) {
                    String result=origin(uri.getScheme()+"://"+a.getHostAddress()+":"+uri.getPort());
                    if (result!=null) return result;
                }
            }
        } catch (Exception ignored) {}
        return null;
    }
    static boolean sameOrigin(String expected,String target) {
        String a=origin(expected);
        return a!=null && a.equals(origin(target));
    }
    static String panel(String url) {
        try {
            String path=new URI(url).getPath();
            if (path==null) return "";
            String[] parts=path.split("/");
            if (parts.length<2) return "";
            String name="/"+parts[1];
            return PANEL.matcher(name).matches()?name:"";
        } catch (Exception e) { return ""; }
    }
    static boolean windyResource(String url) {
        try {
            URI u=new URI(url);
            if (!"https".equalsIgnoreCase(u.getScheme()) || u.getRawUserInfo()!=null ||
                (u.getPort()!=-1 && u.getPort()!=443) || u.getHost()==null) return false;
            String host=u.getHost().toLowerCase(Locale.ROOT);
            return host.equals("windy.com") || host.endsWith(".windy.com");
        } catch (Exception e) { return false; }
    }
    static boolean windyFrame(String url) {
        if (!windyResource(url)) return false;
        try {
            URI u=new URI(url);
            return "embed.windy.com".equalsIgnoreCase(u.getHost()) &&
              ("/embed.html".equals(u.getPath()) || "/embed2.html".equals(u.getPath()));
        } catch (Exception e) { return false; }
    }
    static boolean navigation(String local,String target,boolean mainFrame,boolean windy) {
        return sameOrigin(local,target) || (!mainFrame && windy && windyFrame(target));
    }
    static boolean request(String local,String target,boolean mainFrame,boolean windy,String method) {
        return sameOrigin(local,target) || (!mainFrame && windy && windyResource(target) &&
          ("GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method)));
    }
}
