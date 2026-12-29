package cn.local.medalbook;

import android.app.*;
import android.app.job.JobScheduler;
import android.content.*;
import android.graphics.*;
import android.graphics.pdf.PdfDocument;
import android.os.*;
import android.service.notification.StatusBarNotification;
import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.zip.*;
import javax.crypto.SecretKey;
import org.json.*;

/** Self-targeted instrumentation. The APK has a separate ID, files, keys and notifications. */
public final class DeviceChecks extends Instrumentation {
    private Context context;
    private File root;
    private int count;
    private final List<String> failures=new ArrayList<>();
    private final StringBuilder notes=new StringBuilder();
    private interface Test {void run()throws Exception;}
    @Override public void onCreate(Bundle arguments){super.onCreate(arguments);start();}
    private void test(String label,Test t){
        try{t.run();}
        catch(Throwable e){
            failures.add(label+" "+e+" "+Arrays.toString(Arrays.copyOf(e.getStackTrace(),Math.min(4,e.getStackTrace().length))));
        }
    }
    private void check(boolean status,String label){
        if(status)count++;else failures.add(label);
    }
    @Override public void onStart(){
        Bundle output=new Bundle();
        try{
            context=getTargetContext();
            if(!"cn.local.medalbook.devicechecks".equals(context.getPackageName()))throw new AssertionError("wrong test package");
            root=Files.createTempDirectory(context.getCacheDir().toPath(),"synthetic-").toFile();
            test("image",this::images);
            test("recover captured draft",this::captureRecovery);
            test("EXIF",this::orientation);
            test("pdf",this::pdf);
            test("export source",this::sourceSelection);
            test("mixed PDF",this::mixedPdf);
            test("Office",this::office);
            test("backup",this::backup);
            test("reminder",this::reminders);
            test("ocr",this::recognition);
            test("fields",()->{
                FieldRegressionChecks.main(new String[0]);
                notes.append("Additional field checks passed: ").append(FieldRegressionChecks.count).append(". ");
            });
        }catch(Throwable e){failures.add(e.toString());}
        output.putString("report","API "+Build.VERSION.SDK_INT+", PASS "+count+", FAILED "+failures.size()+"\n"+notes+String.join("\n",failures));
        finish(failures.isEmpty()?Activity.RESULT_OK:Activity.RESULT_CANCELED,output);
    }
    private Book open(File dir)throws Exception{
        return new Book(dir,new File(dir,"cache"),Media::preview,DeviceKey.get(context,dir));
    }
    private byte[] image(String kind)throws Exception{
        Bitmap b=Bitmap.createBitmap(1080,760,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);
        if(!"transparent".equals(kind))c.drawColor(Color.WHITE);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.rgb(171,28,55));p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(7);
        c.drawRect(20,20,1050,730,p);
        p.setStyle(Paint.Style.FILL);p.setTextSize(52);p.setTextAlign(Paint.Align.CENTER);
        c.drawText("荣誉证书",540,128,p);
        p.setTextSize(38);p.setColor(Color.BLACK);p.setTextAlign(Paint.Align.LEFT);
        int y=235;
        for(String text:new String[]{"获奖人：林小禾","在校园科学创意大赛中荣获校级一等奖","证书编号：0012026","颁发单位：示例学校","颁发日期：2026年5月16日","虚构样本"}){
            c.drawText(text,110,y,p);y+=78;
        }
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        b.compress("jpg".equals(kind)?Bitmap.CompressFormat.JPEG:Bitmap.CompressFormat.PNG,96,out);b.recycle();
        return out.toByteArray();
    }
    private JSONObject add(Book book,byte[] bytes,String title)throws Exception{
        JSONObject item=book.stage(new ByteArrayInputStream(bytes)).put("name",title).put("kind","award");
        book.save(item);
        return book.get(item.getString("id"));
    }
    private static Bitmap decode(byte[] data){return BitmapFactory.decodeByteArray(data,0,data.length);}
    private static int luminance(Bitmap b,float x,float y){
        int rgb=b.getPixel(Math.round(x*b.getWidth()),Math.round(y*b.getHeight()));
        return (Color.red(rgb)+Color.green(rgb)+Color.blue(rgb))/3;
    }
    private void images()throws Exception{
        Book b=open(new File(root,"images"));
        JSONObject x=add(b,image("transparent"),"透明底");
        String id=x.getString("id");
        check("png".equals(x.getString("ext")),"PNG import");
        Bitmap thumb=decode(b.cover(id));
        check(thumb.getWidth()<=580&&luminance(thumb,.91f,.85f)>235,"transparent background on white");thumb.recycle();
        JSONObject settings=new JSONObject().put("mode","pdf");
        Word.Picture full=Media.picture(b,x,0,settings,0);
        check(full.width==1080&&full.height==760,"original proportions");
        JSONObject corrected=new JSONObject(x.toString()).put("turn",1).put("fix","100,100,900,100,900,900,100,900,1");
        Word.Picture picture=Media.picture(b,corrected,0,settings,0);
        check(picture.width==608&&picture.height==864,"crop then rotate");
        settings.put("marks",new JSONObject().put(id+"-0",new JSONArray("[[7500,7200,9500,9400]]")));
        Word.Picture masked=Media.picture(b,x,0,settings,0);
        Bitmap redacted=decode(masked.jpeg);
        check(luminance(redacted,.85f,.85f)<45,"redaction is a black pixel");
        check(luminance(redacted,.71f,.85f)>220,"redaction leaves neighboring area alone");redacted.recycle();
        settings.put("watermark","仅供虚构测试");
        Word.Picture marked=Media.picture(b,x,0,settings,0);
        check(!Arrays.equals(marked.jpeg,masked.jpeg),"watermark changes flattened pixels");
        Word.Picture small=Media.picture(b,x,0,settings,26000);
        check(small.jpeg.length<=26000,"compressed output meets pixel budget");
        ByteArrayOutputStream original=new ByteArrayOutputStream();
        b.export(x,original);
        check(Arrays.equals(original.toByteArray(),image("transparent")),"original bytes unchanged after rendering");
        try{b.stage(new ByteArrayInputStream(new byte[]{0,1,2}));check(false,"bad image accepted");}
        catch(IOException expected){check(b.list().length()==1,"unreadable input does not modify other records");}
    }
    private static String corners(Bitmap image){
        StringBuilder layout=new StringBuilder();
        for(int y:new int[]{1,3})for(int x:new int[]{1,3}){
            int c=image.getPixel(image.getWidth()*x/4,image.getHeight()*y/4);
            layout.append(Color.red(c)>190&&Color.green(c)>190?'Y':
                Color.red(c)>190?'R':Color.green(c)>190?'G':Color.blue(c)>190?'B':'?');
        }
        image.recycle();
        return layout.toString();
    }
    private void orientation()throws Exception{
        String[] order={"RGBY","GRYB","YBGR","BYRG","RBGY","BRYG","YGBR","GYRB"};
        Bitmap reference=Bitmap.createBitmap(360,220,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(reference);Paint p=new Paint();
        int[] colors={Color.RED,Color.GREEN,Color.BLUE,Color.YELLOW};
        for(int n=0;n<4;n++){
            int x=n%2*180,y=n/2*110;
            p.setColor(colors[n]);c.drawRect(x,y,x+180,y+110,p);
        }
        // Write a minimal EXIF APP1 block directly. This avoids relying on the
        // Android 8 EXIF writer or using the decoder under test to create its input.
        ByteArrayOutputStream jpeg=new ByteArrayOutputStream();
        if(!reference.compress(Bitmap.CompressFormat.JPEG,97,jpeg))throw new IOException("Cannot create JPEG fixture");
        byte[] bytes=jpeg.toByteArray();
        if(bytes.length<2||(bytes[0]&255)!=255||(bytes[1]&255)!=216)throw new IOException("Missing JPEG marker");
        notes.append("JPEG bytes before EXIF: ").append(bytes.length).append(". ");
        for(int extra:new int[]{0,8192})for(int code=1;code<=8;code++){
            String label=code+"-"+extra;
            File original=new File(root,"exif-"+label+".jpg"),thumb=new File(root,"small-"+label+".jpg");
            try(DataOutputStream out=new DataOutputStream(new FileOutputStream(original))){
                out.writeShort(0xffd8);out.writeShort(0xffe1);out.writeShort(34);
                out.writeBytes("Exif");out.writeShort(0);
                out.writeBytes("MM");out.writeShort(42);out.writeInt(8);
                out.writeShort(1);
                out.writeShort(0x0112);out.writeShort(3);out.writeInt(1);
                out.writeShort(code);out.writeShort(0);out.writeInt(0);
                if(extra>0){out.writeShort(0xfffe);out.writeShort(extra+2);out.write(new byte[extra]);}
                out.write(bytes,2,bytes.length-2);
            }
            String expected=order[code-1];
            String gallery=corners(Media.albumBitmap(context.getContentResolver(),android.net.Uri.fromFile(original),600));
            Media.preview(original,thumb,new JSONObject());
            String saved=corners(BitmapFactory.decodeFile(thumb.getPath()));
            String output=corners(Media.oriented(original,0,0,850,""));
            check(expected.equals(gallery),"EXIF "+label+" gallery "+gallery);
            check(expected.equals(saved),"EXIF "+label+" preview "+saved);
            check(expected.equals(output),"EXIF "+label+" export source "+output);
        }
        reference.recycle();
    }
    private byte[] pdfBytes()throws Exception{
        PdfDocument doc=new PdfDocument();
        try(ByteArrayOutputStream out=new ByteArrayOutputStream()){
            for(int i=1;i<=3;i++){
                PdfDocument.Page p=doc.startPage(new PdfDocument.PageInfo.Builder(i==2?720:480,i==2?480:720,i).create());
                Canvas c=p.getCanvas();c.drawColor(Color.WHITE);
                Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);ink.setTextSize(23);ink.setColor(Color.BLACK);
                c.drawText("Synthetic example page "+i,45,90,ink);doc.finishPage(p);
            }
            doc.writeTo(out);return out.toByteArray();
        }finally{doc.close();}
    }
    private void mixedPdf()throws Exception{
        // A scan inside a PDF can have a selectable page footer but no text layer for the award.
        File f=new File(root,"scan-with-footer.pdf");
        Bitmap award=decode(image("jpg"));
        PdfDocument doc=new PdfDocument();
        try(FileOutputStream out=new FileOutputStream(f)){
            PdfDocument.Page p=doc.startPage(new PdfDocument.PageInfo.Builder(1080,830,1).create());
            Canvas c=p.getCanvas();c.drawColor(Color.WHITE);c.drawBitmap(award,0,0,null);
            Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);ink.setTextSize(20);ink.setColor(Color.BLACK);
            c.drawText("Scanned copy - page 1 of 1",115,800,ink);
            doc.finishPage(p);doc.writeTo(out);
        }finally{doc.close();award.recycle();}
        String raw=Media.recognize(context,f,0,0,"");
        JSONObject fields=Suggest.parse(raw,"");
        check("award".equals(fields.optString("kind")),"mixed page includes scanned certificate, not just its footer");
        check("0012026".equals(fields.optString("number")),"number in bitmap layer");
        check("2026-05-16".equals(fields.optString("date")),"date in bitmap layer");
    }
    private void office()throws Exception{
        JSONObject row=new JSONObject().put("name","示例 & <证书> 🏆").put("number","0013579").put("holder","虚构姓名")
            .put("date","2024-02-29").put("note","仅在本机查看").put("issuer","模拟\u0007学校")
            .put("category","考试_x2026_秋季 _x005F_");
        for(String mode:new String[]{"proof","table","text","xlsx"}){
            JSONObject opts=new JSONObject().put("mode",mode).put("number",true);
            ByteArrayOutputStream data=new ByteArrayOutputStream();
            if(mode.equals("xlsx"))Ledger.write(data,Collections.singletonList(row),opts);
            else Word.write(data,Collections.singletonList(row),opts,x->{throw new IOException("unexpected image read");});
            String xml="";
            try(ZipInputStream zip=new ZipInputStream(new ByteArrayInputStream(data.toByteArray()))){
                for(ZipEntry item;(item=zip.getNextEntry())!=null;){
                    if(!item.getName().matches("word/document[.]xml|xl/worksheets/sheet1[.]xml"))continue;
                    ByteArrayOutputStream text=new ByteArrayOutputStream();
                    Book.transfer(zip,text,200000,null);xml=text.toString("UTF-8");
                }
            }
            check(xml.contains("0013579")&&xml.contains("&amp; &lt;证书&gt; 🏆")&&xml.contains("模拟 学校"),"escaped and numeric values "+mode);
            check(!xml.contains("虚构姓名")&&!xml.contains("仅在本机查看"),"hidden fields "+mode);
            if(mode.equals("xlsx"))check(xml.contains("考试_x005F_x2026_秋季 _x005F_x005F_"),"literal Excel codes");
        }
    }
    private void pdf()throws Exception{
        Book b=open(new File(root,"pdf"));
        byte[] in=pdfBytes();
        JSONObject row=add(b,in,"三页文档");
        check(row.getInt("pages")==3&&row.getString("ext").equals("pdf"),"real PDF detection");
        String id=row.getString("id");
        JSONObject settings=new JSONObject().put("mode","pdf").put("limit",2).put("index",true)
            .put("ids",new JSONArray().put(id)).put("sources",new JSONArray().put(id))
            .put("marks",new JSONObject().put(id+"-1",new JSONArray("[[3500,3500,6500,6500]]")));
        List<JSONObject> rows=Packet.records(b,settings);
        ByteArrayOutputStream result=new ByteArrayOutputStream();
        Packet.write(result,rows,settings,(x,p,cap)->Media.picture(b,x,p,settings,cap));
        check(result.size()>0&&result.size()<=2000000,"merged PDF meets size limit");
        JSONObject merged=add(b,result.toByteArray(),"合并版");
        check(merged.getInt("pages")==4,"exported PDF opens with index and three pages");
        for(int n=0;n<4;n++){
            final int page=n;
            Bitmap bitmap=b.withOriginal(merged.getString("id"),f->decode(Media.large(f,page)));
            check((bitmap.getWidth()>bitmap.getHeight())==(page==2),"orientation on page "+page);
            if(page>0)check((luminance(bitmap,.5f,.5f)<55)==(page==2),"mask isolated to correct page "+page);
            bitmap.recycle();
        }
        settings.put("mode","zip").put("index",false);
        ByteArrayOutputStream archive=new ByteArrayOutputStream();
        Packet.write(archive,Packet.records(b,settings),settings,(x,p,cap)->Media.picture(b,x,p,settings,cap));
        int pages=0;
        try(ZipInputStream z=new ZipInputStream(new ByteArrayInputStream(archive.toByteArray()))){
            for(ZipEntry e;(e=z.getNextEntry())!=null;){
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                Book.transfer(z,bytes,2000000,null);
                Bitmap bmp=decode(bytes.toByteArray());
                check((luminance(bmp,.5f,.5f)<55)==(pages==1),"ZIP redaction "+pages);
                bmp.recycle();pages++;
            }
        }
        check(pages==3,"ZIP page count");
        ByteArrayOutputStream original=new ByteArrayOutputStream();b.export(row,original);
        check(Arrays.equals(in,original.toByteArray()),"exported PDF original unchanged");
        if(Build.VERSION.SDK_INT>=35){
            String text=b.withOriginal(id,f->Media.recognize(context,f,0,1,""));
            check(text.contains("Synthetic example page 2"),"embedded text from selected PDF page");
        }
    }
    private void captureRecovery()throws Exception{
        byte[] shot=image("jpg");
        for(boolean personal:new boolean[]{false,true}){
            File dir=new File(root,personal?"private-shot":"award-shot");
            Book b=open(dir);
            JSONObject draft=b.stage(new ByteArrayInputStream(shot))
                .put("kind",personal?"id":"award").put("privateImport",personal);
            String id=draft.getString("id");
            b.pin(draft);
            draft.put("fromCamera",true).put("name","未完成的拍照草稿");
            b.draft(draft);
            b.state(id,"trash");
            b.scan(id,new JSONObject().put("name","迟到的识别结果"),"不应写入");
            Book reopened=open(dir);
            JSONObject trashed=reopened.get(id);
            check(trashed.optLong("trashed")>0&&trashed.optBoolean("review"),"captured draft survives restart in trash");
            check(!trashed.has("fromCamera")&&!trashed.has("raw"),"camera origin is transient and a late scan is ignored");
            check(reopened.health().getInt("count")==0,"trash excluded from backup count");
            reopened.state(id,"undo");
            Book restored=open(dir);
            JSONObject row=restored.get(id);
            check(row.optLong("trashed")==0&&row.optBoolean("review")&&Book.sensitiveOutput(row),"restored shot returns to protected review");
            check(row.getJSONObject("writing").getString("name").equals("未完成的拍照草稿"),"camera draft edits retained");
            check(row.optBoolean("privateImport")==personal,"camera privacy flag retained");
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            restored.export(row,out);
            check(Arrays.equals(shot,out.toByteArray()),"camera source byte for byte after trash and recovery");
        }
    }
    private void sourceSelection()throws Exception{
        Book b=open(new File(root,"sides"));
        JSONObject privateRow=b.stage(new ByteArrayInputStream(image("jpg")))
            .put("kind","id").put("privateImport",true).put("name","双面示例");
        b.save(privateRow);
        String id=privateRow.getString("id");
        b.attach(id,new ByteArrayInputStream(image("png")));
        String back=b.get(id).getJSONObject("back").getString("id");
        JSONObject opts=new JSONObject().put("mode","pdf").put("privateCopy",true).put("back",true)
            .put("ids",new JSONArray().put(id)).put("sources",new JSONArray().put(back));
        check(Packet.records(b,opts).get(0).getString("id").equals(back),"private back matches preview");
        b.detach(id);
        try{Packet.records(b,opts);check(false,"missing side accepted");}
        catch(IOException expected){check(expected.getMessage().contains("重新预览"),"missing side invalidates proof");}
        b.attach(id,new ByteArrayInputStream(image("transparent")));
        try{Packet.records(b,opts);check(false,"changed side accepted");}
        catch(IOException expected){check(expected.getMessage().contains("重新预览"),"changed side invalidates proof");}
        opts.put("back",false).put("sources",new JSONArray().put(id));
        check(Packet.records(b,opts).get(0).getString("id").equals(id),"front remains available");
    }
    private void backup()throws Exception{
        File local=new File(root,"backup");
        Book b=open(local);
        byte[] image=image("jpg");
        JSONObject row=add(b,image,"🏅 虚构 & 校验");
        String id=row.getString("id");
        b.draft(new JSONObject(row.toString()).put("note","自定义草稿"));
        b=open(local);
        check(b.get(id).getJSONObject("writing").optString("note").equals("自定义草稿"),"Android Keystore reopen and draft");
        char[] pass="虚构测试-2026-🌱".toCharArray();
        byte[] archive;
        try(ByteArrayOutputStream out=new ByteArrayOutputStream()){b.backup(out,pass);archive=out.toByteArray();}
        File other=new File(root,"separate");
        SecretKey sessionKey=new javax.crypto.spec.SecretKeySpec(Seal.random(32),"AES");
        Book fresh=new Book(other,new File(other,"cache"),Media::preview,sessionKey);
        try{fresh.inspect(new ByteArrayInputStream(archive),"another-test-only".toCharArray());check(false,"wrong password accepted");}
        catch(Exception expected){check(fresh.list().length()==0,"failed import left target untouched");}
        JSONObject summary=fresh.inspect(new ByteArrayInputStream(archive),pass);
        check(summary.getInt("added")==1&&fresh.list().length()==0,"preview is isolated");
        fresh.cancelRecovery();
        check(!fresh.original(id).exists(),"cancel removes staged original");
        check(fresh.restore(new ByteArrayInputStream(archive),pass)==1,"new key restores HBK with Unicode password");
        check(fresh.get(id).getString("name").equals("🏅 虚构 & 校验"),"Unicode record survives");
        ByteArrayOutputStream result=new ByteArrayOutputStream();fresh.export(fresh.get(id),result);
        check(Arrays.equals(image,result.toByteArray()),"restored JPEG byte for byte");
        check(fresh.inspect(new ByteArrayInputStream(archive),pass).getInt("same")==1,"same archive detected");
        fresh.cancelRecovery();
    }
    private boolean hasNotice(int id){
        for(StatusBarNotification s:context.getSystemService(NotificationManager.class).getActiveNotifications())
            if(s.getId()==id)return true;
        return false;
    }
    private boolean notice(int id,boolean expected){
        long t=SystemClock.elapsedRealtime();
        while(hasNotice(id)!=expected){
            if(SystemClock.elapsedRealtime()-t>=10000){
                notes.append("Timeout for ").append(id).append(" expected visible=").append(expected).append(". ");
                return false;
            }
            SystemClock.sleep(100);
        }
        if(expected)notes.append("Notification ").append(id).append(" visible after ")
            .append(SystemClock.elapsedRealtime()-t).append(" ms. ");
        return true;
    }
    private void reminders()throws Exception{
        final int dueId=91317,backupId=91318;
        SharedPreferences p=ExpiryJob.prefs(context);
        NotificationManager nm=context.getSystemService(NotificationManager.class);
        JobScheduler js=context.getSystemService(JobScheduler.class);
        p.edit().clear().commit();
        nm.cancelAll();
        try{
            if(!ExpiryJob.allowed(context))throw new AssertionError("grant notification permission on this synthetic test package");
            JSONObject first=new JSONObject().put("remind",30).put("expires",LocalDate.now().plusDays(5).toString());
            JSONArray one=new JSONArray().put(first);
            ExpiryJob.update(context,one);
            check(js.getPendingJob(dueId)!=null,"scheduled expiry job");
            check(notice(dueId,true),"issue expiry notice");
            nm.cancel(dueId);check(notice(dueId,false),"dismissal confirmed by system");
            ExpiryJob.update(context,one);SystemClock.sleep(180);
            check(!hasNotice(dueId),"no repeated reminder after dismissal");
            JSONObject second=new JSONObject(first.toString());
            ExpiryJob.update(context,new JSONArray().put(first).put(second));
            check(notice(dueId,true),"a second certificate on the same dates gets a reminder");
            ExpiryJob.update(context,new JSONArray().put(first.put("archived",true)));
            check(notice(dueId,false),"archiving clears obsolete notification");
            check(js.getPendingJob(dueId)==null,"no remaining jobs after archiving");
            ExpiryJob.update(context,new JSONArray().put(second));
            check(notice(dueId,true),"reminders can be re-enabled for the same dates");
            ExpiryJob.update(context,new JSONArray().put(second.put("trashed",System.currentTimeMillis())));
            check(notice(dueId,false),"deletion withdraws stale notification");
            final long old=System.currentTimeMillis()-12L*86400000;
            p.edit().putInt("backupInterval",7).apply();
            JSONObject h=new JSONObject().put("time",old).put("dirty",1).put("count",1);
            ExpiryJob.backupStatus(context,h);ExpiryJob.update(context,new JSONArray());
            SystemClock.sleep(180);
            check(!hasNotice(backupId),"first edit after a long clean period does not generate an immediate warning");
            p.edit().putLong("dirtySince",old).remove("backupSeen").apply();
            ExpiryJob.notifyDue(context);
            check(notice(backupId,true),"old unbacked changes trigger reminder");
            ExpiryJob.backupStatus(context,h.put("dirty",0));
            ExpiryJob.update(context,new JSONArray());
            check(notice(backupId,false),"successful backup clears notification");
            ExpiryJob.backupStatus(context,h.put("removed",1).put("count",0));
            ExpiryJob.update(context,new JSONArray());
            check(!ExpiryJob.needsBackup(context)&&js.getPendingJob(dueId)==null,"no prompt to export an empty library");
        }finally{
            p.edit().clear().commit();nm.cancelAll();js.cancel(dueId);
        }
    }
    private void recognition()throws Exception{
        File input=new File(root,"sample.jpg");
        Files.write(input.toPath(),image("jpg"));
        long start=SystemClock.elapsedRealtime();
        String raw=Media.recognize(context,input,0,0,"");
        long ms=SystemClock.elapsedRealtime()-start;
        notes.append("Synthetic OCR elapsed ").append(ms).append(" ms. ");
        JSONObject fields=Suggest.parse(raw,"");
        check(raw.contains("荣誉证书")&&"award".equals(fields.optString("kind")),"OCR recognizes award title");
        check("0012026".equals(fields.optString("number")),"OCR preserves leading zeros");
        check("2026-05-16".equals(fields.optString("date")),"OCR reads issue date");
        check("示例学校".equals(fields.optString("issuer")),"OCR reads issuer");
        check("林小禾".equals(fields.optString("holder")),"OCR reads holder");
        if(!failures.isEmpty())notes.append(fields.toString()).append('\n');
    }
}
