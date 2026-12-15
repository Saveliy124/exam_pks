package ru.mirea.examcenter.android.net;

import static org.junit.Assert.*;

import static ru.mirea.examcenter.android.net.Client.send;

import okhttp3.*;

import org.junit.Test;

import ru.mirea.examcenter.android.model.ExamDtos.*;
import ru.mirea.examcenter.android.security.TokenStore;

import java.time.*;
import java.util.*;

/** Launched by check-api.sh with a new database and temporary credentials. */
public class BackendContractTest {
    private static final class TestStore implements TokenStore {
        String token;

        public String load() {
            return token;
        }

        public void save(String value) {
            token = value;
        }

        public void clear() {
            token = null;
        }
    }

    private static String randomPassword() {
        return "Aa1!" + UUID.randomUUID();
    }

    private static MultipartBody.Part csv(String row) {
        String header =
                "externalId,applicantEmail,disciplineCode,scheduledAt,status,score,preparationPercent,documentsVerified,tags\n";
        return MultipartBody.Part.createFormData(
                "file",
                "check.csv",
                RequestBody.create(header + row + "\n", MediaType.get("text/csv")));
    }

    @Test
    public void fullWorkflow() throws Exception {
        String url = System.getenv("KR4_TEST_URL");
        assertTrue(url.matches("http://127[.]0[.]0[.]1:[0-9]+/api/"));
        String mail = System.getenv("BOOTSTRAP_ADMIN_EMAIL");
        String initial = System.getenv("BOOTSTRAP_ADMIN_PASSWORD");
        TestStore store = new TestStore();
        Client client = new Client(url, store);
        assertTrue(client.login(mail, initial).passwordChangeRequired());
        String current = randomPassword();
        send(client.api.initial(new Password(null, current)));
        client.clear();
        assertTrue(client.login(mail, current).admin());
        Client restored = new Client(url, store);
        assertTrue(restored.restore().admin());
        ExamCenterApi api = restored.api;
        assertTrue(send(api.me()).admin());
        long before = send(api.summary()).total();
        Discipline d = send(api.addDiscipline(new Discipline(null, "CHEM4", "Химия", true, null)));
        d =
                send(
                        api.editDiscipline(
                                d.id(),
                                new Discipline(
                                        null, "CHEM4", "Органическая химия", true, d.version())));
        d = send(api.active(d.id(), false, d.version()));
        assertFalse(d.active());
        d = send(api.active(d.id(), true, d.version()));
        assertTrue(send(api.disciplines()).contains(d));
        Applicant a =
                send(
                        api.addApplicant(
                                new Applicant(
                                        null,
                                        "Анна Тестова",
                                        "kr4@example.org",
                                        "",
                                        "ACTIVE",
                                        null)));
        a =
                send(
                        api.editApplicant(
                                a.id(),
                                new Applicant(
                                        null,
                                        "Анна Тестова",
                                        a.email(),
                                        "123",
                                        "ACTIVE",
                                        a.version())));
        assertEquals(1, send(api.applicants(a.email(), 0)).totalElements());
        Examiner person =
                send(
                        api.addExaminer(
                                new Examiner(
                                        null,
                                        "Экзаменатор Тест",
                                        "examiner4@example.org",
                                        "Химия",
                                        "ACTIVE",
                                        null)));
        send(
                api.editExaminer(
                        person.id(),
                        new Examiner(
                                null,
                                person.fullName(),
                                person.email(),
                                person.subject(),
                                "INACTIVE",
                                person.version())));
        assertEquals(1, send(api.examiners(person.fullName(), 0)).totalElements());
        LocalDateTime date = LocalDate.now().plusDays(7).atTime(12, 0);
        ExamApplication e =
                send(
                        api.create(
                                new ApplicationInput(
                                        "MOBILE-1",
                                        a.id(),
                                        d.id(),
                                        date.toString(),
                                        "NEW",
                                        null,
                                        10,
                                        false,
                                        Set.of("тест"),
                                        null)));
        ApplicationInput edit =
                new ApplicationInput(
                        "MOBILE-1",
                        a.id(),
                        d.id(),
                        date.toString(),
                        "APPROVED",
                        null,
                        87,
                        true,
                        Set.of("тест"),
                        e.version());
        String id = e.id();
        e = send(api.update(id, edit));
        assertEquals("LOW", e.riskLevel());
        assertThrows(Client.Problem.class, () -> send(api.update(id, edit)));
        Map<String, String> filter =
                Map.of(
                        "q",
                        "MOBILE",
                        "disciplineId",
                        d.id(),
                        "risk",
                        "LOW",
                        "preparationOp",
                        "GT",
                        "preparationValue",
                        "80",
                        "tag",
                        "тест");
        assertEquals(1, send(api.applications(filter, 0, 1)).totalElements());
        try (ResponseBody csv = send(api.export(filter))) {
            assertTrue(csv.string().contains("MOBILE-1"));
        }
        Note note = send(api.addNote(id, new NoteInput("Текст", false, null)));
        note = send(api.editNote(id, note.id(), new NoteInput("Изменено", true, note.version())));
        assertTrue(send(api.notes(id)).get(0).pinned());
        send(api.deleteNote(id, note.id(), note.version()));
        assertTrue(send(api.notes(id)).isEmpty());
        String row =
                "MOBILE-2,"
                        + a.email()
                        + ","
                        + d.code()
                        + ","
                        + date.plusHours(2)
                        + ",NEW,,30,false,exam";
        assertFalse(send(api.preview(csv(row.replace(",30,", ",150,")), "CREATE_ONLY")).canApply());
        Preview preview = send(api.preview(csv(row), "CREATE_ONLY"));
        assertTrue(preview.canApply());
        assertEquals(1, send(api.apply(Map.of("previewId", preview.previewId()))).created());
        assertEquals(2, send(api.applications(Map.of("q", "MOBILE"), 1, 1)).totalPages());
        for (String action : List.of("ADD_TAG", "REMOVE_TAG", "STATUS", "ARCHIVE", "RESTORE")) {
            Map<String, Long> versions = new LinkedHashMap<>();
            for (ExamApplication exam :
                    send(api.applications(Map.of("q", "MOBILE", "archive", "ALL"), 0, 10))
                            .content()) versions.put(exam.id(), exam.version());
            BulkResult result =
                    send(
                            api.bulk(
                                    new Bulk(
                                            new ArrayList<>(versions.keySet()),
                                            action,
                                            versions,
                                            action.equals("STATUS") ? "APPROVED" : null,
                                            null,
                                            action.endsWith("TAG") ? "bulk" : null)));
            assertEquals(2, result.successful().size());
            assertTrue(result.errors().isEmpty());
        }
        e = send(api.archive(id, send(api.application(id)).version()));
        e = send(api.restore(id, e.version()));
        e = send(api.archive(id, e.version()));
        send(api.delete(id, e.version(), e.externalId()));
        assertEquals(before + 1, send(api.summary()).total());
        User u =
                send(
                        api.addUser(
                                new UserInput(
                                        "view@example.org",
                                        "Наблюдатель",
                                        Set.of("VIEWER"),
                                        null,
                                        randomPassword(),
                                        null)));
        u =
                send(api.users(0)).content().stream()
                        .filter(it -> it.email().equals("view@example.org"))
                        .findFirst()
                        .orElseThrow();
        u =
                send(
                        api.editUser(
                                u.id(),
                                new UserInput(
                                        u.email(),
                                        u.displayName(),
                                        Set.of("OPERATOR"),
                                        false,
                                        null,
                                        u.version())));
        assertFalse(u.enabled());
        u =
                send(api.users(0)).content().stream()
                        .filter(it -> it.email().equals("view@example.org"))
                        .findFirst()
                        .orElseThrow();
        u =
                send(
                        api.editUser(
                                u.id(),
                                new UserInput(
                                        u.email(),
                                        u.displayName(),
                                        Set.of("VIEWER"),
                                        true,
                                        null,
                                        u.version())));
        String reset = randomPassword();
        send(api.reset(u.id(), Map.of("temporaryPassword", reset)));
        assertTrue(send(api.users(0)).totalElements() >= 2);
        assertTrue(send(api.audit("MOBILE", 0)).totalElements() > 0);
        Client viewer = new Client(url, new TestStore());
        assertTrue(viewer.login(u.email(), reset).passwordChangeRequired());
        String fresh = randomPassword();
        send(viewer.api.initial(new Password(null, fresh)));
        assertFalse(viewer.login(u.email(), fresh).editor());
        assertThrows(Client.Problem.class, () -> send(viewer.api.users(0)));
        assertThrows(Client.Problem.class, () -> send(viewer.api.audit("", 0)));
        assertThrows(Client.Problem.class, () -> send(viewer.api.create(edit)));
        viewer.logout();
        String next = randomPassword();
        send(api.change(new Password(current, next)));
        restored.login(mail, next);
        restored.logout();
        assertNull(store.load());
    }
}
