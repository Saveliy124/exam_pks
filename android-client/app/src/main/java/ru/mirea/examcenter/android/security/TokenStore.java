package ru.mirea.examcenter.android.security;

public interface TokenStore {
    void save(String value);

    String load();

    void clear();
}
