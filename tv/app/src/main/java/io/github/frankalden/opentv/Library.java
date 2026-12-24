package io.github.frankalden.opentv;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.AtomicFile;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

final class Library {
    static final String RECENT="recent", FAV="favorites", SEARCH="searches";
    final SharedPreferences prefs;
    final Context app;
    final AtomicFile custom;

    Library(Context context) {
        app=context.getApplicationContext();
        prefs=app.getSharedPreferences("opentv",Context.MODE_PRIVATE);
        custom=new AtomicFile(new File(app.getFilesDir(),"sources.json"));
    }
    Catalog.Config config() throws Exception {
        if(prefs.getBoolean("custom",false)) {
            return Catalog.config(new String(custom.readFully(),StandardCharsets.UTF_8));
        }
        return Catalog.config(new String(Net.read(app.getAssets().open("default.json"),Net.LIMIT),StandardCharsets.UTF_8));
    }
    void importConfig(String raw,String from) throws Exception {
        Catalog.config(raw);
        FileOutputStream out=custom.startWrite();
        try {
            out.write(raw.getBytes(StandardCharsets.UTF_8));
            custom.finishWrite(out);
        } catch (IOException e) { custom.failWrite(out); throw e; }
        prefs.edit().putString("subscription",from).putBoolean("custom",true).putInt("site",0).apply();
    }
    void resetConfig(){
        prefs.edit().remove("subscription").remove("custom").remove("site").apply();
        custom.delete();
    }
    JSONArray array(String key){
        try {return new JSONArray(prefs.getString(key,"[]"));}
        catch(Exception e){return new JSONArray();}
    }
    void clear(String key){prefs.edit().remove(key).apply();}
    void search(String query,boolean add) {
        JSONArray old=array(SEARCH), next=new JSONArray();
        if(add)next.put(query);
        for(int i=0;i<old.length()&&next.length()<12;i++)
            if(!old.optString(i).equals(query))next.put(old.optString(i));
        prefs.edit().putString(SEARCH,next.toString()).apply();
    }
    List<Catalog.Item> items(String key){
        List<Catalog.Item> list=new ArrayList<>();
        JSONArray a=array(key);
        for(int i=0;i<a.length();i++){
            try {list.add(Catalog.Item.restore(a.getJSONObject(i)));}
            catch(Exception ignored){}
        }
        return list;
    }
    JSONObject record(String key,Catalog.Item item) {
        JSONArray a=array(key);
        for(int i=0;i<a.length();i++){
            JSONObject o=a.optJSONObject(i);
            if(o!=null && item.key().equals(Catalog.channelKey(o.optString("key"))))return o;
        }
        return null;
    }
    void remove(String key,Catalog.Item item){update(key,item.key(),null);}
    boolean favorite(Catalog.Item item){return record(FAV,item)!=null;}
    boolean toggle(Catalog.Item item){
        boolean on=!favorite(item);
        update(FAV,item.key(),on?item.meta():null);
        return on;
    }
    private void update(String key,String id,JSONObject entry){
        JSONArray old=array(key), next=new JSONArray();
        if(entry!=null)next.put(entry);
        for(int i=0;i<old.length()&&next.length()<160;i++) {
            JSONObject o=old.optJSONObject(i);
            if(o!=null&&!id.equals(Catalog.channelKey(o.optString("key"))))next.put(o);
        }
        prefs.edit().putString(key,next.toString()).apply();
    }
    void save(Catalog.Item item,int line,int ep,long position,long duration) {
        try{
            JSONObject entry=item.meta().put("line",line).put("ep",ep).put("ms",position)
                .put("length",duration).put("label",item.lines.get(line).episodes.get(ep).name);
            update(RECENT,item.key(),entry);
        }catch(Exception ignored){}
    }
    String lineKey(Catalog.Item item) { return "line:"+item.key(); }
    int best(Catalog.Item item) {
        return LivePolicy.pick(costs(item),java.util.Collections.emptySet(),java.util.Collections.emptyMap());
    }
    private JSONObject history(Catalog.Item item){
        try{return new JSONObject(prefs.getString("quality:"+item.key(),"{}"));}
        catch(Exception e){return new JSONObject();}
    }
    int[] costs(Catalog.Item item){
        JSONObject history=history(item);
        String saved=prefs.getString(lineKey(item),"");
        int[] result=new int[item.lines.size()];
        long now=System.currentTimeMillis();
        for(int i=0;i<result.length;i++){
            String id=addressId(item,i);
            JSONArray record=history.optJSONArray(id);
            result[i]=record!=null?LivePolicy.cost(record.optInt(0),now-record.optLong(1)):
                    saved.equals(id)?LivePolicy.UNKNOWN-1:LivePolicy.UNKNOWN;
        }
        return result;
    }
    static String addressId(Catalog.Item item,int i) {
        return Integer.toHexString(item.lines.get(i).episodes.get(0).url.hashCode());
    }
    void quality(Catalog.Item item,int line,int cost) {
        // Keep only current routes. Signed/expiring stream URLs never go into preferences.
        JSONObject previous=history(item), next=new JSONObject();
        try {
            for(int i=0;i<item.lines.size();i++){
                String id=addressId(item,i);
                if(i==line)next.put(id,new JSONArray().put(cost).put(System.currentTimeMillis()));
                else if(previous.has(id))next.put(id,previous.get(id));
            }
            prefs.edit().putString("quality:"+item.key(),next.toString()).remove(lineKey(item)).apply();
        }catch(org.json.JSONException ignored){}
    }
}
