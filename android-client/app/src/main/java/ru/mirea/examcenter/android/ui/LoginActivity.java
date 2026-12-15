package ru.mirea.examcenter.android.ui;

import android.os.Bundle;
import android.view.*;
import android.widget.*;

import ru.mirea.examcenter.android.R;
import ru.mirea.examcenter.android.model.ExamDtos.User;
import ru.mirea.examcenter.android.util.Rules;

public final class LoginActivity extends Screen {
    @Override
    void build(Bundle state) {
        toolbar.setVisibility(View.GONE);
        content.setGravity(Gravity.CENTER_VERTICAL);
        request(client::restore, this::route, this::signIn);
    }

    private void route(User user) {
        if (user == null) {
            signIn("");
            return;
        }
        me = user;
        if (me.passwordChangeRequired()) {
            content.removeAllViews();
            heading(content, "Замените временный пароль");
            detail(content, me.email());
            PasswordForm.render(this, content, true);
            button(
                    content,
                    "Выйти",
                    false,
                    () ->
                            request(
                                    () -> {
                                        client.logout();
                                        return null;
                                    },
                                    v -> signIn("")));
        } else {
            open(MainActivity.class);
            finish();
        }
    }

    private void signIn(String message) {
        content.removeAllViews();
        ImageView mark = new ImageView(this);
        mark.setImageResource(R.drawable.ic_exam);
        content.addView(mark, dp(60), dp(60));
        text(content, "Экзаменационный\nцентр", 32, R.color.ink);
        LinearLayout form = card(content);
        heading(form, "Вход в систему");
        EditText login = field(form, "Электронная почта", "", EMAIL);
        EditText password = field(form, "Пароль", "", PASSWORD);
        TextView error = text(form, message, 14, R.color.danger);
        error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        button(
                form,
                "Войти",
                true,
                () -> {
                    String address = email(login);
                    String secret = raw(password);
                    Rules.require(!secret.isEmpty(), "Введите пароль");
                    error.setText("");
                    password.setText("");
                    request(() -> client.login(address, secret), this::route, error::setText);
                });
    }
}
