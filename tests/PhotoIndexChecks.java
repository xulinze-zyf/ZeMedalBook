package cn.local.medalbook;

import java.time.*;
import java.util.*;
import org.json.*;

public final class PhotoIndexChecks {
    static int count;
    static void ok(boolean yes,String test){
        if(!yes)throw new AssertionError(test);
        System.out.println(++count+" PASS "+test);
    }
    static boolean rejected(PhotoIndex x,JSONArray a,boolean single){
        try{x.importIds(a,single);return false;}catch(Exception ignored){return true;}
    }
    static long when(int y,int m){return LocalDate.of(y,m,1).atStartOfDay(ZoneId.systemDefault()).toEpochSecond();}
    public static void main(String[] args)throws Exception{
        PhotoIndex empty=new PhotoIndex("z",0);empty.finish();
        ok(empty.new Result("",0,1).block(0).getInt("total")==0,"empty collection");
        PhotoIndex x=new PhotoIndex("a",0);
        long id=9007199254740997L;
        x.add(id,"-123","相机",when(2026,2));
        x.add(56,"34","截图",when(2026,2)-1);
        x.add(54,"-123","相机",when(2026,1));
        x.add(52,"-123","相机",when(2025,12));
        x.add(14,null,null,0);
        x.add(-1,"34","截图",0);
        x.finish();
        JSONObject h=x.info(new JSONArray("[\"54\",\"57\",\"52\"]"));
        ok(h.getInt("size")==5&&h.getJSONArray("albums").length()==3,"grouping and missing metadata");
        ok(h.getJSONArray("kept").toString().equals("[\"54\",\"52\"]"),"lost permissions revalidated");
        JSONObject all=x.new Result("",0,22).block(0);
        ok(all.getJSONArray("ids").getString(0).equals(Long.toString(id)),"long IDs stay strings");
        ok(all.getInt("serial")==22&&all.getString("session").equals("a"),"session identity");
        ok(all.getJSONArray("months").toString().equals("[202602,202601,202512]"),"local month transition");
        ok(x.new Result("-123",202601,0).block(0).getJSONArray("ids").toString().equals("[\"54\"]"),"combined album and month");
        ok(x.new Result("34",0,0).block(0).getJSONArray("months").toString().equals("[202601]"),"album month choices");
        ok(x.new Result("",202601,0).block(0).getJSONArray("ids").toString().equals("[\"56\",\"54\"]"),"same month across albums");
        ok(x.new Result("",202401,0).block(0).getInt("total")==0,"missing month");
        JSONArray choice=new JSONArray("[\"54\",\"56\",\"52\"]");
        ok(Arrays.equals(x.importIds(choice,false),new long[]{54,56,52}),"import order");
        ok(x.importIds(new JSONArray().put(String.valueOf(id)),true)[0]==id,"one private photo");
        ok(rejected(x,choice,true),"multiple private photos blocked");
        ok(rejected(x,new JSONArray(),false),"empty import blocked");
        ok(rejected(x,new JSONArray("[\"54\",\"54\"]"),false),"duplicate import blocked");
        ok(rejected(x,new JSONArray("[\"54\",\"58\"]"),false),"not in current media collection");
        for(int n=3;n<=6;n++)ok(PhotoIndex.BLOCK%n==0,"complete grid rows "+n);
        PhotoIndex many=new PhotoIndex("b",0);
        final int size=100003;
        long epoch=when(2025,10);
        for(int i=size;i>=1;i--)many.add(i,i%2==0?"1":"2","同名相册",epoch);
        many.finish();
        ok(many.info(null).getJSONArray("albums").length()==2,"folders with same label");
        PhotoIndex.Result r=many.new Result("",0,3);
        ok(r.block(0).getInt("total")==size&&r.block(0).getJSONArray("ids").length()==240,"large library and bounded page");
        ok(r.block(240).getJSONArray("ids").getString(0).equals(String.valueOf(size-240)),"page seam");
        int last=(size-1)/PhotoIndex.BLOCK*PhotoIndex.BLOCK;
        ok(r.block(last).getJSONArray("ids").getString(size-last-1).equals("1"),"oldest photo reachable");
        ok(many.new Result("1",0,4).block(0).getInt("total")==50001,"filter across pages");
        ok(many.contains(size)&&many.contains(1)&&!many.contains(0),"membership check");
    }
}
