package cn.local.medalbook;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.json.*;

/** Simulate a valid pre-upgrade catalog near its encoded limit without filling a volume. */
public class CapacityChecks {
    static final int LIMIT=24*1024*1024;
    private static byte[] pixels;
    private static byte[] tinyJpeg()throws Exception{
        java.awt.image.BufferedImage sample=new java.awt.image.BufferedImage(
            16,16,java.awt.image.BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        if(!javax.imageio.ImageIO.write(sample,"jpg",out))throw new IOException("JPEG encoder");
        return out.toByteArray();
    }
    private static int assertions;
    private static final List<String> issues=new ArrayList<>();
    private static void expect(boolean ok,String description){
        assertions++;
        if(!ok)issues.add(description);
    }
    private static byte[] utf(String text){return text.getBytes(StandardCharsets.UTF_8);}
    private static byte[] catalog(Book b,String first,boolean dense)throws Exception{
        JSONObject model=new JSONObject(b.get(first).toString());
        model.put("scanPage",0).put("scanned",1733441234567L);
        model.remove("trashed");
        if(dense){
            for(String field:Book.FIELDS)if(model.optString(field).isEmpty())model.put(field,"甲");
            model.put("expires","2032-06-12").put("remind",30).put("story","记事")
                .put("fix","0,0,1000,0,1000,1000,0,1000,1");
        }
        String raw=new String(new char[Book.RAW_LIMIT]).replace('\0','文');
        model.put("raw",raw);
        byte[] head=utf("{\"format\":"+JSONObject.quote("MedalBook/4")+",\"items\":["),tail=utf("],\"packs\":[]}");
        ByteArrayOutputStream all=new ByteArrayOutputStream(LIMIT);
        all.write(head);
        int n=0;
        while(true){
            String id=n==0?first:Book.id();
            model.put("id",id);
            int left=LIMIT-all.size()-tail.length-(n==0?0:1);
            byte[] next=utf(model.toString());
            if(next.length>left){
                int keep=raw.length()-(next.length-left+2)/3;
                if(keep<1)break;
                model.put("raw",raw.substring(0,keep));
                next=utf(model.toString());
            }
            if(n>0){
                all.write(',');
                Seal.write(b.original(id),BookCheck.key,new ByteArrayInputStream(pixels),Book.FILE_LIMIT);
                Seal.write(b.thumb(id),BookCheck.key,new ByteArrayInputStream(new byte[]{1,2}),4*1024*1024);
            }
            all.write(next);n++;
            if(all.size()+tail.length>=LIMIT-2)break;
        }
        all.write(tail);
        System.out.println("Synthetic catalog rows="+n+", bytes="+all.size()+", remaining="+(LIMIT-all.size()));
        expect(n>500&&all.size()<=LIMIT&&LIMIT-all.size()<3000,"fixture did not reach the old catalog boundary");
        return all.toByteArray();
    }
    private static void setup(Book b,String id,File dir,boolean dense)throws Exception{
        byte[] original=catalog(b,id,dense);
        for(String name:new String[]{"catalog.hc","catalog-copy.hc"})
            Seal.write(new File(dir,name),BookCheck.key,new ByteArrayInputStream(original),original.length);
    }
    private static void atLimit(boolean dense,String[] args)throws Exception{
        File dir=ContinuityChecks.dir("capacity-");
        Book b=BookCheck.open(dir);
        String id=BookCheck.add(b,"合成资料",pixels).getString("id");
        setup(b,id,dir,dense);b=BookCheck.open(dir);
        int n=b.list().length();
        if(b.audit().getInt("damaged")!=0)throw new AssertionError("invalid fixture assets");
        expect(n>500,"fixture count after reopening");
        expect(b.get(id).getString("raw").length()==Book.RAW_LIMIT,"fixture OCR unexpectedly shortened");
        try{
            // Optional preferences must yield to an existing near-limit catalog.
            b.settings(new JSONObject().put("theme","navy"));
            SafeBackupChecks.Destination store=new SafeBackupChecks.Destination("ok");
            try(Book.PreparedBackup prepared=b.prepareBackup(BookCheck.pass)){
                expect(prepared.preferencesSkipped==dense,"only the dense catalog should need the preference fallback");
                b.saveBackup(prepared,store);
            }
            byte[] backup=store.saved.toByteArray();
            JSONObject review=b.inspect(new ByteArrayInputStream(backup),BookCheck.pass);
            expect(review.optBoolean("hasPreferences")!=dense,"compact empty fields before omitting preferences");
            expect(b.health().optBoolean("options")==dense,"only omitted preferences stay pending after verified backup");
            expect(review.optInt("same")==n&&review.getJSONArray("changes").length()==0,"backup differs from the near-limit source");
            b.cancelRecovery();
            if(args.length==1)Files.write(Paths.get(args[0]+(dense?".dense":"")),backup,StandardOpenOption.CREATE_NEW);
            File empty=ContinuityChecks.dir("restore-capacity-");
            // A different decoder can provide a quality hint not present in
            // the old archive. Rebuilding covers must not enlarge the catalog.
            Book target=new Book(empty,new File(empty,"private"),(src,thumb,row)->{
                BookCheck.preview.make(src,thumb,row);
                row.put("quality","图片尺寸太小，请检查文字是否清晰").put("finger",String.join("",Collections.nCopies(32,"01")));
            },BookCheck.key);
            expect(target.restore(new ByteArrayInputStream(backup),BookCheck.pass)==n,"empty-library restore count");
            target=BookCheck.open(empty);
            expect(target.list().length()==n&&target.audit().getInt("damaged")==0,"all restored originals and thumbnails validate");
            expect(!target.get(id).has("quality")&&!target.get(id).has("finger"),"preview generation cannot inflate a restored row");
            boolean text=true;
            JSONArray originalRows=b.list();
            for(int i=0;i<n;i++){
                JSONObject before=originalRows.getJSONObject(i),after=target.get(before.getString("id"));
                if(!before.getString("raw").equals(after.getString("raw")))text=false;
            }
            expect(text,"every archived OCR text survives");
        }catch(IOException ex){expect(false,"cannot back up and restore a valid old catalog after restart: "+ex);}
        if(dense){
            String note=b.get(id).getString("note");
            try{
                b.save(new JSONObject().put("id",id).put("note",note+"超出容量"));
                expect(false,"over-quota write accepted");
            }catch(IOException ex){
                expect(ex.getMessage().contains("目录容量"),"over-quota edit should explain capacity pressure");
            }
            b=BookCheck.open(dir);
            expect(note.equals(b.get(id).getString("note")),"over-quota edit should leave previous text intact");
        }
        try{
            b.state(id,"trash");
            b=BookCheck.open(dir);
            expect(b.get(id).optLong("trashed")>0,"trash operation did not persist");
            if(dense){
                expect(b.audit().optInt("damaged")==0,"full catalog can reopen with trash");
                try{
                    b.save(new JSONObject().put("id",id).put("note",b.get(id).getString("note")+"仍超出容量"));
                    expect(false,"trash bookkeeping cannot be spent on an ordinary edit");
                }catch(IOException ex){
                    expect(ex.getMessage().contains("目录容量"),"ordinary limit still applies with trashed items");
                }
                Files.delete(new File(dir,"catalog-copy.hc").toPath());
                b=BookCheck.open(dir);
                expect(new File(dir,"catalog-copy.hc").isFile(),"rebuild large local mirror");
                Files.delete(new File(dir,"catalog.hc").toPath());
                b=BookCheck.open(dir);
                expect(b.recoveredCatalog&&b.get(id).optLong("trashed")>0,"large local mirror recovers trash");
                byte[] remaining=FourChecks.backup(b);
                JSONObject check=b.inspect(new ByteArrayInputStream(remaining),BookCheck.pass);
                expect(check.optInt("same")==n-1,"trash timestamps must not enter an archive");
                b.cancelRecovery();
            }
            b.state(id,"undo");
            b=BookCheck.open(dir);
            expect(b.list().length()==n&&b.get(id).optLong("trashed")==0,"undo failed after reopen");
            expect(b.get(id).getString("raw").length()==Book.RAW_LIMIT,"compaction must not drop OCR text");
            expect(Arrays.equals(pixels,RepairChecks.content(b,b.get(id))),"compaction changed an original");
            if(dense){
                b.save(new JSONObject().put("id",id).put("note","短"));
                expect(BookCheck.open(dir).get(id).getString("note").equals("短"),"shrinking a full catalog remains possible");
            }
        }catch(IOException ex){expect(false,"cannot organize an otherwise valid catalog: "+ex.getMessage());}
    }
    public static void main(String[] args)throws Exception{
        pixels=tinyJpeg();
        atLimit(true,args);
        atLimit(false,args);
        if(!issues.isEmpty())throw new AssertionError(String.join("\n",issues));
        System.out.println("Capacity PASS "+assertions);
    }
}
