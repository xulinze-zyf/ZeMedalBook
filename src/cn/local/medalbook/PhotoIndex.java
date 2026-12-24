package cn.local.medalbook;

import java.io.IOException;
import java.time.*;
import java.util.*;
import org.json.*;

/** Session-only metadata. Never stores paths, photo contents or names of individual files. */
final class PhotoIndex {
    static final int BLOCK=240;
    final String token;
    private long[] ids,sorted;
    private int[] folders,months;
    private int size,lastMonth;
    private long monthStart,monthEnd;
    private final ZoneId zone=ZoneId.systemDefault();
    private final LinkedHashMap<String,Album> albums=new LinkedHashMap<>();
    private static class Album {
        final int number;
        final String name;
        int count;
        Album(int n,String s){number=n;name=s;}
    }
    PhotoIndex(String token,int estimated){
        this.token=token;
        int n=Math.min(250000,Math.max(64,estimated));
        ids=new long[n];folders=new int[n];months=new int[n];
    }
    void add(long id,String bucket,String name,long added){
        if(id<1)return;
        if(size==ids.length){
            int n=size+size/2;
            ids=Arrays.copyOf(ids,n);folders=Arrays.copyOf(folders,n);months=Arrays.copyOf(months,n);
        }
        if(name==null||name.trim().isEmpty())name="其他照片";
        if(bucket==null||bucket.isEmpty())bucket="unknown";
        Album album=albums.get(bucket);
        if(album==null){album=new Album(albums.size(),name);albums.put(bucket,album);}
        int month=0;
        if(added>0&&added<253402214400L){
            if(added<monthStart||added>=monthEnd){
                LocalDate first=Instant.ofEpochSecond(added).atZone(zone).toLocalDate().withDayOfMonth(1);
                monthStart=first.atStartOfDay(zone).toEpochSecond();
                monthEnd=first.plusMonths(1).atStartOfDay(zone).toEpochSecond();
                lastMonth=first.getYear()*100+first.getMonthValue();
            }
            month=lastMonth;
        }
        ids[size]=id;folders[size]=album.number;months[size]=month;size++;album.count++;
    }
    void finish(){
        sorted=Arrays.copyOf(ids,size);
        Arrays.sort(sorted);
    }
    boolean contains(long id){return sorted!=null&&Arrays.binarySearch(sorted,id)>=0;}
    long[] importIds(JSONArray selected,boolean single)throws Exception{
        int n=selected.length();
        if(n<1||single&&n!=1)throw new IOException(single?"请选择一张照片":"请先选择照片");
        long[] result=new long[n];HashSet<Long> seen=new HashSet<>();
        for(int i=0;i<n;i++){
            long id=Long.parseLong(selected.getString(i));
            if(!contains(id))throw new IOException("照片已不可用，请重新选择");
            if(!seen.add(id))throw new IOException("请勿重复选择同一张照片");
            result[i]=id;
        }
        return result;
    }
    JSONObject info(JSONArray selected)throws Exception{
        JSONArray dirs=new JSONArray(),kept=new JSONArray();
        for(Map.Entry<String,Album> e:albums.entrySet()){
            Album a=e.getValue();
            dirs.put(new JSONObject().put("key",e.getKey()).put("name",a.name).put("count",a.count));
        }
        if(selected!=null)for(int i=0;i<selected.length();i++){
            String id=selected.getString(i);
            if(contains(Long.parseLong(id)))kept.put(id);
        }
        return new JSONObject().put("session",token).put("size",size).put("albums",dirs)
            .put("block",BLOCK).put("kept",kept);
    }
    final class Result {
        final int serial;
        private final int[] matches;
        private final Set<Integer> choices=new LinkedHashSet<>();
        private int count;
        Result(String key,int month,int serial)throws Exception{
            this.serial=serial;
            Album a=albums.get(key);
            if(!key.isEmpty()&&a==null)throw new IOException("相册已变化，请重新选择");
            matches=new int[a==null?size:a.count];
            for(int i=0;i<size;i++){
                if(a!=null&&folders[i]!=a.number)continue;
                if(months[i]>0)choices.add(months[i]);
                if(month==0||month==months[i])matches[count++]=i;
            }
        }
        JSONObject block(int offset)throws Exception{
            if(offset<0||offset>count||offset%BLOCK!=0)throw new IOException("照片范围无效");
            JSONArray rows=new JSONArray();
            for(int i=offset;i<Math.min(count,offset+BLOCK);i++)rows.put(Long.toString(ids[matches[i]]));
            JSONObject o=new JSONObject().put("session",token).put("serial",serial).put("total",count)
                .put("offset",offset).put("ids",rows);
            if(offset==0)o.put("months",new JSONArray(choices));
            return o;
        }
    }
}
