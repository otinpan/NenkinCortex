package com.nenkincortex.sample;

import android.app.Instrumentation;
import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Process;
import com.nenkincortex.protocol.IHubCallback;
import com.nenkincortex.protocol.IHubService;
import org.json.JSONObject;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Debug-only, dependency-free IPC contract runner, executed in each sample's own UID. */
public final class IpcInstrumentation extends Instrumentation {
    private long nextId = 0;
    private int passed = 0;
    private final StringBuilder evidence = new StringBuilder();
    private IHubService hub;
    private final class Reply extends IHubCallback.Stub {
        CountDownLatch latch;
        long expected;
        String code;
        String json;
        synchronized void prepare(long id) { expected = id; latch = new CountDownLatch(1); }
        @Override public synchronized void onResult(long id, String result, String payload) {
            if (id == expected) { code = result; json = payload; latch.countDown(); }
        }
    }
    private void expect(Reply reply, int version, String operation, String expected) throws Exception {
        long id = ++nextId;
        reply.prepare(id);
        hub.request(version, id, operation, reply);
        if (!reply.latch.await(3, TimeUnit.SECONDS)) throw new AssertionError("callback timeout");
        if (!expected.equals(reply.code)) throw new AssertionError(operation + ": " + reply.code);
    }
    private void pass(String name) { passed++; evidence.append("PASS ").append(name).append("\n"); }
    @Override public void onCreate(Bundle arguments) { super.onCreate(arguments); start(); }
    @Override public void onStart() {
        Bundle result = new Bundle();
        CountDownLatch connected = new CountDownLatch(1);
        ServiceConnection connection = new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName name, IBinder binder) {
                hub = IHubService.Stub.asInterface(binder);
                connected.countDown();
            }
            @Override public void onServiceDisconnected(ComponentName name) { }
        };
        Context context = getTargetContext();
        boolean attempted = false;
        try {
            attempted = true;
            if (!context.bindService(new Intent().setComponent(new ComponentName("com.nenkincortex", "com.nenkincortex.ipc.HubService")),
                    connection, Context.BIND_AUTO_CREATE) || !connected.await(3, TimeUnit.SECONDS))
                throw new AssertionError("bind unavailable");
            Reply reply = new Reply();
            expect(reply, 1, "ping", "HUB_UNAVAILABLE");
            pass("ping requires handshake");
            expect(reply, 999, "connect", "VERSION_MISMATCH");
            pass("version mismatch");
            expect(reply, 1, "memory.save", "INVALID_ARGUMENT");
            pass("future operations rejected");
            expect(reply, 1, "connect", "OK");
            JSONObject hello = new JSONObject(reply.json);
            if (hello.getInt("protocolVersion") != 1 || !hello.getJSONArray("capabilities").getString(0).equals("ping"))
                throw new AssertionError("invalid handshake");
            pass("v1 capabilities");
            expect(reply, 1, "ping", "OK");
            JSONObject pong = new JSONObject(reply.json);
            if (!pong.getBoolean("pong") || pong.getInt("callerUid") != Process.myUid())
                throw new AssertionError("caller identity mismatch");
            pass("authenticated caller UID ping");
            hub.disconnect(reply);
            expect(reply, 1, "ping", "HUB_UNAVAILABLE");
            expect(reply, 1, "connect", "OK");
            expect(reply, 1, "ping", "OK");
            pass("disconnect and handshake again");
            Reply[] extra = { new Reply(), new Reply(), new Reply(), new Reply() };
            for (int i = 0; i < 3; i++) expect(extra[i], 1, "connect", "OK");
            expect(extra[3], 1, "connect", "RATE_LIMITED");
            pass("per UID callback limit");
            hub.disconnect(extra[0]);
            expect(extra[3], 1, "connect", "OK");
            for (Reply item : extra) hub.disconnect(item);
            hub.disconnect(reply);
            pass("callback capacity recovered");
            result.putString("stream", "\n" + evidence + "OK (" + passed + " tests)\n");
            result.putInt("testsPassed", passed);
            finish(Activity.RESULT_OK, result);
        } catch (Throwable failure) {
            result.putString("stream", "\n" + evidence + "FAIL " + failure.getClass().getSimpleName() + ": " + failure.getMessage());
            result.putInt("testsPassed", passed);
            finish(Activity.RESULT_CANCELED, result);
        } finally {
            if (attempted) try { context.unbindService(connection); } catch (IllegalArgumentException ignored) { }
        }
    }
}

