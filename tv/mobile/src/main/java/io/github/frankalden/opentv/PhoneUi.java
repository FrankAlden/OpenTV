package io.github.frankalden.opentv;

import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import static io.github.frankalden.opentv.Tv.*;

final class PhoneUi {
    final Tv a;
    PhoneUi(Tv owner){ a=owner; }

    void mount(View page) {
        FrameLayout safe=new FrameLayout(a);
        safe.setBackgroundColor(BG);
        safe.setFitsSystemWindows(true);
        safe.addView(page,new FrameLayout.LayoutParams(MATCH,MATCH));
        a.setContentView(safe);
    }
    Drawable ripple(int color,int radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x3981efd2),a.bg(color,radius),a.bg(WHITE,radius));
    }
    TextView button(String name, boolean primary, Runnable tap){
        TextView v=a.text(name,14,primary?DARK:WHITE,true);
        v.setGravity(Gravity.CENTER);
        v.setMinWidth(a.dp(48));
        v.setMinHeight(a.dp(48));
        v.setBackground(ripple(primary?MINT:PANEL,14));
        a.inset(v,10,0);
        v.setOnClickListener(x->tap.run());
        return v;
    }
    ImageButton icon(String name,int image,Runnable tap){
        ImageButton v=new ImageButton(a);
        v.setContentDescription(name);
        v.setImageResource(image);
        v.setColorFilter(WHITE);
        v.setBackground(ripple(0,24));
        a.inset(v,12,12);
        v.setOnClickListener(x->tap.run());
        return v;
    }
    Drawable glyph(int image,int tint,int size){
        Drawable d=a.getDrawable(image).mutate();
        d.setTint(tint);
        d.setBounds(0,0,a.dp(size),a.dp(size));
        return d;
    }
    void mark(TextView text,int icon,int color){
        text.setCompoundDrawables(glyph(icon,color,18),null,null,null);
        text.setCompoundDrawablePadding(a.dp(6));
    }
    TextView label(String value,int size){
        return a.text(value,size,WHITE,true);
    }
    LinearLayout toolbar(LinearLayout parent, String title,Runnable back){
        LinearLayout bar=a.row();
        if(back!=null)a.add(bar,icon("返回",R.drawable.ic_back,back),48,48);
        else a.gap(bar,16);
        a.add(bar,label(title,back==null?23:18),0,52,1);
        a.add(parent,bar,MATCH,56);
        return bar;
    }
    LinearLayout strip(LinearLayout parent){
        LinearLayout bar=a.row();
        a.inset(bar,16,0);
        a.add(parent,bar,MATCH,56);
        return bar;
    }
    void playIcon(TextView button){
        mark(button,R.drawable.ic_play,DARK);
    }
    void onBack(Runnable action){
        if(android.os.Build.VERSION.SDK_INT>=33){
            a.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,action::run);
        }
    }
}
