package de.lazytv.pro.catalog;

import java.net.HttpURLConnection;
import java.util.concurrent.*;

/** Cancels only the stopped screen's sockets; TLS shutdown never runs on the UI thread. */
public final class RequestCancellation {
  private static final ConcurrentHashMap<Thread, HttpURLConnection> active = new ConcurrentHashMap<>();
  private static final ConcurrentHashMap<Thread, okhttp3.Call> calls = new ConcurrentHashMap<>();
  // Android 7's platform HTTPS disconnect performs TLS network I/O. A bounded cleanup
  // pool keeps lifecycle callbacks responsive. At saturation, ordinary request timeouts
  // still close the interrupted request; cleanup must never fall back to the UI caller.
  private static final ThreadPoolExecutor cleanup = new ThreadPoolExecutor(
      2, 2, 30L, TimeUnit.SECONDS, new ArrayBlockingQueue<>(64),
      task -> { Thread t = new Thread(task, "LazyTV-HttpCancel"); t.setDaemon(true); return t; },
      new ThreadPoolExecutor.DiscardPolicy());

  public static void register(okhttp3.Call call) throws java.io.InterruptedIOException {
    if(Thread.currentThread().isInterrupted()){call.cancel();throw new java.io.InterruptedIOException();}
    calls.put(Thread.currentThread(),call);
    if(Thread.currentThread().isInterrupted()){calls.remove(Thread.currentThread(),call);call.cancel();throw new java.io.InterruptedIOException();}
  }
  public static void unregister(okhttp3.Call call){calls.remove(Thread.currentThread(),call);}
  public static void register(HttpURLConnection c) throws java.io.InterruptedIOException {
    if (Thread.currentThread().isInterrupted()) { c.disconnect(); throw new java.io.InterruptedIOException(); }
    active.put(Thread.currentThread(), c);
    if (Thread.currentThread().isInterrupted()) { unregister(c); c.disconnect(); throw new java.io.InterruptedIOException(); }
  }
  public static void unregister(HttpURLConnection c) { active.remove(Thread.currentThread(), c); }
  public static void cancel(Thread thread) {
    okhttp3.Call call = calls.remove(thread);
    HttpURLConnection c = active.remove(thread);
    if (call == null && c == null) return;
    cleanup.execute(() -> {
      try { if (call != null) call.cancel(); } catch (RuntimeException alreadyClosed) {}
      try { if (c != null) c.disconnect(); } catch (RuntimeException alreadyClosed) {}
    });
  }
  private RequestCancellation() {}
}
