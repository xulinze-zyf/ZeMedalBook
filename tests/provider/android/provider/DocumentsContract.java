package android.provider;
import android.net.Uri;
 public class DocumentsContract{
 public static class Document{
  public static final String COLUMN_DOCUMENT_ID="id",COLUMN_DISPLAY_NAME="name",COLUMN_MIME_TYPE="mime",COLUMN_SIZE="size",COLUMN_LAST_MODIFIED="last",MIME_TYPE_DIR="dir";
 }
 public static final String EXTRA_LOADING="loading";
 public static boolean isTreeUri(Uri u){return u.root!=null;}
 public static String getTreeDocumentId(Uri u){return u.root;}
 public static String getDocumentId(Uri u){return u.id;}
 public static Uri buildDocumentUriUsingTree(Uri root,String id){return new Uri(root.root,id,false);}
 public static Uri buildChildDocumentsUriUsingTree(Uri root,String id){return new Uri(root.root,id,true);}
}