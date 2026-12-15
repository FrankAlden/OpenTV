package io.github.frankalden.opentv;

import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

public class DetailActivity extends Tv {
    LinearLayout root;
    Catalog.Item item;
    int line,ep;
    long position;
    boolean played;
    TextView favorite;

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        root=col();root.setBackgroundColor(BG);
        layout();
        try{
            item=Catalog.Item.restore(new JSONObject(getIntent().getStringExtra("item")));
            fetch();
        }catch(Exception e){finish();}
    }
    void layout(){inset(root,36,24);setContentView(root);}
    void fetch(){
        root.removeAllViews();
        status(root,"正在加载「"+item.name+"」…");
        Catalog.Source site=new Catalog.Source(item.site,item.api);
        String api=Catalog.url(item.api,"ac","detail","ids",item.id);
        load(()->Catalog.parse(Net.get(api),site),page->{
            for(Catalog.Item result:page.items)if(result.id.equals(item.id)&&!result.lines.isEmpty()){
                item=result;
                restore();
                if(getIntent().getBooleanExtra("resume",false)&&position>0)play(ep,position);
                return;
            }
            error("此片源没有可直接播放的线路。请尝试另一个片源。");
        },()->error("暂时无法连接到"+item.site+"，请重试或更换片源。"));
    }
    void error(String message){
        root.removeAllViews();
        status(root,message);
        LinearLayout actions=row();
        TextView retry=action(actions,"重试",this::fetch);
        action(actions,"返回",this::finish);
        add(root,actions,MATCH,46);retry.requestFocus();
    }
    void restore(){
        JSONObject record=library.record(Library.RECENT,item);
        line=0;ep=0;position=0;
        if(record!=null){
            line=valid(record.optInt("line"),item.lines.size());
            ep=valid(record.optInt("ep"),item.lines.get(line).episodes.size());
            position=Math.max(0,record.optLong("ms"));
        }
        show();
    }
    static int valid(int n,int count){return n<0||n>=count?0:n;}
    void show(){
        root.removeAllViews();
        LinearLayout info=row();add(root,info,MATCH,206);
        add(info,art(item.cover),139,MATCH);
        gap(info,24);
        LinearLayout panel=col();
        add(info,panel,0,MATCH,1);
        add(panel,text(item.site+"    /    "+item.type+"    "+item.tag,15,MINT,true),MATCH,25);
        add(panel,text(item.name,28,WHITE,true),MATCH,48);
        TextView plot=text(item.description.isEmpty()?"请选择下方剧集开始播放":item.description,15,SOFT,false);
        plot.setMaxLines(3);plot.setLineSpacing(dp(3),1);
        add(panel,plot,MATCH,0,1);
        LinearLayout buttons=row();
        String first=position>0?"继续  "+time(position):"播放";
        TextView play=action(buttons,first,()->play(ep,position));
        if(position>0)action(buttons,"从头播放",()->play(ep,0));
        favorite=action(buttons,library.favorite(item)?"取消收藏":"加入收藏",()->favorite.setText(library.toggle(item)?"取消收藏":"加入收藏"));
        if(item.lines.size()>1)action(buttons,"切换线路",()->choose("选择线路",item.lines,line,i->{
            line=i;position=0;ep=valid(ep,item.lines.get(i).episodes.size());show();
        }));
        action(buttons,"返回",this::finish);
        add(panel,buttons,MATCH,45);
        gap(root,17);
        Catalog.Line selected=item.lines.get(line);
        String label=selected.episodes.get(ep).name;
        add(root,text("选集   ·   "+selected.episodes.size()+" 集     /     "+selected.name+"     /     当前 "+label,16,WHITE,true),MATCH,38);
        List<String> names=new ArrayList<>();
        for(int i=0;i<selected.episodes.size();i++)names.add((ep==i?"▶  ":"")+selected.episodes.get(i).name);
        GridView grid=labels(names,6,i->play(i,i==ep?position:0));
        add(root,grid,MATCH,0,1);
        grid.setSelection(ep);
        play.requestFocus();
    }
    void play(int selected,long ms){
        played=true;
        WatchActivity.vod(this,item,line,selected,ms);
    }
    @Override protected void onResume(){
        super.onResume();
        if(played){played=false;restore();}
    }
}
