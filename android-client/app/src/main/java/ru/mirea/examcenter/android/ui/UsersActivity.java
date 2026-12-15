package ru.mirea.examcenter.android.ui;

import static ru.mirea.examcenter.android.net.Client.send;

import android.os.Bundle;
import android.widget.*;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import ru.mirea.examcenter.android.R;
import ru.mirea.examcenter.android.model.ExamDtos.*;
import ru.mirea.examcenter.android.ui.adapter.RecordAdapter.Row;
import ru.mirea.examcenter.android.util.*;

import java.util.*;

public final class UsersActivity extends ListScreen {
    @Override
    void configure(Bundle state) {
        toolbar.setTitle("Пользователи");
        button(tools, "Создать пользователя", true, () -> edit(null));
    }

    @Override
    Page<Row> fetch(int page) throws Exception {
        return rows(
                send(api.users(page)),
                u ->
                        new Row(
                                Labels.roles(u.roles()),
                                u.displayName(),
                                u.email()
                                        + "\n"
                                        + (u.enabled() ? "Включён" : "Отключён")
                                        + (u.passwordChangeRequired() ? " · Временный пароль" : ""),
                                () -> actions(u)));
    }

    private void actions(User u) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(u.displayName())
                .setItems(
                        new String[] {"Профиль и роли", "Сбросить пароль"},
                        (d, i) -> {
                            if (i == 0) edit(u);
                            else reset(u);
                        })
                .show();
    }

    private void edit(User u) {
        boolean create = u == null;
        LinearLayout f = form();
        EditText name = field(f, "Имя", create ? "" : u.displayName(), TEXT);
        EditText mail = field(f, "Электронная почта", create ? "" : u.email(), EMAIL);
        Map<String, CheckBox> groups = new LinkedHashMap<>();
        for (String role : new String[] {"VIEWER", "OPERATOR", "ADMIN"})
            groups.put(
                    role,
                    check(
                            f,
                            Labels.label(role),
                            create ? "VIEWER".equals(role) : u.roles().contains(role)));
        CheckBox enabled = create ? null : check(f, "Учётная запись включена", u.enabled());
        EditText password = create ? temporary(f) : null;
        dialog(
                create ? "Новый пользователь" : "Изменить профиль",
                f,
                "Сохранить",
                () -> {
                    String address = email(mail);
                    Set<String> roles = new LinkedHashSet<>();
                    groups.forEach(
                            (role, b) -> {
                                if (b.isChecked()) roles.add(role);
                            });
                    Rules.require(!roles.isEmpty(), "Выберите хотя бы одну роль");
                    UserInput input =
                            new UserInput(
                                    address,
                                    required(name),
                                    roles,
                                    create ? null : enabled.isChecked(),
                                    create ? Rules.password(raw(password), address) : null,
                                    create ? null : u.version());
                    request(
                            () -> send(create ? api.addUser(input) : api.editUser(u.id(), input)),
                            saved -> {
                                if (saved.id().equals(me.id())) client.updateProfile(saved);
                                toast("Профиль сохранён");
                                reload();
                            });
                });
    }

    private EditText temporary(LinearLayout f) {
        detail(f, getString(R.string.password_help));
        return field(f, "Временный пароль", "", PASSWORD);
    }

    private void reset(User u) {
        LinearLayout f = form();
        detail(f, u.email());
        EditText password = temporary(f);
        dialog(
                "Сброс пароля",
                f,
                "Сбросить",
                () -> {
                    String secret = Rules.password(raw(password), u.email());
                    request(
                            () ->
                                    send(
                                            api.reset(
                                                    u.id(),
                                                    Collections.singletonMap(
                                                            "temporaryPassword", secret))),
                            v -> {
                                toast("Временный пароль установлен");
                                if (u.id().equals(me.id())) {
                                    client.clear();
                                    loginScreen();
                                } else reload();
                            });
                });
    }
}
