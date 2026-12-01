package de.lazytv.pro.catalog;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.Test;
import static org.junit.Assert.*;

public class ManagedRefreshHttpTest {
 private MockResponse channel(String id,String path,String referer){
  return new MockResponse().setBody("{\"ok\":true,\"channels\":[{\"id\":\""+id+"\",\"name\":\"Channel\",\"url\":\"http://fixture.invalid/"+path+"\",\"headers\":{\"Referer\":\"http://fixture.invalid/"+referer+"\"}}]}");
 }
 @Test public void refreshReplacesUnsignedUrlAndHeadersWithoutReusingCachedCatalog()throws Exception {
  MockWebServer server=new MockWebServer();server.enqueue(channel("stable","live/1.ts","session/1"));server.enqueue(channel("stable","live/2.ts","session/2"));server.start();
  try {
   ManagedBackendCatalogSource source=new ManagedBackendCatalogSource(server.url("/catalog").toString());
   StreamItem selected=source.load("fixture-unsigned-refresh",true).items.get(0);
   assertEquals(1,server.getRequestCount());
   assertEquals(selected.streamUrl,source.resolve("fixture-unsigned-refresh",selected,false).url);
   ResolvedStream refreshed=source.resolve("fixture-unsigned-refresh",selected,true);
   assertEquals(2,server.getRequestCount());assertEquals("http://fixture.invalid/live/2.ts",refreshed.url);
   assertEquals("http://fixture.invalid/session/2",refreshed.headers.get("Referer"));
   assertEquals(selected.id,source.load("fixture-unsigned-refresh").items.get(0).id);
   assertEquals(2,server.getRequestCount());
  } finally {server.shutdown();}
 }
 @Test public void missingStableIdNeverSubstitutesAnotherChannelWithSameTitle()throws Exception {
  MockWebServer server=new MockWebServer();server.enqueue(channel("replacement","other.ts",""));server.start();
  try {
   ManagedBackendCatalogSource source=new ManagedBackendCatalogSource(server.url("/catalog").toString());
   StreamItem removed=new StreamItem("removed","Channel","cat","","http://fixture.invalid/old.ts","",CatalogType.LIVE);
   try {source.resolve("fixture-missing-id",removed,true);fail("Stale or unrelated stream returned");}
   catch(CatalogException expected){assertTrue(expected.getMessage().contains("rifreskuar"));}
  } finally {server.shutdown();}
 }
 @Test public void failedRefreshDoesNotReturnRejectedUrl()throws Exception {
  MockWebServer server=new MockWebServer();server.enqueue(new MockResponse().setResponseCode(503));server.start();
  try {
   ManagedBackendCatalogSource source=new ManagedBackendCatalogSource(server.url("/catalog").toString());
   StreamItem old=new StreamItem("stable","Channel","cat","","http://fixture.invalid/old.ts","",CatalogType.LIVE);
   try {source.resolve("fixture-failed-refresh",old,true);fail("Rejected URL returned after refresh failure");}
   catch(CatalogException expected){}
  } finally {server.shutdown();}
 }
}
