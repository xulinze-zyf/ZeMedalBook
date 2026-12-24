package android.os;
public class CancellationSignal{ volatile boolean c; public void cancel(){c=true;} public boolean isCanceled(){return c;} }