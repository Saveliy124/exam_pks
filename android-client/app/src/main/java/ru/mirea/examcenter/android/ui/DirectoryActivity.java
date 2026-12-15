package ru.mirea.examcenter.android.ui;

import static ru.mirea.examcenter.android.net.Client.send;

import android.content.Intent;
import android.os.Bundle;
import android.widget.*;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import ru.mirea.examcenter.android.model.ExamDtos.*;
import ru.mirea.examcenter.android.ui.adapter.RecordAdapter.Row;
import ru.mirea.examcenter.android.util.Rules;

import java.util.*;

public final class DirectoryActivity extends ListScreen {
    private boolean applicants, picker, canEdit;

    @Override
    void configure(Bundle state) {
        applicants = "applicants".equals(id());
        picker = getIntent().getBooleanExtra("pick", false);
        if ("disciplines".equals(id())) {
            toolbar.setTitle("Дисциплины");
            if (me.admin()) button(tools, "Добавить дисциплину", true, () -> discipline(null));
        } else {
            toolbar.setTitle(
                    picker ? "Выберите кандидата" : applicants ? "Кандидаты" : "Экзаменаторы");
            searchBox(applicants ? "ФИО или почта" : "ФИО или предмет");
            canEdit = applicants ? me.editor() : me.admin();
            if (canEdit)
                button(
                        tools,
                        applicants ? "Добавить кандидата" : "Добавить экзаменатора",
                        false,
                        () -> person(null, null));
        }
    }

    @Override
    Page<Row> fetch(int page) throws Exception {
        if ("disciplines".equals(id())) {
            List<Discipline> data = send(api.disciplines());
            List<Row> items = new ArrayList<>();
            for (Discipline d : data)
                items.add(
                        new Row(
                                d.code(),
                                d.name(),
                                d.active() ? "Включена" : "Отключена",
                                me.admin() ? () -> actions(d) : null));
            return new Page<>(items, 0, 1, items.size(), true);
        }
        if (applicants)
            return rows(
                    send(api.applicants(query, page)),
                    a ->
                            new Row(
                                    "ACTIVE".equals(a.status()) ? "Активен" : "Заблокирован",
                                    a.fullName(),
                                    a.email() + "\n" + a.phone(),
                                    picker
                                            ? () -> select(a)
                                            : canEdit ? () -> person(a, null) : null));
        return rows(
                send(api.examiners(query, page)),
                e ->
                        new Row(
                                "ACTIVE".equals(e.status()) ? "Активен" : "Отключён",
                                e.fullName(),
                                e.subject() + "\n" + e.email(),
                                canEdit ? () -> person(null, e) : null));
    }

    private void select(Applicant a) {
        if (!"ACTIVE".equals(a.status())) {
            toast("Кандидат заблокирован");
            return;
        }
        setResult(RESULT_OK, new Intent().putExtra("id", a.id()).putExtra("name", a.fullName()));
        finish();
    }

    private void actions(Discipline d) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(d.name())
                .setItems(
                        new String[] {"Изменить", d.active() ? "Отключить" : "Включить"},
                        (dialog, i) -> {
                            if (i == 0) discipline(d);
                            else
                                request(
                                        () -> send(api.active(d.id(), !d.active(), d.version())),
                                        v -> reload());
                        })
                .show();
    }

    private void discipline(Discipline d) {
        LinearLayout f = form();
        EditText code = field(f, "Код", d == null ? "" : d.code(), TEXT);
        EditText name = field(f, "Название", d == null ? "" : d.name(), TEXT);
        CheckBox active = check(f, "Доступна для новых заявок", d == null || d.active());
        dialog(
                d == null ? "Новая дисциплина" : "Изменить дисциплину",
                f,
                "Сохранить",
                () -> {
                    Rules.require(
                            required(code).matches("[A-Za-zА-Яа-яЁё0-9._-]{1,50}"),
                            "Проверьте код дисциплины");
                    Rules.require(required(name).length() >= 2, "Название слишком короткое");
                    // Null fields are omitted by Gson. The identifier belongs in the URL only.
                    Discipline input =
                            new Discipline(
                                    null,
                                    value(code),
                                    value(name),
                                    active.isChecked(),
                                    d == null ? null : d.version());
                    request(
                            () ->
                                    send(
                                            d == null
                                                    ? api.addDiscipline(input)
                                                    : api.editDiscipline(d.id(), input)),
                            v -> reload());
                });
    }

    private void person(Applicant a, Examiner e) {
        LinearLayout f = form();
        EditText name =
                field(f, "ФИО", a != null ? a.fullName() : e != null ? e.fullName() : "", TEXT);
        EditText mail =
                field(
                        f,
                        "Электронная почта",
                        a != null ? a.email() : e != null ? e.email() : "",
                        EMAIL);
        EditText extra =
                field(
                        f,
                        applicants ? "Телефон" : "Предмет",
                        a != null ? a.phone() : e != null ? e.subject() : "",
                        TEXT);
        CheckBox active =
                check(
                        f,
                        "Активен",
                        "ACTIVE"
                                .equals(
                                        a != null
                                                ? a.status()
                                                : e != null ? e.status() : "ACTIVE"));
        dialog(
                applicants ? "Кандидат" : "Экзаменатор",
                f,
                "Сохранить",
                () -> {
                    Rules.require(required(name).length() >= 2, "Укажите ФИО");
                    if (applicants) {
                        Applicant body =
                                new Applicant(
                                        null,
                                        value(name),
                                        email(mail),
                                        value(extra),
                                        active.isChecked() ? "ACTIVE" : "BLOCKED",
                                        a == null ? null : a.version());
                        request(
                                () ->
                                        send(
                                                a == null
                                                        ? api.addApplicant(body)
                                                        : api.editApplicant(a.id(), body)),
                                saved -> {
                                    if (picker && "ACTIVE".equals(saved.status())) select(saved);
                                    else reload();
                                });
                    } else {
                        Examiner body =
                                new Examiner(
                                        null,
                                        value(name),
                                        email(mail),
                                        required(extra),
                                        active.isChecked() ? "ACTIVE" : "INACTIVE",
                                        e == null ? null : e.version());
                        request(
                                () ->
                                        send(
                                                e == null
                                                        ? api.addExaminer(body)
                                                        : api.editExaminer(e.id(), body)),
                                saved -> reload());
                    }
                });
    }
}
