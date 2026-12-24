package io.github.frankalden.opentv;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.text.InputFilter;
import android.widget.EditText;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.UUID;

final class Danmaku {
    final WatchActivity host;
    final DanmakuView view;
    final SharedPreferences prefs;
    final HashSet<Long> muted=new HashSet<>();
    String room="";
    int epoch;
    boolean active,enabled,loaded;
    JSONArray rows=new JSONArray();
    final Runnable poll=()->fetch(false);

    Danmaku(WatchActivity host){
        this.host=host;
        view=new DanmakuView(host);
        prefs=host.getSharedPreferences("danmaku",0);
        enabled=prefs.getBoolean("enabled",false);
        view.setAlpha(prefs.getFloat("alpha",.85f));
    }
    void stop(){
        active=false;
        epoch++;
        host.ui.removeCallbacks(poll);
        view.setCues(Collections.emptyList());
    }
    void start(){
        stop();
        active=true;
        String next=DanmakuData.room(host.item().name,host.item().year,host.route().episodes.get(host.ep).name,host.ep);
        if(!room.equals(next)){muted.clear();view.offset=0;}
        room=next;
        loaded=false;
        rows=new JSONArray();
        if(enabled)fetch(true);
    }
    void fetch(boolean first){
        if(!enabled||!active)return;
        int ticket=++epoch;
        host.ui.removeCallbacks(poll);
        String target=room;
        host.load(()->DanmakuData.request(target,null),result->{
            if(epoch!=ticket)return;
            JSONArray list=result.optJSONArray("items");
            if(list==null){offline(first);return;}
            loaded=true;
            rows=list;
            render();
            host.ui.postDelayed(poll,15000);
        },()->{if(epoch==ticket)offline(first);});
    }
    void offline(boolean first){
        if(first)host.notifyUser("弹幕暂时无法连接，稍后自动重试");
        host.ui.postDelayed(poll,45000);
    }
    void render(){
        ArrayList<DanmakuView.Cue> cues=new ArrayList<>();
        long mine=prefs.getLong("last:"+room,-1);
        for(int i=0;i<rows.length();i++){
            JSONObject obj=rows.optJSONObject(i);
            if(obj==null)continue;
            long id=obj.optLong("id",-1),ms=obj.optLong("ms",-1);
            String text=obj.optString("message","");
            if(id>0&&!muted.contains(id)&&ms>=0&&ms<=86400000&&!text.isEmpty()&&text.length()<=60)
                cues.add(new DanmakuView.Cue(ms,text,id==mine?0x81efd2:0xffffff));
        }
        Collections.sort(cues,(a,b)->Long.compare(a.ms,b.ms));
        view.setCues(cues);
    }
    void enable(boolean on){
        enabled=on;
        prefs.edit().putBoolean("enabled",on).apply();
        start();
        host.notifyUser(on?"已开启弹幕":"已关闭弹幕");
    }
    void open(){
        host.menu(false);
        if(!enabled){
            host.confirm("开启点播弹幕？","将按片名、年份和集数生成房间标识，连接 OpenTV 弹幕服务。发送的文字和时间点对同集观众公开。可随时关闭。",()->{enable(true);options();});
        }else options();
    }
    void options(){
        String target=room;
        String status=loaded?rows.length()+" 条":"同步中";
        host.choose("弹幕 · "+status,Arrays.asList("发弹幕","透明度","时间校准","撤回我在本集的上一条","举报并隐藏","关闭弹幕"),-1,i->{
            if(!target.equals(room)||!active)return;
            if(i==0)compose();
            if(i==1)host.choose("不透明度",Arrays.asList("50%","70%","85%","100%"),-1,k->{
                float alpha=new float[]{.5f,.7f,.85f,1f}[k];
                prefs.edit().putFloat("alpha",alpha).apply();view.setAlpha(alpha);
            });
            if(i==2)host.choose("本集弹幕时间",Arrays.asList("提前 5 秒","提前 2 秒","同步","延后 2 秒","延后 5 秒"),-1,k->{
                view.offset=new int[]{-5000,-2000,0,2000,5000}[k];view.invalidate();
            });
            if(i==3){
                long id=prefs.getLong("last:"+room,-1);
                if(id<1){host.notifyUser("本机暂无可撤回的弹幕");return;}
                String secret=prefs.getString("secret:"+room,"");
                host.confirm("撤回弹幕","从本集公开弹幕中删除你的上一条？",()->post(target,"remove",id,0,"",secret));
            }
            if(i==4)report();
            if(i==5)enable(false);
        });
    }
    void compose(){
        if(host.player==null||!host.ready||host.failed||host.finished){host.notifyUser("请在播放时发送");return;}
        String target=room;
        long ms=host.player.getCurrentPosition();
        boolean playing=host.player.getPlayWhenReady();
        if(playing)host.toggle();
        EditText field=new EditText(host);
        field.setSingleLine();field.setHint("说点什么，最多 60 字");
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(60)});
        AlertDialog d=new AlertDialog.Builder(host).setTitle("发弹幕 · "+host.time(ms))
            .setMessage("同集观众可见，勿发送隐私或广告。").setView(field)
            .setNegativeButton("取消",null).setPositiveButton("公开发送",(w,i)->{
                String message=field.getText().toString().trim();
                if(message.isEmpty()){host.notifyUser("空白弹幕未发送");return;}
                post(target,"send",0,ms,message,UUID.randomUUID().toString().replace("-",""));
            }).create();
        d.setOnDismissListener(w->{
            if(playing&&active&&host.paused&&target.equals(room)&&host.player!=null&&!host.failed)host.toggle();
        });
        d.show();field.requestFocus();
    }
    void report(){
        ArrayList<String> labels=new ArrayList<>();
        ArrayList<Long> ids=new ArrayList<>();
        String target=room;
        for(int i=rows.length()-1;i>=0;i--){
            JSONObject o=rows.optJSONObject(i);
            if(o==null||muted.contains(o.optLong("id")))continue;
            labels.add(host.time(o.optLong("ms"))+"  "+o.optString("message"));
            ids.add(o.optLong("id"));
        }
        host.choose("选择要举报的弹幕",labels,-1,i->host.confirm("举报并隐藏？",labels.get(i),()->{
            if(!room.equals(target))return;
            muted.add(ids.get(i));render();post(target,"report",ids.get(i),0,"","");
        }));
    }
    void post(String target,String action,long id,long ms,String text,String secret){
        if(!enabled||!active||!target.equals(room)){host.notifyUser("已切换剧集，操作取消");return;}
        host.load(()->DanmakuData.request(target,new JSONObject().put("action",action).put("id",id)
                .put("ms",ms).put("message",text).put("secret",secret)),result->{
            int err=result.optInt("error");
            if(err!=0){host.notifyUser(err==429?"请勿重复或频繁发送":err==400?"请检查文字，不支持链接等内容":"操作未成功");return;}
            if(action.equals("send")){
                prefs.edit().putLong("last:"+target,result.optLong("id")).putString("secret:"+target,secret).apply();
                host.notifyUser("弹幕已发送");
            }else if(action.equals("remove")){
                prefs.edit().remove("last:"+target).remove("secret:"+target).apply();host.notifyUser("已撤回");
            }else host.notifyUser("已提交举报");
            if(target.equals(room)&&enabled&&active)fetch(false);
        },()->host.notifyUser("网络异常，请确认弹幕状态"));
    }
}
