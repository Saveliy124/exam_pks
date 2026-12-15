package ru.mirea.examcenter.android.ui;

import static ru.mirea.examcenter.android.net.Client.send;

import android.os.Bundle;
import android.widget.*;

import ru.mirea.examcenter.android.R;
import ru.mirea.examcenter.android.model.ExamDtos.*;
import ru.mirea.examcenter.android.util.Labels;

import java.util.*;

public final class DashboardActivity extends Screen {
    @Override
    void build(Bundle state) {
        toolbar.setTitle("Аналитика");
    }

    @Override
    void resumeScreen() {
        request(
                () -> send(api.summary()),
                this::show,
                err -> {
                    content.removeAllViews();
                    detail(content, err);
                    button(content, "Повторить", true, this::resumeScreen);
                });
    }

    private void show(Summary data) {
        content.removeAllViews();
        LinearLayout top = box(content, false);
        panel(top, getColor(R.color.ink));
        text(top, "Всего заявок", 14, android.R.color.white);
        text(top, Long.toString(data.total()), 34, android.R.color.white);
        text(
                top,
                "Активные · " + data.active() + "      Архив · " + data.archived(),
                15,
                android.R.color.white);
        LinearLayout summary = card(content);
        metric(summary, "Документы проверены", Long.toString(data.documentsVerified()));
        metric(
                summary,
                "Средняя готовность",
                data.averagePreparation() == null
                        ? "—"
                        : String.format(
                                Locale.forLanguageTag("ru"), "%.1f %%", data.averagePreparation()));
        counts("По дисциплинам", data.byDiscipline(), data.total(), false);
        counts("По статусам", data.byStatus(), data.total(), true);
        counts("По уровню риска", data.byRisk(), data.total(), true);
        button(content, "Обновить", false, this::resumeScreen);
    }

    private void metric(LinearLayout card, String name, String value) {
        LinearLayout row = box(card, true);
        stretch(text(row, name, 15, R.color.muted));
        text(row, value, 18, R.color.primary);
    }

    private void counts(String title, List<Count> values, long total, boolean translate) {
        LinearLayout group = card(content);
        heading(group, title);
        if (values.isEmpty()) detail(group, "Пока нет заявок");
        for (Count value : values) {
            metric(
                    group,
                    translate ? Labels.label(value.name()) : value.name(),
                    Long.toString(value.count()));
            ProgressBar bar =
                    new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            bar.setProgress((int) Math.round(100.0 * value.count() / Math.max(total, 1)));
            group.addView(bar, -1, dp(10));
        }
    }
}
