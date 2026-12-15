package ru.mirea.examcenter.android.ui;

import static ru.mirea.examcenter.android.net.Client.send;

import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.*;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import ru.mirea.examcenter.android.R;
import ru.mirea.examcenter.android.model.ExamDtos.*;
import ru.mirea.examcenter.android.ui.adapter.RecordAdapter.Row;
import ru.mirea.examcenter.android.util.*;

import java.util.*;

public final class ApplicationsActivity extends ListScreen {
    private final Map<String, String> filters = new HashMap<>();
    private final Map<String, ExamApplication> selection = new LinkedHashMap<>();
    private Button filtersButton, bulkButton;
    private LinearLayout selectedBar;
    private String mode = "CREATE_ONLY";
    private final ActivityResultLauncher<String[]> input =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::preview);
    private final ActivityResultLauncher<String> output =
            registerForActivityResult(
                    new ActivityResultContracts.CreateDocument("text/csv"), this::export);

    @Override
    void configure(Bundle state) {
        toolbar.setTitle("Заявки");
        toolbar.inflateMenu(R.menu.applications);
        toolbar.getMenu().findItem(R.id.add).setVisible(me.editor());
        toolbar.getMenu().findItem(R.id.importCsv).setVisible(me.editor());
        toolbar.setOnMenuItemClickListener(
                item -> {
                    if (busy) return true;
                    if (item.getItemId() == R.id.add) open(EditActivity.class);
                    if (item.getItemId() == R.id.importCsv) chooseMode();
                    if (item.getItemId() == R.id.exportCsv) output.launch("exam-applications.csv");
                    return true;
                });
        if (state != null) {
            mode = state.getString("mode", "CREATE_ONLY");
            Bundle saved = state.getBundle("filters");
            if (saved != null)
                for (String key : saved.keySet()) filters.put(key, saved.getString(key));
        }
        searchBox("Код, ФИО, дисциплина");
        LinearLayout row = box(tools, true);
        filtersButton =
                button(
                        row,
                        getString(R.string.filters),
                        false,
                        () -> request(() -> send(api.disciplines()), this::filterDialog));
        filterLabel();
        if (me.editor()) button(row, "＋ Заявка", false, () -> open(EditActivity.class));
        selectedBar = box(tools, true);
        bulkButton = button(selectedBar, "Действия", true, this::chooseBulk);
        button(selectedBar, "Снять выбор", false, this::clearSelection);
        selectedBar.setVisibility(View.GONE);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        Bundle data = new Bundle();
        filters.forEach(data::putString);
        state.putBundle("filters", data);
        state.putString("mode", mode);
    }

    private Map<String, String> parameters() {
        Map<String, String> params = new HashMap<>(filters);
        if (!query.isEmpty()) params.put("q", query);
        return params;
    }

    @Override
    Page<Row> fetch(int page) throws Exception {
        return rows(
                send(api.applications(parameters(), page, 12)),
                e ->
                        new Row(
                                e.externalId()
                                        + " · "
                                        + Labels.label(e.status())
                                        + (e.archived() ? " · Архив" : ""),
                                e.applicantName(),
                                e.disciplineName()
                                        + "\n"
                                        + Labels.when(e.scheduledAt())
                                        + " МСК\nГотовность "
                                        + e.preparationPercent()
                                        + " % · Риск "
                                        + Labels.label(e.riskLevel()).toLowerCase(Locale.ROOT),
                                () -> {
                                    if (!busy) open(DetailActivity.class, e.id());
                                },
                                () -> selection.containsKey(e.id()),
                                me.editor() ? checked -> select(e, checked) : null));
    }

    private void select(ExamApplication exam, boolean checked) {
        if (busy) return;
        if (!checked) selection.remove(exam.id());
        else if (selection.size() >= 100) toast("Можно выбрать до 100 заявок");
        else selection.put(exam.id(), exam);
        selectedBar.setVisibility(selection.isEmpty() ? View.GONE : View.VISIBLE);
        bulkButton.setText(getString(R.string.selected_count, selection.size()));
    }

    private void clearSelection() {
        selection.clear();
        selectedBar.setVisibility(View.GONE);
        adapter.notifyItemRangeChanged(0, adapter.getItemCount());
    }

    @Override
    void first() {
        clearSelection();
        super.first();
    }

    @Override
    void resumeScreen() {
        clearSelection();
        super.resumeScreen();
    }

    private void filterLabel() {
        filtersButton.setText(filters.isEmpty() ? "Фильтры" : "Фильтры · " + filters.size());
    }

    private void filterDialog(List<Discipline> disciplines) {
        LinearLayout f = form();
        var archive = options(f, "Раздел", filters.get("archive"), "ACTIVE", "ARCHIVED", "ALL");
        var status =
                options(
                        f,
                        "Статус",
                        filters.get("status"),
                        "",
                        "NEW",
                        "APPROVED",
                        "COMPLETED",
                        "CANCELLED");
        var docs = options(f, "Документы", filters.get("documentsVerified"), "", "true", "false");
        var risk =
                options(
                        f,
                        "Риск",
                        filters.get("risk"),
                        "",
                        "LOW",
                        "MEDIUM",
                        "HIGH",
                        "CRITICAL",
                        "NOT_APPLICABLE");
        List<String> names = new ArrayList<>();
        names.add("Все дисциплины");
        int selected = 0;
        for (Discipline d : disciplines) {
            if (d.id().equals(filters.get("disciplineId"))) selected = names.size();
            names.add(d.toString());
        }
        Spinner discipline = spinner(f, "Дисциплина", names, selected);
        EditText tag = field(f, "Тег", filters.get("tag"), TEXT);
        var op =
                options(
                        f,
                        "Готовность",
                        filters.get("preparationOp"),
                        "GTE",
                        "GT",
                        "EQ",
                        "LT",
                        "LTE");
        EditText prep = field(f, "Процент, если нужен", filters.get("preparationValue"), NUMBER);
        CheckBox reset = check(f, "Сбросить все фильтры и поиск", false);
        dialog(
                "Фильтры",
                f,
                "Применить",
                () -> {
                    Map<String, String> next = new HashMap<>();
                    if (reset.isChecked()) search.setText("");
                    else {
                        if (!"ACTIVE".equals(archive.get())) next.put("archive", archive.get());
                        if (!status.get().isEmpty()) next.put("status", status.get());
                        if (!docs.get().isEmpty()) next.put("documentsVerified", docs.get());
                        if (!risk.get().isEmpty()) next.put("risk", risk.get());
                        if (discipline.getSelectedItemPosition() > 0)
                            next.put(
                                    "disciplineId",
                                    disciplines.get(discipline.getSelectedItemPosition() - 1).id());
                        if (!value(tag).isEmpty()) next.put("tag", Rules.tag(value(tag)));
                        if (!value(prep).isEmpty()) {
                            next.put("preparationOp", op.get());
                            next.put(
                                    "preparationValue",
                                    Integer.toString(Rules.percent(value(prep))));
                        }
                    }
                    filters.clear();
                    filters.putAll(next);
                    filterLabel();
                    find();
                });
    }

    private void chooseBulk() {
        String[] names = {
            "В архив", "Восстановить", "Изменить статус", "Добавить тег", "Удалить тег"
        };
        String[] actions = {"ARCHIVE", "RESTORE", "STATUS", "ADD_TAG", "REMOVE_TAG"};
        new MaterialAlertDialogBuilder(this)
                .setTitle("Выбрано заявок · " + selection.size())
                .setItems(names, (dialog, i) -> bulk(names[i], actions[i]))
                .show();
    }

    private void bulk(String title, String action) {
        LinearLayout f = form();
        detail(f, "Выбрано заявок · " + selection.size());
        boolean change = "STATUS".equals(action);
        var status =
                change
                        ? options(
                                f, "Новый статус", "APPROVED", "APPROVED", "COMPLETED", "CANCELLED")
                        : null;
        EditText score = change ? field(f, "Балл только для завершённых", "", NUMBER) : null;
        EditText tag = action.endsWith("_TAG") ? field(f, "Тег", "", TEXT) : null;
        dialog(
                title,
                f,
                "Выполнить",
                () -> {
                    Map<String, Long> versions = new LinkedHashMap<>();
                    selection.forEach((key, exam) -> versions.put(key, exam.version()));
                    String target = change ? status.get() : null;
                    Bulk body =
                            new Bulk(
                                    new ArrayList<>(versions.keySet()),
                                    action,
                                    versions,
                                    target,
                                    "COMPLETED".equals(target)
                                            ? Rules.percent(required(score))
                                            : null,
                                    tag == null ? null : Rules.tag(required(tag)));
                    request(
                            () -> send(api.bulk(body)),
                            result -> {
                                StringBuilder info =
                                        new StringBuilder(
                                                "Успешно · "
                                                        + result.successful().size()
                                                        + "\nОшибок · "
                                                        + result.errors().size());
                                for (Failure err : result.errors())
                                    info.append("\n")
                                            .append(selection.get(err.id()).externalId())
                                            .append(" — ")
                                            .append(err.message());
                                clearSelection();
                                reload();
                                message("Результат операции", info.toString());
                            });
                });
    }

    private void chooseMode() {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Импорт CSV")
                .setItems(
                        new String[] {"Только новые заявки", "Добавить или обновить по коду"},
                        (d, i) -> {
                            mode = i == 0 ? "CREATE_ONLY" : "UPSERT";
                            input.launch(
                                    new String[] {
                                        "text/*",
                                        "application/csv",
                                        "application/vnd.ms-excel",
                                        "application/octet-stream"
                                    });
                        })
                .show();
    }

    private String errors(List<Issue> issues) {
        StringBuilder text = new StringBuilder();
        for (Issue issue : issues)
            text.append("\nСтрока ").append(issue.row()).append(" — ").append(issue.message());
        return text.toString();
    }

    private void preview(Uri uri) {
        if (uri == null) return;
        request(
                () -> send(api.preview(CsvFiles.read(getContentResolver(), uri), mode)),
                p -> {
                    String counts =
                            "Корректных строк · "
                                    + p.validRows()
                                    + "\nС ошибками · "
                                    + p.errorRows()
                                    + errors(p.errors());
                    if (!p.canApply()) message("Проверка CSV", counts);
                    else
                        confirm(
                                "Проверка CSV",
                                counts,
                                "Импортировать",
                                () ->
                                        request(
                                                () ->
                                                        send(
                                                                api.apply(
                                                                        Collections.singletonMap(
                                                                                "previewId",
                                                                                p.previewId()))),
                                                r -> {
                                                    message(
                                                            "Импорт завершён",
                                                            "Создано · "
                                                                    + r.created()
                                                                    + "\nОбновлено · "
                                                                    + r.updated()
                                                                    + "\nОшибок · "
                                                                    + r.failed()
                                                                    + errors(r.errors()));
                                                    first();
                                                }));
                });
    }

    private void export(Uri uri) {
        if (uri == null) return;
        request(
                () -> {
                    CsvFiles.save(getContentResolver(), uri, send(api.export(parameters())));
                    return null;
                },
                ignored -> toast("CSV сохранён"));
    }
}
