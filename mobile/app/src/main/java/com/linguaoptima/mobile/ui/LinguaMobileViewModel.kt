/**
 * @file LinguaMobileViewModel.kt
 * @brief Reactive Android ViewModel orchestrating all Lingua Optima workflows via shared-client engines.
 */
package com.linguaoptima.mobile.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.linguaoptima.client.dto.AuthModels.*
import com.linguaoptima.client.dto.EducatorModels.*
import com.linguaoptima.client.dto.SubmissionModels.*
import com.linguaoptima.client.dto.TaskModels.*
import com.linguaoptima.client.logic.*
import com.linguaoptima.client.model.enums.AIProvider
import com.linguaoptima.client.model.enums.CefrLevel
import com.linguaoptima.client.model.enums.ClientEnums.*
import com.linguaoptima.client.net.HttpTransport.MultipartPart
import com.linguaoptima.client.net.HttpTransport.StreamHandle
import com.linguaoptima.client.net.SseNotificationClient
import com.linguaoptima.client.net.TokenPersistence
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MobileRoute {
    AUTH,
    STUDENT_HOME,
    TASK_GENERATOR,
    TASK_SOLVER,
    ESSAY_OCR,
    SPEAKING,
    ADAPTIVE_CAT,
    PROGRESS,
    REVIEW,
    TEACHER_PORTAL,
    PROFILE_ALERTS
}

data class LinguaUiState(
    val route: MobileRoute = MobileRoute.AUTH,
    val serverUrl: String = TokenPersistence.DEFAULT_BASE_URL,
    val loading: Boolean = false,
    val statusBanner: String? = null,
    val errorBanner: String? = null,
    val user: UserProfile? = null,
    val subscription: SubscriptionInfo? = null,
    val usage: UsageInfo? = null,
    val tasks: List<TaskItem> = emptyList(),
    val invitations: List<GroupInvitation> = emptyList(),
    val groups: List<GroupSummary> = emptyList(),
    val progress: List<ProgressEntry> = emptyList(),
    val leaderboard: List<LeaderboardEntry> = emptyList(),
    val selectedGroup: GroupSummary? = null,
    val groupReport: GroupReport? = null,
    val studentSummary: DashboardAnalyticsHelper.StudentSummary? = null,
    val educatorSummary: DashboardAnalyticsHelper.EducatorSummary? = null,
    val topicsCatalog: TopicsCatalog? = null,
    val pronunciationPacks: List<PronunciationPack> = emptyList(),
    val teacherSubmissions: List<SubmissionResult> = emptyList(),
    val customCurriculum: List<CustomCurriculumItem> = emptyList(),
    val apiKeys: List<ApiKeyEntry> = emptyList(),
    val notifications: List<NotificationItem> = emptyList(),
    val unreadCount: Int = 0,
    val activeSolverTask: TaskItem? = null,
    val solverQuestionIndex: Int = 0,
    val solverAnswers: Map<String, String> = emptyMap(),
    val solverTfCorrections: Map<String, String> = emptyMap(),
    val instantFeedback: Boolean = false,
    val explainResult: ExplainSentenceResult? = null,
    val activeReview: SubmissionResult? = null,
    val adaptiveSession: AdaptiveSession? = null,
    val adaptiveQuestion: QuestionItem? = null,
    val adaptiveFeedback: AnswerFeedback? = null,
    val pronunciationReport: PhoneticAlignmentEngine.PronunciationReport? = null,
    val essayDraft: String = "",
    val offlineQueueCount: Int = 0,
    val exportedCsvPreview: String? = null
)

/**
 * @brief ViewModel delegating all validation, phonetics, HTTP REST, SSE, and analytics to shared-client.
 */
class LinguaMobileViewModel(
    val sessionController: AppSessionController,
    val draftStore: OfflineDraftStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        LinguaUiState(
            serverUrl = sessionController.apiClient.apiBaseUrl.replace(Regex("/api$"), ""),
            essayDraft = draftStore.getDraft("essay"),
            offlineQueueCount = draftStore.listPendingSubmissions().size
        )
    )
    val uiState: StateFlow<LinguaUiState> = _uiState.asStateFlow()

    private var activeSolverEngine: TaskSolverEngine? = null
    private var sseJob: Job? = null

    /**
     * @brief Attempts silent token bootstrap at startup and routes to workspace or Auth screen.
     */
    fun bootstrapSession() {
        launchTask("Restoring session...") {
            val restored = sessionController.bootstrapSession()
            if (restored) {
                loadDashboardInternal()
                startNotificationStream()
            } else {
                _uiState.update { it.copy(loading = false, route = MobileRoute.AUTH, user = null, statusBanner = null) }
            }
        }
    }

    /**
     * @brief Navigates directly to another mobile route while clearing transient banners.
     */
    fun navigateTo(route: MobileRoute) {
        _uiState.update { it.copy(route = route, errorBanner = null, statusBanner = null) }
    }

    /**
     * @brief Updates API server root URL normalized consistently via LinguaOptimaApiClient.
     */
    fun updateServerUrl(rawUrl: String) {
        sessionController.apiClient.setBaseUrl(rawUrl)
        val normalized = sessionController.apiClient.apiBaseUrl.replace(Regex("/api$"), "")
        _uiState.update { it.copy(serverUrl = normalized) }
    }

    fun signIn(email: String, password: String) {
        if (!TextMetricsHelper.isValidEmail(email.trim())) {
            _uiState.update { it.copy(errorBanner = "Enter a valid email address.") }
            return
        }
        val pwErr = TextMetricsHelper.validatePassword(password)
        if (pwErr != null) {
            _uiState.update { it.copy(errorBanner = pwErr) }
            return
        }
        launchTask("Signing in...") {
            sessionController.login(email.trim(), password)
            loadDashboardInternal()
            startNotificationStream()
        }
    }

    fun sendVerificationCode(email: String) {
        if (!TextMetricsHelper.isValidEmail(email.trim())) {
            _uiState.update { it.copy(errorBanner = "Enter a valid email first.") }
            return
        }
        launchTask("Dispatching verification code...") {
            sessionController.apiClient.sendVerificationCode(email.trim())
            _uiState.update { it.copy(loading = false, statusBanner = "Verification code sent to ${email.trim()}") }
        }
    }

    fun register(fullName: String, email: String, password: String, code: String, role: Role, cefr: CefrLevel) {
        if (fullName.isBlank() || !TextMetricsHelper.isValidEmail(email.trim()) || code.isBlank()) {
            _uiState.update { it.copy(errorBanner = "Name, valid email, and verification code are required.") }
            return
        }
        val pwErr = TextMetricsHelper.validatePassword(password)
        if (pwErr != null) {
            _uiState.update { it.copy(errorBanner = pwErr) }
            return
        }
        val req = RegisterRequest().apply {
            this.fullName = fullName.trim()
            this.email = email.trim()
            this.password = password
            this.verificationCode = code.trim()
            this.role = role
            this.cefrLevel = cefr
        }
        launchTask("Creating account...") {
            sessionController.register(req)
            loadDashboardInternal()
            startNotificationStream()
        }
    }

    fun requestPasswordReset(email: String) {
        if (!TextMetricsHelper.isValidEmail(email.trim())) {
            _uiState.update { it.copy(errorBanner = "Enter account email.") }
            return
        }
        launchTask("Requesting reset email...") {
            sessionController.apiClient.forgotPassword(email.trim())
            _uiState.update { it.copy(loading = false, statusBanner = "Reset instructions sent.") }
        }
    }

    fun confirmPasswordReset(email: String, code: String, newPassword: String) {
        val pwErr = TextMetricsHelper.validatePassword(newPassword)
        if (!TextMetricsHelper.isValidEmail(email.trim()) || code.isBlank() || pwErr != null) {
            _uiState.update { it.copy(errorBanner = pwErr ?: "Valid email and reset code required.") }
            return
        }
        val req = ResetPasswordRequest().apply {
            this.email = email.trim()
            this.code = code.trim()
            this.newPassword = newPassword
        }
        launchTask("Updating password...") {
            sessionController.apiClient.resetPassword(req)
            _uiState.update { it.copy(loading = false, statusBanner = "Password reset complete. Sign in cleanly.") }
        }
    }

    fun refreshDashboard() {
        launchTask("Syncing workspace...") {
            sessionController.refreshDashboardMeta()
            loadDashboardInternal()
        }
    }

    fun acceptInvitation(groupId: String) {
        launchTask("Joining cohort...") {
            sessionController.apiClient.acceptInvitation(groupId)
            loadDashboardInternal()
        }
    }

    fun declineInvitation(groupId: String) {
        launchTask("Declining invitation...") {
            sessionController.apiClient.declineInvitation(groupId)
            loadDashboardInternal()
        }
    }

    fun confirmLevelUp() {
        launchTask("Promoting CEFR level...") {
            sessionController.apiClient.confirmLevelUp()
            sessionController.bootstrapSession()
            loadDashboardInternal()
        }
    }

    fun generateTask(
        type: TaskType,
        cefr: CefrLevel,
        difficulty: DifficultyLevel,
        topic: String,
        domain: String,
        questionCount: Int,
        provider: AIProvider,
        modelName: String,
        ecoMode: Boolean,
        customRule: String
    ) {
        val params = TaskGenerateParams().apply {
            this.taskType = type
            this.cefrLevel = cefr
            this.difficulty = difficulty
            this.grammarTopic = topic.ifBlank { "Conditionals" }
            this.domain = domain.ifBlank { "General" }
            this.numberOfQuestions = questionCount
            this.provider = provider
            this.modelName = modelName.ifBlank { provider.defaultModel }
            this.ecoMode = ecoMode
            if (customRule.isNotBlank()) this.customRule = customRule.trim()
        }
        launchTask("Generating AI exercise...") {
            val task = sessionController.apiClient.generateTask(params)
            bindTaskToSolver(task)
            refreshListsQuietly()
        }
    }

    fun openTask(taskId: String) {
        launchTask("Loading exercise...") {
            val task = sessionController.apiClient.getTaskById(taskId)
            bindTaskToSolver(task)
        }
    }

    private fun bindTaskToSolver(task: TaskItem) {
        activeSolverEngine = TaskSolverEngine(task)
        _uiState.update {
            it.copy(
                loading = false,
                route = MobileRoute.TASK_SOLVER,
                activeSolverTask = task,
                solverQuestionIndex = 0,
                solverAnswers = emptyMap(),
                solverTfCorrections = emptyMap(),
                instantFeedback = false,
                explainResult = null
            )
        }
    }

    fun toggleInstantFeedback(enabled: Boolean) {
        val engine = activeSolverEngine ?: return
        val accepted = engine.setInstantFeedbackEnabled(enabled)
        _uiState.update { it.copy(instantFeedback = accepted) }
    }

    fun selectSolverAnswer(questionId: String, answer: String) {
        val engine = activeSolverEngine ?: return
        engine.setAnswer(questionId, answer)
        _uiState.update { it.copy(solverAnswers = it.solverAnswers + (questionId to engine.getAnswer(questionId))) }
    }

    fun updateSolverTfCorrection(questionId: String, correction: String) {
        val engine = activeSolverEngine ?: return
        engine.setTrueFalseCorrection(questionId, correction)
        _uiState.update { it.copy(solverTfCorrections = it.solverTfCorrections + (questionId to correction)) }
    }

    fun previousSolverQuestion() {
        val engine = activeSolverEngine ?: return
        engine.previousQuestion()
        _uiState.update { it.copy(solverQuestionIndex = engine.currentIndex) }
    }

    fun nextSolverQuestion() {
        val engine = activeSolverEngine ?: return
        engine.nextQuestion()
        _uiState.update { it.copy(solverQuestionIndex = engine.currentIndex) }
    }

    fun explainCurrentSentence() {
        val engine = activeSolverEngine ?: return
        if (!engine.canUseExplainHints()) return
        val t = engine.task
        val target = if (engine.questions.isEmpty()) t.content ?: t.grammarTopic.orEmpty()
        else engine.questions[engine.currentIndex].questionText
        launchTask("Explaining sentence...") {
            val res = sessionController.apiClient.explainSentence(
                ExplainSentenceRequest(target, t.content, t.cefrLevel ?: CefrLevel.B1)
            )
            _uiState.update { it.copy(loading = false, explainResult = res) }
        }
    }

    fun submitActiveSolver(freeformText: String = "") {
        val engine = activeSolverEngine ?: return
        val t = engine.task
        val payload = when {
            t.type == TaskType.SPEAKING -> {
                val report = PhoneticAlignmentEngine.evaluate(
                    t.content.orEmpty(),
                    freeformText,
                    maxOf(5, TextMetricsHelper.countWords(freeformText) / 2)
                )
                engine.buildSpeakingSubmissionPayload(report)
            }
            engine.questions.isEmpty() -> TextSubmissionPayload(
                t.assignmentId,
                t.id,
                freeformText.trim(),
                t.type?.name ?: "ESSAY"
            )
            else -> engine.buildGrammarSubmissionPayload()
        }
        submitTextWithOfflineFallback(payload)
    }

    fun saveEssayDraft(text: String) {
        draftStore.saveDraft("essay", text)
        _uiState.update { it.copy(essayDraft = text, statusBanner = "Draft saved locally.") }
    }

    fun submitEssay(topic: String, text: String) {
        if (text.isBlank()) {
            _uiState.update { it.copy(errorBanner = "Write an essay response before submitting.") }
            return
        }
        val payload = TextSubmissionPayload(null, null, "Topic: ${topic.trim()}\n\n${text.trim()}", "ESSAY")
        submitTextWithOfflineFallback(payload) { draftStore.saveDraft("essay", "") }
    }

    fun submitHomeworkImages(images: List<Pair<String, ByteArray>>) {
        if (images.isEmpty()) {
            _uiState.update { it.copy(errorBanner = "Select at least one photo first.") }
            return
        }
        launchTask("Running Zero-Retention OCR & Grading...") {
            val parts = images.map { (name, bytes) -> MultipartPart.file("files", name, "image/jpeg", bytes) }
            val result = sessionController.apiClient.submitImages(parts, null)
            _uiState.update { it.copy(loading = false, activeReview = result, route = MobileRoute.REVIEW) }
        }
    }

    fun retryQueuedSubmissions() {
        val queued = draftStore.listPendingSubmissions()
        if (queued.isEmpty()) {
            _uiState.update { it.copy(statusBanner = "Offline queue is already empty.") }
            return
        }
        launchTask("Syncing offline submissions...") {
            var delivered = 0
            val remaining = mutableListOf<TextSubmissionPayload>()
            for (item in queued) {
                if (remaining.isEmpty()) {
                    try {
                        sessionController.apiClient.submitText(item)
                        delivered++
                    } catch (_: Exception) {
                        remaining.add(item)
                    }
                } else {
                    remaining.add(item)
                }
            }
            draftStore.replacePendingQueue(remaining)
            refreshListsQuietly()
            _uiState.update {
                it.copy(
                    loading = false,
                    offlineQueueCount = remaining.size,
                    statusBanner = "Delivered $delivered queued submission(s)."
                )
            }
        }
    }

    fun evaluatePronunciation(reference: String, transcript: String, durationSeconds: Int) {
        val report = PhoneticAlignmentEngine.evaluate(reference, transcript, durationSeconds)
        _uiState.update { it.copy(pronunciationReport = report, errorBanner = null) }
    }

    fun submitSpeakingDrill(reference: String, transcript: String, durationSeconds: Int) {
        val task = TaskItem().apply {
            id = null
            type = TaskType.SPEAKING
            content = reference
            speakingMode = "TEXT"
        }
        val report = PhoneticAlignmentEngine.evaluate(reference, transcript, durationSeconds)
        val payload = TaskSolverEngine(task).buildSpeakingSubmissionPayload(report)
        submitTextWithOfflineFallback(payload)
    }

    fun loadPronunciationPacks(cefrLevel: CefrLevel?) {
        launchTask("Loading pronunciation drills...") {
            val packs = sessionController.apiClient.getPronunciationPacks(cefrLevel?.name)
            _uiState.update { it.copy(loading = false, pronunciationPacks = packs) }
        }
    }

    fun startOrResumeCat() {
        launchTask("Initializing Adaptive CAT...") {
            val api = sessionController.apiClient
            var session = api.getActiveAdaptiveSession()
            if (session == null) {
                val assignmentId = _uiState.value.tasks.firstOrNull {
                    it.assignmentId != null && !"GRADED".equals(it.assignmentStatus, ignoreCase = true)
                        && it.type?.isQuestionDriven == true
                }?.assignmentId ?: api.generateTask(TaskGenerateParams().apply {
                    cefrLevel = _uiState.value.user?.cefrLevel ?: CefrLevel.B1
                    taskType = TaskType.MCQ
                    grammarTopic = "Adaptive Placement"
                    numberOfQuestions = 10
                }).let { it.assignmentId ?: it.id }
                session = api.startAdaptiveSession(assignmentId)
            }
            val nextQ = api.getNextQuestion(session.id)
            _uiState.update {
                it.copy(loading = false, adaptiveSession = session, adaptiveQuestion = nextQ, adaptiveFeedback = null)
            }
        }
    }

    fun submitCatAnswer(answer: String) {
        val ses = _uiState.value.adaptiveSession ?: return
        val q = _uiState.value.adaptiveQuestion ?: return
        if (answer.isBlank()) {
            _uiState.update { it.copy(errorBanner = "Enter an answer first.") }
            return
        }
        launchTask("Calibrating next question...") {
            val api = sessionController.apiClient
            val fb = api.submitAdaptiveAnswer(ses.id, AnswerRequestPayload(q.id, answer.trim()))
            if (fb.completed) {
                val result = api.completeAdaptiveSession(ses.id)
                _uiState.update {
                    it.copy(loading = false, adaptiveSession = null, adaptiveQuestion = null, activeReview = result, route = MobileRoute.REVIEW)
                }
            } else {
                ses.currentDifficulty = fb.newDifficulty
                ses.currentQuestionIndex = fb.currentQuestionIndex
                val nextQ = api.getNextQuestion(ses.id)
                _uiState.update {
                    it.copy(loading = false, adaptiveFeedback = fb, adaptiveQuestion = nextQ)
                }
            }
        }
    }

    fun openSubmissionReview(submissionId: String) {
        launchTask("Loading diagnostic review...") {
            val sub = sessionController.apiClient.getSubmissionById(submissionId)
            _uiState.update { it.copy(loading = false, activeReview = sub, route = MobileRoute.REVIEW) }
        }
    }

    fun loadCohortDetails(groupId: String) {
        launchTask("Loading cohort metrics...") {
            val api = sessionController.apiClient
            val group = api.getGroup(groupId)
            val board = api.getGroupLeaderboard(groupId)
            val prog = api.getGroupProgress(groupId)
            val report = api.getGroupReportPreview(groupId, null, null)
            _uiState.update {
                it.copy(loading = false, selectedGroup = group, groupReport = report, leaderboard = board, progress = prog)
            }
        }
    }

    fun createGroup(name: String) {
        if (name.isBlank()) {
            _uiState.update { it.copy(errorBanner = "Enter a cohort name.") }
            return
        }
        launchTask("Creating cohort...") {
            val created = sessionController.apiClient.createGroup(name.trim())
            loadDashboardInternal()
            _uiState.update { it.copy(loading = false, selectedGroup = created, statusBanner = "Created ${created.name}") }
        }
    }

    fun deleteGroup(groupId: String) {
        launchTask("Deleting cohort...") {
            sessionController.apiClient.deleteGroup(groupId)
            loadDashboardInternal()
        }
    }

    fun inviteStudent(groupId: String, email: String) {
        if (!TextMetricsHelper.isValidEmail(email.trim())) {
            _uiState.update { it.copy(errorBanner = "Enter a valid student email.") }
            return
        }
        launchTask("Inviting student...") {
            sessionController.apiClient.addStudentToGroup(groupId, email.trim())
            loadCohortDetails(groupId)
        }
    }

    fun removeStudent(groupId: String, studentId: String) {
        launchTask("Removing student...") {
            sessionController.apiClient.removeStudentFromGroup(groupId, studentId)
            loadCohortDetails(groupId)
        }
    }

    fun assignTaskToGroup(taskId: String, groupId: String) {
        val payload = AssignTaskPayload().apply {
            groupIds = listOf(groupId)
            maxAttempts = 2
        }
        launchTask("Assigning task...") {
            sessionController.apiClient.assignTask(taskId, payload)
            _uiState.update { it.copy(loading = false, statusBanner = "Assigned task to cohort.") }
        }
    }

    fun overrideSubmissionScore(
        submissionId: String,
        score: Double,
        teacherComment: String,
        aiFeedback: String? = null,
        editedItems: List<SubmissionItem>? = null
    ) {
        val payload = OverridePayload().apply {
            overrideScore = score
            this.teacherComment = teacherComment.trim()
            feedback = (aiFeedback ?: teacherComment).trim()
            if (editedItems != null) {
                items = editedItems
            }
        }
        launchTask("Saving grade override...") {
            val updated = sessionController.apiClient.overrideScore(submissionId, payload)
            val subs = sessionController.apiClient.teacherSubmissions
            val activeGrpId = _uiState.value.selectedGroup?.id
            val refreshedReport = if (activeGrpId != null) sessionController.apiClient.getGroupReportPreview(activeGrpId, null, null) else _uiState.value.groupReport
            _uiState.update {
                it.copy(
                    loading = false,
                    teacherSubmissions = subs,
                    groupReport = refreshedReport,
                    activeReview = updated,
                    statusBanner = "Saved review & grade adjustments."
                )
            }
        }
    }

    fun exportGroupCsvPreview(groupId: String) {
        launchTask("Exporting CSV report...") {
            val bytes = sessionController.apiClient.downloadGroupReport(groupId, "CSV", null, null)
            _uiState.update { it.copy(loading = false, exportedCsvPreview = String(bytes, Charsets.UTF_8)) }
        }
    }

    fun createCurriculumNote(title: String, content: String, type: CurriculumFileType) {
        if (title.isBlank() || content.isBlank()) {
            _uiState.update { it.copy(errorBanner = "Title and content required.") }
            return
        }
        val payload = CreateCustomCurriculumPayload().apply {
            this.title = title.trim()
            this.content = content.trim()
            this.curriculumType = type.name
        }
        launchTask("Saving curriculum note...") {
            sessionController.apiClient.createCustomCurriculum(payload)
            val all = sessionController.apiClient.getCustomCurriculum(null)
            _uiState.update { it.copy(loading = false, customCurriculum = all, statusBanner = "Saved curriculum note.") }
        }
    }

    fun deleteCurriculumNote(id: String) {
        launchTask("Deleting note...") {
            sessionController.apiClient.deleteCustomCurriculum(id)
            val all = sessionController.apiClient.getCustomCurriculum(null)
            _uiState.update { it.copy(loading = false, customCurriculum = all) }
        }
    }

    fun toggleRole() {
        launchTask("Switching workspace role...") {
            sessionController.toggleRole()
            loadDashboardInternal()
        }
    }

    fun updateProfile(fullName: String, alias: String, cefrLevel: CefrLevel) {
        val cur = _uiState.value.user ?: return
        val req = UpdateUserRequest().apply {
            this.fullName = fullName.trim()
            this.displayAlias = alias.trim()
            this.cefrLevel = cefrLevel
            this.role = cur.role
        }
        launchTask("Saving profile...") {
            val updated = sessionController.updateProfile(req)
            _uiState.update { it.copy(loading = false, user = updated, statusBanner = "Profile saved.") }
        }
    }

    fun upgradeSubscription(tier: SubscriptionTier) {
        val payload = UpgradePayload().apply { targetTier = tier }
        launchTask("Upgrading plan...") {
            sessionController.apiClient.upgradeSubscription(payload)
            sessionController.refreshDashboardMeta()
            _uiState.update {
                it.copy(loading = false, subscription = sessionController.subscription, usage = sessionController.usage, statusBanner = "Subscription updated.")
            }
        }
    }

    fun addApiKey(provider: AIProvider, rawKey: String, model: String) {
        if (rawKey.isBlank()) {
            _uiState.update { it.copy(errorBanner = "Enter API key secret.") }
            return
        }
        val payload = CreateApiKeyPayload().apply {
            this.provider = provider
            this.rawKey = rawKey.trim()
            this.modelName = model.ifBlank { provider.defaultModel }
        }
        launchTask("Encrypting API key...") {
            sessionController.apiClient.addApiKey(payload)
            val keys = sessionController.apiClient.apiKeys
            _uiState.update { it.copy(loading = false, apiKeys = keys, statusBanner = "Saved ${provider.name} BYOK key.") }
        }
    }

    fun deleteApiKey(id: String) {
        launchTask("Removing API key...") {
            sessionController.apiClient.deleteApiKey(id)
            val keys = sessionController.apiClient.apiKeys
            _uiState.update { it.copy(loading = false, apiKeys = keys) }
        }
    }

    fun markAllNotificationsRead() {
        launchTask("Updating alerts...") {
            sessionController.markAllNotificationsRead()
            _uiState.update { it.copy(loading = false, notifications = sessionController.notifications, unreadCount = 0) }
        }
    }

    fun signOut() {
        stopNotificationStream()
        launchTask("Signing out...") {
            sessionController.logout()
            _uiState.update {
                LinguaUiState(
                    route = MobileRoute.AUTH,
                    serverUrl = _uiState.value.serverUrl,
                    essayDraft = draftStore.getDraft("essay"),
                    offlineQueueCount = draftStore.listPendingSubmissions().size
                )
            }
        }
    }

    fun startNotificationStream() {
        if (!sessionController.isAuthenticated) return
        sseJob?.cancel()
        sseJob = viewModelScope.launch(ioDispatcher) {
            try {
                sessionController.apiClient.openNotificationStream().use { handle: StreamHandle ->
                    SseNotificationClient.consumeStream(handle.inputStream()) { item ->
                        _uiState.update { state ->
                            state.copy(
                                notifications = listOf(item) + state.notifications,
                                unreadCount = state.unreadCount + if (item.isRead) 0 else 1
                            )
                        }
                    }
                }
            } catch (_: Exception) {
                // Stream shuts down quietly on cancellation or offline state
            }
        }
    }

    fun stopNotificationStream() {
        sseJob?.cancel()
        sseJob = null
    }

    private fun submitTextWithOfflineFallback(payload: TextSubmissionPayload, onSuccessSideEffect: () -> Unit = {}) {
        viewModelScope.launch(ioDispatcher) {
            _uiState.update { it.copy(loading = true, errorBanner = null) }
            try {
                val res = sessionController.apiClient.submitText(payload)
                onSuccessSideEffect()
                refreshListsQuietly()
                _uiState.update {
                    it.copy(loading = false, activeReview = res, route = MobileRoute.REVIEW, essayDraft = draftStore.getDraft("essay"))
                }
            } catch (ex: Exception) {
                draftStore.enqueueSubmission(payload)
                _uiState.update {
                    it.copy(
                        loading = false,
                        offlineQueueCount = draftStore.listPendingSubmissions().size,
                        errorBanner = "Queued offline: ${ex.message}"
                    )
                }
            }
        }
    }

    private fun loadDashboardInternal() {
        val api = sessionController.apiClient
        val user = sessionController.currentUser
        val tasks = api.tasks
        val groups = api.groups
        val invitations = if (sessionController.isEducator) emptyList() else api.pendingInvitations
        val progress = if (sessionController.isEducator) emptyList() else api.myProgress
        val topics = api.topicsCatalog
        val packs = api.getPronunciationPacks(user?.cefrLevel?.name)
        val keys = api.apiKeys
        val subs = if (sessionController.isEducator) api.teacherSubmissions else emptyList()
        val curriculum = if (sessionController.isEducator) api.getCustomCurriculum(null) else emptyList()
        val selected = groups.firstOrNull()
        val board = if (selected != null) api.getGroupLeaderboard(selected.id) else emptyList()
        val report = if (sessionController.isEducator && selected != null) api.getGroupReportPreview(selected.id, null, null) else null

        _uiState.update {
            it.copy(
                loading = false,
                errorBanner = null,
                route = if (sessionController.isEducator) MobileRoute.TEACHER_PORTAL else MobileRoute.STUDENT_HOME,
                user = user,
                subscription = sessionController.subscription,
                usage = sessionController.usage,
                tasks = tasks,
                invitations = invitations,
                groups = groups,
                selectedGroup = selected,
                groupReport = report,
                progress = progress,
                leaderboard = board,
                topicsCatalog = topics,
                pronunciationPacks = packs,
                apiKeys = keys,
                teacherSubmissions = subs,
                customCurriculum = curriculum,
                notifications = sessionController.notifications,
                unreadCount = sessionController.unreadCount,
                studentSummary = DashboardAnalyticsHelper.summarizeStudent(tasks, progress),
                educatorSummary = DashboardAnalyticsHelper.summarizeEducator(groups, subs),
                offlineQueueCount = draftStore.listPendingSubmissions().size
            )
        }
    }

    private fun refreshListsQuietly() {
        val api = sessionController.apiClient
        val tasks = api.tasks
        val progress = if (sessionController.isEducator) emptyList() else api.myProgress
        _uiState.update {
            it.copy(
                tasks = tasks,
                progress = progress,
                studentSummary = DashboardAnalyticsHelper.summarizeStudent(tasks, progress)
            )
        }
    }

    private fun launchTask(banner: String, block: () -> Unit) {
        viewModelScope.launch(ioDispatcher) {
            _uiState.update { it.copy(loading = true, errorBanner = null, statusBanner = banner) }
            try {
                block()
            } catch (ex: Exception) {
                _uiState.update { it.copy(loading = false, statusBanner = null, errorBanner = ex.message ?: "Request failed") }
            }
        }
    }

    override fun onCleared() {
        stopNotificationStream()
        super.onCleared()
    }
}
