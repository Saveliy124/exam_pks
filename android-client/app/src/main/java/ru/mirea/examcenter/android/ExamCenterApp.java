package ru.mirea.examcenter.android;

import android.app.Application;

import ru.mirea.examcenter.android.net.Client;
import ru.mirea.examcenter.android.security.EncryptedTokenStore;

import java.util.concurrent.*;

public final class ExamCenterApp extends Application {
    public Client client;
    public final ExecutorService io = Executors.newFixedThreadPool(4);

    @Override
    public void onCreate() {
        super.onCreate();
        client = new Client(BuildConfig.API_BASE_URL, new EncryptedTokenStore(this));
    }
}
