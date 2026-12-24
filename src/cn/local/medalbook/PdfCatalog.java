package cn.local.medalbook;

import java.io.IOException;
import java.util.*;
import java.util.function.BooleanSupplier;
import org.json.*;

/** An in-memory view of the folders explicitly connected to the PDF picker. */
final class PdfCatalog<T> {
    interface Children<T>{void list(T dir,Visitor<T> visitor)throws Exception;}
    interface Visitor<T>{void accept(T item,String identity,boolean dir,String name,String mime,long bytes,long modified)throws Exception;}
    private static final class Dir<T>{
        final T item;
        final String path;
        Dir(T item,String path){this.item=item;this.path=path;}
    }
    final PdfSelection<T> files=new PdfSelection<>(false);
    final List<JSONObject> entries=new ArrayList<>();
    private final Map<String,JSONObject> identities=new HashMap<>();

    static boolean pdf(String name,String mime){
        if("application/pdf".equalsIgnoreCase(mime))return true;
        if(name==null||!name.trim().toLowerCase(Locale.ROOT).endsWith(".pdf"))return false;
        return mime==null||mime.isEmpty()||"application/octet-stream".equalsIgnoreCase(mime)||"application/x-pdf".equalsIgnoreCase(mime);
    }

    boolean collect(T start,String rootId,String rootKey,Children<T> children,BooleanSupplier cancel)throws Exception{
        ArrayDeque<Dir<T>> queue=new ArrayDeque<>();
        Set<String> seen=new HashSet<>();
        queue.add(new Dir<>(start,""));seen.add(rootId);
        boolean ok=true;
        while(!queue.isEmpty()){
            if(cancel.getAsBoolean())throw new InterruptedException();
            Dir<T> dir=queue.remove();
            try{
                children.list(dir.item,(item,ref,isDir,name,mime,bytes,modified)->{
                    if(cancel.getAsBoolean())throw new InterruptedException();
                    if(item==null||ref==null||ref.isEmpty())return;
                    if(isDir){
                        if(!seen.add(ref))return;
                        String part=name==null?"":name.trim();
                        String path=dir.path.isEmpty()?part:dir.path+" / "+part;
                        if(path.length()>220)path="…"+path.substring(path.length()-200);
                        queue.add(new Dir<>(item,path));return;
                    }
                    if(!pdf(name,mime))return;
                    JSONObject previous=identities.get(ref);
                    if(previous!=null){
                        JSONArray groups=previous.getJSONArray("groups");
                        if(!rootKey.equals(groups.getString(groups.length()-1)))groups.put(rootKey);
                        return;
                    }
                    if(files.has(item))return;
                    files.add(item,name,bytes);
                    JSONObject file=files.entry(entries.size());
                    file.put("ref",ref).put("groups",new JSONArray().put(rootKey)).put("folder",dir.path)
                        .put("modified",Math.max(0,modified));
                    identities.put(ref,file);entries.add(file);
                });
            }catch(InterruptedException e){throw e;}
            catch(SecurityException|IOException|IllegalArgumentException e){ok=false;}
        }
        return ok;
    }

    List<T> selected(String token,JSONArray ids,boolean single)throws Exception{
        if(single&&ids.length()!=1)throw new IOException("这里只能选择一份 PDF");
        return files.selected(token,ids);
    }
}
