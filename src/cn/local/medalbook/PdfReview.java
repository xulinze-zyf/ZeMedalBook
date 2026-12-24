package cn.local.medalbook;

import android.content.ContentResolver;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.WebResourceResponse;
import java.io.*;
import java.util.*;
import org.json.*;

final class PdfReview {
    private final ContentResolver resolver;
    private final Object rendering=new Object();
    private volatile PdfSelection<Uri> pending;
    PdfReview(ContentResolver resolver){this.resolver=resolver;}
    void display(PdfSelection<Uri> sources){pending=sources;}
    private PdfSelection<Uri> require(String token)throws IOException{
        PdfSelection<Uri> s=pending;
        if(s==null||!s.token.equals(token))throw new IOException("请重新选择 PDF");
        return s;
    }
    void allowMore(String token)throws IOException{
        if(require(token).single)throw new IOException("此处只能选择一份 PDF");
    }
    JSONObject review(List<Uri> uris,boolean single,String append)throws Exception{
        PdfSelection<Uri> s=append.isEmpty()?new PdfSelection<>(single):require(append);
        if(single!=s.single||single&&uris.size()>1)throw new IOException("此处只能选择一份 PDF");
        boolean original=append.isEmpty();
        for(Uri uri:uris){
            if(uri==null||!"content".equals(uri.getScheme())||"cn.local.medalbook.shot".equals(uri.getAuthority())||s.has(uri))continue;
            String name=null;long size=-1;
            try(Cursor c=resolver.query(uri,new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE},null,null,null)){
                if(c!=null&&c.moveToFirst()){
                    int label=c.getColumnIndex(OpenableColumns.DISPLAY_NAME),n=c.getColumnIndex(OpenableColumns.SIZE);
                    if(label>=0)name=c.getString(label);
                    if(n>=0&&!c.isNull(n))size=c.getLong(n);
                }
            }catch(RuntimeException ignored){}
            s.add(uri,name,size);
        }
        JSONObject result=s.describe();
        if(original)pending=s;
        return result;
    }
    List<Uri> selected(JSONObject d)throws Exception{
        String token=d.getString("token");
        return require(token).selected(token,d.getJSONArray("ids"));
    }
    void close(String token){
        PdfSelection<Uri> s=pending;
        if(s!=null&&(token==null||s.token.equals(token)))pending=null;
    }

    WebResourceResponse image(String path)throws Exception{
        String[] p=path.split("/");
        if(p.length!=4||!("small".equals(p[3])||"large".equals(p[3])))throw new IOException();
        PdfSelection<Uri> s=require(p[1]);
        Uri uri=s.get(p[1],Integer.parseInt(p[2]));
        boolean large="large".equals(p[3]);
        synchronized(rendering){
            if(s!=pending)throw new IOException();
            try(ParcelFileDescriptor fd=resolver.openFileDescriptor(uri,"r")){
                if(fd==null)throw new IOException();
                try(PdfRenderer pdf=new PdfRenderer(fd);PdfRenderer.Page page=pdf.openPage(0)){
                    int w=page.getWidth(),h=page.getHeight();
                    double scale=(large?1920d:280d)/Math.max(1,Math.max(w,h));
                    Bitmap b=Bitmap.createBitmap(Math.max(1,(int)(w*scale)),Math.max(1,(int)(h*scale)),Bitmap.Config.ARGB_8888);
                    try{
                        b.eraseColor(Color.WHITE);
                        page.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                        ByteArrayOutputStream out=new ByteArrayOutputStream();
                        if(pending!=s||!b.compress(Bitmap.CompressFormat.JPEG,large?92:85,out))throw new IOException();
                        return new WebResourceResponse("image/jpeg",null,200,"OK",
                            Collections.singletonMap("Cache-Control","no-store, private"),new ByteArrayInputStream(out.toByteArray()));
                    }finally{b.recycle();}
                }
            }
        }
    }
}
