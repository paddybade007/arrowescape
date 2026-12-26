package com.paddy.arrowescape;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.util.Log;
import java.io.IOException;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.ResponseBody;
import org.json.JSONException;
import org.json.JSONObject;
import retrofit2.Call;
import retrofit2.Retrofit;
import retrofit2.http.Body;
import retrofit2.http.POST;
import retrofit2.http.Streaming;
import retrofit2.http.Url;

final class LeaderboardApiService {
    private static final String TAG = "ROPE_LEADERBOARD";
    private static final Set<String> SAFE_ERRORS = new java.util.HashSet<>(java.util.Arrays.asList("RECOVERY_REQUIRED", "invalidRequest",
            "invalidPlayer", "invalidCredentials", "invalidAction", "invalidUsername",
            "usernameTaken", "invalidProgress", "unknownPlayer", "unavailable", "sheetUnavailable"));
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static final int MAX_BODY_BYTES = 512 * 1024;

    interface Endpoint {
        @Streaming @POST Call<ResponseBody> post(@Url String url, @Body RequestBody request);
    }

    private final OkHttpClient client;
    private final Endpoint endpoint;

    private final boolean debug;

    LeaderboardApiService(Context context) {
        debug = (context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        OkHttpClient.Builder transport = new OkHttpClient.Builder();
        client = transport.followRedirects(false)
                .followSslRedirects(false)
                .retryOnConnectionFailure(false)
                .callTimeout(20, TimeUnit.SECONDS)
                .build();
        endpoint = new Retrofit.Builder().baseUrl("https://script.google.com/")
                .client(client).build().create(Endpoint.class);
    }

    JSONObject send(JSONObject request) throws IOException {
        debug("action=" + request.optString("action") + " sheetName=" + LeaderboardConfig.SHEET_NAME);
        try {
            return exchange(request);
        } catch (IOException failure) {
            debug("requestFailure=" + failure.getClass().getSimpleName());
            throw failure;
        }
    }

    private JSONObject exchange(JSONObject request) throws IOException {
        retrofit2.Response<ResponseBody> response = endpoint.post(LeaderboardConfig.ENDPOINT,
                RequestBody.create(request.toString(), JSON)).execute();
        logResponse(response.code(), response.headers().get("Content-Type"));
        if (response.isSuccessful()) return parse(response.body());
        ResponseBody error = response.errorBody();
        if (error != null) error.close();
        if (response.code() != 302 && response.code() != 303) throw new IOException("Leaderboard HTTP error");

        // Apps Script serves the POST result at a one-time URL. Only a fresh GET may follow it.
        String location = response.headers().get("Location");
        HttpUrl url = location == null ? null : HttpUrl.parse(location);
        if (url == null || !url.isHttps() || !url.host().equals("script.googleusercontent.com")
                || url.port() != 443 || !url.username().isEmpty() || !url.password().isEmpty()) {
            throw new IOException("Unexpected leaderboard redirect");
        }
        try (okhttp3.Response redirected = client.newCall(new Request.Builder().url(url).get().build()).execute()) {
            logResponse(redirected.code(), redirected.header("Content-Type"));
            if (!redirected.isSuccessful()) throw new IOException("Leaderboard response unavailable");
            return parse(redirected.body());
        }
    }

    static final class Rejected extends IOException {
        Rejected(String code) { super(code); }
        String code() { return getMessage(); }
    }

    void logRankings(LeaderboardResponse result) {
        debug("totalPlayers=" + result.totalPlayers() + " listSize=" + result.remaining().size()
                + " currentRank=" + (result.myRank() == null ? "none" : result.myRank().rank()));
    }

    void logJsonError(JSONException invalid) {
        // Parser messages can contain body excerpts, including credentials or identifiers.
        debug("jsonError=" + invalid.getClass().getSimpleName());
    }

    private void logResponse(int status, String contentType) {
        MediaType type = contentType == null ? null : MediaType.parse(contentType);
        debug("httpStatus=" + status + " contentType="
                + (type == null ? "unknown" : type.type() + "/" + type.subtype()));
    }

    private void debug(String message) {
        if (debug) Log.d(TAG, message);
    }

    private JSONObject parse(ResponseBody body) throws IOException {
        if (body == null) throw new IOException("Missing response");
        try (ResponseBody payload = body) {
            MediaType type = payload.contentType();
            if (type != null && type.type().equals("text") && type.subtype().equals("html")) {
                throw new IOException("Unexpected HTML leaderboard response");
            }
            if (payload.source().request(MAX_BODY_BYTES + 1L)) throw new IOException("Response too large");
            JSONObject result = new JSONObject(payload.string());
            boolean success = result.getBoolean("success");
            debug("success=" + success);
            if (!success) {
                String code = result.optString("code");
                if (!SAFE_ERRORS.contains(code)) code = result.optString("error");
                if (!SAFE_ERRORS.contains(code)) code = "requestRejected";
                debug("backendError=" + code);
                throw new Rejected(code);
            }
            return result;
        } catch (JSONException invalid) {
            logJsonError(invalid);
            throw new IOException("Invalid leaderboard response", invalid);
        }
    }
}
