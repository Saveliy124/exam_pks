package ru.mirea.examcenter.android.ui;

import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.*;
import android.widget.*;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.*;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.*;

import ru.mirea.examcenter.android.*;
import ru.mirea.examcenter.android.model.ExamDtos.User;
import ru.mirea.examcenter.android.net.Client;
import ru.mirea.examcenter.android.net.ExamCenterApi;
import ru.mirea.examcenter.android.util.*;

import java.util.*;
import java.util.concurrent.Callable;
import java.util.function.*;

abstract class Screen extends AppCompatActivity {
    Client client;
    ExamCenterApi api;
    User me;
    LinearLayout content;
    MaterialToolbar toolbar;
    boolean busy;
    private AlertDialog formDialog;
    private boolean leaving;

    @Override
    protected final void onCreate(Bundle state) {
        super.onCreate(state);
        client = ((ExamCenterApp) getApplication()).client;
        api = client.api;
        me = client.user();
        if (!allowed()) return;
        setContentView(R.layout.activity_screen);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.root),
                (v, insets) -> {
                    var area =
                            insets.getInsets(
                                    WindowInsetsCompat.Type.systemBars()
                                            | WindowInsetsCompat.Type.displayCutout()
                                            | WindowInsetsCompat.Type.ime());
                    v.setPadding(area.left, area.top, area.right, area.bottom);
                    return WindowInsetsCompat.CONSUMED;
                });
        if (this instanceof LoginActivity)
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        toolbar = findViewById(R.id.toolbar);
        if (!(this instanceof LoginActivity || this instanceof MainActivity)) {
            toolbar.setNavigationIcon(R.drawable.ic_arrow_back);
            toolbar.setNavigationContentDescription(R.string.back);
            toolbar.setNavigationOnClickListener(v -> finish());
        }
        content = findViewById(R.id.content);
        build(state);
    }

    abstract void build(Bundle state);

    private boolean allowed() {
        if (this instanceof LoginActivity) return true;
        me = client.user();
        if (me == null || me.passwordChangeRequired()) {
            loginScreen();
            return false;
        }
        if (((this instanceof UsersActivity || this instanceof AuditActivity) && !me.admin())
                || (this instanceof EditActivity && !me.editor())) {
            finish();
            return false;
        }
        return true;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!isFinishing() && allowed() && !busy && formDialog == null) resumeScreen();
    }

    void resumeScreen() {}

    void onIdle() {}

    void loginScreen() {
        if (leaving) return;
        leaving = true;
        startActivity(
                new Intent(this, LoginActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }

    void open(Class<?> type) {
        startActivity(new Intent(this, type));
    }

    void open(Class<?> type, String id) {
        startActivity(new Intent(this, type).putExtra("id", id));
    }

    String id() {
        return getIntent().getStringExtra("id");
    }

    void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }

    void message(String title, String msg) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setMessage(msg)
                .setPositiveButton("Понятно", null)
                .show();
    }

    void confirm(String title, String msg, String action, Runnable task) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(title)
                .setMessage(msg)
                .setNegativeButton("Отмена", null)
                .setPositiveButton(action, (d, i) -> task.run())
                .show();
    }

    <T> void request(Callable<T> work, Consumer<T> done) {
        request(work, done, err -> message("Не удалось выполнить действие", err));
    }

    <T> void request(Callable<T> work, Consumer<T> done, Consumer<String> failure) {
        if (busy) return;
        busy = true;
        findViewById(R.id.progress).setVisibility(View.VISIBLE);
        AlertDialog dialog = formDialog;
        if (dialog != null) {
            dialog.setCancelable(false);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);
        }
        ((ExamCenterApp) getApplication())
                .io.execute(
                        () -> {
                            try {
                                T data = work.call();
                                runOnUiThread(
                                        () -> {
                                            if (!idle(dialog)) return;
                                            if (dialog != null) dialog.dismiss();
                                            done.accept(data);
                                        });
                            } catch (Exception ex) {
                                String msg =
                                        ex instanceof Client.Problem
                                                ? ex.getMessage()
                                                : "Проверьте соединение и доступность сервера."
                                                        + " Повторите попытку.";
                                runOnUiThread(
                                        () -> {
                                            if (idle(dialog)) failure.accept(msg);
                                        });
                            }
                        });
    }

    private boolean idle(AlertDialog dialog) {
        if (isDestroyed() || isFinishing()) return false;
        busy = false;
        if (dialog != null) {
            dialog.setCancelable(true);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(true);
        }
        findViewById(R.id.progress).setVisibility(View.INVISIBLE);
        onIdle();
        return allowed();
    }

    int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    LinearLayout box(LinearLayout parent, boolean row) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(row ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        if (row) layout.setGravity(Gravity.CENTER_VERTICAL);
        if (parent != null) parent.addView(layout, new LinearLayout.LayoutParams(-1, -2));
        return layout;
    }

    void stretch(View v) {
        v.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
    }

    void panel(LinearLayout view, int color) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(20));
        view.setBackground(bg);
        view.setPadding(dp(18), dp(15), dp(18), dp(15));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(5), 0, dp(6));
        view.setLayoutParams(lp);
    }

    LinearLayout card(LinearLayout parent) {
        LinearLayout layout = box(parent, false);
        panel(layout, 0xffffffff);
        return layout;
    }

    TextView text(LinearLayout parent, String value, int size, int color) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(getColor(color));
        t.setLineSpacing(dp(2), 1);
        t.setPadding(0, dp(4), 0, dp(4));
        if (size >= 17) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        parent.addView(t);
        return t;
    }

    TextView detail(LinearLayout parent, String s) {
        return text(parent, s, 14, R.color.muted);
    }

    TextView heading(LinearLayout parent, String s) {
        return text(parent, s, 19, R.color.ink);
    }

    MaterialButton button(LinearLayout parent, String label, boolean primary, Runnable action) {
        MaterialButton b =
                new MaterialButton(
                        this,
                        null,
                        primary
                                ? com.google.android.material.R.attr.materialButtonStyle
                                : com.google.android.material.R.attr.materialButtonOutlinedStyle);
        b.setText(label);
        b.setMinHeight(dp(54));
        b.setMinimumWidth(dp(46));
        b.setMinWidth(dp(46));
        b.setPadding(dp(12), dp(6), dp(12), dp(6));
        b.setCornerRadius(dp(15));
        b.setOnClickListener(
                v -> {
                    if (!busy) validate(action);
                });
        parent.addView(b);
        if (parent.getOrientation() == LinearLayout.HORIZONTAL) {
            stretch(b);
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) b.getLayoutParams();
            lp.setMargins(dp(3), 0, dp(3), 0);
        } else b.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        return b;
    }

    void validate(Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException ex) {
            toast(ex.getMessage());
        }
    }

    EditText field(LinearLayout parent, String hint, String value, int type) {
        TextInputLayout block =
                new TextInputLayout(
                        this, null, com.google.android.material.R.attr.textInputOutlinedStyle);
        block.setHint(hint);
        TextInputEditText input = new TextInputEditText(block.getContext());
        input.setInputType(type);
        input.setFilters(
                new android.text.InputFilter[] {
                    new android.text.InputFilter.LengthFilter(
                            type == PASSWORD
                                    ? 128
                                    : type == EMAIL
                                            ? 254
                                            : (type & InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
                                                    ? 4000
                                                    : 600)
                });
        input.setText(value);
        input.setSingleLine((type & InputType.TYPE_TEXT_FLAG_MULTI_LINE) == 0);
        block.addView(input, new LinearLayout.LayoutParams(-1, -2));
        if (type == PASSWORD) {
            input.setTransformationMethod(
                    android.text.method.PasswordTransformationMethod.getInstance());
            block.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
            input.setSaveEnabled(false);
            input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(6), 0, dp(3));
        parent.addView(block, lp);
        input.setTag(block);
        return input;
    }

    static TextInputLayout block(EditText field) {
        return (TextInputLayout) field.getTag();
    }

    static final int PASSWORD = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
    static final int EMAIL =
            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS;
    static final int NUMBER = InputType.TYPE_CLASS_NUMBER;
    static final int TEXT = InputType.TYPE_CLASS_TEXT;

    static String value(EditText v) {
        return v.getText().toString().trim();
    }

    static String raw(EditText v) {
        return v.getText().toString();
    }

    static String required(EditText v) {
        String s = value(v);
        if (s.isEmpty()) {
            v.requestFocus();
            v.setError("Обязательное поле");
        }
        Rules.require(!s.isEmpty(), "Заполните обязательные поля");
        return s;
    }

    static String email(EditText v) {
        String s = required(v);
        Rules.require(
                android.util.Patterns.EMAIL_ADDRESS.matcher(s).matches(), "Проверьте адрес почты");
        return s;
    }

    CheckBox check(LinearLayout parent, String label, boolean checked) {
        CheckBox b = new CheckBox(this);
        b.setText(label);
        b.setChecked(checked);
        b.setMinHeight(dp(48));
        parent.addView(b);
        return b;
    }

    <T> Spinner spinner(LinearLayout parent, String title, List<T> values, int index) {
        detail(parent, title);
        Spinner s = new Spinner(this, Spinner.MODE_DIALOG);
        s.setPrompt(title);
        ArrayAdapter<T> adapter =
                new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, values);
        s.setAdapter(adapter);
        s.setSelection(Math.max(0, index));
        s.setMinimumHeight(dp(48));
        parent.addView(s, new LinearLayout.LayoutParams(-1, -2));
        return s;
    }

    record Choice(Spinner view, String[] keys) {
        String get() {
            return keys[view.getSelectedItemPosition()];
        }
    }

    Choice options(LinearLayout parent, String label, String initial, String... keys) {
        List<String> names = new ArrayList<>();
        for (String key : keys) names.add(Labels.label(key));
        Spinner s = spinner(parent, label, names, Arrays.asList(keys).indexOf(initial));
        return new Choice(s, keys);
    }

    LinearLayout form() {
        LinearLayout form = box(null, false);
        form.setPadding(dp(22), dp(6), dp(22), dp(6));
        return form;
    }

    void dialog(String title, LinearLayout form, String positive, Runnable submit) {
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        AlertDialog d =
                new MaterialAlertDialogBuilder(this)
                        .setTitle(title)
                        .setView(scroll)
                        .setPositiveButton(positive, null)
                        .setNegativeButton("Отмена", null)
                        .show();
        if (d.getWindow() != null
                && (this instanceof UsersActivity || this instanceof MainActivity))
            d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        formDialog = d;
        d.setOnDismissListener(
                ignored -> {
                    if (formDialog == d) formDialog = null;
                });
        d.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(
                        v -> {
                            if (!busy)
                                validate(
                                        () -> {
                                            submit.run();
                                            if (!busy) d.dismiss();
                                        });
                        });
    }
}
