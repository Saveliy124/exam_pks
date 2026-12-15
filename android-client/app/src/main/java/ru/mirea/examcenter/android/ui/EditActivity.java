package ru.mirea.examcenter.android.ui;

import static ru.mirea.examcenter.android.net.Client.send;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.*;

import androidx.activity.result.*;
import androidx.activity.result.contract.ActivityResultContracts;

import ru.mirea.examcenter.android.model.ExamDtos.*;
import ru.mirea.examcenter.android.util.*;

import java.time.*;
import java.util.*;

public final class EditActivity extends Screen {
    private record FormData(ExamApplication exam, List<Discipline> disciplines) {}

    private String applicantId, applicantName;
    private Button applicant, date;
    private LocalDateTime scheduled;
    private Bundle draft;
    private Runnable saveDraft;

    private final ActivityResultLauncher<Intent> picker =
            registerForActivityResult(
                    new ActivityResultContracts.StartActivityForResult(),
                    result -> {
                        if (result.getResultCode() != RESULT_OK || result.getData() == null) return;
                        applicantId = result.getData().getStringExtra("id");
                        applicantName = result.getData().getStringExtra("name");
                        if (applicant != null) applicant.setText(applicantName);
                    });

    @Override
    void build(Bundle state) {
        toolbar.setTitle(id() == null ? "Новая заявка" : "Изменить заявку");
        if (state != null) {
            draft = state.getBundle("draft");
            applicantId = state.getString("applicant");
            applicantName = state.getString("name");
        }
        load();
    }

    private void load() {
        request(
                () ->
                        new FormData(
                                id() == null ? null : send(api.application(id())),
                                send(api.disciplines())),
                this::render,
                err -> {
                    content.removeAllViews();
                    detail(content, err);
                    button(content, "Повторить", true, this::load);
                });
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("applicant", applicantId);
        state.putString("name", applicantName);
        if (saveDraft != null) saveDraft.run();
        state.putBundle("draft", draft);
    }

    private void render(FormData form) {
        content.removeAllViews();
        ExamApplication e = form.exam();
        if (e != null && (e.archived() || Rules.statuses(e.status()).length == 1)) {
            detail(content, "Эта заявка закрыта для изменения");
            return;
        }
        if (draft != null && e != null && draft.getLong("version") != e.version()) {
            toast("Заявка была изменена. Показаны актуальные данные");
            draft = null;
            applicantId = null;
            applicantName = null;
        }
        LinearLayout f = card(content);
        EditText code = field(f, "Код заявки", e == null ? "" : e.externalId(), TEXT);
        detail(f, "Кандидат");
        if (applicantId == null && e != null) {
            applicantId = e.applicantId();
            applicantName = e.applicantName();
        }
        applicant =
                button(
                        f,
                        applicantName == null ? "Выбрать кандидата" : applicantName,
                        false,
                        () ->
                                picker.launch(
                                        new Intent(this, DirectoryActivity.class)
                                                .putExtra("id", "applicants")
                                                .putExtra("pick", true)));
        List<Discipline> disciplines = new ArrayList<>();
        int current = 0;
        for (Discipline d : form.disciplines()) {
            boolean same = e != null && d.id().equals(e.disciplineId());
            if (same) current = disciplines.size();
            if (same || d.active()) disciplines.add(d);
        }
        if (disciplines.isEmpty()) {
            detail(
                    f,
                    "Нет доступных дисциплин. Попросите администратора включить дисциплину в"
                            + " справочнике.");
            return;
        }
        Spinner discipline = spinner(f, "Дисциплина", disciplines, current);
        scheduled =
                e == null
                        ? LocalDate.now(Labels.MOSCOW).plusDays(1).atTime(10, 0)
                        : LocalDateTime.parse(e.scheduledAt());
        detail(f, "Дата и время экзамена · Москва");
        date = button(f, scheduled.format(Labels.DATE), false, this::chooseDate);
        LinearLayout values = card(content);
        String[] statuses = Rules.statuses(e == null ? null : e.status());
        var status = options(values, "Статус", statuses[0], statuses);
        EditText score = field(values, "Балл за завершённый экзамен", "", NUMBER);
        View scoreBlock = block(score);
        scoreBlock.setVisibility(View.GONE);
        Spinner select = status.view();
        select.setEnabled(statuses.length > 1);
        select.setOnItemSelectedListener(
                new AdapterView.OnItemSelectedListener() {
                    public void onItemSelected(AdapterView<?> v, View view, int index, long id) {
                        scoreBlock.setVisibility(
                                "COMPLETED".equals(statuses[index]) ? View.VISIBLE : View.GONE);
                    }

                    public void onNothingSelected(AdapterView<?> v) {}
                });
        EditText prep =
                field(
                        values,
                        "Готовность, %",
                        e == null ? "0" : Integer.toString(e.preparationPercent()),
                        NUMBER);
        CheckBox docs = check(values, "Документы проверены", e != null && e.documentsVerified());
        EditText tags =
                field(
                        values,
                        "Теги через запятую",
                        e == null ? "" : String.join(", ", e.tags()),
                        TEXT);
        if (draft != null) {
            code.setText(draft.getString("code"));
            scheduled = LocalDateTime.parse(draft.getString("scheduled"));
            date.setText(scheduled.format(Labels.DATE));
            for (int i = 0; i < disciplines.size(); i++) {
                if (disciplines.get(i).id().equals(draft.getString("discipline")))
                    discipline.setSelection(i);
            }
            select.setSelection(
                    Math.max(0, Arrays.asList(statuses).indexOf(draft.getString("status"))));
            score.setText(draft.getString("score"));
            prep.setText(draft.getString("prep"));
            tags.setText(draft.getString("tags"));
            docs.setChecked(draft.getBoolean("docs"));
        }
        saveDraft =
                () -> {
                    draft = new Bundle();
                    if (e != null) draft.putLong("version", e.version());
                    draft.putString("code", raw(code));
                    draft.putString("scheduled", scheduled.toString());
                    draft.putString("discipline", ((Discipline) discipline.getSelectedItem()).id());
                    draft.putString("status", status.get());
                    draft.putString("score", raw(score));
                    draft.putString("prep", raw(prep));
                    draft.putString("tags", raw(tags));
                    draft.putBoolean("docs", docs.isChecked());
                };
        button(
                content,
                "Сохранить заявку",
                true,
                () -> {
                    Rules.require(
                            required(code).matches("[A-Za-zА-Яа-яЁё0-9._/-]{1,100}"),
                            "Проверьте код заявки");
                    Rules.require(applicantId != null, "Выберите кандидата");
                    boolean completed = "COMPLETED".equals(status.get());
                    LocalDateTime now = LocalDateTime.now(Labels.MOSCOW);
                    if (e == null || !scheduled.equals(LocalDateTime.parse(e.scheduledAt())))
                        Rules.require(scheduled.isAfter(now), "Выберите дату в будущем");
                    Rules.require(
                            !completed || !scheduled.isAfter(now), "Экзамен ещё не состоялся");
                    Discipline chosen = (Discipline) discipline.getSelectedItem();
                    ApplicationInput input =
                            new ApplicationInput(
                                    value(code),
                                    applicantId,
                                    chosen.id(),
                                    scheduled.toString(),
                                    status.get(),
                                    completed ? Rules.percent(required(score)) : null,
                                    Rules.percent(required(prep)),
                                    docs.isChecked(),
                                    Rules.tags(value(tags)),
                                    e == null ? null : e.version());
                    request(
                            () -> send(e == null ? api.create(input) : api.update(e.id(), input)),
                            result -> {
                                toast("Заявка сохранена");
                                if (e == null) open(DetailActivity.class, result.id());
                                finish();
                            });
                });
    }

    private void chooseDate() {
        new DatePickerDialog(
                        this,
                        (view, y, m, d) ->
                                new TimePickerDialog(
                                                this,
                                                (v, h, min) -> {
                                                    scheduled =
                                                            LocalDateTime.of(y, m + 1, d, h, min);
                                                    date.setText(scheduled.format(Labels.DATE));
                                                },
                                                scheduled.getHour(),
                                                scheduled.getMinute(),
                                                true)
                                        .show(),
                        scheduled.getYear(),
                        scheduled.getMonthValue() - 1,
                        scheduled.getDayOfMonth())
                .show();
    }
}
