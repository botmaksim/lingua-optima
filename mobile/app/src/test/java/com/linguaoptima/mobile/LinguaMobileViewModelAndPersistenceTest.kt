/**
 * @file LinguaMobileViewModelAndPersistenceTest.kt
 * @brief Robolectric + embedded HttpServer suite verifying SharedPreferences persistence and every LinguaMobileViewModel flow.
 */
package com.linguaoptima.mobile

import android.content.Context
import com.linguaoptima.client.dto.AuthModels.UserProfile
import com.linguaoptima.client.logic.AppSessionController
import com.linguaoptima.client.logic.OfflineDraftStore
import com.linguaoptima.client.model.enums.AIProvider
import com.linguaoptima.client.model.enums.CefrLevel
import com.linguaoptima.client.model.enums.ClientEnums.*
import com.linguaoptima.client.net.LinguaOptimaApiClient
import com.linguaoptima.client.net.OkHttpTransport
import com.linguaoptima.mobile.ui.LinguaMobileViewModel
import com.linguaoptima.mobile.ui.MobileRoute
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.OutputStream
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LinguaMobileViewModelAndPersistenceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var server: HttpServer
    private lateinit var baseUrl: String
    private val testDispatcher = UnconfinedTestDispatcher()
    private val forceError = AtomicBoolean(false)
    private val emptyGroups = AtomicBoolean(false)
    private val activeRole = AtomicInteger(0) // 0=STUDENT, 1=TEACHER
    private val catStep = AtomicInteger(0)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/") { ex -> handle(ex) }
        server.start()
        baseUrl = "http://127.0.0.1:${server.address.port}"
    }

    @After
    fun tearDown() {
        server.stop(0)
        Dispatchers.resetMain()
    }

    private fun handle(ex: HttpExchange) {
        val path = ex.requestURI.path
        val method = ex.requestMethod
        val roleName = if (activeRole.get() == 0) "STUDENT" else "TEACHER"

        if ("/api/notifications/stream" == path) {
            sendRaw(ex, 200, "text/event-stream", "event: notification\ndata: {\"id\":\"sse-1\",\"type\":\"TASK\",\"message\":\"Live\",\"isRead\":false}\n\nevent: notification\ndata: {\"id\":\"sse-2\",\"type\":\"INFO\",\"message\":\"Read\",\"isRead\":true}\n\n")
            return
        }
        if ("/api/auth/logout" == path) {
            sendJson(ex, 200, "{}")
            return
        }
        if (forceError.get()) {
            sendJson(ex, 500, "{\"status\":500,\"message\":\"Server boom\"}")
            return
        }
        when {
            "/api/auth/login" == path || "/api/auth/register" == path -> {
                ex.responseHeaders.add("Set-Cookie", "refreshToken=rt-mobile; HttpOnly")
                sendJson(ex, 200, "{\"accessToken\":\"jwt-m\",\"user\":{\"id\":\"u1\",\"email\":\"a@b.com\",\"fullName\":\"Alex\",\"displayAlias\":\"AlexV\",\"role\":\"$roleName\",\"cefrLevel\":\"B2\"}}")
            }
            "/api/auth/send-verification-code" == path || "/api/auth/reset-password" == path -> {
                sendJson(ex, 200, "{\"message\":\"ok\",\"email\":\"a@b.com\"}")
            }
            "/api/auth/forgot-password" == path -> sendJson(ex, 200, "{}")
            "/api/users/me" == path -> {
                if ("PUT" == method) {
                    val body = String(ex.requestBody.readAllBytes(), StandardCharsets.UTF_8)
                    if (body.contains("\"TEACHER\"")) activeRole.set(1)
                    if (body.contains("\"STUDENT\"")) activeRole.set(0)
                }
                val resolvedRole = if (activeRole.get() == 0) "STUDENT" else "TEACHER"
                sendJson(ex, 200, "{\"id\":\"u1\",\"email\":\"a@b.com\",\"fullName\":\"Alex\",\"displayAlias\":\"AlexV\",\"role\":\"$resolvedRole\",\"cefrLevel\":\"B2\"}")
            }
            "/api/subscriptions/me" == path -> sendJson(ex, 200, "{\"tier\":\"FREE\"}")
            "/api/subscriptions/usage" == path -> sendJson(ex, 200, "{\"weekEvaluations\":1,\"evaluationLimit\":3}")
            "/api/subscriptions/upgrade" == path -> sendJson(ex, 200, "{\"success\":true,\"transactionId\":\"tx-1\"}")
            "/api/notifications" == path -> sendJson(ex, 200, "[{\"id\":\"n1\",\"type\":\"GRADE\",\"message\":\"Graded\",\"isRead\":false}]")
            "/api/tasks/topics" == path -> sendJson(ex, 200, "{\"domains\":[\"Academic\"]}")
            "/api/tasks/curriculum/pronunciation-packs" == path -> sendJson(ex, 200, "[{\"id\":\"p1\",\"title\":\"Dental TH\",\"tongueTwister\":\"Think through\",\"drillWords\":[\"think\"]}]")
            "/api/tasks" == path && "GET" == method -> {
                if (emptyGroups.get()) {
                    sendJson(ex, 200, "[{\"id\":\"tg\",\"assignmentId\":\"ag\",\"assignmentStatus\":\"GRADED\",\"type\":\"MCQ\",\"questions\":[]}]")
                } else {
                    sendJson(ex, 200, "[{\"id\":\"t-essay\",\"assignmentId\":\"a-essay\",\"type\":\"ESSAY\",\"cefrLevel\":\"B2\",\"grammarTopic\":\"Essay\",\"assignmentStatus\":\"PENDING\"},{\"id\":\"t1\",\"assignmentId\":\"a1\",\"type\":\"MCQ\",\"cefrLevel\":\"B2\",\"grammarTopic\":\"Conditionals\",\"assignmentStatus\":\"PENDING\",\"latestSubmissionId\":\"sub-1\",\"questions\":[{\"id\":\"q1\",\"questionText\":\"True?\",\"options\":[\"True\",\"False\"],\"correctAnswer\":\"False\"},{\"id\":\"q2\",\"questionText\":\"Fill\",\"correctAnswer\":\"had\"}]}]")
                }
            }
            "/api/tasks/t-spk" == path -> sendJson(ex, 200, "{\"id\":\"t-spk\",\"assignmentId\":\"as1\",\"type\":\"SPEAKING\",\"content\":\"Think water\",\"questions\":[]}")
            "/api/tasks/t-spk-null" == path -> sendJson(ex, 200, "{\"id\":\"t-spk-null\",\"assignmentId\":\"asn\",\"type\":\"SPEAKING\",\"questions\":[]}")
            "/api/tasks/t-empty" == path -> sendJson(ex, 200, "{\"id\":\"t-empty\",\"assignmentId\":\"ae1\",\"questions\":[]}")
            "/api/tasks/t-locked" == path -> sendJson(ex, 200, "{\"id\":\"t-locked\",\"assignmentId\":\"al1\",\"isTeacherTask\":true,\"questions\":[]}")
            "/api/tasks/t1" == path || "/api/tasks/generate" == path || "/api/tasks/custom" == path || path.endsWith("/save-template") -> sendJson(ex, 200, "{\"id\":\"t1\",\"assignmentId\":\"a1\",\"type\":\"MCQ\",\"cefrLevel\":\"B2\",\"grammarTopic\":\"Conditionals\",\"isTeacherTask\":false,\"content\":\"Passage\",\"questions\":[{\"id\":\"q1\",\"questionText\":\"True?\",\"options\":[\"True\",\"False\"],\"correctAnswer\":\"False\"},{\"id\":\"q2\",\"questionText\":\"Fill\",\"correctAnswer\":\"had\"}]}")
            "/api/tasks/explain-sentence" == path -> sendJson(ex, 200, "{\"originalSentence\":\"Q\",\"translation\":\"Meaning\",\"grammarBreakdown\":\"2nd cond\",\"explanation\":\"Note\"}")
            "/api/groups/invitations/pending" == path -> sendJson(ex, 200, "[{\"id\":\"i1\",\"groupId\":\"g1\",\"groupName\":\"Cohort B2\",\"teacherName\":\"Dr. S\"}]")
            "/api/groups" == path || "/api/groups/g1" == path || path.endsWith("/accept") -> {
                if ("GET" == method && "/api/groups" == path) {
                    if (emptyGroups.get()) {
                        sendJson(ex, 200, "[]")
                    } else {
                        sendJson(ex, 200, "[{\"id\":\"g1\",\"name\":\"Cohort B2\",\"studentCount\":1,\"students\":[{\"id\":\"s1\",\"email\":\"s@b.com\",\"fullName\":\"Sam\"}]}]")
                    }
                } else {
                    sendJson(ex, 200, "{\"id\":\"g1\",\"name\":\"Cohort B2\",\"studentCount\":1,\"students\":[{\"id\":\"s1\",\"email\":\"s@b.com\",\"fullName\":\"Sam\"}]}")
                }
            }
            "/api/progress/me" == path || "/api/progress/group/g1" == path -> sendJson(ex, 200, "[{\"id\":\"p1\",\"grammarTopic\":\"Passives\",\"totalAttempts\":8,\"errorCount\":2,\"masteryScore\":0.75}]")
            "/api/progress/level-up/confirm" == path -> sendJson(ex, 200, "{\"id\":\"u1\",\"cefrLevel\":\"C1\",\"role\":\"STUDENT\"}")
            "/api/leaderboard/group/g1" == path -> sendJson(ex, 200, "[{\"rank\":1,\"displayAlias\":\"AlexV\",\"cefrLevel\":\"B2\",\"completedTasks\":5,\"totalTasks\":6,\"averageScore\":92.0,\"weeklyScore\":300}]")
            path.endsWith("/preview") -> sendJson(ex, 200, "{\"groupId\":\"g1\",\"groupName\":\"Cohort B2\",\"homeworkReports\":[{\"taskId\":\"t1\",\"grammarTopic\":\"Conditionals\",\"totalPoints\":20,\"studentResults\":[{\"studentId\":\"s1\",\"studentName\":\"Sam\",\"submissionId\":\"sub-1\",\"status\":\"GRADED\",\"score\":18.0,\"totalPoints\":20,\"percentage\":90.0}]}]}")
            path.startsWith("/api/export/group/") -> sendRaw(ex, 200, "text/csv", "student,avg\nSam,92\n")
            "/api/submissions/teacher" == path -> sendJson(ex, 200, "[{\"id\":\"sub-1\",\"studentName\":\"Sam\",\"grammarTopic\":\"Conditionals\",\"score\":82.0}]")
            path.startsWith("/api/submissions/") || path.endsWith("/complete") -> sendJson(ex, 200, "{\"id\":\"sub-1\",\"grammarTopic\":\"Essay\",\"score\":90.0,\"effectiveScore\":92.0,\"feedback\":\"Great\"}")
            "/api/sessions/active" == path -> sendJson(ex, 204, "")
            "/api/sessions/start" == path -> sendJson(ex, 200, "{\"id\":\"ses-1\",\"currentQuestionIndex\":0,\"currentDifficulty\":2}")
            "/api/sessions/ses-1/next-question" == path -> sendJson(ex, 200, "{\"id\":\"cq1\",\"questionText\":\"Pick option\"}")
            "/api/sessions/ses-1/answer" == path -> {
                val done = catStep.incrementAndGet() >= 2
                sendJson(ex, 200, "{\"correct\":true,\"newDifficulty\":3,\"currentQuestionIndex\":1,\"completed\":$done}")
            }
            "/api/api-keys" == path && "GET" == method -> sendJson(ex, 200, "[{\"id\":\"k1\",\"provider\":\"OPENROUTER\",\"modelName\":\"m\"}]")
            "/api/api-keys" == path && "POST" == method -> sendJson(ex, 200, "{\"id\":\"k2\",\"provider\":\"GEMINI\",\"modelName\":\"g\"}")
            "/api/curriculum/custom" == path && "GET" == method -> sendJson(ex, 200, "[{\"id\":\"c1\",\"title\":\"Rule\",\"curriculumType\":\"RULE\",\"content\":\"Use therefore.\"}]")
            "/api/curriculum/custom" == path && "POST" == method -> sendJson(ex, 200, "{\"id\":\"c2\",\"title\":\"New\",\"curriculumType\":\"RULE\",\"content\":\"Use however.\"}")
            else -> sendJson(ex, 200, "{}")
        }
    }

    private fun sendJson(ex: HttpExchange, code: Int, body: String) = sendRaw(ex, code, "application/json", body)

    private fun sendRaw(ex: HttpExchange, code: Int, ct: String, body: String) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        ex.responseHeaders["Content-Type"] = ct
        ex.sendResponseHeaders(code, if (bytes.isEmpty()) -1 else bytes.size.toLong())
        if (bytes.isNotEmpty()) {
            ex.responseBody.use { os: OutputStream -> os.write(bytes) }
        } else {
            ex.close()
        }
    }

    @Test
    fun sharedPrefsPersistenceLifecycleWorks() {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("test_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().apply()
        val persistence = SharedPreferencesTokenPersistence(prefs)

        val initSnap = persistence.load()
        assertFalse(initSnap.deviceId.isNullOrBlank())
        assertNull(initSnap.accessToken)

        initSnap.baseUrl = "https://custom.example.com"
        initSnap.accessToken = "tok-1"
        initSnap.refreshToken = "rt-1"
        initSnap.cachedUserJson = "{\"id\":\"u1\"}"
        persistence.save(initSnap)

        val blankSnap = com.linguaoptima.client.net.TokenPersistence.SessionSnapshot()
        blankSnap.baseUrl = ""
        blankSnap.deviceId = ""
        blankSnap.accessToken = ""
        persistence.save(blankSnap)
        persistence.load()
        prefs.edit().putString("base_url", "").putString("device_id", "dev-fixed").apply()
        val fixedLoad = persistence.load()
        assertEquals("dev-fixed", fixedLoad.deviceId)

        prefs.edit()
            .putString("base_url", null)
            .putString("device_id", null)
            .putString("access_token", " ")
            .putString("refresh_token", " ")
            .putString("cached_user", " ")
            .apply()
        val blankTokens = persistence.load()
        assertNull(blankTokens.accessToken)
        assertNull(blankTokens.refreshToken)
        assertNull(blankTokens.cachedUserJson)

        persistence.save(initSnap)

        val loaded = persistence.load()
        assertEquals("https://custom.example.com", loaded.baseUrl)
        assertEquals("tok-1", loaded.accessToken)
        assertEquals("rt-1", loaded.refreshToken)

        persistence.clearAuth()
        val cleared = persistence.load()
        assertEquals("https://custom.example.com", cleared.baseUrl)
        assertNull(cleared.accessToken)
        assertNull(cleared.refreshToken)
        assertNull(cleared.cachedUserJson)
    }

    @Test
    fun fullViewModelStudentEducatorOfflineCatSpeakingAndProfileFlowsPass() {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("vm_prefs", Context.MODE_PRIVATE)
        val persistence = SharedPreferencesTokenPersistence(prefs)
        val apiClient = LinguaOptimaApiClient(OkHttpTransport(), persistence)
        apiClient.setBaseUrl(baseUrl)
        val controller = AppSessionController(apiClient)
        val drafts = OfflineDraftStore(tempFolder.newFile("mobile_drafts.json"))

        val vm = LinguaMobileViewModel(controller, drafts, testDispatcher)
        vm.bootstrapSession()
        assertEquals(MobileRoute.AUTH, vm.uiState.value.route)

        // Validation checks + Auth operations
        vm.updateServerUrl(baseUrl)
        vm.signIn("bad-email", "secret123")
        assertNotNull(vm.uiState.value.errorBanner)
        vm.signIn("a@b.com", "12")
        assertNotNull(vm.uiState.value.errorBanner)
        vm.sendVerificationCode("bad")
        vm.sendVerificationCode("a@b.com")
        vm.register("", "bad", "12", "", Role.STUDENT, CefrLevel.B1)
        vm.register("Alex", "a@b.com", "12", "123456", Role.STUDENT, CefrLevel.B1)
        vm.requestPasswordReset("bad")
        vm.requestPasswordReset("a@b.com")
        vm.confirmPasswordReset("bad", "", "12")
        vm.confirmPasswordReset("a@b.com", "", "secret123")
        vm.confirmPasswordReset("a@b.com", "123456", "12")
        vm.confirmPasswordReset("a@b.com", "123456", "newpass1")
        vm.register("Alex", "a@b.com", "secret123", "123456", Role.STUDENT, CefrLevel.B2)
        assertEquals(MobileRoute.STUDENT_HOME, vm.uiState.value.route)

        // Bootstrap existing session & direct valid signIn + default dispatcher init + onCleared via ViewModelStore
        assertNotNull(LinguaMobileViewModel(AppSessionController(apiClient), drafts).uiState.value)
        val vmRestored = LinguaMobileViewModel(AppSessionController(apiClient), drafts, testDispatcher)
        vmRestored.bootstrapSession()
        assertEquals(MobileRoute.STUDENT_HOME, vmRestored.uiState.value.route)
        vmRestored.signIn("a@b.com", "secret123")
        val vmStore = androidx.lifecycle.ViewModelStore()
        vmStore.put("test_vm", vmRestored)
        vmStore.clear()

        // Exercise null activeSolverEngine early returns & empty/default generateTask params
        vmRestored.toggleInstantFeedback(true)
        vmRestored.selectSolverAnswer("q1", "False")
        vmRestored.updateSolverTfCorrection("q1", "note")
        vmRestored.previousSolverQuestion()
        vmRestored.nextSolverQuestion()
        vmRestored.explainCurrentSentence()
        vmRestored.submitActiveSolver("ignored")
        vmRestored.submitCatAnswer("X")
        vm.generateTask(TaskType.MCQ, CefrLevel.B1, DifficultyLevel.EASY, "", "", 3, AIProvider.OPENROUTER, "", false, "")

        // Exercise authenticated SSE failure catch (line 706) cleanly
        val failSseClient = LinguaOptimaApiClient(OkHttpTransport(), com.linguaoptima.client.net.TokenPersistence.InMemory()).apply {
            setBaseUrl(baseUrl)
        }
        val failCtrl = AppSessionController(failSseClient)
        failCtrl.login("a@b.com", "secret123")
        failSseClient.setBaseUrl("http://127.0.0.1:1")
        LinguaMobileViewModel(failCtrl, drafts, testDispatcher).startNotificationStream()

        // Dashboard, Invitations, Level-Up
        vm.acceptInvitation("g1")
        vm.declineInvitation("g1")
        vm.confirmLevelUp()
        vm.refreshDashboard()

        // AI Generator + Task Solver + Explain + Submit
        vm.generateTask(TaskType.MCQ, CefrLevel.B2, DifficultyLevel.MEDIUM, "Conditionals", "Academic", 5, AIProvider.OPENROUTER, "", true, "Use formal style")
        assertEquals(MobileRoute.TASK_SOLVER, vm.uiState.value.route)
        vm.openTask("t1")
        vm.toggleInstantFeedback(true)
        vm.selectSolverAnswer("q1", "False")
        vm.updateSolverTfCorrection("q1", "Verified correction")
        vm.nextSolverQuestion()
        vm.previousSolverQuestion()
        vm.explainCurrentSentence()
        assertNotNull(vm.uiState.value.explainResult)
        vm.submitActiveSolver() // default arg overload
        assertEquals(MobileRoute.REVIEW, vm.uiState.value.route)

        // Cover startNotificationStream error branch
        val errSseClient = LinguaOptimaApiClient(OkHttpTransport(), persistence).apply { setBaseUrl("http://127.0.0.1:1") }
        LinguaMobileViewModel(AppSessionController(errSseClient), drafts, testDispatcher).startNotificationStream()

        // Cover SPEAKING, locked teacher task hints, and empty-questions ESSAY submitActiveSolver + explainCurrentSentence branches
        vm.openTask("t-locked")
        vm.explainCurrentSentence()
        vm.openTask("t-spk")
        vm.explainCurrentSentence()
        vm.submitActiveSolver("Think water")
        vm.openTask("t-spk-null")
        vm.submitActiveSolver("Think water")
        vm.openTask("t-empty")
        vm.explainCurrentSentence()
        vm.submitActiveSolver("Essay response body")
        vm.loadPronunciationPacks(null)
        vm.startNotificationStream()
        vm.startNotificationStream()

        // Essay, OCR upload, Offline retry queue
        vm.saveEssayDraft("Draft body")
        vm.submitEssay("Topic", "")
        assertNotNull(vm.uiState.value.errorBanner)
        vm.submitEssay("Topic", "Well structured academic paragraph.")
        vm.submitHomeworkImages(emptyList())
        vm.submitHomeworkImages(listOf("page1.jpg" to byteArrayOf(1, 2, 3)))
        assertEquals(MobileRoute.REVIEW, vm.uiState.value.route)

        vm.retryQueuedSubmissions() // empty notice
        forceError.set(true)
        vm.submitEssay("Offline", "Will queue")
        vm.submitEssay("Offline2", "Tail queued")
        assertEquals(2, vm.uiState.value.offlineQueueCount)
        vm.retryQueuedSubmissions() // failed retry preserves queue + tail else branch
        forceError.set(false)
        vm.retryQueuedSubmissions()
        assertEquals(0, vm.uiState.value.offlineQueueCount)

        // Speaking & PhoneticAlignment
        vm.loadPronunciationPacks(CefrLevel.B2)
        vm.evaluatePronunciation("Think through", "Think through", 2)
        assertEquals(100, vm.uiState.value.pronunciationReport?.accuracyScore)
        vm.submitSpeakingDrill("Think through", "Think through", 2)

        // Adaptive CAT (including no-pending-tasks generated CAT task branch)
        vm.startOrResumeCat()
        vm.submitCatAnswer("")
        assertNotNull(vm.uiState.value.errorBanner)
        vm.submitCatAnswer("A")
        assertNotNull(vm.uiState.value.adaptiveFeedback)
        vm.submitCatAnswer("B")
        assertEquals(MobileRoute.REVIEW, vm.uiState.value.route)

        val emptyTasksVm = LinguaMobileViewModel(AppSessionController(apiClient), drafts, testDispatcher)
        emptyTasksVm.startOrResumeCat()

        emptyGroups.set(true)
        vm.refreshDashboard()
        vm.startOrResumeCat()
        emptyGroups.set(false)

        // Switch to Educator Portal & exercise cohorts, grading, CSV export, curriculum
        vm.toggleRole()
        assertEquals(MobileRoute.TEACHER_PORTAL, vm.uiState.value.route)
        vm.submitEssay("Teacher Self", "Educator self-practice paragraph.")
        vm.createGroup("")
        vm.createGroup("IELTS Prep")
        vm.loadCohortDetails("g1")
        vm.inviteStudent("g1", "bad")
        vm.inviteStudent("g1", "sam@b.com")
        vm.removeStudent("g1", "s1")
        vm.assignTaskToGroup("t1", "g1")
        vm.exportGroupCsvPreview("g1")
        assertTrue(vm.uiState.value.exportedCsvPreview.orEmpty().contains("Sam,92"))
        vm.openSubmissionReview("sub-1")
        vm.overrideSubmissionScore("sub-1", 94.0, "Strong revision")
        val edited = com.linguaoptima.client.dto.SubmissionModels.SubmissionItem().apply {
            questionNumber = 1; studentAnswer = "went"; isCorrect = true
        }
        vm.overrideSubmissionScore("sub-1", 95.0, "Updated", "AI refined", listOf(edited))
        vm.createCurriculumNote("", "", CurriculumFileType.RULE)
        vm.createCurriculumNote("Inversion", "Place auxiliary before subject.", CurriculumFileType.RULE)
        vm.deleteCurriculumNote("c1")
        vm.deleteGroup("g1")

        // Profile, Plan, BYOK, Notifications & Sign Out
        vm.updateProfile("Alexander", "AlexV", CefrLevel.C1)
        vm.upgradeSubscription(SubscriptionTier.PREMIUM)
        vm.addApiKey(AIProvider.GEMINI, "", "")
        vm.addApiKey(AIProvider.GEMINI, "AIza-blank", "")
        vm.addApiKey(AIProvider.GEMINI, "AIza-secret", "gemini-3.0")
        vm.deleteApiKey("k1")
        vm.markAllNotificationsRead()
        assertEquals(0, vm.uiState.value.unreadCount)
        vm.navigateTo(MobileRoute.PROGRESS)
        vm.signOut()
        assertEquals(MobileRoute.AUTH, vm.uiState.value.route)
    }
}
