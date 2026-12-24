package cn.local.medalbook;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.CancellationSignal;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.webkit.WebResourceResponse;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** Only reads tree grants chosen by the user. No paths or metadata are written to app preferences. */
final class PdfFolders {
    private final ContentResolver resolver;
    private final PhotoGallery.Sink sink;
    private final PdfReview covers;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private volatile CancellationSignal active;
    private volatile PdfCatalog<Uri> catalog;
    private volatile boolean destroyed;

    PdfFolders(ContentResolver resolver,PhotoGallery.Sink sink){
        this.resolver=resolver;this.sink=sink;covers=new PdfReview(resolver);
    }
    private static String key(String value){
        return UUID.nameUUIDFromBytes(value.getBytes(StandardCharsets.UTF_8)).toString().replace("-","");
    }
    private static String ref(Uri doc){
        return key(doc.getAuthority()+"\n"+DocumentsContract.getDocumentId(doc));
    }
    private List<Uri> grants(){
        List<Uri> list=new ArrayList<>();
        for(UriPermission grant:resolver.getPersistedUriPermissions()){
            Uri tree=grant.getUri();
            if(grant.isReadPermission()&&DocumentsContract.isTreeUri(tree))list.add(tree);
        }
        return list;
    }
    String connect(Uri tree){
        try{
            if(tree==null||!"content".equals(tree.getScheme())||!DocumentsContract.isTreeUri(tree))
                throw new IOException();
            boolean existing=grants().contains(tree);
            resolver.takePersistableUriPermission(tree,Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if(!grants().contains(tree))throw new IOException();
            return existing?"此文件夹已连接，列表已刷新":"已记住文件夹，以后可直接选取 PDF";
        }catch(Exception e){
            return "此位置无法保留读取授权，请选择其他文件夹，或使用「系统选文件」";
        }
    }
    String disconnect(String id){
        try{
            for(Uri uri:grants())if(key(uri.toString()).equals(id)){
                resolver.releasePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
                if(grants().contains(uri))throw new IOException();
                return "已移除文件夹授权，原文件和已收录档案仍保留";
            }
            return "文件夹授权已失效";
        }catch(Exception e){return "未能移除授权，请重试";}
    }
    private String name(Uri root,CancellationSignal signal){
        try(Cursor c=resolver.query(root,new String[]{Document.COLUMN_DISPLAY_NAME},null,null,null,signal)){
            if(c!=null&&c.moveToFirst()&&!c.isNull(0)){
                String n=c.getString(0).trim();
                if(!n.isEmpty())return n.length()>128?n.substring(0,128):n;
            }
        }catch(Exception ignored){}
        return "";
    }
    private static String str(Cursor c,int col){return col<0||c.isNull(col)?null:c.getString(col);}
    private static long number(Cursor c,int col){return col<0||c.isNull(col)?-1:c.getLong(col);}
    private void children(Uri parent,PdfCatalog.Visitor<Uri> visit,CancellationSignal signal)throws Exception{
        Uri list=DocumentsContract.buildChildDocumentsUriUsingTree(parent,DocumentsContract.getDocumentId(parent));
        String[] cols={Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,Document.COLUMN_LAST_MODIFIED};
        try(Cursor c=resolver.query(list,cols,null,null,null,signal)){
            if(c==null)throw new IOException();
            int id=c.getColumnIndexOrThrow(cols[0]),n=c.getColumnIndex(cols[1]),type=c.getColumnIndex(cols[2]);
            int size=c.getColumnIndex(cols[3]),modified=c.getColumnIndex(cols[4]);
            while(c.moveToNext()){
                if(signal.isCanceled())throw new InterruptedException();
                String docId=str(c,id),mime=str(c,type),name=str(c,n);
                boolean dir=Document.MIME_TYPE_DIR.equals(mime);
                if(docId==null||(!dir&&!PdfCatalog.pdf(name,mime)))continue;
                Uri doc=DocumentsContract.buildDocumentUriUsingTree(parent,docId);
                visit.accept(doc,ref(doc),dir,name,mime,number(c,size),number(c,modified));
            }
            if(c.getExtras()!=null&&c.getExtras().getBoolean(DocumentsContract.EXTRA_LOADING,false))throw new IOException();
        }catch(InterruptedException e){throw e;}
        catch(RuntimeException e){throw new IOException(e);}
    }
    void open(int seq,int columns){
        clear();
        CancellationSignal signal=new CancellationSignal();active=signal;
        worker.execute(()->{
            try{
                PdfCatalog<Uri> result=new PdfCatalog<>();
                JSONArray folders=new JSONArray();
                for(Uri tree:grants()){
                    if(active!=signal)return;
                    String group=key(tree.toString()),title="";
                    boolean complete=false;
                    try{
                        Uri root=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
                        title=name(root,signal);
                        complete=result.collect(root,ref(root),group,(dir,visit)->children(dir,visit,signal),signal::isCanceled);
                    }catch(InterruptedException e){return;}
                    catch(Exception ignored){}
                    if(title.isEmpty())title="文件夹 "+(folders.length()+1);
                    folders.put(new JSONObject().put("key",group).put("name",title).put("incomplete",!complete));
                }
                synchronized(this){
                    if(active!=signal||destroyed)return;
                    catalog=result;covers.display(result.files);
                }
                int total=result.entries.size();
                for(int offset=0;offset<total||offset==0;offset+=120){
                    if(active!=signal)return;
                    int end=Math.min(total,offset+120);
                    JSONObject payload=new JSONObject().put("seq",seq).put("token",result.files.token)
                        .put("files",new JSONArray(result.entries.subList(offset,end))).put("last",end==total);
                    if(offset==0)payload.put("folders",folders).put("columns",columns);
                    sink.emit("pdfCatalog",payload);
                }
            }catch(Exception|OutOfMemoryError e){
                if(active==signal&&!destroyed)sink.emit("pdfFolderError",String.valueOf(seq));
            }
        });
    }
    WebResourceResponse image(String path)throws Exception{return covers.image(path);}
    List<Uri> selected(JSONObject data,boolean single)throws Exception{
        PdfCatalog<Uri> current=catalog;
        if(current==null)throw new IOException("列表已失效，请刷新后重新选择");
        return current.selected(data.getString("token"),data.getJSONArray("ids"),single);
    }
    synchronized void clear(){
        CancellationSignal signal=active;active=null;catalog=null;covers.close(null);
        if(signal!=null)signal.cancel();
    }
    void destroy(){destroyed=true;clear();worker.shutdownNow();}
}
