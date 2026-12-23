package io.github.frankalden.opentv;

import java.net.URI;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/** Updates are a separate, fixed trust domain, unrelated to subscriptions. */
final class ReleasePolicy {
    static final String REPO="https://github.com/FrankAlden/OpenTV";
    static final String INDEX="https://api.github.com/repos/FrankAlden/OpenTV/releases?per_page=100";
    static final String PAGE=REPO+"/releases";
    static final long MAX=128L*1024*1024;
    static final String TV_CERT="c5410fd00b2e22f8b3a8d31ee20d495fc72983b1d8cf6f6638e11cb3805b1bdb";
    static final String PHONE_CERT="c69be43090874902796c1869d948bea829062ca618707f423a107efe8de55245";
    private static final Pattern VERSION=Pattern.compile("(0|[1-9][0-9]{0,6})\\.(0|[1-9][0-9]{0,6})\\.(0|[1-9][0-9]{0,6})");
    static boolean tv(String device){return "Android TV".equals(device);}
    static String pkg(String device){return "io.github.frankalden.opentv."+(tv(device)?"tv":"mobile");}
    static final class Offer {
        final String version,notes,url,digest,page; final long size;
        Offer(String v,String n,String u,String d,long s,String p){version=v;notes=n;url=u;digest=d;size=s;page=p;}
        boolean downloadable(){return !digest.isEmpty() && size>0 && size<=MAX;}
    }
    static boolean valid(String version){return version!=null && VERSION.matcher(version).matches();}
    static int compare(String a,String b){
        Matcher x=VERSION.matcher(a), y=VERSION.matcher(b);
        if(!x.matches()||!y.matches())throw new IllegalArgumentException("Version must be X.Y.Z");
        for(int i=1;i<=3;i++){int c=Integer.compare(Integer.parseInt(x.group(i)),Integer.parseInt(y.group(i)));if(c!=0)return c;}return 0;
    }
    static Offer find(String json,String device,String installed) throws Exception {
        if(!valid(installed)||!("Android".equals(device)||tv(device)))throw new IllegalArgumentException("Unsupported build");
        String prefix=tv(device)?"tv-v":"mobile-v", platform=tv(device)?"TV":"Mobile";
        JSONArray releases=new JSONArray(json);
        Offer best=null;
        for(int i=0;i<releases.length();i++){
            JSONObject r=releases.optJSONObject(i);
            if(r==null||!Boolean.FALSE.equals(r.opt("draft"))||!Boolean.FALSE.equals(r.opt("prerelease")))continue;
            String tag=r.optString("tag_name","");
            if(!tag.startsWith(prefix))continue;
            String v=tag.substring(prefix.length());
            if(!valid(v)||compare(v,installed)<=0||best!=null&&compare(v,best.version)<=0)continue;
            String page=PAGE+"/tag/"+tag;
            String file="OpenTV-"+platform+"-v"+v+".apk", url=REPO+"/releases/download/"+tag+"/"+file;
            String digest="";long size=0;int hits=0;
            JSONArray assets=r.optJSONArray("assets");
            if(assets!=null)for(int j=0;j<assets.length();j++){
                JSONObject a=assets.optJSONObject(j);
                if(a==null||!file.equals(a.optString("name")))continue;
                hits++;
                String d=a.optString("digest","");
                if(!url.equals(a.optString("browser_download_url"))||!"uploaded".equals(a.optString("state"))||!d.matches("sha256:[0-9a-f]{64}"))continue;
                digest=d.substring(7);size=a.optLong("size",0);
            }
            if(hits!=1||size<=0||size>MAX){digest="";size=0;}
            String raw=r.isNull("body")?"":r.optString("body","");
            String notes=raw.substring(0,Math.min(raw.length(),1800)).replaceAll("[\\p{Cf}\\p{Cc}&&[^\\n\\r\\t]]","").trim();
            best=new Offer(v,notes,url,digest,size,page);
        }
        return best;
    }
    static boolean allowedAssetTarget(URI u){
        String h=u.getHost();
        return "https".equals(u.getScheme()) && u.getPort()==-1 && u.getRawUserInfo()==null && u.getRawFragment()==null
            && ("release-assets.githubusercontent.com".equals(h)||"objects.githubusercontent.com".equals(h));
    }
    static String hex(byte[] b){char[] digits="0123456789abcdef".toCharArray(),out=new char[b.length*2];
        for(int i=0;i<b.length;i++){out[2*i]=digits[(b[i]&255)>>>4];out[2*i+1]=digits[b[i]&15];}return new String(out);}
    private ReleasePolicy(){}
}
