package io.github.frankalden.opentv;

import android.view.*;
import android.widget.*;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;
import static io.github.frankalden.opentv.Tv.*;

/** One scrolling surface for the feature, section tools and recycled poster rows. */
final class PosterFeed extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    private final Tv a;
    private final List<Catalog.Item> items;
    private final View header;
    private final Pick select,hold;
    private final int height;
    private final boolean search;
    final RecyclerView view;

    PosterFeed(Tv owner,List<Catalog.Item> data,View top,Pick click,Pick longClick) {
        a=owner;items=data;header=top;select=click;hold=longClick;
        search=data instanceof VodSearch.Results;
        int width=a.getResources().getConfiguration().screenWidthDp;
        int count=Math.max(2,Math.min(6,(width-20)/108));
        height=Math.max(115,Math.round(((width-20)/count-10)*1.43f));
        GridLayoutManager layout=new GridLayoutManager(a,count);
        layout.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup(){
            @Override public int getSpanSize(int position){return position==0?count:1;}
        });
        view=new RecyclerView(a);
        view.setLayoutManager(layout);
        view.setClipToPadding(false);
        view.setPadding(a.dp(11),0,a.dp(11),a.dp(10));
        view.setAdapter(this);
    }
    @Override public int getItemCount(){return items.size()+1;}
    @Override public int getItemViewType(int pos){return pos==0?0:1;}
    @Override public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup p,int type){
        if(type==0) {
            header.setLayoutParams(new RecyclerView.LayoutParams(MATCH,WRAP));
            return new RecyclerView.ViewHolder(header){};
        }
        return new Tile(a.col());
    }
    @Override public void onBindViewHolder(RecyclerView.ViewHolder h,int pos){
        if(pos>0)((Tile)h).bind(pos-1);
    }
    final class Tile extends RecyclerView.ViewHolder {
        final ImageView cover;
        final TextView title,sub,metadata;
        Tile(LinearLayout box){
            super(box);
            box.setLayoutParams(new RecyclerView.LayoutParams(MATCH,WRAP));
            box.setPadding(a.dp(5),0,a.dp(5),a.dp(13));
            cover=a.art("");
            a.add(box,cover,MATCH,height);
            title=a.text("",14,WHITE,true);
            sub=a.text("",12,SOFT,false);
            a.gap(box,6);a.add(box,title,MATCH,20);
            metadata=search?a.text("",11,MINT,false):null;
            if(search)a.add(box,metadata,MATCH,17);
            a.add(box,sub,MATCH,18);
            box.setOnClickListener(v->pick(select));
            if(hold!=null)box.setOnLongClickListener(v->{pick(hold);return true;});
        }
        void pick(Pick callback){
            int p=getBindingAdapterPosition();
            if(p>0 && p<=items.size())callback.select(p-1);
        }
        void bind(int i){
            Catalog.Item it=items.get(i);
            Net.image(cover,it.cover);
            title.setText(it.name);
            if(search)metadata.setText(((VodSearch.Results)items).caption(i));
            sub.setText(search?it.tag:it.site+(it.tag.isEmpty()?"":" · "+it.tag));
        }
    }
}
