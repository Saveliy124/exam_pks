package ru.mirea.examcenter.android.util;

import android.content.ContentResolver;
import android.net.Uri;

import okhttp3.*;

import ru.mirea.examcenter.android.net.Client.Problem;

import java.io.*;

public final class CsvFiles {
    private CsvFiles() {}

    public static MultipartBody.Part read(ContentResolver files, Uri uri) throws IOException {
        try (InputStream input = files.openInputStream(uri);
                ByteArrayOutputStream data = new ByteArrayOutputStream()) {
            if (input == null) throw new Problem("Не удалось открыть CSV");
            byte[] buf = new byte[8192];
            int n;
            while ((n = input.read(buf)) != -1) {
                if (data.size() + n > 2 * 1024 * 1024) throw new Problem("Размер CSV больше 2 МБ");
                data.write(buf, 0, n);
            }
            if (data.size() == 0) throw new Problem("Файл пуст");
            return MultipartBody.Part.createFormData(
                    "file",
                    "applications.csv",
                    RequestBody.create(data.toByteArray(), MediaType.get("text/csv")));
        } catch (Problem e) {
            throw e;
        } catch (IOException | SecurityException e) {
            throw new Problem("Не удалось прочитать выбранный файл");
        }
    }

    public static void save(ContentResolver files, Uri uri, ResponseBody body) throws IOException {
        try (body;
                InputStream in = body.byteStream();
                OutputStream out = files.openOutputStream(uri, "wt")) {
            if (out == null) throw new IOException();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        } catch (IOException | SecurityException e) {
            throw new Problem("Не удалось сохранить CSV. Проверьте доступ к файлу");
        }
    }
}
