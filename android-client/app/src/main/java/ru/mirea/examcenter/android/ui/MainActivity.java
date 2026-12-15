package ru.mirea.examcenter.android.ui;

import static ru.mirea.examcenter.android.net.Client.send;

import android.os.Bundle;
import android.widget.*;

import ru.mirea.examcenter.android.R;
import ru.mirea.examcenter.android.util.Labels;

public final class MainActivity extends Screen {
    @Override
    void build(Bundle state) {
        toolbar.setTitle(R.string.app_name);
    }

    @Override
    void resumeScreen() {
        request(
                () -> send(api.me()),
                profile -> {
                    client.updateProfile(profile);
                    me = profile;
                    if (me.passwordChangeRequired()) {
                        loginScreen();
                        return;
                    }
                    render();
                },
                error -> {
                    render();
                    toast(error);
                });
    }

    private void render() {
        content.removeAllViews();
        LinearLayout profile = box(content, false);
        panel(profile, getColor(R.color.ink));
        text(profile, Labels.roles(me.roles()), 14, android.R.color.white).setTextColor(0xff9ce5da);
        text(profile, me.displayName(), 23, android.R.color.white);
        text(profile, me.email(), 14, android.R.color.white);
        button(content, "Заявки на экзамены", true, () -> open(ApplicationsActivity.class));
        LinearLayout records = card(content);
        item(records, "Аналитика", () -> open(DashboardActivity.class));
        item(records, "Дисциплины", () -> open(DirectoryActivity.class, "disciplines"));
        item(records, "Кандидаты", () -> open(DirectoryActivity.class, "applicants"));
        item(records, "Экзаменаторы", () -> open(DirectoryActivity.class, "examiners"));
        if (me.admin()) {
            LinearLayout admin = card(content);
            text(admin, "Администрирование", 14, R.color.primary);
            item(admin, "Пользователи", () -> open(UsersActivity.class));
            item(admin, "Журнал аудита", () -> open(AuditActivity.class));
        }
        LinearLayout actions = box(content, true);
        button(actions, "Сменить пароль", false, () -> PasswordForm.render(this, form(), false));
        button(
                        actions,
                        "Выйти",
                        false,
                        () ->
                                confirm(
                                        "Выйти из системы?",
                                        "Для следующего входа потребуется пароль.",
                                        "Выйти",
                                        () ->
                                                request(
                                                        () -> {
                                                            client.logout();
                                                            return null;
                                                        },
                                                        ignored -> loginScreen())))
                .setTextColor(getColor(R.color.danger));
    }

    private void item(LinearLayout parent, String name, Runnable action) {
        LinearLayout row = box(parent, true);
        row.setMinimumHeight(dp(50));
        stretch(text(row, name, 17, R.color.ink));
        text(row, "›", 24, R.color.primary);
        row.setOnClickListener(
                v -> {
                    if (!busy) action.run();
                });
        row.setFocusable(true);
        android.util.TypedValue ripple = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
        row.setBackgroundResource(ripple.resourceId);
    }
}
