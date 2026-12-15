package ru.mirea.examcenter.android.net;

import okhttp3.MultipartBody;
import okhttp3.ResponseBody;

import retrofit2.Call;
import retrofit2.http.*;

import ru.mirea.examcenter.android.model.ExamDtos.*;

import java.util.List;
import java.util.Map;

public interface ExamCenterApi {
    @GET("auth/me")
    Call<User> me();

    @POST("auth/login")
    Call<Session> login(@Body Login body);

    @POST("auth/refresh")
    Call<Session> refresh(@Body Refresh body);

    @POST("auth/logout")
    Call<Void> logout(@Body Refresh body);

    @POST("auth/change-initial-password")
    Call<Void> initial(@Body Password body);

    @POST("auth/change-password")
    Call<Void> change(@Body Password body);

    @GET("analytics/summary")
    Call<Summary> summary();

    @GET("applications")
    Call<Page<ExamApplication>> applications(
            @QueryMap Map<String, String> filters,
            @Query("page") int page,
            @Query("size") int size);

    @GET("applications/{id}")
    Call<ExamApplication> application(@Path("id") String id);

    @POST("applications")
    Call<ExamApplication> create(@Body ApplicationInput body);

    @PUT("applications/{id}")
    Call<ExamApplication> update(@Path("id") String id, @Body ApplicationInput body);

    @DELETE("applications/{id}")
    Call<ExamApplication> archive(@Path("id") String id, @Query("version") long version);

    @POST("applications/{id}/restore")
    Call<ExamApplication> restore(@Path("id") String id, @Query("version") long version);

    @DELETE("applications/{id}/permanent")
    Call<Void> delete(
            @Path("id") String id,
            @Query("version") long version,
            @Header("X-Confirm-Delete") String code);

    @POST("applications/bulk")
    Call<BulkResult> bulk(@Body Bulk body);

    @Multipart
    @POST("applications/import/preview")
    Call<Preview> preview(@Part MultipartBody.Part file, @Query("mode") String mode);

    @POST("applications/import/apply")
    Call<ImportResult> apply(@Body Map<String, String> preview);

    @Streaming
    @GET("applications/export")
    Call<ResponseBody> export(@QueryMap Map<String, String> filters);

    @GET("applications/{app}/notes")
    Call<List<Note>> notes(@Path("app") String app);

    @POST("applications/{app}/notes")
    Call<Note> addNote(@Path("app") String app, @Body NoteInput body);

    @PUT("applications/{app}/notes/{id}")
    Call<Note> editNote(@Path("app") String app, @Path("id") String id, @Body NoteInput body);

    @DELETE("applications/{app}/notes/{id}")
    Call<Void> deleteNote(
            @Path("app") String app, @Path("id") String id, @Query("version") long version);

    @GET("disciplines")
    Call<List<Discipline>> disciplines();

    @POST("disciplines")
    Call<Discipline> addDiscipline(@Body Discipline body);

    @PUT("disciplines/{id}")
    Call<Discipline> editDiscipline(@Path("id") String id, @Body Discipline body);

    @PATCH("disciplines/{id}/active")
    Call<Discipline> active(
            @Path("id") String id, @Query("active") boolean active, @Query("version") long version);

    @GET("applicants")
    Call<Page<Applicant>> applicants(@Query("q") String query, @Query("page") int page);

    @POST("applicants")
    Call<Applicant> addApplicant(@Body Applicant body);

    @PUT("applicants/{id}")
    Call<Applicant> editApplicant(@Path("id") String id, @Body Applicant body);

    @GET("examiners")
    Call<Page<Examiner>> examiners(@Query("q") String query, @Query("page") int page);

    @POST("examiners")
    Call<Examiner> addExaminer(@Body Examiner body);

    @PUT("examiners/{id}")
    Call<Examiner> editExaminer(@Path("id") String id, @Body Examiner body);

    @GET("admin/users")
    Call<Page<User>> users(@Query("page") int page);

    @POST("admin/users")
    Call<User> addUser(@Body UserInput body);

    @PUT("admin/users/{id}")
    Call<User> editUser(@Path("id") String id, @Body UserInput body);

    @POST("admin/users/{id}/reset-password")
    Call<Void> reset(@Path("id") String id, @Body Map<String, String> body);

    @GET("admin/audit")
    Call<Page<Audit>> audit(@Query("q") String query, @Query("page") int page);
}
