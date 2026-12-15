package ru.mirea.examcenter.android.ui;

import static ru.mirea.examcenter.android.net.Client.send;

import android.os.Bundle;

import ru.mirea.examcenter.android.model.ExamDtos.Page;
import ru.mirea.examcenter.android.ui.adapter.RecordAdapter.Row;
import ru.mirea.examcenter.android.util.Labels;

public final class AuditActivity extends ListScreen {
    @Override
    void configure(Bundle state) {
        toolbar.setTitle("Журнал аудита");
        searchBox("Поиск по событиям");
    }

    @Override
    Page<Row> fetch(int page) throws Exception {
        return rows(
                send(api.audit(query, page)),
                a ->
                        new Row(
                                Labels.when(a.occurredAt()) + " · " + a.eventType(),
                                a.summary(),
                                a.actorEmail() == null ? "Система" : a.actorEmail(),
                                () ->
                                        message(
                                                a.eventType(),
                                                a.summary()
                                                        + "\n\n"
                                                        + a.entityType()
                                                        + "\n"
                                                        + (a.entityId() == null ? "" : a.entityId())
                                                        + "\n\nID запроса\n"
                                                        + a.correlationId())));
    }
}
