package ru.mirea.examcenter.android.ui;

import static ru.mirea.examcenter.android.net.Client.send;
import static ru.mirea.examcenter.android.ui.Screen.*;

import android.widget.*;

import ru.mirea.examcenter.android.R;
import ru.mirea.examcenter.android.model.ExamDtos.Password;
import ru.mirea.examcenter.android.util.Rules;

final class PasswordForm {
    static void render(Screen screen, LinearLayout box, boolean initial) {
        screen.detail(box, screen.getString(R.string.password_help));
        EditText current = initial ? null : screen.field(box, "Текущий пароль", "", PASSWORD);
        EditText next = screen.field(box, "Новый пароль", "", PASSWORD);
        EditText repeat = screen.field(box, "Повторите пароль", "", PASSWORD);
        Runnable submit =
                () -> {
                    String old = initial ? null : raw(current);
                    Rules.require(initial || !old.isEmpty(), "Введите текущий пароль");
                    String password = Rules.password(raw(next), screen.me.email());
                    Rules.require(password.equals(raw(repeat)), "Пароли не совпадают");
                    Password body = new Password(old, password);
                    screen.request(
                            () -> {
                                send(initial ? screen.api.initial(body) : screen.api.change(body));
                                screen.client.clear();
                                return null;
                            },
                            ignored -> screen.loginScreen());
                };
        if (initial) screen.button(box, "Сохранить и войти заново", true, submit);
        else screen.dialog("Смена пароля", box, "Сохранить", submit);
    }
}
