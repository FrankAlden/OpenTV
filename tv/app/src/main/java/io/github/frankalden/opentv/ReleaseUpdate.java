package io.github.frankalden.opentv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;
import androidx.core.content.FileProvider;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.HttpsURLConnection;

final class ReleaseUpdate {
    interface Feed { String read() throws Exception; }
    // No exported setters, Intent extras, preferences or remotely configurable endpoints.
    static volatile Feed feed;
    private static final WeakHashMap<Activity,Boolean> pending=new WeakHashMap<>();
    private static final AtomicBoolean downloading=new AtomicBoolean(false);
    private static boolean alive(Activity a){return !a.isFinishing()&&!a.isDestroyed();}
    private static boolean debug(Activity a){return BuildConfig.DEBUG && a.getPackageName().endsWith(".debug");}
    private static HttpsURLConnection connect(URL url) throws IOException {
        HttpsURLConnection c=(HttpsURLConnection)url.openConnection();
        c.setRequestProperty("User-Agent","OpenTV-Update");c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(8000);c.setReadTimeout(12000);c.setUseCaches(false);return c;
    }
    static String index() throws Exception {
        HttpsURLConnection c=connect(new URL(ReleasePolicy.INDEX));try{
            c.setRequestProperty("Accept","application/vnd.github+json");
            if(c.getResponseCode()!=200)throw new IOException("Release feed unavailable");
            return new String(Net.read(c.getInputStream(),4*1024*1024),StandardCharsets.UTF_8);
        }finally{c.disconnect();}
    }
    static void check(Activity a,boolean manual){
        if(pending.containsKey(a)){if(manual)pending.put(a,true);return;}
        pending.put(a,manual);
        Net.IO.execute(()->{
            ReleasePolicy.Offer found=null;boolean success=false;
            try{Feed injected=debug(a)?feed:null;
                found=ReleasePolicy.find(injected!=null?injected.read():index(),BuildConfig.DEVICE_TYPE,BuildConfig.VERSION_NAME);success=true;
            }catch(Exception unavailable){/* No network or invalid release metadata is not an update. */}
            ReleasePolicy.Offer result=found; boolean ok=success;
            a.runOnUiThread(()->{boolean requested=Boolean.TRUE.equals(pending.remove(a));if(!alive(a))return;
                if(result!=null)present(a,result);
                else if(requested && ok)toast(a,"未发现适用于本机的新正式版本");
                else if(requested)notice(a,"暂时无法检查更新","无法读取官方发布信息。当前版本仍可正常使用。",ReleasePolicy.PAGE);
            });
        });
    }
    static void present(Activity a,ReleasePolicy.Offer o){
        if(!alive(a))return;
        boolean trusted=false;
        try{trusted=!debug(a)&&officialInstall(a);}catch(Exception ignored){}
        boolean install=trusted&&o.downloadable();
        String note=o.notes.isEmpty()?"本次发行未提供更新说明。":o.notes;
        String state=install?"确认后下载并验证安装包，再由系统提示覆盖更新。更新不会清除应用数据。":
            (debug(a)?"当前是独立的测试版，正式包不能覆盖它。":"此版本不具备可信覆盖更新条件。")+" 你可以查看官方发布页。";
        AlertDialog.Builder b=new AlertDialog.Builder(a).setTitle("发现新版本 "+o.version)
            .setMessage("当前版本："+BuildConfig.VERSION_NAME+"\n\n"+note+"\n\n"+state).setNegativeButton("稍后",null);
        if(install)b.setPositiveButton("下载并更新",(d,w)->download(a,o)).setNeutralButton("查看发布页",(d,w)->page(a,o.page));
        else b.setPositiveButton("查看发布页",(d,w)->page(a,o.page));
        b.show();
    }
    private static void toast(Activity a,String s){Toast.makeText(a,s,Toast.LENGTH_LONG).show();}
    private static void page(Activity a,String url){
        if(!url.equals(ReleasePolicy.PAGE)&&!url.matches("https://github\\.com/FrankAlden/OpenTV/releases/tag/(tv|mobile)-v[0-9]+\\.[0-9]+\\.[0-9]+"))return;
        try{a.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE));}
        catch(ActivityNotFoundException e){new AlertDialog.Builder(a).setTitle("官方发布页").setMessage("可用其他设备打开：\n"+url).setPositiveButton("知道了",null).show();}
    }
    private static void notice(Activity a,String title,String message,String url){
        if(alive(a))new AlertDialog.Builder(a).setTitle(title).setMessage(message).setNegativeButton("关闭",null)
            .setPositiveButton("查看发布页",(d,w)->page(a,url)).show();
    }
    @SuppressWarnings("deprecation") private static int flags(){return Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;}
    @SuppressWarnings("deprecation") private static long code(PackageInfo p){return Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode;}
    @SuppressWarnings("deprecation") static Set<String> certs(PackageInfo info) throws Exception{
        Set<String> out=new LinkedHashSet<>();if(info==null)return out;
        Signature[] certs=Build.VERSION.SDK_INT>=28?(info.signingInfo==null?null:info.signingInfo.getApkContentsSigners()):info.signatures;
        if(certs!=null)for(Signature c:certs)out.add(ReleasePolicy.hex(MessageDigest.getInstance("SHA-256").digest(c.toByteArray())));
        return out;
    }
    static boolean officialInstall(Activity a)throws Exception{
        if(!ReleasePolicy.pkg(BuildConfig.DEVICE_TYPE).equals(a.getPackageName()))return false;
        Set<String> current=certs(a.getPackageManager().getPackageInfo(a.getPackageName(),flags()));
        return current.size()==1&&current.contains(ReleasePolicy.tv(BuildConfig.DEVICE_TYPE)?ReleasePolicy.TV_CERT:ReleasePolicy.PHONE_CERT);
    }
    static void verifyArchive(Activity a,File f,ReleasePolicy.Offer o)throws Exception{
        if(!officialInstall(a))throw new IOException("Not official");
        PackageManager pm=a.getPackageManager();
        PackageInfo current=pm.getPackageInfo(a.getPackageName(),flags());
        PackageInfo next=pm.getPackageArchiveInfo(f.getAbsolutePath(),flags());
        if(next==null||!current.packageName.equals(next.packageName)||code(next)<=code(current)||
            !o.version.equals(next.versionName)||!certs(current).equals(certs(next)))throw new IOException("Incompatible package");
    }
    private static void download(Activity a,ReleasePolicy.Offer o){
        if(!downloading.compareAndSet(false,true)){toast(a,"已有更新正在下载");return;}
        toast(a,"正在下载并校验安装包…");
        Net.IO.execute(()->{
            File file=null;try{
                if(!officialInstall(a)||!o.downloadable())throw new IOException("No trusted metadata");
                File dir=new File(a.getCacheDir(),"verified-updates");
                if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cache unavailable");
                File[] previous=dir.listFiles();
                if(previous!=null)for(File old:previous)if(old.getName().matches("release-[0-9]+\\.apk")&&System.currentTimeMillis()-old.lastModified()>48L*3600000)old.delete();
                file=File.createTempFile("release-",".apk",dir);copyAsset(o,file);verifyArchive(a,file,o);
                File ready=file;a.runOnUiThread(()->{if(alive(a))install(a,ready,o);else ready.delete();});
            }catch(Exception e){if(file!=null)file.delete();a.runOnUiThread(()->notice(a,"更新未安装","下载或完整性、包名、签名、版本校验未通过。原应用和资料未更改。",o.page));}
            finally{downloading.set(false);}
        });
    }
    private static void copyAsset(ReleasePolicy.Offer o,File target)throws Exception{
        URI u=new URI(o.url);
        for(int i=0;i<4;i++){
            HttpsURLConnection c=connect(u.toURL());
            try{
                int status=c.getResponseCode();
                if(status==301||status==302||status==303||status==307||status==308){
                    String location=c.getHeaderField("Location");if(location==null)throw new IOException("Invalid redirect");
                    URI next=u.resolve(location);if(!ReleasePolicy.allowedAssetTarget(next))throw new IOException("Untrusted redirect");u=next;continue;
                }
                if(status!=200)throw new IOException("Download failed");
                try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(target)){verifiedCopy(in,out,o);}
                return;
            }finally{c.disconnect();}
        }
        throw new IOException("Too many redirects");
    }
    static void verifiedCopy(InputStream in,java.io.OutputStream out,ReleasePolicy.Offer o)throws Exception{
        if(!o.downloadable())throw new IOException("Missing asset metadata");
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        byte[] buf=new byte[32768];long total=0;int n;
        while((n=in.read(buf))!=-1){total+=n;if(total>o.size||total>ReleasePolicy.MAX)throw new IOException("Invalid length");md.update(buf,0,n);out.write(buf,0,n);}
        if(total!=o.size||!o.digest.equals(ReleasePolicy.hex(md.digest())))throw new IOException("Invalid digest");out.flush();
    }
    @SuppressWarnings("deprecation") private static void install(Activity a,File file,ReleasePolicy.Offer o){
        try{
            if(Build.VERSION.SDK_INT>=26&&!a.getPackageManager().canRequestPackageInstalls()){
                new AlertDialog.Builder(a).setTitle("需要系统安装授权").setMessage("系统尚未允许 OpenTV 请求安装应用。你可以前往系统设置；返回后手动点击继续安装，或取消。")
                    .setNegativeButton("取消",(d,w)->file.delete()).setOnCancelListener(d->file.delete())
                    .setPositiveButton("系统设置",(d,w)->{
                        try{a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+a.getPackageName())));
                            new AlertDialog.Builder(a).setTitle("继续更新").setMessage("授权后点击继续，由系统确认安装。")
                                .setNegativeButton("取消",(x,y)->file.delete()).setOnCancelListener(x->file.delete()).setPositiveButton("继续安装",(x,y)->install(a,file,o)).show();
                        }catch(ActivityNotFoundException e){file.delete();notice(a,"无法打开系统设置","此设备不支持此安装方式。",o.page);}
                    }).show();return;
            }
            verifyArchive(a,file,o);
            Uri content=FileProvider.getUriForFile(a,a.getPackageName()+".updates",file);
            Intent i=new Intent(Intent.ACTION_INSTALL_PACKAGE).setDataAndType(content,"application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            i.setClipData(ClipData.newRawUri("update",content));
            String installer=null,activity=null;
            for(ResolveInfo r:a.getPackageManager().queryIntentActivities(i,PackageManager.MATCH_DEFAULT_ONLY)){
                if(r.activityInfo!=null&&(r.activityInfo.applicationInfo.flags&(ApplicationInfo.FLAG_SYSTEM|ApplicationInfo.FLAG_UPDATED_SYSTEM_APP))!=0){
                    installer=r.activityInfo.packageName;activity=r.activityInfo.name;break;}
            }
            if(installer==null)throw new ActivityNotFoundException("No system installer");
            a.startActivity(i.setClassName(installer,activity));
        }catch(Exception e){file.delete();notice(a,"未打开系统安装器","无法验证或系统未提供安装界面。原应用和资料未更改。",o.page);}
    }
    private ReleaseUpdate(){}
}
