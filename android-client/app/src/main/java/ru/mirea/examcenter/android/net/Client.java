package ru.mirea.examcenter.android.net;

import com.google.gson.Gson;

import okhttp3.*;

import retrofit2.Call;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

import ru.mirea.examcenter.android.model.ExamDtos.*;
import ru.mirea.examcenter.android.security.TokenStore;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

public final class Client {
    public final ExamCenterApi api;
    private final ExamCenterApi auth;
    private final TokenStore store;
    private volatile String access;
    private volatile User user;
    private volatile long generation;

    public Client(String url, TokenStore store) {
        this.store = store;
        OkHttpClient base =
                new OkHttpClient.Builder()
                        .followRedirects(false)
                        .retryOnConnectionFailure(false)
                        .callTimeout(50, TimeUnit.SECONDS)
                        .readTimeout(35, TimeUnit.SECONDS)
                        .addInterceptor(
                                chain ->
                                        chain.proceed(
                                                chain.request()
                                                        .newBuilder()
                                                        .header(
                                                                "X-Correlation-ID",
                                                                UUID.randomUUID().toString())
                                                        .build()))
                        .build();
        Retrofit.Builder rest =
                new Retrofit.Builder()
                        .baseUrl(url)
                        .addConverterFactory(GsonConverterFactory.create());
        // Login, refresh and logout never invoke the authenticator recursively.
        auth = rest.client(base).build().create(ExamCenterApi.class);
        OkHttpClient protectedClient =
                base.newBuilder()
                        .addInterceptor(
                                chain -> {
                                    long account = generation;
                                    String jwt = access;
                                    if (jwt == null) throw new Problem("Войдите в систему");
                                    return chain.proceed(
                                            chain.request()
                                                    .newBuilder()
                                                    .header("Authorization", "Bearer " + jwt)
                                                    .tag(Long.class, account)
                                                    .build());
                                })
                        .authenticator((route, response) -> retry(response))
                        .build();
        api = rest.client(protectedClient).build().create(ExamCenterApi.class);
    }

    public User user() {
        return user;
    }

    public synchronized void updateProfile(User value) {
        if (user != null && user.id().equals(value.id())) user = value;
    }

    public synchronized User login(String email, String password) throws IOException {
        return install(send(auth.login(new Login(email, password, "NATIVE"))));
    }

    public synchronized User restore() throws IOException {
        if (user != null) return user;
        String token = store.load();
        if (token == null) return null;
        return rotate(token);
    }

    private User install(Session result) throws Problem {
        if (result == null
                || result.user() == null
                || result.accessToken() == null
                || result.refreshToken() == null) {
            clear();
            throw new Problem("Сервер не вернул данные сессии");
        }
        try {
            store.save(result.refreshToken());
        } catch (IllegalStateException ex) {
            clear();
            throw new Problem("Не удалось защитить сессию на устройстве");
        }
        access = result.accessToken();
        user = result.user();
        return user;
    }

    private User rotate(String token) throws IOException {
        try {
            if (token == null) throw new Problem("Сессия истекла");
            return install(send(auth.refresh(new Refresh(token))));
        } catch (IOException | RuntimeException e) {
            clear();
            throw new Problem("Сессия завершена. Войдите снова");
        }
    }

    // Only the first 401 for a given access token rotates the refresh token.
    private synchronized Request retry(Response response) throws IOException {
        Request request = response.request();
        if (access == null || !Long.valueOf(generation).equals(request.tag(Long.class)))
            return null;
        if (response.priorResponse() != null) {
            // A wrong current password is also a 401. Keep the newly rotated session in that case.
            if (!request.url().encodedPath().endsWith("/auth/change-password")
                    && ("Bearer " + access).equals(request.header("Authorization"))) clear();
            return null;
        }
        if (("Bearer " + access).equals(request.header("Authorization"))) rotate(store.load());
        return request.newBuilder().header("Authorization", "Bearer " + access).build();
    }

    public synchronized void clear() {
        generation++;
        access = null;
        user = null;
        store.clear();
    }

    public void logout() {
        String token;
        synchronized (this) {
            token = store.load();
            clear();
        }
        if (token != null) {
            try {
                send(auth.logout(new Refresh(token)));
            } catch (IOException ignored) {
                /* Local credentials have already been removed. */
            }
        }
    }

    public static final class Problem extends IOException {
        public Problem(String text) {
            super(text);
        }
    }

    public static <T> T send(Call<T> call) throws IOException {
        retrofit2.Response<T> result = call.execute();
        if (result.isSuccessful()) return result.body();
        try (ResponseBody raw = result.errorBody()) {
            if (result.code() == 401)
                throw new Problem("Неверная почта или пароль. Проверьте данные для входа");
            if (raw != null) {
                ErrorBody error = new Gson().fromJson(raw.string(), ErrorBody.class);
                if (error != null
                        && error.validationErrors() != null
                        && !error.validationErrors().isEmpty())
                    throw new Problem(String.join("\n", error.validationErrors().values()));
                if (error != null && error.message() != null) throw new Problem(error.message());
            }
        } catch (com.google.gson.JsonParseException ignored) {
        }
        throw new Problem("Сервер вернул ошибку " + result.code());
    }
}
