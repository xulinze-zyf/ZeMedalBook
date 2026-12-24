package cn.local.medalbook;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

public class PhotoProvider extends ContentProvider {
    static Uri uri(String token) {
        return Uri.parse("content://cn.local.medalbook.shot/" + token + ".jpg");
    }
    static File shot(Context c, String token) {
        if (token == null || !token.matches("[a-f0-9]{32}")) throw new IllegalArgumentException();
        return new File(c.getCacheDir(), "camera-" + token + ".jpg");
    }
    private File file(Uri uri) {
        String token = uri.getLastPathSegment().replaceFirst("[.]jpg$", "");
        if (!uri(token).equals(uri)) throw new SecurityException();
        return shot(getContext(), token);
    }
    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) { return "image/jpeg"; }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.parseMode(mode));
    }
    @Override public Cursor query(Uri uri, String[] projection, String where, String[] args, String sort) {
        File f = file(uri);
        String[] names = projection == null ? new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE} : projection;
        MatrixCursor c = new MatrixCursor(names);
        MatrixCursor.RowBuilder row = c.newRow();
        for (String name : names) {
            if (OpenableColumns.DISPLAY_NAME.equals(name)) row.add("photo.jpg");
            else if (OpenableColumns.SIZE.equals(name)) row.add(f.length());
            else row.add(null);
        }
        return c;
    }
    @Override public Uri insert(Uri u, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
