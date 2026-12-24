package android.net;
public class Uri{
 public String root,id;public boolean children;
 public Uri(String r,String i,boolean c){root=r;id=i;children=c;}
 public String getScheme(){return "content";} public String getAuthority(){return "example.test";}
 public String toString(){return "content://example.test/tree/"+root+"/document/"+id;}
 public boolean equals(Object o){return o instanceof Uri&&toString().equals(o.toString());}
 public int hashCode(){return toString().hashCode();}
}