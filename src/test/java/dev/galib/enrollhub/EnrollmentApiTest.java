package dev.galib.enrollhub;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.galib.enrollhub.user.Role;
import dev.galib.enrollhub.user.User;
import dev.galib.enrollhub.user.UserRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** End-to-end tests through HTTP: real security, real JWTs, real database (H2), rolled back after each test. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class EnrollmentApiTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;
    @Autowired
    UserRepository users;
    @Autowired
    PasswordEncoder encoder;

    String adminToken;
    String instructorToken;
    String otherInstructorToken;
    String aliceToken;
    String bobToken;
    String carolToken;
    Long instructorId;

    @BeforeEach
    void setUp() throws Exception {
        adminToken = account("admin@test.dev", Role.ADMIN);
        instructorToken = account("prof@test.dev", Role.INSTRUCTOR);
        instructorId = users.findByEmailIgnoreCase("prof@test.dev").orElseThrow().getId();
        otherInstructorToken = account("other.prof@test.dev", Role.INSTRUCTOR);
        aliceToken = account("alice@test.dev", Role.STUDENT);
        bobToken = account("bob@test.dev", Role.STUDENT);
        carolToken = account("carol@test.dev", Role.STUDENT);
    }

    // ---------- helpers ----------

    private String account(String email, Role role) throws Exception {
        users.save(new User(email, encoder.encode("Passw0rd!"), email.split("@")[0], role));
        String body = json.writeValueAsString(Map.of("email", email, "password", "Passw0rd!"));
        String response = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(response).get("accessToken").asText();
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private Map<String, Object> course(String code, int credits, int capacity, List<String> days, String start,
                                       String end, List<Long> prereqs) {
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("code", code);
        c.put("title", code + " title");
        c.put("credits", credits);
        c.put("capacity", capacity);
        c.put("term", "2027-SPRING");
        c.put("instructorId", instructorId);
        c.put("days", days);
        c.put("startTime", start);
        c.put("endTime", end);
        c.put("prerequisiteIds", prereqs);
        return c;
    }

    private long createCourse(Map<String, Object> body) throws Exception {
        String res = mvc.perform(post("/api/courses").header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(res).get("id").asLong();
    }

    private long simpleCourse(String code, int capacity) throws Exception {
        return createCourse(course(code, 3, capacity, List.of("MONDAY"), "09:00", "10:30", List.of()));
    }

    private ResultActions enroll(String token, long courseId) throws Exception {
        return mvc.perform(post("/api/courses/" + courseId + "/enrollments").header("Authorization", bearer(token)));
    }

    private long enrollmentId(ResultActions result) throws Exception {
        JsonNode node = json.readTree(result.andReturn().getResponse().getContentAsString());
        return node.get("id").asLong();
    }

    // ---------- auth & security ----------

    @Test
    void catalogueIsPublicButEnrollingNeedsAToken() throws Exception {
        long id = simpleCourse("CSE101", 10);
        mvc.perform(get("/api/courses")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].code", hasItem("CSE101")));
        mvc.perform(post("/api/courses/" + id + "/enrollments")).andExpect(status().isUnauthorized());
    }

    @Test
    void webClientIsServedWithoutLogin() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk());
        mvc.perform(get("/assets/app.js")).andExpect(status().isOk());
    }

    @Test
    void registerCreatesAStudentAndRejectsDuplicateEmail() throws Exception {
        String body = json.writeValueAsString(Map.of("email", "new@test.dev", "password", "Passw0rd1",
                "fullName", "New Student"));
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role").value("STUDENT"))
                .andExpect(jsonPath("$.accessToken").isNotEmpty());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));
    }

    @Test
    void wrongPasswordIsUnauthorized() throws Exception {
        String body = json.writeValueAsString(Map.of("email", "alice@test.dev", "password", "wrong-pass1"));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("BAD_CREDENTIALS"));
    }

    @Test
    void studentsCannotCreateCourses() throws Exception {
        mvc.perform(post("/api/courses").header("Authorization", bearer(aliceToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(course("CSE999", 3, 10, List.of("MONDAY"), "09:00", "10:00",
                                List.of()))))
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidCourseReturnsFieldErrors() throws Exception {
        Map<String, Object> bad = course("bad code", 9, 0, List.of("MONDAY"), "09:00", "10:00", List.of());
        mvc.perform(post("/api/courses").header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(bad)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.code").exists())
                .andExpect(jsonPath("$.errors.credits").exists())
                .andExpect(jsonPath("$.errors.capacity").exists());
    }

    // ---------- enrollment rules ----------

    @Test
    void fullCourseWaitlistsAndDropPromotesTheNextStudent() throws Exception {
        long id = simpleCourse("CSE201", 1);
        long aliceEnrollment = enrollmentId(enroll(aliceToken, id)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ENROLLED")));
        enroll(bobToken, id).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("WAITLISTED"))
                .andExpect(jsonPath("$.waitlistPosition").value(1));
        enroll(carolToken, id).andExpect(jsonPath("$.waitlistPosition").value(2));

        mvc.perform(get("/api/courses/" + id)).andExpect(jsonPath("$.seatsLeft").value(0))
                .andExpect(jsonPath("$.waitlisted").value(2));

        mvc.perform(delete("/api/enrollments/" + aliceEnrollment).header("Authorization", bearer(aliceToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DROPPED"));

        mvc.perform(get("/api/me/enrollments").header("Authorization", bearer(bobToken)))
                .andExpect(jsonPath("$[0].status").value("ENROLLED"));
        mvc.perform(get("/api/me/enrollments").header("Authorization", bearer(carolToken)))
                .andExpect(jsonPath("$[0].waitlistPosition").value(1));
    }

    @Test
    void gradedStudentsKeepTheirSeat() throws Exception {
        long id = simpleCourse("CSE207", 1);
        long enrollment = enrollmentId(enroll(aliceToken, id));
        enroll(bobToken, id).andExpect(jsonPath("$.status").value("WAITLISTED"));
        mvc.perform(put("/api/enrollments/" + enrollment + "/grade").header("Authorization", bearer(instructorToken))
                .contentType(MediaType.APPLICATION_JSON).content("{\"grade\":\"A\"}"));
        mvc.perform(get("/api/courses/" + id)).andExpect(jsonPath("$.seatsLeft").value(0))
                .andExpect(jsonPath("$.waitlisted").value(1));
    }

    @Test
    void raisingCapacityPromotesWaitlistedStudents() throws Exception {
        Map<String, Object> body = course("CSE202", 3, 1, List.of("MONDAY"), "09:00", "10:30", List.of());
        long id = createCourse(body);
        enroll(aliceToken, id);
        enroll(bobToken, id).andExpect(jsonPath("$.status").value("WAITLISTED"));
        body.put("capacity", 2);
        mvc.perform(put("/api/courses/" + id).header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enrolled").value(2))
                .andExpect(jsonPath("$.waitlisted").value(0));
    }

    @Test
    void cannotEnrollTwice() throws Exception {
        long id = simpleCourse("CSE203", 5);
        enroll(aliceToken, id).andExpect(status().isCreated());
        enroll(aliceToken, id).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_ENROLLED"));
    }

    @Test
    void prerequisitesMustBePassed() throws Exception {
        long intro = simpleCourse("CSE110", 5);
        long advanced = createCourse(course("CSE310", 3, 5, List.of("TUESDAY"), "09:00", "10:30", List.of(intro)));
        enroll(aliceToken, advanced).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PREREQUISITES_NOT_MET"));

        long enrollment = enrollmentId(enroll(aliceToken, intro));
        mvc.perform(put("/api/enrollments/" + enrollment + "/grade").header("Authorization", bearer(instructorToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"grade\":\"B\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        enroll(aliceToken, advanced).andExpect(status().isCreated());
    }

    @Test
    void failingGradeDoesNotSatisfyPrerequisite() throws Exception {
        long intro = simpleCourse("CSE111", 5);
        long advanced = createCourse(course("CSE311", 3, 5, List.of("TUESDAY"), "09:00", "10:30", List.of(intro)));
        long enrollment = enrollmentId(enroll(aliceToken, intro));
        mvc.perform(put("/api/enrollments/" + enrollment + "/grade").header("Authorization", bearer(instructorToken))
                .contentType(MediaType.APPLICATION_JSON).content("{\"grade\":\"F\"}"));
        enroll(aliceToken, advanced).andExpect(jsonPath("$.code").value("PREREQUISITES_NOT_MET"));
    }

    @Test
    void timetableClashIsRejected() throws Exception {
        long a = createCourse(course("CSE301", 3, 5, List.of("MONDAY", "WEDNESDAY"), "10:00", "11:30", List.of()));
        long b = createCourse(course("MAT301", 3, 5, List.of("WEDNESDAY"), "11:00", "12:00", List.of()));
        long c = createCourse(course("ENG301", 3, 5, List.of("WEDNESDAY"), "11:30", "12:30", List.of()));
        enroll(aliceToken, a).andExpect(status().isCreated());
        enroll(aliceToken, b).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SCHEDULE_CLASH"));
        enroll(aliceToken, c).andExpect(status().isCreated());
    }

    @Test
    void creditLimitPerTermIsEnforced() throws Exception {
        String[] days = {"MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY"};
        for (int i = 0; i < 3; i++) {
            long id = createCourse(course("LAB10" + i, 6, 5, List.of(days[i]), "09:00", "12:00", List.of()));
            enroll(aliceToken, id).andExpect(status().isCreated());
        }
        long extra = createCourse(course("LAB109", 3, 5, List.of(days[3]), "09:00", "12:00", List.of()));
        enroll(aliceToken, extra).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CREDIT_LIMIT_EXCEEDED"));
    }

    @Test
    void closedCoursesRejectEnrollment() throws Exception {
        long id = simpleCourse("CSE204", 5);
        mvc.perform(patch("/api/courses/" + id + "/status").header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CLOSED\"}"))
                .andExpect(status().isOk());
        enroll(aliceToken, id).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COURSE_NOT_OPEN"));
    }

    // ---------- grades, roster, transcript ----------

    @Test
    void onlyTheCoursesOwnInstructorCanGradeOrSeeTheRoster() throws Exception {
        long id = simpleCourse("CSE205", 5);
        long enrollment = enrollmentId(enroll(aliceToken, id));
        mvc.perform(put("/api/enrollments/" + enrollment + "/grade").header("Authorization", bearer(otherInstructorToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"grade\":\"A\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/courses/" + id + "/roster").header("Authorization", bearer(otherInstructorToken)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/courses/" + id + "/roster").header("Authorization", bearer(instructorToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].email").value("alice@test.dev"));
        mvc.perform(delete("/api/enrollments/" + enrollment).header("Authorization", bearer(bobToken)))
                .andExpect(status().isForbidden());
    }

    @Test
    void transcriptShowsCreditWeightedGpa() throws Exception {
        long four = createCourse(course("PHY101", 4, 5, List.of("MONDAY"), "09:00", "12:00", List.of()));
        long two = createCourse(course("ART101", 2, 5, List.of("TUESDAY"), "09:00", "11:00", List.of()));
        for (Object[] pair : new Object[][] {{four, "A"}, {two, "C"}}) {
            long e = enrollmentId(enroll(aliceToken, (Long) pair[0]));
            mvc.perform(put("/api/enrollments/" + e + "/grade").header("Authorization", bearer(instructorToken))
                    .contentType(MediaType.APPLICATION_JSON).content("{\"grade\":\"" + pair[1] + "\"}"));
        }
        // (4 x 4.0 + 2 x 2.0) / 6 = 3.33
        mvc.perform(get("/api/me/transcript").header("Authorization", bearer(aliceToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gpa").value(3.33))
                .andExpect(jsonPath("$.creditsEarned").value(6));
    }

    @Test
    void courseWithEnrollmentsCannotBeDeleted() throws Exception {
        long id = simpleCourse("CSE206", 5);
        enroll(aliceToken, id);
        mvc.perform(delete("/api/courses/" + id).header("Authorization", bearer(adminToken)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COURSE_HAS_ENROLLMENTS"));
    }

    @Test
    void unknownCourseIs404() throws Exception {
        mvc.perform(get("/api/courses/987654")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}
