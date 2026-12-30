package de.bdcinside.hatvlocal;
public final class PolicyTest {
  private static void ok(boolean b){if(!b)throw new AssertionError();}
  public static void main(String[] args){
    String ha="http://192.168.2.89:8123";
    ok(ha.equals(OriginPolicy.origin(ha+"/dashboard-tv/0")));
    ok(OriginPolicy.origin("https://10.0.0.2").equals("https://10.0.0.2:443"));
    ok(OriginPolicy.origin("http://172.31.0.1:8123")!=null);
    for(String rejected:new String[]{"http://8.8.8.8","http://127.0.0.1","http://172.32.0.1","http://192.168.02.89:8123","http://user@192.168.2.89:8123","file:///tmp/x","http://[::1]:8123","http://192.168.2.89:65536"})
      ok(OriginPolicy.origin(rejected)==null);
    ok(OriginPolicy.candidate("ha.local","8123",false)!=null);
    ok(OriginPolicy.candidate("HA","8123",false)!=null);
    for(String name:new String[]{"example.com","http://192.168.2.89","192.168.2.89/dashboard","8.8.8.8","ha.local@evil.com","ha.local:8123"})
      ok(OriginPolicy.candidate(name,"8123",false)==null);
    ok(OriginPolicy.sameOrigin(ha,ha+"/auth/authorize"));
    ok(!OriginPolicy.sameOrigin(ha,"https://192.168.2.89:8123"));
    ok(!OriginPolicy.sameOrigin(ha,"http://192.168.2.89:8124"));
    String embed="https://embed.windy.com/embed.html?play=1";
    ok(OriginPolicy.navigation(ha,embed,false,true));
    ok(!OriginPolicy.navigation(ha,embed,true,true));
    ok(!OriginPolicy.navigation(ha,embed,false,false));
    ok(OriginPolicy.request(ha,"https://tiles.windy.com/a",false,true,"GET"));
    ok(!OriginPolicy.request(ha,"https://tiles.windy.com/a",true,true,"GET"));
    ok(!OriginPolicy.request(ha,"https://tiles.windy.com/a",false,true,"POST"));
    for(String bad:new String[]{"https://windy.com.evil.example/a","https://evilwindy.com/a","http://embed.windy.com/embed.html","https://embed.windy.com:444/embed.html","https://ha-token@embed.windy.com/embed.html","https://example.com/a"})
      ok(!OriginPolicy.request(ha,bad,false,true,"GET"));
    ok(OriginPolicy.panel(ha+"/dashboard-tv/0").equals("/dashboard-tv"));
    System.out.println("PASS: private IPv4, pinned origin and HTTPS Windy request policy.");
  }
}
