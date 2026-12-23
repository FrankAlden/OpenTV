package io.github.frankalden.opentv;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReleasePolicyTest {
    static final String digest="ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    static JSONObject release(String tag,String file) throws Exception{
        JSONObject asset=new JSONObject().put("name",file).put("digest","sha256:"+digest).put("size",3).put("state","uploaded")
            .put("browser_download_url",ReleasePolicy.REPO+"/releases/download/"+tag+"/"+file);
        return new JSONObject().put("tag_name",tag).put("draft",false).put("prerelease",false).put("body","更新说明").put("assets",new JSONArray().put(asset));
    }
    static ReleasePolicy.Offer find(JSONObject... rows)throws Exception{
        JSONArray a=new JSONArray();for(JSONObject r:rows)a.put(r);return ReleasePolicy.find(a.toString(),"Android TV","0.1.2");
    }
    @Test public void newestStablePerPlatformOnly()throws Exception{
        JSONObject tv=release("tv-v0.1.10","OpenTV-TV-v0.1.10.apk");
        assertEquals("0.1.10",find(release("tv-v0.1.4","OpenTV-TV-v0.1.4.apk"),tv,
            release("mobile-v9.1.0","OpenTV-Mobile-v9.1.0.apk"),release("tv-v9.0.0","x").put("draft",true),
            release("tv-v8.0.0","x").put("prerelease",true),release("tv-v0.3.0-beta","x")).version);
        assertNull(find(release("tv-v0.1.2","x"),release("tv-v0.0.9","x")));
        assertNull(find(release("v99.0.0","x")));
        assertTrue(find(tv).downloadable());
    }
    @Test public void unsupportedOrAmbiguousAssetManualOnly()throws Exception{
        String tag="tv-v0.1.3", file="OpenTV-TV-v0.1.3.apk";
        JSONObject r=release(tag,file);JSONObject a=r.getJSONArray("assets").getJSONObject(0);
        r.put("html_url","https://untrusted.invalid/");
        a.put("browser_download_url","https://untrusted.invalid/"+file);
        assertFalse(find(r).downloadable());assertTrue(find(r).page.startsWith(ReleasePolicy.PAGE+"/tag/tv-"));
        a.put("browser_download_url",ReleasePolicy.REPO+"/releases/download/"+tag+"/"+file);
        a.remove("digest");assertFalse(find(r).downloadable());a.put("digest","sha256:"+digest);
        a.put("size",0);assertFalse(find(r).downloadable());a.put("size",ReleasePolicy.MAX+1);assertFalse(find(r).downloadable());
        a.put("size",3);a.put("state","open");assertFalse(find(r).downloadable());
        a.put("state","uploaded");r.getJSONArray("assets").put(a);assertFalse(find(r).downloadable());
    }
    @Test public void redirectsMustBePinnedHttps()throws Exception{
        assertTrue(ReleasePolicy.allowedAssetTarget(new URI("https://release-assets.githubusercontent.com/path?x=1")));
        for(String u:new String[]{"http://objects.githubusercontent.com/x","https://objects.githubusercontent.com:443/x",
               "https://foo@objects.githubusercontent.com/x","https://objects.githubusercontent.com.evil.invalid/x","https://evil.invalid/x"})
            assertFalse(u,ReleasePolicy.allowedAssetTarget(new URI(u)));
    }
    @Test public void truncatedTooLongAndWrongBytesDenied()throws Exception{
        ReleasePolicy.Offer offer=find(release("tv-v0.1.3","OpenTV-TV-v0.1.3.apk"));
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        ReleaseUpdate.verifiedCopy(new ByteArrayInputStream(new byte[]{97,98,99}),out,offer);assertArrayEquals(new byte[]{97,98,99},out.toByteArray());
        for(byte[] bad:new byte[][]{new byte[]{},new byte[]{97,98,100},new byte[]{97,98,99,100}}){
            try{ReleaseUpdate.verifiedCopy(new ByteArrayInputStream(bad),new ByteArrayOutputStream(),offer);fail("accepted altered content");}catch(IOException expected){}
        }
    }
}
