package ru.mirea.examcenter.android.ui;

import android.os.Bundle;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;

import androidx.recyclerview.widget.*;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import ru.mirea.examcenter.android.R;
import ru.mirea.examcenter.android.model.ExamDtos.Page;
import ru.mirea.examcenter.android.ui.adapter.RecordAdapter;
import ru.mirea.examcenter.android.ui.adapter.RecordAdapter.Row;

import java.util.*;
import java.util.function.Function;

abstract class ListScreen extends Screen {
    LinearLayout tools;
    final RecordAdapter adapter = new RecordAdapter();
    private RecyclerView list;
    private SwipeRefreshLayout refresh;
    private TextView empty, counter;
    private Button previous, next;
    private int page;
    String query = "";
    EditText search;

    @Override
    final void build(Bundle state) {
        findViewById(R.id.scroll).setVisibility(View.GONE);
        findViewById(R.id.listPanel).setVisibility(View.VISIBLE);
        tools = findViewById(R.id.tools);
        list = findViewById(R.id.records);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(adapter);
        empty = findViewById(R.id.empty);
        refresh = findViewById(R.id.refresh);
        refresh.setOnRefreshListener(this::reload);
        LinearLayout pager = findViewById(R.id.paging);
        previous = button(pager, "Назад", false, () -> load(page - 1));
        counter = detail(pager, "");
        counter.setGravity(Gravity.CENTER);
        stretch(counter);
        next = button(pager, "Далее", false, () -> load(page + 1));
        next.setEnabled(false);
        previous.setEnabled(false);
        if (state != null) {
            query = state.getString("query", "");
            page = state.getInt("page");
        }
        configure(state);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("query", query);
        state.putInt("page", page);
    }

    abstract void configure(Bundle state);

    abstract Page<Row> fetch(int page) throws Exception;

    void searchBox(String hint) {
        LinearLayout bar = box(tools, true);
        search = field(bar, hint, query, TEXT);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 3);
        lp.bottomMargin = dp(6);
        block(search).setLayoutParams(lp);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setOnEditorActionListener(
                (v, i, event) -> {
                    if (!busy) find();
                    return true;
                });
        button(bar, "Найти", true, this::find);
    }

    void find() {
        getSystemService(InputMethodManager.class)
                .hideSoftInputFromWindow(search.getWindowToken(), 0);
        query = value(search);
        first();
    }

    void first() {
        load(0);
    }

    void reload() {
        load(page);
    }

    @Override
    void resumeScreen() {
        reload();
    }

    @Override
    void onIdle() {
        refresh.setRefreshing(false);
    }

    <T> Page<Row> rows(Page<T> data, Function<T, Row> convert) {
        List<Row> rows = new ArrayList<>();
        for (T item : data.content()) rows.add(convert.apply(item));
        return new Page<>(rows, data.page(), data.totalPages(), data.totalElements(), data.last());
    }

    private void load(int target) {
        if (busy) return;
        request(
                () -> fetch(target),
                result -> {
                    if (result.content().isEmpty() && target > 0) {
                        load(Math.max(0, result.totalPages() - 1));
                        return;
                    }
                    page = result.page();
                    adapter.submit(result.content());
                    list.scrollToPosition(0);
                    empty.setVisibility(result.content().isEmpty() ? View.VISIBLE : View.GONE);
                    empty.setText("Нет записей. Потяните вниз для обновления");
                    counter.setText(
                            getString(
                                    R.string.page_count,
                                    page + 1,
                                    Math.max(result.totalPages(), 1),
                                    result.totalElements()));
                    previous.setEnabled(page > 0);
                    next.setEnabled(!result.last());
                },
                err -> {
                    adapter.submit(Collections.emptyList());
                    empty.setText(getString(R.string.retry_list, err));
                    empty.setVisibility(View.VISIBLE);
                    counter.setText("—");
                    previous.setEnabled(false);
                    next.setEnabled(false);
                });
    }
}
