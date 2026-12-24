package cn.local.medalbook;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.provider.Settings;
import android.util.Size;
import android.webkit.WebResourceResponse;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

final class PhotoGallery {
    static final int ACCESS=36;
    interface Sink { void emit(String event,Object data); }
    private final Activity host;
    private final Sink sink;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Semaphore decoding=new Semaphore(2,true);
    private volatile PhotoIndex current;
    private volatile CancellationSignal pending;
    private PhotoIndex.Result filtered;
    private volatile boolean destroyed;
    private int asking;
    private static final Uri IMAGES=MediaStore.Images.Media.EXTERNAL_CONTENT_URI;

    PhotoGallery(Activity host,Sink sink){this.host=host;this.sink=sink;}
    private boolean granted(String name){return host.checkSelfPermission(name)==PackageManager.PERMISSION_GRANTED;}
    private int access(){
        if(granted(Build.VERSION.SDK_INT>=33?Manifest.permission.READ_MEDIA_IMAGES:Manifest.permission.READ_EXTERNAL_STORAGE))return 2;
        if(Build.VERSION.SDK_INT>=34&&granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED))return 1;
        return 0;
    }
    private int columns(){
        int n=ExpiryJob.prefs(host).getInt("galleryColumns",4);
        return n>=3&&n<=6?n:4;
    }
    private JSONObject status(int seq,String state)throws Exception{
        return new JSONObject().put("seq",seq).put("state",state).put("columns",columns())
            .put("partialSupported",Build.VERSION.SDK_INT>=34);
    }
    void permissionResult(){
        if(asking==0||destroyed)return;
        int seq=asking;asking=0;
        try{sink.emit("galleryPermission",status(seq,access()==0?"denied":"granted"));}catch(Exception ignored){}
    }
    private void request(int seq){
        if(asking!=0)return;
        asking=seq;
        try{
            if(Build.VERSION.SDK_INT>=34)
                host.requestPermissions(new String[]{Manifest.permission.READ_MEDIA_IMAGES,Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED},ACCESS);
            else host.requestPermissions(new String[]{Build.VERSION.SDK_INT>=33?
                Manifest.permission.READ_MEDIA_IMAGES:Manifest.permission.READ_EXTERNAL_STORAGE},ACCESS);
        }catch(Exception e){permissionResult();}
    }
    private void error(int seq){
        try{if(!destroyed)sink.emit("galleryIndex",status(seq,"error"));}catch(Exception ignored){}
    }
    // The UI thread only coordinates permission dialogs and schedules queries.
    void handle(String action,String payload){
        if(destroyed)return;
        int seq=0;
        try{
            JSONObject d=new JSONObject(payload);seq=d.optInt("seq");
            switch(action){
                case "galleryOpen":open(d);break;
                case "galleryAsk":request(seq);break;
                case "gallerySettings":
                    host.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package",host.getPackageName(),null)));break;
                case "galleryColumns":{
                    int n=d.optInt("columns");
                    if(n>=3&&n<=6)ExpiryJob.prefs(host).edit().putInt("galleryColumns",n).apply();
                    break;
                }
                case "galleryList":case "galleryRows":
                    worker.execute(()->rows(action,d));break;
                case "galleryClose":clear();break;
            }
        }catch(Exception e){error(seq);}
    }
    private void open(JSONObject d)throws Exception{
        clear();
        final int seq=d.getInt("seq"),level=access();
        if(level==0){sink.emit("galleryIndex",status(seq,"need"));return;}
        final CancellationSignal signal=new CancellationSignal();
        pending=signal;
        worker.execute(()->{
            String[] fields={MediaStore.Images.Media._ID,MediaStore.Images.Media.BUCKET_ID,
                MediaStore.Images.Media.BUCKET_DISPLAY_NAME,MediaStore.Images.Media.DATE_ADDED};
            String sort=fields[3]+" DESC, "+fields[0]+" DESC";
            try(Cursor cursor=host.getContentResolver().query(IMAGES,fields,null,null,sort,signal)){
                if(cursor==null)throw new IOException();
                PhotoIndex index=new PhotoIndex(Book.id(),cursor.getCount());
                while(cursor.moveToNext()){
                    if(signal.isCanceled()||destroyed)return;
                    index.add(cursor.getLong(0),cursor.getString(1),cursor.getString(2),cursor.getLong(3));
                }
                index.finish();
                JSONObject info=index.info(d.optJSONArray("keep")).put("seq",seq).put("state","ready")
                    .put("limited",level==1).put("columns",columns());
                synchronized(this){
                    if(destroyed||pending!=signal||signal.isCanceled())return;
                    current=index;
                }
                sink.emit("galleryIndex",info);
            }catch(Exception|OutOfMemoryError e){if(!signal.isCanceled())error(seq);}
        });
    }
    private void rows(String action,JSONObject d){
        PhotoIndex index=current;
        if(index==null||!index.token.equals(d.optString("session")))return;
        try{
            int serial=d.getInt("serial");
            if("galleryList".equals(action)){
                PhotoIndex.Result result=index.new Result(d.optString("album"),d.optInt("month"),serial);
                synchronized(this){if(current!=index)return;filtered=result;}
            }
            PhotoIndex.Result result;
            synchronized(this){result=filtered;}
            if(result==null||result.serial!=serial||current!=index)return;
            sink.emit("galleryRows",result.block(d.optInt("offset")));
        }catch(Exception|OutOfMemoryError e){if(current==index)error(d.optInt("seq"));}
    }
    synchronized List<Uri> take(JSONObject d,boolean single)throws Exception{
        PhotoIndex index=current;
        if(index==null||!index.token.equals(d.optString("session")))
            throw new IOException("照片访问权限已变化，请重新选择");
        List<Uri> list=new ArrayList<>();
        try{
            if(access()==0)throw new IOException("照片访问权限已变化，请重新选择");
            for(long id:index.importIds(d.getJSONArray("ids"),single))list.add(ContentUris.withAppendedId(IMAGES,id));
            return list;
        }finally{clear();}
    }
    synchronized void clear(){
        current=null;filtered=null;
        CancellationSignal signal=pending;pending=null;
        if(signal!=null)signal.cancel();
    }
    void destroy(){destroyed=true;clear();worker.shutdownNow();}

    WebResourceResponse resource(String path)throws Exception{
        String[] parts=path.split("/");
        PhotoIndex index=current;
        if(index==null||parts.length!=4||!index.token.equals(parts[1]))throw new IOException();
        long id=Long.parseLong(parts[2]);
        boolean large=parts[3].equals("large");
        if(!index.contains(id)||(!large&&!parts[3].equals("small")))throw new IOException();
        Uri uri=ContentUris.withAppendedId(IMAGES,id);
        Bitmap b=null;
        decoding.acquire();
        try{
            if(index!=current||access()==0)throw new IOException();
            ContentResolver resolver=host.getContentResolver();
            if(!large&&Build.VERSION.SDK_INT>=29){
                try{b=resolver.loadThumbnail(uri,new Size(256,256),null);}catch(IOException|RuntimeException ignored){}
            }
            if(b==null)b=Media.albumBitmap(resolver,uri,large?1920:256);
            if(b==null||index!=current)throw new IOException();
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            if(!b.compress(Bitmap.CompressFormat.JPEG,large?92:84,bytes))throw new IOException();
            return new WebResourceResponse("image/jpeg",null,200,"OK",
                Collections.singletonMap("Cache-Control","private, no-store"),new ByteArrayInputStream(bytes.toByteArray()));
        }finally{if(b!=null)b.recycle();decoding.release();}
    }
}
