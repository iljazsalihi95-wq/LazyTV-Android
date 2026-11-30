package de.lazytv.pro.catalog;

import java.net.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import static org.junit.Assert.*;

public class RequestCancellationTest {
  private static final class Connection extends HttpURLConnection {
    final CountDownLatch disconnected = new CountDownLatch(1);
    final AtomicReference<Thread> disconnectThread = new AtomicReference<>();
    Connection() throws Exception { super(new URL("https://fixture.invalid/")); }
    public void connect() {}
    public boolean usingProxy() { return false; }
    public void disconnect() {
      disconnectThread.set(Thread.currentThread());
      disconnected.countDown();
    }
  }

  private Thread register(Connection connection) throws Exception {
    AtomicReference<Throwable> failure = new AtomicReference<>();
    Thread owner = new Thread(() -> {
      try { RequestCancellation.register(connection); }
      catch (Exception error) { failure.set(error); }
    });
    owner.start();
    owner.join(2000);
    assertFalse(owner.isAlive());
    assertNull(failure.get());
    return owner;
  }

  @Test public void lifecycleCancellationClosesOnlyOwnedConnectionOffCallerThread() throws Exception {
    Connection selected = new Connection(), other = new Connection();
    Thread selectedOwner = register(selected), otherOwner = register(other);
    Thread lifecycleCaller = Thread.currentThread();
    try {
      RequestCancellation.cancel(selectedOwner);
      assertTrue(selected.disconnected.await(2, TimeUnit.SECONDS));
      assertNotSame(lifecycleCaller, selected.disconnectThread.get());
      assertEquals(1L, other.disconnected.getCount());
      RequestCancellation.cancel(selectedOwner); // already removed: harmless
    } finally {
      RequestCancellation.cancel(otherOwner);
      assertTrue(other.disconnected.await(2, TimeUnit.SECONDS));
    }
  }
}
