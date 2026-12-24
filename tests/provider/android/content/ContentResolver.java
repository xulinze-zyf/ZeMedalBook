package android.content;
import java.util.*; import android.net.Uri;import android.database.Cursor;import android.os.CancellationSignal;
public class ContentResolver {
 public boolean allow=true,fail=false;
 public final Set<Uri> saved=new HashSet<>(); public int reads=0;
 public List<UriPermission> getPersistedUriPermissions(){List<UriPermission> out=new ArrayList<>();for(Uri u:saved)out.add(new UriPermission(u));return out;}
 public void takePersistableUriPermission(Uri u,int flags){if(flags!=1||!allow)throw new SecurityException();saved.add(u);}
 public void releasePersistableUriPermission(Uri u,int flags){if(flags!=1)throw new SecurityException(); saved.remove(u);}
 public Cursor query(Uri u,String[] cols,String a,String[] b,String c,CancellationSignal signal){
   if(!saved.contains(new Uri(u.root,u.root,false))||fail)throw new SecurityException();reads++;
   Cursor out=new Cursor(cols);
   if(!u.children)out.add("学校");
   else if(u.id.equals("school")){out.add("f","邀请函.jpg","image/jpeg",143,1);out.add("sub","证件","dir",0,2);out.add("x","获奖证明.pdf","application/pdf",432,3);}
   else if(u.id.equals("sub"))for(int i=0;i<136;i++)out.add("doc"+i,"培训"+i+".pdf","application/pdf",60+i,4+i);
   return out;
 }
}