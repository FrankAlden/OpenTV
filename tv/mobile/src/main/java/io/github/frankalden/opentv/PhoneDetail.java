package io.github.frankalden.opentv;

import android.app.AlertDialog;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;

public final class PhoneDetail extends DetailActivity {
    final PhoneUi p=new PhoneUi(this);
    @Override boolean touch(){return true;}
    @Override Class<?> playerScreen(){return PhonePlayer.class;}
    @Override void layout(){
        LinearLayout page=col();
        p.toolbar(page,"影片详情",this::finish);
        inset(root,16,6);add(page,root,MATCH,0,1);
        p.mount(page);
    }
    @Override void error(String message){
        root.removeAllViews();status(root,message);
        add(root,p.button("重试",true,this::fetch),MATCH,48);gap(root,16);
    }
    @Override void show(){
        root.removeAllViews();
        LinearLayout info=row();
        add(info,art(item.cover),95,144);gap(info,16);
        LinearLayout meta=col();
        TextView title=p.label(item.name,21);title.setMaxLines(2);
        add(meta,title,MATCH,54);
        add(meta,text(item.site+"   "+item.type,13,MINT,true),MATCH,25);
        String description=item.description.isEmpty()?"暂无剧情简介":item.description;
        TextView plot=text(description,14,SOFT,false);
        plot.setMaxLines(3);plot.setLineSpacing(dp(2),1);
        plot.setOnClickListener(v->new AlertDialog.Builder(this).setTitle(item.name)
                .setMessage(description).setPositiveButton("关闭",null).show());
        add(meta,plot,MATCH,62);
        add(info,meta,0,MATCH,1);
        add(root,info,MATCH,148);
        gap(root,16);
        LinearLayout actions=row();
        TextView play=p.button(position>0?"继续 "+time(position):"立即播放",true,()->play(ep,position));
        p.playIcon(play);add(actions,play,0,48,1);gap(actions,8);
        favorite=p.button(library.favorite(item)?"已收藏":"收藏",false,()->favorite.setText(library.toggle(item)?"已收藏":"收藏"));
        if(position==0)p.mark(favorite,R.drawable.ic_star,MINT);
        add(actions,favorite,position==0?96:72,48);
        if(position>0){gap(actions,8);add(actions,p.button("从头播",false,()->play(ep,0)),70,48);}
        add(root,actions,MATCH,48);gap(root,12);
        Catalog.Line current=item.lines.get(line);
        LinearLayout row=row();
        add(row,p.label("选集 · "+current.episodes.size(),17),0,48,1);
        if(item.lines.size()>1){
            add(row,p.button(current.name+"  ▾",false,()->choose("选择线路",item.lines,line,i->{
                if(i==line)return;
                if(ep>=item.lines.get(i).episodes.size()){ep=0;position=0;}
                line=i;show();
            })),147,48);
        } else {
            TextView route=text(current.name,13,MINT,false);route.setMaxWidth(dp(140));
            add(row,route,WRAP,48);
        }
        add(root,row,MATCH,52);
        gap(root,6);
        List<String> names=new ArrayList<>();
        for(int i=0;i<current.episodes.size();i++)names.add((ep==i?"▶ ":"")+current.episodes.get(i).name);
        GridView grid=labels(names,names.size()<=2?names.size():3,i->play(i,i==ep?position:0));
        add(root,grid,MATCH,0,1);
        grid.setSelection(ep);
    }
}
