package cn.local.medalbook;

import java.io.*;
import java.util.*;
import org.json.*;

/** Short-lived selection. The page gets indices, never provider URIs. */
final class PdfSelection<T> {
    final String token=Book.id();
    final boolean single;
    private final ArrayList<T> sources=new ArrayList<>();
    private final HashSet<T> known=new HashSet<>();
    private final JSONArray files=new JSONArray();

    PdfSelection(boolean single){this.single=single;}
    synchronized boolean has(T source){return known.contains(source);}
    synchronized JSONObject entry(int index)throws Exception{return new JSONObject(files.getJSONObject(index).toString());}
    synchronized void add(T source,String name,long bytes)throws Exception{
        if(source==null||has(source))return;
        if(single&&!sources.isEmpty())throw new IOException("此处只能选择一份 PDF");
        String label=name==null?"":name.replaceAll("[\\p{Cntrl}\\u202a-\\u202e\\u2066-\\u2069]"," ").trim();
        int i=sources.size();
        if(label.isEmpty())label="文件 "+(i+1)+".pdf";
        if(label.length()>240)label=label.substring(0,205)+"…"+label.substring(label.length()-30);
        files.put(new JSONObject().put("id",i).put("name",label).put("size",bytes)
            .put("blocked",bytes==0||bytes>Book.FILE_LIMIT));
        sources.add(source);known.add(source);
    }
    synchronized JSONObject describe()throws Exception{
        if(sources.isEmpty())throw new IOException("没有可用的 PDF，请重新选择");
        return new JSONObject().put("token",token).put("single",single).put("files",new JSONArray(files.toString()));
    }
    synchronized T get(String key,int i)throws Exception{
        if(!token.equals(key)||i<0||i>=sources.size())throw new IOException("选取已失效，请重新选择 PDF");
        if(files.getJSONObject(i).optBoolean("blocked"))throw new IOException("请选择非空且不超过 80 MB 的 PDF");
        return sources.get(i);
    }
    synchronized List<T> selected(String key,JSONArray ids)throws Exception{
        if(ids.length()==0||single&&ids.length()!=1)throw new IOException("请检查选中的 PDF 数量");
        LinkedHashSet<T> chosen=new LinkedHashSet<>();
        for(int i=0;i<ids.length();i++)chosen.add(get(key,ids.getInt(i)));
        return new ArrayList<>(chosen);
    }
    static InputStream checked(InputStream raw)throws IOException{
        BufferedInputStream in=new BufferedInputStream(raw);
        in.mark(8);
        for(int b:new int[]{37,80,68,70,45})if(in.read()!=b)throw new IOException("文件不是可读取的 PDF，请重新选择");
        in.reset();return in;
    }
}
