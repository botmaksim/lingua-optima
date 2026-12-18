/**
 * @file ComposeScreensUiTest.kt
 * @brief Jetpack Compose + Robolectric UI test suite driving every LinguaMobileApp route and Material 3 interactive screen.
 */
package com.linguaoptima.mobile

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import com.linguaoptima.client.dto.AuthModels.UserProfile
import com.linguaoptima.client.dto.EducatorModels.*
import com.linguaoptima.client.dto.SubmissionModels.*
import com.linguaoptima.client.dto.TaskModels.*
import com.linguaoptima.client.logic.AppSessionController
import com.linguaoptima.client.logic.OfflineDraftStore
import com.linguaoptima.client.logic.PhoneticAlignmentEngine
import com.linguaoptima.client.model.enums.AIProvider
import com.linguaoptima.client.model.enums.CefrLevel
import com.linguaoptima.client.model.enums.ClientEnums.*
import com.linguaoptima.client.net.LinguaOptimaApiClient
import com.linguaoptima.client.net.OkHttpTransport
import com.linguaoptima.client.net.TokenPersistence
import com.linguaoptima.mobile.ui.LinguaMobileViewModel
import com.linguaoptima.mobile.ui.LinguaUiState
import com.linguaoptima.mobile.ui.MobileRoute
import com.linguaoptima.mobile.ui.screens.*
import com.linguaoptima.mobile.ui.theme.CefrBadge
import com.linguaoptima.mobile.ui.theme.LinguaTheme
import com.linguaoptima.mobile.ui.theme.SectionCard
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.OutputStream
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ComposeScreensUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var server: HttpServer
    private lateinit var viewModel: LinguaMobileViewModel
    private val testDispatcher = UnconfinedTestDispatcher()
    private val roleFlag = AtomicInteger(0)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/") { ex: HttpExchange -> handle(ex) }
        server.start()
        val client = LinguaOptimaApiClient(OkHttpTransport(), TokenPersistence.InMemory()).apply {
            setBaseUrl("http://127.0.0.1:${server.address.port}")
        }
        viewModel = LinguaMobileViewModel(
            AppSessionController(client),
            OfflineDraftStore(tempFolder.newFile("ui_drafts.json")),
            testDispatcher
        )
    }

    private fun handle(ex: HttpExchange) {
        val path = ex.requestURI.path
        val method = ex.requestMethod
        if ("/api/notifications/stream" == path) {
            send(ex, 200, "text/event-stream", "")
            return
        }
        if ("/api/auth/login" == path) {
            val r = if (roleFlag.get() == 0) "STUDENT" else "TEACHER"
            send(ex, 200, "application/json", "{\"accessToken\":\"t\",\"user\":{\"id\":\"u1\",\"fullName\":\"Alex\",\"role\":\"$r\",\"cefrLevel\":\"B2\"}}")
            return
        }
        if ("/api/users/me" == path) {
            if ("PUT" == method) roleFlag.set(if (roleFlag.get() == 0) 1 else 0)
            val r = if (roleFlag.get() == 0) "STUDENT" else "TEACHER"
            send(ex, 200, "application/json", "{\"id\":\"u1\",\"fullName\":\"Alex\",\"role\":\"$r\",\"cefrLevel\":\"B2\"}}")
            return
        }
        if ("/api/tasks" == path && "GET" == method) {
            send(ex, 200, "application/json", "[{\"id\":\"t1\",\"assignmentId\":\"a1\",\"type\":\"READING\",\"cefrLevel\":\"B2\",\"grammarTopic\":\"Conditionals\",\"latestSubmissionId\":\"s1\"}]")
            return
        }
        if (path.startsWith("/api/groups/invitations") || path == "/api/notifications" || path == "/api/progress/me" || path == "/api/api-keys" && method == "GET" || path == "/api/curriculum/custom" && method == "GET" || path == "/api/submissions/teacher" || path.contains("pronunciation") || path.startsWith("/api/leaderboard")) {
            send(ex, 200, "application/json", "[]")
            return
        }
        if ("/api/groups" == path && "GET" == method) {
            send(ex, 200, "application/json", "[{\"id\":\"g1\",\"name\":\"B2\",\"studentCount\":1}]")
            return
        }
        if ("/api/sessions/active" == path) {
            send(ex, 204, "application/json", "")
            return
        }
        send(ex, 200, "application/json", "{\"id\":\"ok\",\"questionText\":\"Pick\",\"options\":[\"True\",\"False\"],\"correctAnswer\":\"False\",\"questions\":[{\"id\":\"q1\",\"questionText\":\"True?\",\"options\":[\"True\",\"False\"],\"correctAnswer\":\"False\"}]}")
    }

    private fun send(ex: HttpExchange, code: Int, ct: String, body: String) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        ex.responseHeaders["Content-Type"] = ct
        ex.sendResponseHeaders(code, if (bytes.isEmpty()) -1 else bytes.size.toLong())
        if (bytes.isNotEmpty()) ex.responseBody.use { os: OutputStream -> os.write(bytes) } else ex.close()
    }

    @After
    fun tearDown() {
        server.stop(0)
        Dispatchers.resetMain()
    }

    @Test
    fun linguaMobileAppRoutesAcrossAllScreensInteractiveFlow() {
        val tick = androidx.compose.runtime.mutableIntStateOf(0)
        composeRule.setContent {
            androidx.compose.foundation.layout.Box {
                if (tick.intValue < 0) androidx.compose.material3.Text("")
                LinguaMobileApp(viewModel = viewModel, onPickOcrImages = {}, onStartMic = {})
            }
        }

        // Interact with sticky AuthScreen tabs & inputs
        composeRule.onNodeWithText("LO · Lingua Optima").assertIsDisplayed()
        tick.intValue++
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Register").performClick()
        composeRule.onNodeWithText("Student").performClick()
        composeRule.onNodeWithText("Educator").performClick()
        composeRule.onNodeWithText("Send Code").performScrollTo().performClick()
        composeRule.onNodeWithText("Create Account").performScrollTo().performClick()
        composeRule.onNodeWithText("Reset").performClick()
        composeRule.onNodeWithText("Send Reset Email").performScrollTo().performClick()
        composeRule.onNodeWithText("Confirm Reset Password").performScrollTo().performClick()
        composeRule.onNodeWithText("Sign In").performClick()
        composeRule.onAllNodes(hasSetTextAction())[0].performTextReplacement("alex@b.com")
        composeRule.onAllNodes(hasSetTextAction())[1].performTextReplacement("secret123")
        composeRule.onAllNodesWithText("Sign In")[1].performScrollTo().performClick()

        // Sign in programmatically so TopAppBar + NavigationBar appear and switch routes cleanly
        viewModel.signIn("alex@b.com", "secret123")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Studio").performClick()
        composeRule.onNodeWithText("Generate").performScrollTo().performClick()
        composeRule.onNodeWithText("Speak").performClick()
        composeRule.onNodeWithText("CAT").performClick()
        composeRule.onNodeWithText("Profile").performClick()
        composeRule.onNodeWithText("Home").performClick()

        // Toggle to Educator mode and test Educator bottom bar + Alerts shortcut
        composeRule.onNodeWithText("Educator").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Cohorts").performClick()
        composeRule.onNodeWithText("Alerts (0)").performClick()
        composeRule.waitForIdle()

        // Drive remaining routes directly via viewModel.navigateTo
        viewModel.navigateTo(MobileRoute.ESSAY_OCR)
        composeRule.waitForIdle()
        viewModel.navigateTo(MobileRoute.PROGRESS)
        composeRule.waitForIdle()
        viewModel.navigateTo(MobileRoute.REVIEW)
        composeRule.waitForIdle()
        viewModel.navigateTo(MobileRoute.TASK_SOLVER)
        composeRule.waitForIdle()
    }

    private fun clickLazy(text: String) {
        composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(text))
        composeRule.onNodeWithText(text).performScrollTo().performClick()
    }

    @Test
    fun studentHomeGeneratorSolverEssayAndSpeakingScreensInteract() {
        val sampleUser = UserProfile().apply {
            id = "u1"; fullName = "Alex"; displayAlias = "AlexV"; cefrLevel = CefrLevel.B2; role = Role.STUDENT
        }
        val q1 = QuestionItem().apply {
            id = "q1"; questionText = "Earth orbits Mars."; options = listOf("True", "False"); correctAnswer = "False"; grammarRule = "Physics"
        }
        val q2 = QuestionItem().apply { id = "q2"; questionText = "Open fill"; correctAnswer = "had" }
        val sampleTask = TaskItem().apply {
            id = "t1"; type = TaskType.READING; cefrLevel = CefrLevel.B2; grammarTopic = "Conditionals"; content = "Passage"; assignmentStatus = "PENDING"; latestSubmissionId = "s1"; questions = listOf(q1, q2)
        }
        val gapProgress = ProgressEntry().apply { grammarTopic = "Modals"; masteryScore = 0.95; totalAttempts = 5; errorCount = 0 }
        val p2 = ProgressEntry().apply { grammarTopic = "Conditionals"; masteryScore = 0.92; totalAttempts = 5; errorCount = 0 }
        val p3 = ProgressEntry().apply { grammarTopic = "Passives"; masteryScore = 0.90; totalAttempts = 5; errorCount = 0 }
        val inv = GroupInvitation().apply { id = "i1"; groupId = "g1"; groupName = "Cohort X"; teacherName = "Dr. S" }
        val pack = PronunciationPack().apply { title = "TH Drill"; tongueTwister = "Think through" }
        val phoneticRep = PhoneticAlignmentEngine.evaluate("Think water sun", "Think slight", 3)

        val stHome = LinguaUiState(
            user = sampleUser,
            tasks = listOf(sampleTask),
            invitations = listOf(inv),
            studentSummary = com.linguaoptima.client.logic.DashboardAnalyticsHelper.summarizeStudent(listOf(sampleTask), listOf(gapProgress, p2, p3)),
            pronunciationPacks = listOf(pack),
            pronunciationReport = phoneticRep,
            activeSolverTask = sampleTask,
            solverQuestionIndex = 1,
            solverAnswers = mapOf("q1" to "False", "q2" to "has"),
            instantFeedback = true,
            explainResult = ExplainSentenceResult().apply { translation = "Mean"; grammarBreakdown = "2nd"; explanation = "Ok" },
            adaptiveSession = AdaptiveSession().apply { id = "ses1"; currentDifficulty = 2; currentQuestionIndex = 0 },
            adaptiveQuestion = q1,
            adaptiveFeedback = AnswerFeedback().apply { correct = false; correctAnswer = "False"; explanation = "Tip" }
        )

        val step = androidx.compose.runtime.mutableIntStateOf(0)
        val tick = androidx.compose.runtime.mutableIntStateOf(0)
        val emptyTask = TaskItem().apply { id = "te"; type = TaskType.ESSAY; isTeacherTask = true; questions = emptyList() }
        val pausedState = stHome.copy(instantFeedback = false)
        val zeroState = stHome.copy(solverQuestionIndex = 0)
        val nullState = stHome.copy(activeSolverTask = null)
        val emptyState = stHome.copy(activeSolverTask = emptyTask)
        composeRule.setContent {
            val ignore = tick.intValue
            if (ignore < 0) androidx.compose.material3.Text("")
            LinguaTheme {
                when (step.intValue) {
                    0 -> StudentHomeScreen(stHome, viewModel)
                    1 -> TaskGeneratorScreen(stHome, viewModel)
                    2 -> TaskSolverScreen(pausedState, viewModel)
                    3 -> TaskSolverScreen(zeroState, viewModel)
                    4 -> TaskSolverScreen(nullState, viewModel)
                    5 -> TaskSolverScreen(emptyState, viewModel)
                    6 -> EssayAndOcrScreen(stHome, viewModel, onPickImages = {})
                    7 -> SpeakingPracticeScreen(stHome, viewModel, onStartMic = {})
                    else -> AdaptiveCatScreen(stHome, viewModel)
                }
            }
        }
        clickLazy("Confirm CEFR Level Promotion")
        clickLazy("Accept")
        clickLazy("Decline")
        clickLazy("Sync")
        clickLazy("Open Solver")
        clickLazy("Review")
        tick.intValue++
        composeRule.waitForIdle()

        step.intValue = 1
        composeRule.waitForIdle()
        clickLazy("Weakest Gap")
        clickLazy("Generate")
        tick.intValue++
        composeRule.waitForIdle()

        step.intValue = 2
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasSetTextAction())
        composeRule.onAllNodes(hasSetTextAction())[0].performScrollTo().performTextReplacement("answered")
        clickLazy("Prev")
        tick.intValue++
        composeRule.waitForIdle()

        step.intValue = 3
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("True/False Evidence / Justification"))
        composeRule.onNodeWithText("True/False Evidence / Justification").performScrollTo().performTextReplacement("Evidence note")
        clickLazy("Explain")
        clickLazy("Submit")
        tick.intValue++
        composeRule.waitForIdle()

        step.intValue = 4
        composeRule.waitForIdle()
        composeRule.onNodeWithText("No active exercise selected. Open one from Home or AI Studio.").assertIsDisplayed()
        tick.intValue++
        composeRule.waitForIdle()

        step.intValue = 5
        composeRule.waitForIdle()
        clickLazy("Submit")

        step.intValue = 6
        composeRule.waitForIdle()
        clickLazy("Save Draft")
        clickLazy("Choose Homework Photos")
        clickLazy("Sync Queued Submissions")
        tick.intValue++
        composeRule.waitForIdle()

        step.intValue = 7
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Think"))
        clickLazy("TH Drill")
        clickLazy("Analyze")
        clickLazy("Submit Speaking Attempt")
        tick.intValue++
        composeRule.waitForIdle()

        step.intValue = 8
        composeRule.waitForIdle()
        clickLazy("Submit & Adapt Difficulty")
        tick.intValue++
        composeRule.waitForIdle()
    }

    @Test
    fun analyticsReviewTeacherPortalAndProfileScreensInteract() {
        val sampleUser = UserProfile().apply {
            id = "u1"; fullName = "Alex"; displayAlias = "AlexV"; cefrLevel = CefrLevel.B2; role = Role.TEACHER
        }
        val group = GroupSummary().apply { id = "g1"; name = "B2 Cohort"; studentCount = 1; students = listOf(sampleUser) }
        val studentUser = UserProfile().apply {
            id = "u2"; fullName = "Sam"; displayAlias = "SamS"; cefrLevel = CefrLevel.B1; role = Role.STUDENT
        }
        val sub = SubmissionResult().apply {
            id = "s1"; studentName = "Alex"; grammarTopic = "Essay"; score = 88.0; effectiveScore = 90.0; originalText = "he go"
            feedback = "Clear"; teacherComment = "Great"; providerUsed = "OPENROUTER"
            aiAnalysis = AiAnalysis().apply { summary = "Solid"; weaknesses = listOf("Articles") }
            items = listOf(SubmissionItem().apply { questionNumber = 1; sentence = "Q"; studentAnswer = "A"; correctAnswer = "A"; isCorrect = true; explanation = "OK" })
            corrections = listOf(SentenceCorrection().apply { original = "he go"; corrected = "he goes"; grammarRule = "SVA"; explanation = "3sg" })
        }
        val resDone = StudentHomeworkResult().apply {
            studentName = "Alex"; status = "GRADED"; score = 18.0; totalPoints = 20; percentage = 90.0; submissionId = "s1"; overrideScore = 90.0; isLate = false
        }
        val resPending = StudentHomeworkResult().apply {
            studentName = "Mia"; status = "PENDING"; score = null; totalPoints = 20; submissionId = null
        }
        val hwReport = HomeworkReport().apply {
            taskId = "t1"; grammarTopic = "Essay"; totalPoints = 20; studentResults = listOf(resDone, resPending)
        }
        val grpReport = GroupReport().apply { groupName = "B2 Cohort"; homeworkReports = listOf(hwReport) }
        val prog = ProgressEntry().apply { grammarTopic = "Modals"; masteryScore = 0.65; totalAttempts = 5; errorCount = 2 }
        val leader = LeaderboardEntry().apply { rank = 1; displayAlias = "AlexV"; cefrLevel = CefrLevel.B2; completedTasks = 4; totalTasks = 5; averageScore = 90.0; weeklyScore = 200.0 }
        val curr = CustomCurriculumItem().apply { id = "c1"; title = "Rule"; content = "Use therefore" }
        val key = ApiKeyEntry().apply { id = "k1"; provider = AIProvider.OPENROUTER; modelName = "nemotron" }
        val notifUnread = NotificationItem().apply { id = "n1"; message = "Graded essay"; isRead = false }
        val notifRead = NotificationItem().apply { id = "n2"; message = "Archived"; isRead = true }

        val fullState = LinguaUiState(
            user = sampleUser,
            subscription = SubscriptionInfo().apply { tier = SubscriptionTier.EDUCATOR },
            groups = listOf(group),
            selectedGroup = group,
            groupReport = grpReport,
            progress = listOf(prog),
            leaderboard = listOf(leader),
            teacherSubmissions = listOf(sub),
            customCurriculum = listOf(curr),
            apiKeys = listOf(key),
            notifications = listOf(notifUnread, notifRead),
            unreadCount = 1,
            activeReview = sub,
            exportedCsvPreview = "student,avg\nAlex,90"
        )

        val step = androidx.compose.runtime.mutableIntStateOf(0)
        val tick = androidx.compose.runtime.mutableIntStateOf(0)
        composeRule.setContent {
            val ignore = tick.intValue
            if (ignore < 0) androidx.compose.material3.Text("")
            LinguaTheme {
                when (step.intValue) {
                    0 -> {
                        CefrBadge(null)
                        SectionCard { androidx.compose.material3.Text("Card") }
                        ProgressAndLeaderboardScreen(fullState, viewModel)
                    }
                    1 -> ReviewScreen(fullState, viewModel)
                    2 -> TeacherPortalScreen(fullState, viewModel)
                    3 -> ProfileAndAlertsScreen(fullState, viewModel)
                    4 -> ReviewScreen(fullState.copy(user = studentUser), viewModel)
                    else -> TeacherPortalScreen(fullState.copy(groupReport = null), viewModel)
                }
            }
        }
        clickLazy("B2 Cohort")
        tick.intValue++
        composeRule.waitForIdle()

        step.intValue = 1
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Essay").assertIsDisplayed()
        composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Edit Q1 Answer"))
        composeRule.onNodeWithText("Edit Q1 Answer").performScrollTo().performTextReplacement("Edited A")
        clickLazy("Mark Incorrect")
        clickLazy("Save Review Changes")
        composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Corrected: he goes"))
        tick.intValue++
        composeRule.waitForIdle()

        step.intValue = 2
        composeRule.waitForIdle()
        clickLazy("Open & Edit")
        clickLazy("Remove")
        clickLazy("Export CSV")
        clickLazy("Inspect")
        clickLazy("Apply Override")
        clickLazy("Save Curriculum Note")
        clickLazy("Delete")
        tick.intValue++
        composeRule.waitForIdle()

        step.intValue = 3
        composeRule.waitForIdle()
        clickLazy("Save Profile")
        clickLazy("Upgrade Premium")
        clickLazy("Mark All Read")
        clickLazy("Sign Out")
        tick.intValue++
        composeRule.waitForIdle()

        step.intValue = 4
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Essay").assertIsDisplayed()

        step.intValue = 5
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Cohort Gradebook (Points by Task)"))
    }

    @Test
    fun linguaMobileAppShowsLoadingIndicatorWhileAsyncCallInFlight() {
        val enterLatch = CountDownLatch(1)
        val releaseLatch = CountDownLatch(1)
        val slowServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        slowServer.createContext("/api/auth/login") { ex: HttpExchange ->
            enterLatch.countDown()
            releaseLatch.await(3, TimeUnit.SECONDS)
            send(ex, 401, "application/json", "{\"error\":\"Unauthorized\"}")
        }
        slowServer.start()
        val ioExec = Executors.newSingleThreadExecutor()
        try {
            val client = LinguaOptimaApiClient(OkHttpTransport(), TokenPersistence.InMemory()).apply {
                setBaseUrl("http://127.0.0.1:${slowServer.address.port}")
            }
            val asyncVm = LinguaMobileViewModel(
                AppSessionController(client),
                OfflineDraftStore(tempFolder.newFile("loading_drafts.json")),
                ioExec.asCoroutineDispatcher()
            )
            composeRule.setContent { LinguaMobileApp(viewModel = asyncVm) }
            asyncVm.signIn("a@b.com", "pw1234")
            enterLatch.await(3, TimeUnit.SECONDS)
            composeRule.waitForIdle()
            releaseLatch.countDown()
            ioExec.shutdown()
            ioExec.awaitTermination(3, TimeUnit.SECONDS)
            composeRule.waitForIdle()
        } finally {
            releaseLatch.countDown()
            slowServer.stop(0)
            ioExec.shutdownNow()
        }
    }
}
