package de.lazytv.pro.catalog;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public class ProviderPlaybackPolicyTest {
    @Test public void managedDirectDefaultCanRecoverAForbiddenClientButProviderAgentIsPreserved(){
        StreamItem item=new StreamItem("1","Channel","c","","http://fixture.invalid/live.ts","",CatalogType.LIVE);
        ResolvedStream direct=DirectPlaybackRequest.resolve(item,item.streamUrl,"LIVE");
        for(int code:new int[]{403,409}){
            ResolvedStream retry=ProviderPlaybackPolicy.retryHeaders(direct,item,code,1);
            assertEquals("IPTVSmartersPro",retry.headers.get("User-Agent"));assertEquals(direct.url,retry.url);
            assertSame(direct,ProviderPlaybackPolicy.retryHeaders(direct,item,code,2));
        }
        Map<String,String> metadata=new HashMap<>();metadata.put("User-Agent",direct.headers.get("User-Agent"));
        StreamItem explicit=new StreamItem("1","Channel","c","",item.streamUrl,"",CatalogType.LIVE,Collections.emptyList(),metadata);
        ResolvedStream supplied=DirectPlaybackRequest.resolve(explicit,explicit.streamUrl,"LIVE");
        assertSame(supplied,ProviderPlaybackPolicy.retryHeaders(supplied,explicit,403,1));
    }
    @Test public void refusalsAndFreshLinkRecoveryAreBounded(){
        for(int code:new int[]{402,404,405,406,415,451,511})assertFalse(ProviderPlaybackPolicy.shouldRetry(code,0));
        assertTrue(ProviderPlaybackPolicy.shouldRetry(458,0));assertFalse(ProviderPlaybackPolicy.shouldRetry(458,1));
        for(int code:new int[]{401,403,409}){assertTrue(ProviderPlaybackPolicy.shouldRetry(code,0));assertFalse(ProviderPlaybackPolicy.shouldRetry(code,1));}
        assertTrue(ProviderPlaybackPolicy.shouldRetry(429,1));assertFalse(ProviderPlaybackPolicy.shouldRetry(429,2));
        assertTrue(ProviderPlaybackPolicy.shouldRetry(503,2));assertFalse(ProviderPlaybackPolicy.shouldRetry(503,3));
    }

    private ResolvedStream stream(Map<String,String> headers){return new ResolvedStream("http://local/stream","LIVE","Channel","","",headers,Collections.emptyMap());}
    private Map<String,String> defaults(){Map<String,String> h=new LinkedHashMap<>();h.put("User-Agent","Mozilla/5.0 (Linux; Android 10; Android TV) AppleWebKit/537.36 Chrome/120.0 Safari/537.36");h.put("Referer","http://provider/");h.put("Cookie","session=fixture");return h;}
    @Test public void nestedHttpStatusRemainsVisible(){assertEquals(402,ProviderPlaybackPolicy.status(new RuntimeException(new ProviderHttpException(402))));assertTrue(ProviderPlaybackPolicy.message(409).contains("409"));}
    @Test public void paymentDoesNotChangeClientOrStream(){ResolvedStream original=stream(defaults());assertSame(original,ProviderPlaybackPolicy.retryHeaders(original,null,402,1));}
    @Test public void provider458AllowsOnlyFreshResolverRetryAndDoesNotMutateHeaders(){ResolvedStream original=stream(defaults());assertTrue(ProviderPlaybackPolicy.shouldRetry(458,0));assertFalse(ProviderPlaybackPolicy.shouldRetry(458,1));assertSame(original,ProviderPlaybackPolicy.retryHeaders(original,null,458,1));}
    @Test public void alternateDefaultHeadersAreBoundedAndPreserveProviderHeaders(){ResolvedStream original=stream(defaults());ResolvedStream retry=ProviderPlaybackPolicy.retryHeaders(original,null,409,1);assertEquals(original.url,retry.url);assertEquals("IPTVSmartersPro",retry.headers.get("User-Agent"));assertEquals(original.headers.get("Cookie"),retry.headers.get("Cookie"));assertEquals(original.headers.get("Referer"),retry.headers.get("Referer"));assertSame(original,ProviderPlaybackPolicy.retryHeaders(original,null,409,2));}
    @Test public void portalAndExplicitM3uHeadersRemainIntact(){Map<String,String> h=defaults();h.put("X-User-Agent","Model: MAG254; Link: Ethernet");ResolvedStream portal=stream(h);assertSame(portal,ProviderPlaybackPolicy.retryHeaders(portal,null,403,1));Map<String,String> explicit=new HashMap<>();explicit.put("user-agent","Provider agent");M3uStreamItem item=new M3uStreamItem("1","Channel","1","","http://local/stream","",CatalogType.LIVE,explicit);ResolvedStream original=stream(defaults());assertSame(original,ProviderPlaybackPolicy.retryHeaders(original,item,403,1));}
 @org.junit.Test public void refused458CannotReuseMissingOrIdenticalUrl(){
  assertFalse(ProviderPlaybackPolicy.usableRefresh(458,"http://fixture/a?play_token=old",null));
  assertFalse(ProviderPlaybackPolicy.usableRefresh(458,"http://fixture/a?play_token=old","http://fixture/a?play_token=old"));
  assertTrue(ProviderPlaybackPolicy.usableRefresh(458,"http://fixture/a?play_token=old","http://fixture/a?play_token=new"));
  assertFalse(ProviderPlaybackPolicy.usableRefresh(458,"http://fixture/a?play_token=old","http://fixture/a?new_param=1&play_token=old"));
  assertFalse(ProviderPlaybackPolicy.usableRefresh(458,"http://fixture/a?play_token=ol%64","http://fixture/b?play_token=old"));
  assertTrue(ProviderPlaybackPolicy.shouldRetry(458,0));assertFalse(ProviderPlaybackPolicy.shouldRetry(458,1));
 }
}
