package ru.mirea.examcenter.android.ui;

import static ru.mirea.examcenter.android.net.Client.send;

import android.os.Bundle;
import android.widget.*;

import ru.mirea.examcenter.android.R;
import ru.mirea.examcenter.android.model.ExamDtos.*;
import ru.mirea.examcenter.android.util.*;

import java.util.*;

public final class DetailActivity extends Screen {
    private record Detail(ExamApplication exam, List<Note> notes) {}

    @Override
    void build(Bundle state) {
        toolbar.setTitle("Карточка заявки");
    }

    @Override
    void resumeScreen() {
        request(
                () -> new Detail(send(api.application(id())), send(api.notes(id()))),
                this::render,
                err -> {
                    content.removeAllViews();
                    detail(content, err);
                    button(content, "Обновить", true, this::resumeScreen);
                });
    }

    private void render(Detail data) {
        content.removeAllViews();
        ExamApplication e = data.exam();
        toolbar.setTitle("Заявка " + e.externalId());
        LinearLayout info = card(content);
        text(
                info,
                (e.archived() ? "Архив · " : "") + Labels.label(e.status()),
                15,
                R.color.primary);
        heading(info, e.applicantName());
        text(info, e.disciplineCode() + " · " + e.disciplineName(), 16, R.color.ink);
        detail(info, Labels.when(e.scheduledAt()) + " МСК");
        LinearLayout results = card(content);
        text(results, "Готовность " + e.preparationPercent() + " %", 18, R.color.teal);
        detail(results, "Риск · " + Labels.label(e.riskLevel()));
        if (e.score() != null) detail(results, "Балл · " + e.score());
        detail(results, e.documentsVerified() ? "Документы проверены" : "Документы не проверены");
        detail(results, e.tags().isEmpty() ? "Без тегов" : "Теги · " + String.join(", ", e.tags()));
        if (me.editor()) {
            LinearLayout actions = box(content, true);
            if (!e.archived() && Rules.statuses(e.status()).length > 1)
                button(actions, "Изменить", true, () -> open(EditActivity.class, id()));
            String action = e.archived() ? "Восстановить" : "В архив";
            button(
                    actions,
                    action,
                    false,
                    () ->
                            confirm(
                                    action,
                                    e.externalId() + " · " + e.applicantName(),
                                    action,
                                    () ->
                                            request(
                                                    () ->
                                                            send(
                                                                    e.archived()
                                                                            ? api.restore(
                                                                                    id(),
                                                                                    e.version())
                                                                            : api.archive(
                                                                                    id(),
                                                                                    e.version())),
                                                    v -> resumeScreen())));
            if (e.archived() && me.admin())
                button(content, "Удалить навсегда", false, () -> remove(e))
                        .setTextColor(getColor(R.color.danger));
        }
        heading(content, "Заметки · " + data.notes().size());
        if (me.editor()) button(content, "Добавить заметку", false, () -> editNote(null));
        for (Note note : data.notes()) {
            LinearLayout card = card(content);
            text(
                    card,
                    (note.pinned() ? "Закреплено · " : "") + note.authorName(),
                    14,
                    R.color.primary);
            text(card, note.body(), 16, R.color.ink);
            detail(card, Labels.when(note.createdAt()) + " МСК");
            if (me.admin() || (me.editor() && me.id().equals(note.authorId()))) {
                LinearLayout row = box(card, true);
                button(row, "Изменить", false, () -> editNote(note));
                button(
                        row,
                        "Удалить",
                        false,
                        () ->
                                confirm(
                                        "Удалить заметку?",
                                        note.body(),
                                        "Удалить",
                                        () ->
                                                request(
                                                        () ->
                                                                send(
                                                                        api.deleteNote(
                                                                                id(),
                                                                                note.id(),
                                                                                note.version())),
                                                        v -> resumeScreen())));
            }
        }
    }

    private void remove(ExamApplication e) {
        LinearLayout f = form();
        detail(f, "Восстановить запись будет невозможно. Введите код " + e.externalId());
        EditText code = field(f, "Код заявки", "", TEXT);
        dialog(
                "Удаление навсегда",
                f,
                "Удалить",
                () -> {
                    Rules.require(e.externalId().equals(required(code)), "Код не совпадает");
                    request(
                            () -> send(api.delete(id(), e.version(), e.externalId())),
                            v -> {
                                toast("Заявка удалена");
                                finish();
                            });
                });
    }

    private void editNote(Note note) {
        LinearLayout f = form();
        EditText body =
                field(
                        f,
                        "Текст заметки",
                        note == null ? "" : note.body(),
                        TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        body.setMinLines(3);
        CheckBox pinned = check(f, "Закрепить", note != null && note.pinned());
        dialog(
                note == null ? "Новая заметка" : "Изменить заметку",
                f,
                "Сохранить",
                () -> {
                    Rules.require(required(body).length() <= 4000, "Не больше 4000 символов");
                    NoteInput input =
                            new NoteInput(
                                    value(body),
                                    pinned.isChecked(),
                                    note == null ? null : note.version());
                    request(
                            () ->
                                    send(
                                            note == null
                                                    ? api.addNote(id(), input)
                                                    : api.editNote(id(), note.id(), input)),
                            v -> resumeScreen());
                });
    }
}
