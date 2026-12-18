/**
 * @file AnalyticsEducatorProfileScreens.kt
 * @brief Jetpack Compose screens for Progress/Leaderboard, Submission Review, Educator Portal, and Profile/Alerts.
 */
package com.linguaoptima.mobile.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.linguaoptima.client.dto.SubmissionModels.SubmissionItem
import com.linguaoptima.client.logic.DashboardAnalyticsHelper
import com.linguaoptima.client.logic.TextMetricsHelper
import com.linguaoptima.client.model.enums.AIProvider
import com.linguaoptima.client.model.enums.CefrLevel
import com.linguaoptima.client.model.enums.ClientEnums.CurriculumFileType
import com.linguaoptima.client.model.enums.ClientEnums.Role
import com.linguaoptima.client.model.enums.ClientEnums.SubscriptionTier
import com.linguaoptima.mobile.ui.LinguaMobileViewModel
import com.linguaoptima.mobile.ui.LinguaUiState
import com.linguaoptima.mobile.ui.theme.CefrBadge
import com.linguaoptima.mobile.ui.theme.LinguaColors
import com.linguaoptima.mobile.ui.theme.SectionCard
import kotlin.math.roundToInt

/**
 * @brief Displays personal CEFR grammar topic mastery and privacy-scoped cohort leaderboard rankings.
 */
@Composable
fun ProgressAndLeaderboardScreen(state: LinguaUiState, viewModel: LinguaMobileViewModel) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(LinguaColors.SurfaceBg).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Personal Grammar Mastery", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        items(state.progress) { p ->
            val pct = DashboardAnalyticsHelper.normalizeScore(p.masteryScore).roundToInt()
            SectionCard(Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(p.grammarTopic ?: "Topic", fontWeight = FontWeight.SemiBold)
                    Text("$pct%", fontWeight = FontWeight.Bold, color = if (pct < 70) LinguaColors.Amber else LinguaColors.Emerald)
                }
                LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth())
                Text("Attempts: ${p.totalAttempts} · Errors: ${p.errorCount}", fontSize = 12.sp, color = LinguaColors.SlateMuted)
            }
        }

        item {
            Text("Cohort Weekly Leaderboard", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                state.groups.forEach { g ->
                    FilterChip(
                        selected = state.selectedGroup?.id == g.id,
                        onClick = { g.id?.let { viewModel.loadCohortDetails(it) } },
                        label = { Text(g.name ?: "Cohort") }
                    )
                }
            }
        }

        items(state.leaderboard) { row ->
            SectionCard(Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("#${row.rank} ${row.displayAlias ?: row.fullName ?: "Learner"}", fontWeight = FontWeight.Bold)
                    CefrBadge(row.cefrLevel)
                }
                Text(
                    "Avg: ${row.averageScore.roundToInt()}% · Tasks: ${row.completedTasks}/${row.totalTasks} · Weekly Pts: ${row.weeklyScore.roundToInt()}",
                    fontSize = 12.sp,
                    color = LinguaColors.SlateMuted
                )
            }
        }
    }
}

/**
 * @brief Detailed diagnostic submission report showing AI score, rubric breakdown, and inline educator editing.
 */
@Composable
fun ReviewScreen(state: LinguaUiState, viewModel: LinguaMobileViewModel) {
    val sub = state.activeReview
    if (sub == null) {
        Column(modifier = Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("No submission selected yet.")
        }
        return
    }
    val isEducator = state.user?.role == Role.TEACHER || state.user?.role == Role.ADMIN
    var scoreInput by remember(sub.id) { mutableStateOf((sub.effectiveScore ?: sub.score ?: 0.0).roundToInt().toString()) }
    var teacherCommentInput by remember(sub.id) { mutableStateOf(sub.teacherComment.orEmpty()) }
    var aiFeedbackInput by remember(sub.id) { mutableStateOf(sub.feedback.orEmpty()) }
    var editedItems by remember(sub.id) { mutableStateOf(sub.items.toList()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(LinguaColors.SurfaceBg).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(sub.grammarTopic ?: "Evaluation Report", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("${sub.taskType ?: "TEXT"} · ${sub.providerUsed ?: "AI"}", fontSize = 12.sp, color = LinguaColors.SlateMuted)
                    }
                    Text(
                        TextMetricsHelper.formatScorePercent(sub.score, sub.effectiveScore),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = LinguaColors.Indigo
                    )
                }
                if (!sub.feedback.isNullOrBlank()) Text(sub.feedback.orEmpty(), fontSize = 13.sp)
                if (!sub.teacherComment.isNullOrBlank()) Text("Teacher Comment: ${sub.teacherComment}", fontWeight = FontWeight.SemiBold, color = LinguaColors.Emerald)
                sub.aiAnalysis?.let { ai ->
                    if (!ai.summary.isNullOrBlank()) Text("AI Summary: ${ai.summary}", fontSize = 13.sp)
                    if (ai.weaknesses.isNotEmpty()) Text("Focus Areas: ${ai.weaknesses.joinToString()}", fontSize = 12.sp, color = LinguaColors.Amber)
                }
            }
        }

        if (isEducator) {
            item {
                SectionCard(Modifier.fillMaxWidth()) {
                    Text("Educator Review & Editor", fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = scoreInput, onValueChange = { scoreInput = it }, label = { Text("Score %") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = teacherCommentInput, onValueChange = { teacherCommentInput = it }, label = { Text("Teacher Advice / Comment") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = aiFeedbackInput, onValueChange = { aiFeedbackInput = it }, label = { Text("AI Evaluation Comment") }, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            sub.id?.let { id ->
                                viewModel.overrideSubmissionScore(
                                    id,
                                    scoreInput.toDoubleOrNull() ?: 85.0,
                                    teacherCommentInput,
                                    aiFeedbackInput,
                                    editedItems
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Save Review Changes") }
                }
            }
        }

        items(editedItems) { item ->
            SectionCard(Modifier.fillMaxWidth()) {
                Text("Q${item.questionNumber}: ${item.sentence ?: ""}", fontWeight = FontWeight.SemiBold)
                Text(
                    "Your answer: ${item.studentAnswer ?: "—"} | Expected: ${item.correctAnswer ?: "—"}",
                    fontSize = 12.sp,
                    color = if (item.isCorrect) LinguaColors.Emerald else LinguaColors.Rose
                )
                if (!item.explanation.isNullOrBlank()) Text(item.explanation.orEmpty(), fontSize = 12.sp, color = LinguaColors.SlateMuted)
                if (isEducator) {
                    var ansDraft by remember(item.questionNumber, sub.id) { mutableStateOf(item.studentAnswer.orEmpty()) }
                    OutlinedTextField(
                        value = ansDraft,
                        onValueChange = { txt ->
                            ansDraft = txt
                            editedItems = editedItems.map { cur ->
                                if (cur.questionNumber == item.questionNumber) {
                                    SubmissionItem().apply {
                                        questionNumber = cur.questionNumber; sentence = cur.sentence; correctAnswer = cur.correctAnswer
                                        explanation = cur.explanation; grammarRule = cur.grammarRule; points = cur.points; options = cur.options
                                        studentAnswer = txt; isCorrect = cur.isCorrect; isSkipped = txt.isBlank()
                                    }
                                } else cur
                            }
                        },
                        label = { Text("Edit Q${item.questionNumber} Answer") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(onClick = {
                        editedItems = editedItems.map { cur ->
                            if (cur.questionNumber == item.questionNumber) {
                                SubmissionItem().apply {
                                    questionNumber = cur.questionNumber; sentence = cur.sentence; correctAnswer = cur.correctAnswer
                                    explanation = cur.explanation; grammarRule = cur.grammarRule; points = cur.points; options = cur.options
                                    studentAnswer = cur.studentAnswer; isCorrect = !cur.isCorrect; isSkipped = cur.isSkipped
                                }
                            } else cur
                        }
                    }) {
                        Text(if (item.isCorrect) "Mark Incorrect" else "Mark Correct")
                    }
                }
            }
        }

        items(sub.corrections) { c ->
            SectionCard(Modifier.fillMaxWidth()) {
                Text("Original: ${c.original ?: ""}", color = LinguaColors.Rose, fontSize = 12.sp)
                Text("Corrected: ${c.corrected ?: ""}", color = LinguaColors.Emerald, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                if (!c.explanation.isNullOrBlank()) Text("${c.grammarRule ?: ""} · ${c.explanation}", fontSize = 12.sp, color = LinguaColors.SlateMuted)
            }
        }
    }
}

/**
 * @brief Educator portal supporting cohorts, student invitations, grading overrides, CSV exports, and curriculum rules.
 */
@Composable
fun TeacherPortalScreen(state: LinguaUiState, viewModel: LinguaMobileViewModel) {
    var cohortName by remember { mutableStateOf("") }
    var inviteEmail by remember { mutableStateOf("") }
    var overrideScore by remember { mutableStateOf("90") }
    var overrideComment by remember { mutableStateOf("") }
    var ruleTitle by remember { mutableStateOf("") }
    var ruleBody by remember { mutableStateOf("") }

    val ed = state.educatorSummary
    val activeGroup = state.selectedGroup ?: state.groups.firstOrNull()

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(LinguaColors.SurfaceBg).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(Modifier.fillMaxWidth()) {
                Text("Educator Cohort Studio", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(
                    "Cohorts: ${ed?.groupCount ?: 0} · Students: ${ed?.totalStudents ?: 0} · Submissions: ${ed?.totalSubmissions ?: 0} · Avg: ${ed?.avgScorePercent ?: 0}%",
                    fontSize = 12.sp,
                    color = LinguaColors.SlateMuted
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = cohortName, onValueChange = { cohortName = it }, label = { Text("New Cohort") }, modifier = Modifier.weight(1f))
                    Button(onClick = { viewModel.createGroup(cohortName); cohortName = "" }) { Text("Create") }
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.groups.forEach { g ->
                        FilterChip(
                            selected = activeGroup?.id == g.id,
                            onClick = { g.id?.let { viewModel.loadCohortDetails(it) } },
                            label = { Text("${g.name} (${g.studentCount})") }
                        )
                    }
                }
                activeGroup?.let { grp ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = inviteEmail, onValueChange = { inviteEmail = it }, label = { Text("Invite Email") }, modifier = Modifier.weight(1f))
                        Button(onClick = { grp.id?.let { viewModel.inviteStudent(it, inviteEmail); inviteEmail = "" } }) { Text("Invite") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { grp.id?.let { viewModel.exportGroupCsvPreview(it) } }) { Text("Export CSV") }
                        OutlinedButton(onClick = { grp.id?.let { viewModel.deleteGroup(it) } }) { Text("Delete Cohort") }
                    }
                    grp.students.forEach { s ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("${s.bestDisplayName()} (${s.email ?: ""})", fontSize = 12.sp)
                            TextButton(onClick = { if (grp.id != null && s.id != null) viewModel.removeStudent(grp.id, s.id) }) { Text("Remove") }
                        }
                    }
                }
                state.exportedCsvPreview?.let { csv ->
                    Text(TextMetricsHelper.truncate(csv, 200), fontSize = 11.sp, color = LinguaColors.SlateMuted)
                }
            }
        }

        item {
            SectionCard(Modifier.fillMaxWidth()) {
                Text("Cohort Gradebook (Points by Task)", fontWeight = FontWeight.Bold)
                val homeworks = state.groupReport?.homeworkReports.orEmpty()
                if (homeworks.isEmpty()) {
                    Text("Select a cohort with assigned homework to inspect points.", fontSize = 12.sp, color = LinguaColors.SlateMuted)
                } else {
                    homeworks.forEach { hw ->
                        Text("${hw.grammarTopic ?: "Assignment"} · Max ${hw.totalPoints ?: 100} pts", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        hw.studentResults.forEach { res ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("${res.studentName ?: "Student"}: ${TextMetricsHelper.formatPointsOutOf(res.score, res.totalPoints)} (${res.status ?: "PENDING"})", fontSize = 12.sp, modifier = Modifier.weight(1f))
                                res.submissionId?.let { subId ->
                                    TextButton(onClick = { viewModel.openSubmissionReview(subId) }) { Text("Open & Edit") }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionCard(Modifier.fillMaxWidth()) {
                Text("Student Submissions & Override (${state.teacherSubmissions.size})", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = overrideScore, onValueChange = { overrideScore = it }, label = { Text("Score %") }, modifier = Modifier.width(100.dp))
                    OutlinedTextField(value = overrideComment, onValueChange = { overrideComment = it }, label = { Text("Educator Feedback") }, modifier = Modifier.weight(1f))
                }
            }
        }

        items(state.teacherSubmissions) { sub ->
            SectionCard(Modifier.fillMaxWidth()) {
                Text("${sub.studentName ?: "Student"} · ${sub.grammarTopic ?: "Task"} (${TextMetricsHelper.formatScorePercent(sub.score, sub.effectiveScore)})", fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { sub.id?.let { viewModel.openSubmissionReview(it) } }) { Text("Inspect") }
                    Button(onClick = { sub.id?.let { viewModel.overrideSubmissionScore(it, overrideScore.toDoubleOrNull() ?: 85.0, overrideComment) } }) {
                        Text("Apply Override")
                    }
                }
            }
        }

        item {
            SectionCard(Modifier.fillMaxWidth()) {
                Text("Custom Curriculum Knowledge Base", fontWeight = FontWeight.Bold)
                OutlinedTextField(value = ruleTitle, onValueChange = { ruleTitle = it }, label = { Text("Rule Title") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = ruleBody, onValueChange = { ruleBody = it }, label = { Text("Rule Explanation") }, modifier = Modifier.fillMaxWidth())
                Button(onClick = { viewModel.createCurriculumNote(ruleTitle, ruleBody, CurriculumFileType.RULE); ruleTitle = ""; ruleBody = "" }) {
                    Text("Save Curriculum Note")
                }
                state.customCurriculum.forEach { note ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${note.title}: ${TextMetricsHelper.truncate(note.content, 48)}", fontSize = 12.sp, modifier = Modifier.weight(1f))
                        TextButton(onClick = { note.id?.let { viewModel.deleteCurriculumNote(it) } }) { Text("Delete") }
                    }
                }
            }
        }
    }
}

/**
 * @brief Profile settings, workspace role switcher, BYOK AI keys, subscription billing, and live SSE alerts inbox.
 */
@Composable
fun ProfileAndAlertsScreen(state: LinguaUiState, viewModel: LinguaMobileViewModel) {
    val user = state.user
    var fullName by remember(user?.fullName) { mutableStateOf(user?.fullName.orEmpty()) }
    var alias by remember(user?.displayAlias) { mutableStateOf(user?.displayAlias.orEmpty()) }
    var cefr by remember(user?.cefrLevel) { mutableStateOf(user?.cefrLevel ?: CefrLevel.B1) }
    var apiProvider by remember { mutableStateOf(AIProvider.OPENROUTER) }
    var apiSecret by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(LinguaColors.SurfaceBg).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(Modifier.fillMaxWidth()) {
                Text("Profile & Role Settings", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Full Name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = alias, onValueChange = { alias = it }, label = { Text("Leaderboard Alias") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { cefr = cefr.nextLevel }) { Text("Target: ${cefr.name}") }
                    Button(onClick = { viewModel.updateProfile(fullName, alias, cefr) }) { Text("Save Profile") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { viewModel.toggleRole() }) { Text("Switch Role (${user?.role?.name ?: "STUDENT"})") }
                    OutlinedButton(onClick = { viewModel.signOut() }) { Text("Sign Out") }
                }
            }
        }

        item {
            SectionCard(Modifier.fillMaxWidth()) {
                val tier = state.subscription?.tier?.name ?: "FREE"
                Text("Subscription ($tier) & BYOK Keys", fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { viewModel.upgradeSubscription(SubscriptionTier.PREMIUM) }) { Text("Upgrade Premium") }
                    OutlinedButton(onClick = { viewModel.upgradeSubscription(SubscriptionTier.EDUCATOR) }) { Text("Upgrade Educator") }
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AIProvider.entries.forEach { p ->
                        FilterChip(selected = apiProvider == p, onClick = { apiProvider = p }, label = { Text(p.name) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = apiSecret, onValueChange = { apiSecret = it }, label = { Text("API Key Secret") }, modifier = Modifier.weight(1f))
                    Button(onClick = { viewModel.addApiKey(apiProvider, apiSecret, apiProvider.defaultModel); apiSecret = "" }) { Text("Add") }
                }
                state.apiKeys.forEach { k ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${k.provider?.name} · ${k.modelName ?: "Default"}", fontSize = 12.sp)
                        TextButton(onClick = { k.id?.let { viewModel.deleteApiKey(it) } }) { Text("Delete") }
                    }
                }
            }
        }

        item {
            SectionCard(Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Notifications (${state.unreadCount} unread)", fontWeight = FontWeight.Bold)
                    TextButton(onClick = { viewModel.markAllNotificationsRead() }) { Text("Mark All Read") }
                }
                state.notifications.forEach { n ->
                    Text(
                        "${if (n.isRead) "Read" else "NEW"} · ${n.message.orEmpty()}",
                        fontSize = 12.sp,
                        color = if (n.isRead) LinguaColors.SlateMuted else LinguaColors.SlateDark
                    )
                }
            }
        }
    }
}
