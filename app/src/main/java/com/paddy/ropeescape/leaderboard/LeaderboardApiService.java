package com.paddy.ropeescape.leaderboard;

import com.paddy.ropeescape.game.LevelManager;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.Strictness;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.RequestBody;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.Streaming;
import retrofit2.http.Url;

final class LeaderboardApiService {
    private static final MediaType JSON = MediaType.get("application/json");
    private static final Gson GSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();
    private static final long MAX_RESPONSE_BYTES = 128 * 1024;

    interface WebApp {
        @Streaming @POST Call<ResponseBody> post(@Url String endpoint, @Body RequestBody body);
        @Streaming @GET Call<ResponseBody> content(@Url HttpUrl location);
    }

    private final WebApp webApp;
    private final String endpoint;

    LeaderboardApiService(String endpoint, OkHttpClient client) {
        if (!endpoint.matches("https://script\\.google\\.com/macros/s/[A-Za-z0-9_-]+/exec")) {
            throw new IllegalArgumentException("Invalid Apps Script deployment");
        }
        this.endpoint = endpoint;
        OkHttpClient transport = client.newBuilder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(10, TimeUnit.SECONDS)
                .callTimeout(30, TimeUnit.SECONDS)
                .retryOnConnectionFailure(false)
                .followRedirects(false)
                .followSslRedirects(false)
                .build();
        webApp = new Retrofit.Builder().baseUrl("https://script.google.com/")
                .client(transport).build().create(WebApp.class);
    }

    PlayerProfile register(PlayerProfile player, String token, String legacyId) throws IOException {
        JsonObject body = request("register", player.deviceId, token);
        body.addProperty("username", player.username);
        if (legacyId != null) body.addProperty("playerId", legacyId);
        JsonObject response = send(body);
        String id = LeaderboardResponse.string(response.get("deviceId"));
        String name = LeaderboardResponse.string(response.get("username"));
        if (!player.deviceId.equals(id) || Username.isEmpty(name)) throw ApiFailure.invalid();
        JsonElement count = response.get("levelsCompleted");
        if (count == null || !count.isJsonPrimitive() || !count.getAsJsonPrimitive().isNumber()) {
            throw ApiFailure.invalid();
        }
        int levels;
        try {
            levels = count.getAsBigDecimal().intValueExact();
        } catch (ArithmeticException | NumberFormatException invalid) {
            throw ApiFailure.invalid();
        }
        if (levels < 0 || levels > LevelManager.FINAL_LEVEL) throw ApiFailure.invalid();
        return new PlayerProfile(id, name, levels, true, false, false);
    }

    boolean checkUsername(String deviceId, String username, String token) throws IOException {
        JsonObject body = request("checkUsername", deviceId, token);
        body.addProperty("username", username);
        JsonElement available = send(body).get("available");
        if (available == null || !available.isJsonPrimitive()
                || !available.getAsJsonPrimitive().isBoolean()) throw ApiFailure.invalid();
        return available.getAsBoolean();
    }

    void updateName(String deviceId, String username, String token) throws IOException {
        JsonObject body = request("updateName", deviceId, token);
        body.addProperty("username", username);
        send(body);
    }

    boolean updateProgress(PlayerProfile player, String token) throws IOException {
        JsonObject body = request("updateProgress", player.deviceId, token);
        body.addProperty("levelsCompleted", player.levelsCompleted);
        body.addProperty("bestLevel", player.ranking.bestLevel);
        body.addProperty("bestTimeMs", player.ranking.bestTimeMs);
        body.addProperty("weekStart", player.ranking.week);
        body.addProperty("weeklyLevel", player.ranking.weeklyLevel);
        body.addProperty("weeklyTimeMs", player.ranking.weeklyTimeMs);
        JsonElement accepted = send(body).get("scoreAccepted");
        return accepted != null && accepted.isJsonPrimitive() && accepted.getAsJsonPrimitive().isBoolean()
                && accepted.getAsBoolean();
    }

    LeaderboardResponse leaderboard(String id, Set<String> friends) throws IOException {
        JsonObject body = request("leaderboard", id, null);
        JsonArray ids = new JsonArray();
        for (String friend : friends) ids.add(friend);
        body.add("friendIds", ids);
        JsonObject json = send(body);
        json.addProperty("friendsKey", android.text.TextUtils.join(",", friends));
        return LeaderboardResponse.parse(json);
    }

    private static JsonObject request(String action, String id, String token) {
        JsonObject json = new JsonObject();
        json.addProperty("action", action);
        json.addProperty("sheetName", "rope-escape");
        json.addProperty("deviceId", id);
        if (token != null) json.addProperty("playerToken", token);
        return json;
    }

    private JsonObject send(JsonObject json) throws IOException {
        RequestBody body = RequestBody.create(json.toString().getBytes(StandardCharsets.UTF_8), JSON);
        Response<ResponseBody> response = webApp.post(endpoint, body).execute();
        int code = response.code();
        if (code >= 300 && code < 400) {
            closeError(response);
            // ContentService replies with a one-time URL. Use a fresh, bodyless GET.
            String location = response.headers().get("Location");
            HttpUrl url = location == null ? null : HttpUrl.parse(location);
            if ((code != 301 && code != 302 && code != 303) || url == null || !url.isHttps()
                    || !url.host().equals("script.googleusercontent.com") || url.port() != 443
                    || !url.username().isEmpty() || !url.password().isEmpty()) {
                throw new ApiFailure(ApiFailure.Reason.REDIRECT);
            }
            response = webApp.content(url).execute();
        }
        if (!response.isSuccessful()) {
            closeError(response);
            int status = response.code();
            boolean temporary = status == 408 || status == 425 || status == 429 || status >= 500;
            throw new ApiFailure(temporary ? ApiFailure.Reason.TEMPORARY : ApiFailure.Reason.REJECTED);
        }
        try (ResponseBody result = response.body()) {
            if (result == null || result.source().request(MAX_RESPONSE_BYTES + 1)) throw ApiFailure.invalid();
            return decode(result.string());
        }
    }

    private static void closeError(Response<ResponseBody> response) {
        if (response.errorBody() != null) response.errorBody().close();
    }

    static JsonObject decode(String text) throws ApiFailure {
        JsonObject result;
        try {
            result = GSON.fromJson(text, JsonObject.class);
        } catch (JsonParseException | IllegalStateException badJson) {
            throw ApiFailure.invalid();
        }
        JsonElement success = result == null ? null : result.get("success");
        if (success == null || !success.isJsonPrimitive() || !success.getAsJsonPrimitive().isBoolean()) {
            throw ApiFailure.invalid();
        }
        if (!success.getAsBoolean()) {
            JsonElement error = result.get("error");
            String type = error != null && error.isJsonPrimitive() ? error.getAsString() : "";
            switch (type) {
                case "RECOVERY_REQUIRED":
                    throw new ApiFailure(ApiFailure.Reason.RECOVERY_REQUIRED);
                case "UNKNOWN_PLAYER":
                    throw new ApiFailure(ApiFailure.Reason.UNKNOWN_PLAYER);
                case "USERNAME_TAKEN":
                    throw new ApiFailure(ApiFailure.Reason.USERNAME_TAKEN);
                case "UNAUTHORIZED":
                case "INVALID_NAME":
                case "INVALID_REQUEST":
                case "INVALID_PROGRESS":
                case "INVALID_TOKEN":
                case "NOT_CONFIGURED":
                    throw new ApiFailure(ApiFailure.Reason.REJECTED);
                default:
                    throw new ApiFailure(ApiFailure.Reason.TEMPORARY);
            }
        }
        return result;
    }
}
