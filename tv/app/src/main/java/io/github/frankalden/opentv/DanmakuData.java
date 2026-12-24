package io.github.frankalden.opentv;

import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.io.OutputStream;
import org.json.JSONObject;

final class DanmakuData {
    static final String API="https://opentv-danmaku.wholebadger.chatgpt.site/v1/rooms/";
    static final Pattern EP=Pattern.compile("^(?:第|ep?|episode)?\\s*0*(\\d{1,4})(?:\\s*[集话期]|\\b|$)",Pattern.CASE_INSENSITIVE);

    static String room(String title,String year,String label,int index){
        String normalized=Normalizer.normalize(title,Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT).replaceAll("[\\s\\p{Z}]+","");
        Matcher m=EP.matcher(Normalizer.normalize(label.trim(),Normalizer.Form.NFKC));
        int episode=m.find()?Integer.parseInt(m.group(1)):index+1;
        String key="opentv:1\n"+normalized+"\n"+BrowseYears.normalize(year)+"\n"+episode;
        try{
            byte[] hash=MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            StringBuilder b=new StringBuilder();
            for(byte h:hash)b.append(Integer.toHexString(256+(h&255)).substring(1));
            return b.toString();
        }catch(Exception e){throw new IllegalStateException(e);}
    }
    static JSONObject request(String room,JSONObject body)throws Exception {
        HttpURLConnection c=(HttpURLConnection)new URL(API+room).openConnection();
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(5500);
        c.setReadTimeout(7000);
        c.setRequestProperty("User-Agent",Net.AGENT);
        c.setRequestProperty("Accept","application/json");
        try{
            if(body!=null){
                byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type","application/json");
                c.setFixedLengthStreamingMode(bytes.length);
                try(OutputStream stream=c.getOutputStream()){stream.write(bytes);}
            }
            int status=c.getResponseCode();
            if(status!=200&&status!=201)return new JSONObject().put("error",status);
            return new JSONObject(new String(Net.read(c.getInputStream(),1024*1024),StandardCharsets.UTF_8));
        }finally{c.disconnect();}
    }
}
