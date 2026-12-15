package ru.mirea.examcenter.android.net;

import static org.junit.Assert.*;

import okhttp3.mockwebserver.*;

import org.junit.*;

import ru.mirea.examcenter.android.security.TokenStore;

import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public class ClientTest {
    private final MockWebServer server = new MockWebServer();
    private Client client;

    private static class Memory implements TokenStore {
        String value;

        public void save(String s) {
            value = s;
        }

        public String load() {
            return value;
        }

        public void clear() {
            value = null;
        }
    }

    private final Memory store = new Memory();

    @Before
    public void init() throws Exception {
        server.start();
        client = new Client(server.url("/api/").toString(), store);
    }

    @After
    public void close() throws Exception {
        server.shutdown();
    }

    private MockResponse session(String id) {
        return new MockResponse()
                .setBody(
                        "{\"user\":{\"id\":\"a\",\"roles\":[\"VIEWER\"]},\"accessToken\":\"access"
                                + id
                                + "\",\"refreshToken\":\"refresh"
                                + id
                                + "\"}");
    }

    @Test
    public void nativeLoginRestoreAndLogout() throws Exception {
        server.enqueue(session("1"));
        client.login("u@example.org", "placeholder");
        var request = server.takeRequest();
        assertNull(request.getHeader("Authorization"));
        assertNotNull(request.getHeader("X-Correlation-ID"));
        assertTrue(request.getBody().readUtf8().contains("\"clientType\":\"NATIVE\""));
        assertEquals("refresh1", store.load());
        server.enqueue(session("2"));
        Client restarted = new Client(server.url("/api/").toString(), store);
        restarted.restore();
        assertEquals("/api/auth/refresh", server.takeRequest().getPath());
        assertEquals("refresh2", store.load());
        server.enqueue(new MockResponse().setResponseCode(204));
        restarted.logout();
        assertNull(restarted.user());
        assertNull(store.load());
    }

    @Test
    public void failedRotationClearsSession() throws Exception {
        server.enqueue(session("1"));
        client.login("u@example.org", "placeholder");
        server.enqueue(new MockResponse().setResponseCode(401));
        server.enqueue(new MockResponse().setResponseCode(401));
        assertThrows(Client.Problem.class, () -> Client.send(client.api.summary()));
        assertNull(client.user());
        assertNull(store.load());
        assertEquals(3, server.getRequestCount());
    }

    @Test
    public void neverReplayMoreThanOnce() throws Exception {
        server.enqueue(session("1"));
        client.login("u@example.org", "placeholder");
        server.enqueue(new MockResponse().setResponseCode(401));
        server.enqueue(session("2"));
        server.enqueue(new MockResponse().setResponseCode(401));
        assertThrows(Client.Problem.class, () -> Client.send(client.api.summary()));
        assertEquals(4, server.getRequestCount());
    }

    @Test
    public void parallelUnauthorizedRequestsRotateOnlyOnce() throws Exception {
        AtomicInteger rotations = new AtomicInteger();
        CountDownLatch arrived = new CountDownLatch(2);
        server.setDispatcher(
                new Dispatcher() {
                    @Override
                    public MockResponse dispatch(RecordedRequest request)
                            throws InterruptedException {
                        if (request.getPath().endsWith("/login")) return session("1");
                        if (request.getPath().endsWith("/refresh")) {
                            rotations.incrementAndGet();
                            return session("2");
                        }
                        if ("Bearer access1".equals(request.getHeader("Authorization"))) {
                            arrived.countDown();
                            if (!arrived.await(4, TimeUnit.SECONDS))
                                return new MockResponse().setResponseCode(500);
                            return new MockResponse().setResponseCode(401);
                        }
                        if ("Bearer access2".equals(request.getHeader("Authorization")))
                            return new MockResponse().setBody("{\"total\":7}");
                        return new MockResponse().setResponseCode(403);
                    }
                });
        client.login("u@example.org", "placeholder");
        ExecutorService workers = Executors.newFixedThreadPool(2);
        try {
            Callable<Long> load = () -> Client.send(client.api.summary()).total();
            var a = workers.submit(load);
            var b = workers.submit(load);
            assertEquals(Long.valueOf(7), a.get(10, TimeUnit.SECONDS));
            assertEquals(Long.valueOf(7), b.get(10, TimeUnit.SECONDS));
            assertEquals(1, rotations.get());
        } finally {
            workers.shutdownNow();
        }
    }
}
