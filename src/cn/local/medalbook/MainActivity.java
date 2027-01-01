package cn.local.medalbook;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.*;
import android.provider.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

public final class MainActivity extends Activity {
    private static final String ORIGIN = "https://shelf.invalid/";
    private static final int PICK=1, PHOTO=2, BACKUP=3, RESTORE=4, EXPORT=5, DOC=6, AUTH=7, POSTER=8, PDF_PICK=9, PDF_TREE=10;
    private byte[] posterBytes;
    private static final int GRANT = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    private static final ExecutorService jobs = Executors.newSingleThreadExecutor();
    private static final Object rendering = new Object();
    private WebView web;
    private PhotoGallery gallery;
    private PdfReview pdfReview;
    private PdfFolders pdfFolders;
    private String appendPdf="";
    private Runnable deferredPicker;
    private boolean photoPermissionPending;
    private volatile Book book;
    private volatile boolean closed;
    private String camera, exportId,extraId="",attachLabel="";
    private boolean attachRevision;
    private volatile String previewToken="";
    private volatile byte[] previewBytes;
    private volatile boolean ready;
    private final List<String> queued = new ArrayList<>();

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);readState(saved);
        if (saved != null) {
            camera = saved.getString("camera");
            exportId = saved.getString("export");
        }
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(251,248,241));
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,ins)->{
                android.graphics.Insets i=ins.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(i.left,i.top,i.right,i.bottom);
                return WindowInsets.CONSUMED;
            });
        }
        gallery=new PhotoGallery(this,this::send);
        pdfReview=new PdfReview(getContentResolver());
        pdfFolders=new PdfFolders(getContentResolver(),this::send);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        try{web=new WebView(this);}
        catch(RuntimeException|LinkageError unavailable){webFailure();return;}
        web.setSaveEnabled(false);
        web.setSaveFromParentEnabled(false);
        root.addView(web, new FrameLayout.LayoutParams(-1,-1));
        setupLock(root);setContentView(root);
        web.setBackgroundColor(Color.rgb(251,248,241));
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        WebSettings settings = web.getSettings();
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccess(false);
        settings.setJavaScriptEnabled(true);
        settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setSupportMultipleWindows(false);
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setTextZoom(Math.round(100*getResources().getConfiguration().fontScale));
        web.addJavascriptInterface(new Bridge(),"MedalBook");
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest req){ return true; }
            @Override public boolean onRenderProcessGone(WebView view,RenderProcessGoneDetail details){
                if(!closed)webFailure();
                return true;
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest req){
                return resource(req.getUrl().toString());
            }
        });
        jobs.execute(()->{
            try {
                File dir=new File(getFilesDir(),"album"),temp=new File(getCacheDir(),"work");
                File[] old=temp.listFiles();
                if(old!=null)for(File f:old)if(f.getName().endsWith(".tmp"))f.delete();
                book=new Book(dir,temp,Media::preview,DeviceKey.get(this,dir));
                book.progress(this::backupProgress);
                File[] shots = getCacheDir().listFiles();
                if (shots!=null) for (File f:shots) {
                    if (f.getName().matches("camera-[a-f0-9]{32}[.]jpg") &&
                        System.currentTimeMillis()-f.lastModified()>86400000L) f.delete();
                }
                changed("init",book.correctedBack?"已修正重复的背面记录，请检查本机文件并另存备份":book.recoveredCatalog?"已从加密副本恢复目录，请检查本机文件并备份":book.upgraded?"原有奖状已迁移并加密":"");
            } catch(Book.CatalogUnavailable e) { send("fatal",JSONObject.quote(e.getMessage())); }
            catch(Exception|OutOfMemoryError e) { send("fatal",JSONObject.quote("无法打开档案。请保留应用数据和原备份，检查剩余空间后重试。")); }
        });
        web.loadUrl(ORIGIN+"index.html");
        // This timer only waits for the local scripts, not a large catalog.
        root.postDelayed(()->{if(!ready&&!closed)webFailure();},20000);
    }

    private void webFailure(){
        ready=false;closed=true;queued.clear();deferredPicker=null;
        if(passwordDialog!=null)passwordDialog.dismiss();
        if(web!=null){
            if(web.getParent() instanceof ViewGroup)((ViewGroup)web.getParent()).removeView(web);
            web.destroy();web=null;
        }
        LinearLayout page=new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);page.setGravity(Gravity.CENTER);
        int pad=(int)(28*getResources().getDisplayMetrics().density);
        page.setPadding(pad,pad,pad,pad);
        TextView title=new TextView(this);title.setText("荣誉册暂时无法显示");title.setTextSize(22);
        TextView text=new TextView(this);text.setTextSize(16);
        text.setText("请重试。若仍无法打开，请在系统中启用或更新 Android System WebView 或 Chrome，再打开荣誉册。\n\n请保留应用和数据，不要卸载或清除存储。");
        text.setPadding(0,pad,0,pad);
        Button retry=new Button(this);retry.setText("重新打开");retry.setOnClickListener(v->recreate());
        page.addView(title);page.addView(text);page.addView(retry);setContentView(page);
    }

    private WebResourceResponse resource(String url) {
        try {
            if (!url.startsWith(ORIGIN)) throw new IOException();
            String path = url.substring(ORIGIN.length());
            if(path.startsWith("pdffile/")&&!closed&&!locked)return pdfFolders.image(path);
            if(path.startsWith("pdfview/")&&!closed&&!locked)return pdfReview.image(path);
            if(path.startsWith("pict/")&&!closed&&!locked)return gallery.resource(path);
            if(path.startsWith("proof/")&&path.substring(6).equals(previewToken)&&previewBytes!=null)
                return new WebResourceResponse("image/jpeg",null,new ByteArrayInputStream(previewBytes));
            String fix="";
            int q=path.indexOf("?fix=");
            if(q>=0){fix=path.substring(q+5);path=path.substring(0,q);}
            if (path.matches("[a-z]+[.](svg|js|html|css)")) {
                String mime = path.endsWith(".svg")?"image/svg+xml":path.endsWith(".js")?"application/javascript":
                              path.endsWith(".css")?"text/css":"text/html";
                return new WebResourceResponse(mime,"UTF-8",getAssets().open(path));
            }
            if (path.matches("thumb/[a-f0-9]{32}")) {
                return new WebResourceResponse("image/jpeg",null,new ByteArrayInputStream(Media.adjusted(book.cover(path.substring(6)),fix)));
            }
            if (path.matches("view/[a-f0-9]{32}/[0-9]{1,7}")) {
                String[] parts=path.split("/");
                synchronized(rendering) {
                    byte[] b=book.withOriginal(parts[1],f->Media.large(f,Integer.parseInt(parts[2])));
                    return new WebResourceResponse("image/jpeg",null,new ByteArrayInputStream(Media.adjusted(b,fix)));
                }
            }
        } catch(Exception|OutOfMemoryError ignored) {}
        return new WebResourceResponse("text/plain","UTF-8",404,"Missing",Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));
    }

    private long lastProgress;
    private String lastStage="";
    // Only the storage executor calls this. Leave the UI queue free while locked.
    private void backupProgress(String label,long done,long total){
        long now=android.os.SystemClock.elapsedRealtime();
        if(label.equals(lastStage)&&done<total&&now-lastProgress<240)return;
        lastProgress=now;lastStage=label;
        boolean counting="加密档案".equals(label)||"核对档案".equals(label)||"修复文件".equals(label);
        String detail=total<=0?"…":counting?"  "+done+" / "+total:"  "+(done*100/total)+"%";
        final String message=JSONObject.quote("正在"+label+detail);
        runOnUiThread(()->{
            if(!closed&&ready&&!locked)web.evaluateJavascript("window.receive('storageProgress',"+message+");",null);
        });
    }
    private void send(String name, Object data) {
        final String js="window.receive("+JSONObject.quote(name)+",JSON.parse("+JSONObject.quote(String.valueOf(data))+"));";
        runOnUiThread(()->{
            if (closed) return;
            if (ready&&!locked) web.evaluateJavascript(js,null);
            else queued.add(js);
        });
    }
    // Only deliver archived records to the screen after a successful unlock.
    private void deliverPending(){
        if(closed||locked||!ready)return;
        for(String script:queued) web.evaluateJavascript(script,null);
        queued.clear();
    }
    private void readNotice(String name)throws Exception{
        String file;
        switch(name){
            case "project":file="ze-license.txt";break;
            case "components":file="components.txt";break;
            case "paddle":file="paddle-license.txt";break;
            case "rapid":file="rapid-license.txt";break;
            case "runtime":file="onnx-license.txt";break;
            case "notices":file="onnx-notices.txt";break;
            default:throw new IOException("未知的许可文件");
        }
        try(InputStream in=getAssets().open(file); ByteArrayOutputStream out=new ByteArrayOutputStream()){
            Book.transfer(in,out,1024*1024,null);
            send("licenseText",new JSONObject().put("name",name).put("text",out.toString("UTF-8")));
        }
    }
    private boolean systemDark(){
        return (getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration config){
        super.onConfigurationChanged(config);
        if(web!=null)web.getSettings().setTextZoom(Math.round(100*config.fontScale));
        send("fontScale",Float.toString(config.fontScale));
        send("systemTheme",String.valueOf(systemDark()));
    }
    private void changed(String name,String msg) throws Exception {
        JSONObject health=book.health();
        int interval=ExpiryJob.prefs(this).getInt("backupInterval",0);
        health.put("interval",interval);
        ExpiryJob.backupStatus(this,health);
        ExpiryJob.update(this,book.list());
        // A restore may only change preferences. Always resume the local queue, never one from a backup.
        boolean resume="init".equals(name)||"restored".equals(name);
        send(name,new JSONObject().put("reviewPosition",resume?book.reviewPosition():null)
                .put("fontScale",(double)getResources().getConfiguration().fontScale).put("systemDark",systemDark()).put("health",health).put("preferences",book.settings()).put("packs",book.packages()).put("items",book.light()).put("message",msg).put("locked",lockSet()).put("notices",ExpiryJob.allowed(this)));
    }
    private void refreshBackupReminder(){
        if(ExpiryJob.prefs(this).getInt("backupInterval",0)<=0)return;
        try{
            ExpiryJob.backupStatus(this,book.health());
            ExpiryJob.update(this,book.list());
        }catch(Exception|OutOfMemoryError ignored){}
    }
    private void failure(String msg) { send("error",JSONObject.quote(msg)); }
    private void problem(Throwable e, String fallback) { failure(errorText(e,fallback)); }
    private String errorText(Throwable e, String fallback) {
        String message=e.getMessage();
        if (e instanceof OutOfMemoryError) return "内存不足，请尝试较小的文件";
        if (message!=null && message.matches(".*[\u4e00-\u9fff].*") && message.length()<=80) return message;
        if (message!=null && message.contains("ENOSPC")) return "手机空间不足，操作未完成";
        return fallback;
    }


    private LinearLayout guard;
    private volatile boolean locked;
    private boolean prompting,changing;
    private static final ExecutorService recognition=Executors.newSingleThreadExecutor();
    private String backId="",exportOpts="";
    private boolean exportingBack,privateImport;
    private AlertDialog passwordDialog;
    private Uri backupUri;
    private Book.PreparedBackup pendingBackup;
    private boolean awaitingPicker,resumed;
    private void clearBackup(){
        if(pendingBackup!=null)pendingBackup.close();
        pendingBackup=null;awaitingPicker=false;
    }
    private void offerBackup(){
        if(resumed&&!locked&&awaitingPicker&&pendingBackup!=null&&!closed){
            awaitingPicker=false;launch(BACKUP,null);
        }
    }
    private int backupKind;
    private boolean lockSet(){return ExpiryJob.prefs(this).getBoolean("lock",false);}
    private void hideBook(){
        locked=true;guard.setVisibility(View.VISIBLE);web.setVisibility(View.INVISIBLE);
    }
    private void access(boolean ok){
        prompting=false;
        if(closed)return;
        if(!ok){changing=false;return;}
        if(changing){
            changing=false;boolean enabled=!lockSet();
            SharedPreferences prefs=ExpiryJob.prefs(this);
            // Do not report a changed lock setting before it is durable. A
            // failed commit can still change the in-memory preference.
            if(prefs.edit().putBoolean("lock",enabled).commit())send("lock",String.valueOf(enabled));
            else{
                prefs.edit().putBoolean("lock",!enabled).apply();
                failure("应用锁设置未保存，请检查剩余空间后重试");
            }
        }
        locked=false;guard.setVisibility(View.GONE);web.setVisibility(View.VISIBLE);
        deliverPending();
        deliverPicker();
        if(photoPermissionPending){photoPermissionPending=false;gallery.permissionResult();}
        if(ready)send("resumeDraft","null");
        if(passwordDialog!=null)passwordDialog.show();
        else if(backupUri!=null)askPassword(backupUri,backupKind);
        else offerBackup();
    }
    private void deliverPicker(){
        if(closed||locked||!resumed||deferredPicker==null)return;
        Runnable action=deferredPicker;deferredPicker=null;action.run();
    }
    private void authenticate(boolean toggle){
        if(prompting)return;
        KeyguardManager km=getSystemService(KeyguardManager.class);
        if(!km.isDeviceSecure()){
            Toast.makeText(this,"请先设置手机锁屏密码",Toast.LENGTH_LONG).show();return;
        }
        changing=toggle;prompting=true;
        if(Build.VERSION.SDK_INT>=30){
            try{
                new android.hardware.biometrics.BiometricPrompt.Builder(this).setTitle("验证后访问荣誉册")
                  .setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG |
                    android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL).build()
                  .authenticate(new CancellationSignal(),getMainExecutor(),new android.hardware.biometrics.BiometricPrompt.AuthenticationCallback(){
                    @Override public void onAuthenticationSucceeded(android.hardware.biometrics.BiometricPrompt.AuthenticationResult r){access(true);}
                    @Override public void onAuthenticationError(int code,CharSequence message){access(false);}
                });
                return;
            }catch(Exception ignored){}
        }
        try{startActivityForResult(km.createConfirmDeviceCredentialIntent("荣誉册","请确认手机锁屏凭据"),AUTH);}
        catch(Exception e){access(false);Toast.makeText(this,"暂时无法调用系统验证",Toast.LENGTH_SHORT).show();}
    }
    @Override protected void onStop(){
        super.onStop();
        if(!closed&&lockSet()&&!isFinishing()){
            if(passwordDialog!=null)passwordDialog.hide();
            hideBook();
        }
    }
    @Override protected void onPause(){
        resumed=false;
        if(ready&&!closed&&!locked)send("pauseDraft","null");
        super.onPause();
    }
    @Override protected void onResume(){
        super.onResume();if(closed)return;
        resumed=true;deliverPicker();offerBackup();
        if(locked&&!prompting)authenticate(false);
        else if(ready&&!locked){
            send("resumeDraft","null");
            send("notices",String.valueOf(ExpiryJob.allowed(this)));
        }
    }
    private void readState(Bundle b){
        if(b==null)return;
        extraId=b.getString("extraId","");attachLabel=b.getString("attachLabel","");attachRevision=b.getBoolean("revision");
        backId=b.getString("back","");
        exportOpts=b.getString("opts","");
        exportingBack=b.getBoolean("exportBack");
        privateImport=b.getBoolean("privateImport");
    }
    private void setupLock(FrameLayout root){
        web.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        guard=new LinearLayout(this);guard.setGravity(Gravity.CENTER);guard.setOrientation(LinearLayout.VERTICAL);
        guard.setBackgroundColor(Color.rgb(251,248,241));
        ImageView medal=new ImageView(this);
        medal.setImageResource(getApplicationInfo().icon);
        int size=(int)(getResources().getDisplayMetrics().density*80);
        guard.addView(medal,new LinearLayout.LayoutParams(size,size));
        TextView caption=new TextView(this);caption.setText("荣誉册已锁定");caption.setTextSize(22);caption.setPadding(0,30,0,38);guard.addView(caption);
        Button open=new Button(this);open.setText("使用手机解锁");open.setOnClickListener(v->authenticate(false));guard.addView(open);
        root.addView(guard,new FrameLayout.LayoutParams(-1,-1));
        if(lockSet())hideBook();else guard.setVisibility(View.GONE);
    }
    private final ConcurrentMap<String,String> activeScans=new ConcurrentHashMap<>();
    private void scan(String id,int turn,int page,String hint,boolean batch,String fix){
        Book shelf=book;
        final String ticket=Book.id();activeScans.put(id,ticket);
        final String actual;
        try{actual=Book.effective(shelf.get(id)).getString("id");}
        catch(Exception err){failedScan(id,ticket,batch);return;}
        recognition.execute(()->{
            if(closed||!ticket.equals(activeScans.get(id)))return;
            try{
                String raw=shelf.withOriginal(actual,f->Media.recognize(getApplicationContext(),f,turn,page,fix));
                String body=Book.limitedText(raw,Book.RAW_LIMIT);
                JSONObject fields=Suggest.parse(body,hint);
                jobs.execute(()->{
                    if(closed||shelf!=book||!activeScans.remove(id,ticket))return;
                    try{
                        JSONObject record=shelf.get(id);
                        if(record.optLong("trashed")!=0||!actual.equals(Book.effective(record).getString("id"))){scanError(id,batch);return;}
                        if(!body.isEmpty())shelf.scan(id,fields,body,page);
                        JSONObject result=new JSONObject().put("id",id).put("fields",fields).put("raw",body)
                            .put("source",actual).put("page",page).put("turn",turn).put("fix",fix)
                            .put("health",shelf.health().put("interval",ExpiryJob.prefs(this).getInt("backupInterval",0)));
                        // The initial batch event already delivered every record.
                        // Avoid one queued copy of the whole catalog per OCR result.
                        if(batch)result.put("item",shelf.lightItem(id));
                        else{
                            result.put("items",shelf.light());
                            ExpiryJob.backupStatus(this,result.getJSONObject("health"));
                            ExpiryJob.update(this,shelf.list());
                        }
                        send(batch?"reviewed":"scan",result);
                    }catch(Exception|OutOfMemoryError e){scanError(id,batch);}
                });
            }catch(Exception|LinkageError|OutOfMemoryError e){failedScan(id,ticket,batch);}
        });
    }
    private void failedScan(String id,String ticket,boolean batch){
        // Report failure in the same order as success. Otherwise the worker
        // can finish before the batch has registered its pending IDs.
        jobs.execute(()->{if(!closed&&activeScans.remove(id,ticket))scanError(id,batch);});
    }
    private void scanError(String id,boolean batch){
        try{send("scanError",new JSONObject().put("id",id).put("batch",batch));}catch(Exception ignored){}
    }
    private void checkNotice(){
        if(Build.VERSION.SDK_INT>=33&&!ExpiryJob.allowed(this)){
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},32);
        }else if(!ExpiryJob.allowed(this))failure("手机已关闭通知，仍可在首页查看到期提醒");
        else send("notices","true");
    }
    @Override public void onRequestPermissionsResult(int req,String[] p,int[] g){
        super.onRequestPermissionsResult(req,p,g);
        if(req==PhotoGallery.ACCESS){
            if(locked)photoPermissionPending=true;else gallery.permissionResult();
            return;
        }
        if(req==32){
            send("notices",String.valueOf(ExpiryJob.allowed(this)));
            if(!ExpiryJob.allowed(this))failure("通知未开启，仍可在首页查看到期提醒");
            else try{ExpiryJob.notifyDue(this);}catch(Exception ignored){}
        }
    }
    public final class Bridge {
        @JavascriptInterface public void post(String action,String payload){
            if(closed)return;
            if("ready".equals(action)){
                runOnUiThread(()->{
                    if(closed)return;
                    ready=true;
                    deliverPending();
                });
                return;
            }
            if(locked)return;
            if(action.startsWith("gallery")&&!"galleryImport".equals(action)){
                runOnUiThread(()->{if(!closed&&!locked)gallery.handle(action,payload);});
                return;
            }
            jobs.execute(()->{
                if(closed)return;
                try{
                    JSONObject data=new JSONObject(payload);
                    if("reload".equals(action)){runOnUiThread(()->recreate());return;}
                    if(book==null)throw new IOException("暂时无法读取本机档案");
                    String id=data.optString("id");
                    switch(action){
                        case "licenseText":readNotice(data.getString("name"));break;
                        case "pdfLayout":{
                            int n=data.getInt("columns");
                            if(n==1||n>=3&&n<=5)ExpiryJob.prefs(MainActivity.this).edit().putInt("pdfColumns",n).apply();
                            break;
                        }
                        case "pdfBrowse":pdfFolders.open(data.getInt("seq"),ExpiryJob.prefs(MainActivity.this).getInt("pdfColumns",3));break;
                        case "pdfLeave":pdfFolders.clear();break;
                        case "pdfConnect":launch(PDF_TREE,null);break;
                        case "pdfDisconnect":{
                            String result=pdfFolders.disconnect(data.getString("key"));
                            send("pdfFolderChange",JSONObject.quote(result));break;
                        }
                        case "pdfClose":pdfReview.close(data.optString("token"));break;
                        case "pdfMore":{
                            String token=data.getString("token");
                            pdfReview.allowMore(token);appendPdf=token;launch(PDF_PICK,null);break;
                        }
                        case "pdfImport":{
                            List<Uri> selectedPdfs=pdfReview.selected(data);
                            importFiles(selectedPdfs,null,backId,true);
                            pdfReview.close(data.getString("token"));
                            break;
                        }
                        case "pdfFolderImport":case "pdfSystem":case "galleryImport":case "pick":case "photo":
                            backId=data.optString("back");attachLabel=data.optString("attach");attachRevision=data.optBoolean("revision");
                            privateImport=data.optBoolean("privateImport");
                            if("pdfFolderImport".equals(action)){
                                List<Uri> docs=pdfFolders.selected(data,privateImport||!backId.isEmpty());
                                importFiles(docs,null,backId,true);
                                pdfFolders.clear();
                            }else if("pdfSystem".equals(action)){
                                appendPdf="";pdfReview.close(null);launch(PDF_PICK,null);
                            }else if("galleryImport".equals(action)){
                                List<Uri> chosen=gallery.take(data,privateImport||!backId.isEmpty());
                                importFiles(chosen,null,backId);
                            }else launch(action.equals("photo")?PHOTO:PICK,null);
                            break;
                        case "backup":runOnUiThread(()->askPassword(null,BACKUP));break;
                        case "backupInterval":{
                            int n=data.optInt("days");
                            if(n!=0&&n!=7&&n!=30&&n!=90)throw new IOException();
                            ExpiryJob.prefs(MainActivity.this).edit().putInt("backupInterval",n).remove("backupSeen").apply();
                            changed("health","已更新备份提醒");
                            if(n>0)runOnUiThread(()->checkNotice());break;
                        }
                        case "applyRestore":{
                            int previous=book.packages().length();
                            int count=book.applyRecovery(data.getJSONArray("accept"),data.optBoolean("repair",true),data.optBoolean("restorePreferences",false));
                            List<String> result=new ArrayList<>();
                            if(count>0)result.add("已恢复 "+count+" 份档案");
                            if(book.packages().length()>previous)result.add("已恢复材料包");
                            if(book.repaired>0)result.add("已修复 "+book.repaired+" 个文件");
                            if(book.preferencesApplied)result.add("已恢复个人偏好");
                            if(book.preferencesFailed)result.add("个人偏好未写入，请检查本机存储");
                            changed("restored",result.isEmpty()?"本机资料未变":android.text.TextUtils.join("，",result));break;
                        }
                        case "cancelRestore":book.cancelRecovery();break;
                        case "prefs":{
                            book.settings(data);
                            JSONObject state=book.health().put("interval",ExpiryJob.prefs(MainActivity.this).getInt("backupInterval",0));
                            ExpiryJob.backupStatus(MainActivity.this,state);
                            send("prefs",new JSONObject().put("preferences",book.settings()).put("health",state));break;
                        }
                        case "audit":send("audit",book.audit(data.optBoolean("rebuild"),data.optBoolean("localRepair")).put("items",book.light()));break;
                        case "undoTag":book.undoTag();changed("untagged","已撤销本次标签修改");break;
                        case "activate":book.activate(id,data.getString("file"),data);changed("side","当前版本已更新，材料包同步生效");break;
                        case "pin":book.state(id,"pin");changed("pinned","已更新荣誉墙");break;
                        case "tag":book.tag(data.getJSONArray("ids"),data.getString("category"));changed("tagged","已更新标签");break;
                        case "poster":{
                            JSONArray ids=data.getJSONArray("ids");if(ids.length()<1||ids.length()>24)throw new IOException("请选择 1 至 24 份奖状");
                            for(int j=0;j<ids.length();j++){
                                JSONObject row=book.get(ids.getString(j));Word.check(row);
                                if(!row.optString("kind").equals("award")||row.optBoolean("archived"))throw new IOException("请重新选择奖状");
                            }
                            String image=data.getString("jpg");if(image.length()>12582912)throw new IOException("图片太大，请减少奖状数量");
                            byte[] bytes=android.util.Base64.decode(image,android.util.Base64.NO_WRAP);
                            android.graphics.BitmapFactory.Options bounds=new android.graphics.BitmapFactory.Options();
                            bounds.inJustDecodeBounds=true;
                            android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);
                            if(!"image/jpeg".equals(bounds.outMimeType)||bounds.outWidth!=1080||bounds.outHeight<100||bounds.outHeight>10000)throw new IOException("长图生成失败");
                            posterBytes=bytes;launch(POSTER,null);break;
                        }
                        case "register":send("register",book.register());refreshBackupReminder();break;
                        case "keep":book.draft(data);changed("kept","已保留草稿");break;
                        case "typing":{
                            JSONObject reply=new JSONObject().put("id",id).put("seq",data.optLong("seq"));
                            try{book.draft(data);send("drafted",reply);refreshBackupReminder();}
                            catch(Exception|OutOfMemoryError e){send("draftError",reply);}
                            break;
                        }
                        case "abandon":book.abandon(id,data.optBoolean("drop"));changed("abandoned","已放弃本次编辑");break;
                        case "pack":case "dropPack":book.pack(data,action.equals("dropPack"));changed("packs",action.equals("pack")?"材料包已保存":"已移除材料包，档案仍保留");break;
                        case "removeFile":book.removeFile(id,data.getString("file"));changed("side","附件已移除");break;
                        case "releaseProof":previewBytes=null;previewToken="";break;
                        case "previewPage":{
                            try{
                                List<JSONObject> list=Packet.records(book,data);
                                int which=data.getInt("item"),page=data.getInt("page");
                                boolean proof=data.optString("mode").equals("proof");
                                int cap=Packet.budget(data,Packet.total(list,proof));
                                synchronized(rendering){
                                    previewBytes=Media.picture(book,list.get(which),page,data,cap).jpeg;
                                    previewToken=Book.id();
                                    send("pageReady",new JSONObject().put("request",data.optInt("request")).put("token",previewToken).put("bytes",previewBytes.length));
                                }
                            }catch(Exception|OutOfMemoryError e){
                                send("pageFailed",new JSONObject().put("request",data.optInt("request"))
                                    .put("message",errorText(e,"预览未完成，请重试")));
                            }
                            break;
                        }
                        case "restore":launch(RESTORE,null);break;
                        case "export":
                            exportingBack=data.optBoolean("back");exportId=id;
                            extraId=data.optString("file");
                            launch(EXPORT,extraId.isEmpty()?Book.side(book.get(id),exportingBack):book.attachment(id,extraId));break;
                        case "doc":
                            List<JSONObject> batch=Packet.records(book,data);
                            if(data.toString().length()>145000)throw new IOException("页面过多，请分批保存");
                            String mode=data.getString("mode");
                            if(mode.matches("pdf|zip")||data.optBoolean("image")){
                                if(!data.optBoolean("checked"))throw new IOException("请先预览并核对图片");
                                Packet.budget(data,Packet.total(batch,mode.equals("proof")));
                            }
                            exportOpts=data.toString();launch(DOC,data);break;
                        case "cancelScan":activeScans.remove(id);break;
                        case "reviewPosition":
                            try{book.reviewPosition(data);}
                            catch(Exception e){send("reviewPositionError","{}");}
                            break;
                        case "reviewEvidence":{
                            JSONObject row=book.get(id);
                            String raw=Book.reviewText(row);
                            if(raw.isEmpty()||row.optInt("scanPage",0)!=data.optInt("page",-1)||
                               row.optLong("scanned")!=data.optLong("scanned",-1))
                                throw new IOException("没有本页识别记录，可重新识别");
                            JSONObject fields=Suggest.parse(raw,"");
                            send("reviewEvidence",new JSONObject().put("id",id).put("raw",raw).put("fields",fields)
                                    .put("page",row.optInt("scanPage",0)).put("scanned",row.optLong("scanned")));
                            break;
                        }
                        case "scan":scan(id,data.optInt("turn"),data.optInt("page"),"",false,data.optString("fix"));break;
                        case "raw":{
                            JSONObject row=book.get(id);
                            String raw=Book.visibleRaw(row);
                            if(raw.isEmpty())throw new IOException("没有可查看的识别原文");
                            send("raw",new JSONObject().put("id",id).put("raw",raw).put("page",row.optInt("scanPage",-1)));
                            break;
                        }

                        case "save":
                            if(book.list().length()>0&&data.optBoolean("hasBack")&&!data.optString("kind").equals("id"))throw new IOException("已有背面，请保留在个人证件中");
                            book.save(data);changed("saved","已保存");break;
                        case "star":case "archive":case "trash":case "undo":book.state(id,action);changed(action,"");break;
                        case "detach":book.detach(id);changed("side","已移除背面");break;
                        case "purge":book.remove(id);changed("purge","已永久删除");break;
                        case "lock":runOnUiThread(()->authenticate(true));break;
                        case "notices":runOnUiThread(()->checkNotice());break;
                    }
                }catch(Exception|OutOfMemoryError e){problem(e,"操作未完成，请检查存储空间后重试");}
            });
        }
    }
    private void launch(int kind,JSONObject r){
        runOnUiThread(()->{
            if(closed)return;
            try{
                Intent i;
                if(kind==PHOTO){
                    camera=Book.id();Uri output=PhotoProvider.uri(camera);
                    PhotoProvider.shot(this,camera).createNewFile();
                    i=new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT,output).addFlags(GRANT);
                    i.setClipData(ClipData.newRawUri("photo",output));
                }else if(kind==PDF_TREE){
                    i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|
                        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
                }else if(kind==PDF_PICK){
                    i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/pdf").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,backId.isEmpty()&&!privateImport);
                }else if(kind==PICK||kind==RESTORE){
                    i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                    if(kind==PICK)i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"image/*","application/pdf"}).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,backId.isEmpty()&&!privateImport);
                }else{
                    String name="荣誉册-"+LocalDate.now()+".hbk",mime="application/octet-stream";
                    if(kind==POSTER){name="荣誉墙-"+LocalDate.now()+".jpg";mime="image/jpeg";}
                    else if(kind==EXPORT){
                        String ext=r.getString("ext");
                        boolean sensitive=!extraId.isEmpty()||Book.sensitiveOutput(r)||exportingBack;
                        name=(sensitive?"个人档案-"+LocalDate.now()+(exportingBack?"-背面":""):r.optString("name").replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]","_"))+"."+ext;
                        mime=ext.equals("pdf")?"application/pdf":ext.equals("jpg")?"image/jpeg":"image/"+ext;
                    }else if(kind==DOC){
                        String mode=r.getString("mode");boolean pdf=mode.equals("pdf");
                        String label=pdf?"证明材料":mode.equals("table")?"证书汇总":mode.equals("proof")?"档案详情":"获奖与获证经历";
                        if(r.optBoolean("privateCopy"))label="证件副本";
                        name=label+"-"+LocalDate.now()+(pdf?".pdf":".docx");
                        mime=pdf?"application/pdf":"application/vnd.openxmlformats-officedocument.wordprocessingml.document";
                        if(mode.equals("xlsx")){name="荣誉与证书台账-"+LocalDate.now()+".xlsx";mime="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";}
                        if(mode.equals("zip")){name="证明材料-"+LocalDate.now()+".zip";mime="application/zip";}
                    }
                    i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime).putExtra(Intent.EXTRA_TITLE,name);
                }
                startActivityForResult(i,kind);
            }catch(Exception e){
                if(kind==PHOTO)clearCamera();
                if(kind==BACKUP)clearBackup();
                failure(kind==PHOTO?"相机不可用，请先拍照再导入":"系统文件选择器不可用");
            }
        });
    }
    private void clearCamera() {
        if (camera==null) return;
        revokeUriPermission(PhotoProvider.uri(camera),GRANT);
        PhotoProvider.shot(this,camera).delete();
        camera=null;
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        state.putString("camera",camera);
        state.putString("extraId",extraId);state.putString("attachLabel",attachLabel);state.putBoolean("revision",attachRevision);
        state.putString("export",exportId);
        state.putString("back",backId);state.putString("opts",exportOpts);state.putBoolean("exportBack",exportingBack);
        state.putBoolean("privateImport",privateImport);
        super.onSaveInstanceState(state);
    }
    private String suggest(Uri uri) {
        try (Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) {
            if(c!=null && c.moveToFirst()) {
                String s=c.getString(0).replaceFirst("[.][^.]+$","").trim();
                if (s.length()<=100 && !s.matches("(?i)(IMG|PXL|PHOTO|Screenshot|DSC|WX|mmexport|[0-9]).*")) return s;
            }
        } catch(Exception ignored){}
        return "";
    }

    private InputStream read(Uri uri)throws Exception{
        if(!"content".equals(uri.getScheme())||"cn.local.medalbook.shot".equals(uri.getAuthority()))throw new IOException();
        InputStream in=getContentResolver().openInputStream(uri);if(in==null)throw new IOException("文件无法读取");return in;
    }
    private void reviewPdfs(List<Uri> sources){
        final String append=appendPdf;appendPdf="";
        final boolean single=privateImport||!backId.isEmpty();
        send("busy",JSONObject.quote("正在读取 PDF 信息…"));
        jobs.execute(()->{
            if(closed)return;
            try{send("pdfReview",pdfReview.review(sources,single,append));}
            catch(Exception|OutOfMemoryError e){problem(e,"无法读取所选 PDF，请重新选择");}
        });
    }
    private void importFiles(List<Uri> sources,String shot,String back)throws Exception{
        importFiles(sources,shot,back,false);
    }
    private void importFiles(List<Uri> sources,String shot,String back,boolean pdfOnly)throws Exception{
        boolean batch=sources.size()>1;
        int added=0,duplicates=0,errors=0;
        JSONArray ids=new JSONArray();
        for(int i=0;i<sources.size();i++){
            Uri uri=sources.get(i);
            if(batch)send("busy",JSONObject.quote("正在收录 "+(i+1)+" / "+sources.size()));
            try(InputStream original=shot==null?read(uri):new FileInputStream(PhotoProvider.shot(this,shot))){
                InputStream in=pdfOnly?PdfSelection.checked(original):original;
                if(!back.isEmpty()&&!attachLabel.isEmpty()){book.addFile(back,in,attachLabel,attachRevision);changed("side",attachRevision?"已保留新版本":"附件已保存");return;}
                if(!back.isEmpty()){book.attach(back,in);changed("side","背面已保存");return;}
                JSONObject x=book.stage(in);
                String dup=book.duplicate(x),id=x.getString("id");
                String hint=shot==null&&!privateImport?suggest(uri):"";
                if(batch&&!dup.isEmpty()){book.discard();duplicates++;continue;}
                String k=privateImport?"id":Suggest.kind(hint);
                x.put("kind",k.isEmpty()?(batch?"other":"award"):k);
                if(privateImport)x.put("privateImport",true);
                x.put("name",hint).put("duplicate",dup).put("similar",dup.isEmpty()&&book.similar(x));
                if(batch){
                    x.put("review",true);
                    if(hint.isEmpty())x.put("name","待整理 "+LocalDate.now()+" ("+(i+1)+")");
                    book.save(x);added++;ids.put(id);
                }else{
                    book.pin(x);
                    // Only the live editor needs to know that the camera may not keep another copy.
                    if(shot!=null)x.put("fromCamera",true);
                    send("draft",x);refreshBackupReminder();
                }
                scan(id,0,0,hint,batch,"");
            }catch(Exception e){if(!batch)throw e;book.discard();errors++;}
        }
        if(batch&&added>0)try{
            book.reviewPosition(new JSONObject().put("ids",ids).put("at",ids.getString(0)));
        }catch(Exception ignored){send("reviewPositionError","{}");}
        if(batch){JSONObject h=book.health().put("interval",ExpiryJob.prefs(this).getInt("backupInterval",0));ExpiryJob.backupStatus(this,h);ExpiryJob.update(this,book.list());send("batch",new JSONObject().put("items",book.light()).put("health",h).put("ids",ids)
            .put("message","已收录 "+added+" 份，跳过重复 "+duplicates+" 份，失败 "+errors+" 份"));}
    }
    private EditText password(String hint){
        EditText box=new EditText(this);box.setHint(hint);box.setSingleLine(true);
        box.setSaveEnabled(false);
        box.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        box.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        box.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        return box;
    }
    private void askPassword(Uri uri,int kind){
        if(closed)return;
        backupUri=uri;backupKind=kind;
        if(locked)return;
        backupUri=null;
        boolean saving=kind==BACKUP;
        LinearLayout group=new LinearLayout(this);group.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(24*getResources().getDisplayMetrics().density);group.setPadding(pad,0,pad,0);
        EditText first=password(saving?"至少 8 位":"备份密码"),confirm=password("再输入一次");
        group.addView(first);if(saving)group.addView(confirm);
        AlertDialog dlg=new AlertDialog.Builder(this).setTitle(saving?"设置备份密码":"输入备份密码")
            .setMessage(saving?"请单独保管密码，遗忘将无法恢复。应用先在本机生成加密备份，再选择保存位置并回读校验。请预留一份备份所需的临时空间。":"先检查完整性并对比本机记录。确认恢复后才会修改档案。")
            .setView(group).setNegativeButton("取消",null).setPositiveButton(saving?"加密备份":"校验并预览",null).create();
        passwordDialog=dlg;
        dlg.setOnDismissListener(d->{passwordDialog=null;first.setText("");confirm.setText("");});
        dlg.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dlg.show();
        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(saving&&first.length()<8){first.setError("至少 8 位");return;}
            if(saving&&!android.text.TextUtils.equals(first.getText(),confirm.getText())){confirm.setError("两次输入不一致");return;}
            char[] pass=new char[first.length()];first.getText().getChars(0,pass.length,pass,0);
            dlg.dismiss();doBackup(uri,kind,pass);
        });
    }
    private void doBackup(Uri uri,int kind,char[] pass){
        send("busy",JSONObject.quote(kind==RESTORE?"正在逐份校验备份…":"正在加密备份…"));
        jobs.execute(()->{
            try{
                if(kind==RESTORE){
                    try(InputStream in=read(uri)){send("recovery",book.inspect(in,pass));}
                }else{
                    Book.PreparedBackup ready=book.prepareBackup(pass);
                    runOnUiThread(()->{
                        if(closed){ready.close();return;}
                        clearBackup();pendingBackup=ready;awaitingPicker=true;offerBackup();
                    });
                }
            }catch(Exception|OutOfMemoryError e){problem(e,kind==RESTORE?"恢复失败，请检查密码和备份完整性":"备份未完成，请检查剩余空间");}
            finally{if(pass!=null)Arrays.fill(pass,(char)0);}
        });
    }
    @Override protected void onActivityResult(int kind,int result,Intent data){
        super.onActivityResult(kind,result,data);
        if(closed){
            if(kind==PHOTO)clearCamera();
            if(kind==BACKUP)clearBackup();
            return;
        }
        if(kind==AUTH){access(result==RESULT_OK);return;}
        // A picker can return before credential verification completes. In
        // particular, never write an unencrypted export just because it returned.
        if(locked&&result==RESULT_OK){
            deferredPicker=()->pickerResult(kind,result,data);
            return;
        }
        pickerResult(kind,result,data);
    }
    private void pickerResult(int kind,int result,Intent data){
        if(kind==PDF_TREE){
            String message=result==RESULT_OK&&data!=null?pdfFolders.connect(data.getData()):"";
            send("pdfFolderChange",JSONObject.quote(message));
            return;
        }
        Uri uri=data==null?null:data.getData();
        List<Uri> sources=new ArrayList<>();
        if((kind==PICK||kind==PDF_PICK)&&data!=null&&data.getClipData()!=null&&data.getClipData().getItemCount()>0){
            ClipData clip=data.getClipData();for(int j=0;j<clip.getItemCount();j++)sources.add(clip.getItemAt(j).getUri());
        }else if(uri!=null||kind==PHOTO)sources.add(uri);
        if(result!=RESULT_OK||sources.isEmpty()||(kind==PHOTO&&camera==null)){
            if(kind==POSTER)posterBytes=null;
            if(kind==BACKUP)clearBackup();
            if(kind==PHOTO)clearCamera();send("cancel","null");return;
        }
        if(kind==PDF_PICK){
            reviewPdfs(sources);
            return;
        }
        final String shot=kind==PHOTO?camera:null,original=exportId,back=backId,opts=exportOpts;
        final boolean second=exportingBack;
        final String attached=extraId;
        if(kind==PHOTO){revokeUriPermission(PhotoProvider.uri(shot),GRANT);camera=null;}
        if(kind==BACKUP){
            final Book.PreparedBackup ready=pendingBackup;
            pendingBackup=null;awaitingPicker=false;
            if(ready==null){failure("备份已中断，请重新导出。刚选择的位置可能只有空文件");return;}
            send("busy",JSONObject.quote("正在写入并校验备份…"));
            jobs.execute(()->{
                try{
                    book.saveBackup(ready,new Book.BackupDestination(){
                        public OutputStream write()throws Exception{return getContentResolver().openOutputStream(uri,"wt");}
                        public InputStream read()throws Exception{return MainActivity.this.read(uri);}
                    });
                    JSONObject state=book.health();
                    boolean more=state.optInt("dirty")>0||state.optInt("removed")>0||state.optBoolean("packages")||state.optBoolean("options");
                    changed("health",ready.preferencesSkipped?"档案已备份并校验，个人偏好未能写入备份":more?"备份校验通过，生成后有新改动待备份":"已导出并校验加密备份");
                }catch(Exception|OutOfMemoryError e){problem(e,"备份未完成，请保留旧备份并检查保存位置和空间");}
                finally{ready.close();}
            });
            return;
        }
        send("busy",JSONObject.quote(kind==DOC||kind==EXPORT||kind==POSTER?"正在导出…":"正在读取文件…"));
        jobs.execute(()->{
            try{
                if(book==null)throw new IOException("无法打开本机档案");
                if(kind==PICK||kind==PHOTO)importFiles(sources,shot,back);
                else if(kind==RESTORE){
                    boolean classic;
                    try(InputStream in=read(uri)){classic=in.read()==80&&in.read()==75;}
                    if(classic)doBackup(uri,kind,null);
                    else {send("cancel","null");runOnUiThread(()->askPassword(uri,kind));}
                }else if(kind==POSTER){
                    try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                        if(posterBytes==null||out==null)throw new IOException("请重新生成荣誉墙长图");
                        out.write(posterBytes);
                    }finally{posterBytes=null;}
                    send("done",JSONObject.quote("荣誉墙已保存为 JPG 长图"));
                }else if(kind==DOC||kind==EXPORT){
                    // Resolve before opening the destination in truncate mode.
                    JSONObject settings=kind==DOC?new JSONObject(opts):null;
                    List<JSONObject> items=kind==DOC?Packet.records(book,settings):null;
                    JSONObject source=kind==EXPORT?(attached.isEmpty()?Book.side(book.get(original),second):book.attachment(original,attached)):null;
                    try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                        if(out==null)throw new IOException();
                        if(kind==EXPORT)book.export(source,out);
                        else{
                            synchronized(rendering){
                                if(settings.getString("mode").matches("pdf|zip"))Packet.write(out,items,settings,(x,n,cap)->Media.picture(book,x,n,settings,cap));
                                else if(settings.getString("mode").equals("xlsx"))Ledger.write(out,items,settings);
                                else Word.write(out,items,settings,x->Media.picture(book,x,0,settings,0));
                            }
                        }
                    }
                    previewBytes=null;previewToken="";send("done",JSONObject.quote("已导出文件"));
                }
            }catch(Exception|OutOfMemoryError e){problem(e,kind==DOC||kind==EXPORT||kind==POSTER?"导出失败，请检查空间或减少份数":"无法导入，请检查格式和存储空间");}
            finally{if(shot!=null)PhotoProvider.shot(this,shot).delete();}
        });
    }
    @Override public void onBackPressed() {
        if(locked){moveTaskToBack(true);return;}
        if (!ready || closed) { super.onBackPressed(); return; }
        web.evaluateJavascript("window.goBack ? window.goBack() : false", r->{
            if ("false".equals(r) && !closed) moveTaskToBack(true);
        });
    }
    @Override protected void onDestroy() {
        closed=true;queued.clear();activeScans.clear();clearBackup();gallery.destroy();pdfFolders.destroy();pdfReview.close(null);deferredPicker=null;
        if(passwordDialog!=null)passwordDialog.dismiss();
        if(web!=null){web.removeJavascriptInterface("MedalBook");web.destroy();}
        super.onDestroy();
    }
}
