package ru.mirea.examcenter.android.ui.adapter;

import android.view.*;
import android.widget.*;

import androidx.recyclerview.widget.RecyclerView;

import ru.mirea.examcenter.android.R;

import java.util.*;
import java.util.function.*;

public final class RecordAdapter extends RecyclerView.Adapter<RecordAdapter.Holder> {
    public record Row(
            String label,
            String title,
            String details,
            Runnable open,
            BooleanSupplier selected,
            Consumer<Boolean> toggle) {
        public Row(String label, String title, String details, Runnable open) {
            this(label, title, details, open, null, null);
        }
    }

    private List<Row> data = Collections.emptyList();

    public void submit(List<Row> rows) {
        int count = data.size();
        data = rows;
        notifyItemRangeRemoved(0, count);
        notifyItemRangeInserted(0, rows.size());
    }

    @Override
    public int getItemCount() {
        return data.size();
    }

    @Override
    public Holder onCreateViewHolder(ViewGroup parent, int type) {
        return new Holder(
                LayoutInflater.from(parent.getContext())
                        .inflate(R.layout.item_record, parent, false));
    }

    @Override
    public void onBindViewHolder(Holder h, int index) {
        Row row = data.get(index);
        h.label.setText(row.label());
        h.title.setText(row.title());
        h.details.setText(row.details());
        h.itemView.setOnClickListener(row.open() == null ? null : v -> row.open().run());
        h.itemView.setClickable(row.open() != null);
        h.check.setOnCheckedChangeListener(null);
        h.check.setVisibility(row.toggle() == null ? View.GONE : View.VISIBLE);
        if (row.toggle() != null) {
            h.check.setContentDescription("Выбрать " + row.label());
            h.check.setChecked(row.selected().getAsBoolean());
            h.check.setOnCheckedChangeListener(
                    (v, checked) -> {
                        row.toggle().accept(checked);
                        v.setChecked(row.selected().getAsBoolean());
                    });
        }
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final TextView label, title, details;
        final CheckBox check;

        Holder(View v) {
            super(v);
            label = v.findViewById(R.id.label);
            title = v.findViewById(R.id.title);
            details = v.findViewById(R.id.details);
            check = v.findViewById(R.id.select);
        }
    }
}
