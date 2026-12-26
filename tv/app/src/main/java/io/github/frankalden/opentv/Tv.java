package io.github.frankalden.opentv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;

abstract class Tv extends Activity {
    static final int BG=0xff08121c, PANEL=0xff162637, SOFT=0xffb7c9da, WHITE=0xfff4faff,
            MINT=0xff81efd2, DARK=0xff06241f, ON=0xff18453f;
    static final int MATCH=ViewGroup.LayoutParams.MATCH_PARENT, WRAP=ViewGroup.LayoutParams.WRAP_CONTENT;
    static final int[][] STATES={{android.R.attr.state_focused},{android.R.attr.state_pressed},
            {android.R.attr.state_activated},{}};
    final Handler ui=new Handler(Looper.getMainLooper());
    Library library;
    float scale;
    volatile int generation;
    Toast toast;
    interface Pick { void select(int index); }
    interface Result<T>{ void done(T value); }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        android.util.DisplayMetrics dm=getResources().getDisplayMetrics();
        scale=touch()?dm.density:Math.min(dm.widthPixels/960f,dm.heightPixels/540f);
        library=new Library(this);
        immersive();
    }
    boolean touch(){return false;}
    Class<?> playerScreen(){return WatchActivity.class;}
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(focused)immersive();
    }
    @SuppressWarnings("deprecation")
    private void immersive(){
        if(touch() && !(this instanceof WatchActivity))return;
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN |
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY |
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION |
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }
    @Override protected void onDestroy(){
        generation++;ui.removeCallbacksAndMessages(null);
        if(toast!=null)toast.cancel();
        super.onDestroy();
    }
    <T> void load(Callable<T> worker,Result<T> result,Runnable fail) {
        int ticket=generation;
        Net.IO.execute(()->{
            try{
                T value=worker.call();
                ui.post(()->{if(valid(ticket))result.done(value);});
            }catch(Exception e){ui.post(()->{if(valid(ticket))fail.run();});}
        });
    }
    boolean valid(int ticket){return !isFinishing()&&!isDestroyed()&&generation==ticket;}
    int dp(int size){return size<0?size:Math.round(size*scale);}
    void inset(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    GradientDrawable bg(int color,int radius) {
        GradientDrawable g=new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }
    LinearLayout row(){return linear(LinearLayout.HORIZONTAL);}
    LinearLayout col(){return linear(LinearLayout.VERTICAL);}
    LinearLayout linear(int orientation) {
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(orientation);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    void add(LinearLayout parent,View child,int width,int height) {add(parent,child,width,height,0);}
    void add(LinearLayout parent,View child,int width,int height,float weight) {
        parent.addView(child,new LinearLayout.LayoutParams(dp(width),dp(height),weight));
    }
    void gap(LinearLayout p,int size){add(p,new Space(this),size,size);}
    void put(FrameLayout parent,View v,int w,int h,int gravity) {
        parent.addView(v,new FrameLayout.LayoutParams(dp(w),dp(h),gravity));
    }
    TextView text(String label,int size,int color,boolean bold){
        TextView t=new TextView(this);
        t.setText(label);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,dp(size));
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setMaxLines(1);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setIncludeFontPadding(false);
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    TextView button(String title, Runnable action) {
        TextView b=text(title,15,WHITE,true);
        b.setGravity(Gravity.CENTER);
        b.setFocusable(true);
        b.setClickable(true);
        b.setMinHeight(dp(37));
        b.setMaxWidth(dp(230));
        inset(b,13,6);
        StateListDrawable d=new StateListDrawable();
        int[] fill={MINT,0xffe0fff8,ON,PANEL};
        for(int i=0;i<STATES.length;i++)d.addState(STATES[i],bg(fill[i],9));
        b.setTextColor(new ColorStateList(STATES,new int[]{DARK,DARK,MINT,WHITE}));
        b.setBackground(d);
        b.setOnClickListener(v->action.run());
        b.setOnFocusChangeListener((v,f)->v.animate().scaleX(f?1.035f:1f).scaleY(f?1.035f:1f).setDuration(105).start());
        return b;
    }
    TextView action(LinearLayout bar,String title,Runnable run) {
        TextView b=button(title,run);
        if(bar.getChildCount()>0) gap(bar,8);
        add(bar,b,WRAP,38);
        return b;
    }
    ImageView art(String address){
        ImageView v=new ImageView(this);
        v.setScaleType(ImageView.ScaleType.CENTER_CROP);
        v.setBackground(bg(PANEL,8));
        v.setClipToOutline(true);
        Net.image(v,address);
        return v;
    }
    void notifyUser(String s){
        if(toast!=null)toast.cancel();
        toast=Toast.makeText(this,s,Toast.LENGTH_SHORT);toast.show();
    }
    void choose(String title, List<?> values,int selected,Pick callback){
        if(values.isEmpty()){notifyUser("暂无可选项");return;}
        String[] labels=new String[values.size()];
        for(int i=0;i<labels.length;i++)labels[i]=String.valueOf(values.get(i));
        AlertDialog d=new AlertDialog.Builder(this).setTitle(title)
            .setSingleChoiceItems(labels,selected,(w,i)->{w.dismiss();callback.select(i);}).create();
        d.show();
        d.getListView().requestFocus();
        d.getListView().setSelection(Math.max(0,selected));
    }
    void confirm(String title,String message,Runnable ok){
        AlertDialog d=new AlertDialog.Builder(this).setTitle(title).setMessage(message)
            .setPositiveButton("确认",(w,i)->ok.run()).setNegativeButton("取消",null).show();
        d.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
    }
    TextView status(LinearLayout base,String message){
        TextView t=text(message,17,SOFT,false);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(3);
        add(base,t,MATCH,0,1);
        return t;
    }
    GridView grid(int columns) {
        GridView grid=new GridView(this);
        grid.setNumColumns(columns);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setHorizontalSpacing(dp(10));
        grid.setVerticalSpacing(dp(10));
        grid.setPadding(dp(4),dp(4),dp(4),dp(4));
        grid.setClipToPadding(false);
        grid.setVerticalScrollBarEnabled(false);
        grid.setCacheColorHint(Color.TRANSPARENT);
        GradientDrawable ring=bg(Color.TRANSPARENT,11);
        ring.setStroke(dp(3),MINT);
        StateListDrawable focus=new StateListDrawable();
        focus.addState(new int[]{android.R.attr.state_pressed},ring);
        focus.addState(new int[]{android.R.attr.state_focused},ring);
        focus.addState(new int[]{android.R.attr.state_selected},ring);
        grid.setSelector(focus);
        grid.setDrawSelectorOnTop(true);
        return grid;
    }
    GridView posters(List<Catalog.Item> items,boolean compact,Pick onClick) {
        boolean search=items instanceof VodSearch.Results;
        GridView g=grid(6);
        g.setAdapter(new BaseAdapter(){
            public int getCount(){return items.size();}
            public Catalog.Item getItem(int i){return items.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View reusable,ViewGroup parent) {
                Catalog.Item item=getItem(i);
                LinearLayout tile=col();
                tile.setLayoutParams(new AbsListView.LayoutParams(MATCH,dp(compact?193:230)));
                tile.setBackground(bg(PANEL,10));
                inset(tile,5,5);
                add(tile,art(item.cover),MATCH,0,1);
                TextView name=text(item.name,15,WHITE,true);
                inset(name,5,0);
                add(tile,name,MATCH,26);
                if(search){
                    TextView metadata=text(((VodSearch.Results)items).caption(i),11,MINT,false);
                    inset(metadata,5,0);
                    add(tile,metadata,MATCH,16);
                }
                TextView sub=text(search?item.tag:item.site+(item.tag.isEmpty()?"":"  ·  "+item.tag),12,SOFT,false);
                inset(sub,5,0);
                add(tile,sub,MATCH,17);
                return tile;
            }
        });
        g.setOnItemClickListener((a,v,i,id)->onClick.select(i));
        return g;
    }
    GridView labels(List<String> names,int columns,Pick callback){
        GridView g=grid(columns);
        g.setAdapter(new BaseAdapter(){
            public int getCount(){return names.size();}
            public String getItem(int i){return names.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View recycled,ViewGroup parent){
                TextView v=recycled==null?text("",15,WHITE,true):(TextView)recycled;
                v.setLayoutParams(new AbsListView.LayoutParams(MATCH,dp(47)));
                v.setBackground(bg(PANEL,10));
                v.setGravity(Gravity.CENTER);
                inset(v,7,3);
                v.setText(getItem(i));
                return v;
            }
        });
        g.setOnItemClickListener((a,v,i,id)->callback.select(i));
        return g;
    }
    static String time(long ms){
        long s=Math.max(0,ms/1000);
        return String.format(Locale.ROOT,s>=3600?"%d:%02d:%02d":"%02d:%02d",s>=3600?s/3600:s/60,s>=3600?s/60%60:s%60,s%60);
    }
    void focusGrid(GridView g,int index) {
        g.requestFocus();
        g.setSelection(Math.min(Math.max(0,index),Math.max(0,g.getCount()-1)));
    }
}
