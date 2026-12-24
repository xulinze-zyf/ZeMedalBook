package android.database;
import java.util.*;
public class Cursor implements AutoCloseable{
 String[] columns; List<Object[]> rows=new ArrayList<>();int pos=-1;
 public Cursor(String[] columns){this.columns=columns;} public void add(Object...x){rows.add(x);}
 public void close(){} public boolean moveToNext(){return ++pos<rows.size();} public boolean moveToFirst(){pos=-1;return moveToNext();}
 public boolean isNull(int col){return rows.get(pos)[col]==null;} public String getString(int col){return (String)rows.get(pos)[col];}
 public long getLong(int col){return ((Number)rows.get(pos)[col]).longValue();}
 public int getColumnIndex(String field){return Arrays.asList(columns).indexOf(field);}
 public int getColumnIndexOrThrow(String field){int i=getColumnIndex(field);if(i<0)throw new IllegalArgumentException();return i;}
 public android.os.Bundle getExtras(){return new android.os.Bundle();}
}