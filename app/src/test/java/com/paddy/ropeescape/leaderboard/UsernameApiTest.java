package com.paddy.ropeescape.leaderboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.Test;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;

public class UsernameApiTest {
    private static final String DEVICE = "1234abcd";
    private static final String TOKEN = "test-token";
    private static final String URL = "https://script.google.com/macros/s/test/exec";
    private final AtomicReference<JsonObject> sent = new AtomicReference<>();

    @Test
    public void checksAvailabilityWithAllAuthenticatedFields() throws IOException {
        String name = "🚀  Ångström / ? # " + "界".repeat(24);
        assertTrue(service("{\"success\":true,\"available\":true}").checkUsername(DEVICE, name, TOKEN));

        JsonObject body = sent.get();
        assertEquals(5, body.size());
        assertEquals("checkUsername", body.get("action").getAsString());
        assertEquals("rope-escape", body.get("sheetName").getAsString());
        assertEquals(name, body.get("username").getAsString());
        assertEquals(DEVICE, body.get("deviceId").getAsString());
        assertEquals(TOKEN, body.get("playerToken").getAsString());
    }

    @Test
    public void rejectsTakenAndUnconfirmedAvailability() throws IOException {
        assertFalse(service("{\"success\":true,\"available\":false}").checkUsername(DEVICE, "a", TOKEN));
        assertEquals(ApiFailure.Reason.INVALID_RESPONSE, assertThrows(ApiFailure.class,
                () -> service("{\"success\":true}").checkUsername(DEVICE, "a", TOKEN)).reason);
        assertEquals(ApiFailure.Reason.INVALID_RESPONSE, assertThrows(ApiFailure.class,
                () -> service("{\"success\":true,\"available\":\"true\"}").checkUsername(DEVICE, "a", TOKEN)).reason);
    }

    @Test
    public void handlesServerConflictsOnRegistrationAndRename() {
        LeaderboardApiService api = service("{\"success\":false,\"error\":\"USERNAME_TAKEN\"}");
        PlayerProfile candidate = new PlayerProfile(DEVICE, "Taken", 7, false, true, true);
        assertEquals(ApiFailure.Reason.USERNAME_TAKEN, assertThrows(ApiFailure.class,
                () -> api.register(candidate, TOKEN, null)).reason);
        assertEquals("register", sent.get().get("action").getAsString());
        assertEquals(ApiFailure.Reason.USERNAME_TAKEN, assertThrows(ApiFailure.class,
                () -> api.updateName(DEVICE, "TAKEN", TOKEN)).reason);
        assertEquals("updateName", sent.get().get("action").getAsString());
    }

    @Test
    public void registrationAcceptsNamesWithNoLegacyRestrictions() throws IOException {
        String name = "_🎮" + " a".repeat(32);
        LeaderboardApiService api = service("{\"success\":true,\"deviceId\":\"" + DEVICE
                + "\",\"username\":\"" + name + "\",\"levelsCompleted\":7}");
        PlayerProfile candidate = new PlayerProfile(DEVICE, name, 7, false, true, false);
        PlayerProfile registered = api.register(candidate, TOKEN, null);
        assertEquals(name, registered.username);
        assertEquals(DEVICE, registered.deviceId);
        assertEquals(7, registered.levelsCompleted);
        assertFalse(Username.isEmpty("x"));
        assertTrue(Username.isEmpty(" \t "));
    }

    private LeaderboardApiService service(String response) {
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            Buffer body = new Buffer();
            RequestBody requestBody = chain.request().body();
            assertNotNull(requestBody);
            requestBody.writeTo(body);
            sent.set(JsonParser.parseString(body.readUtf8()).getAsJsonObject());
            return new Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(ResponseBody.create(response, MediaType.get("application/json")))
                    .build();
        }).build();
        return new LeaderboardApiService(URL, client);
    }
}
