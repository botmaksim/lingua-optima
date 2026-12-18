/**
 * @file AuthAndDashboardScreens.kt
 * @brief Jetpack Compose authentication and student home dashboard screens for Lingua Optima Android.
 */
package com.linguaoptima.mobile.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.linguaoptima.client.logic.TextMetricsHelper
import com.linguaoptima.client.model.enums.CefrLevel
import com.linguaoptima.client.model.enums.ClientEnums.Role
import com.linguaoptima.mobile.ui.LinguaMobileViewModel
import com.linguaoptima.mobile.ui.LinguaUiState
import com.linguaoptima.mobile.ui.MobileRoute
import com.linguaoptima.mobile.ui.theme.CefrBadge
import com.linguaoptima.mobile.ui.theme.LinguaColors
import com.linguaoptima.mobile.ui.theme.SectionCard

/**
 * @brief Authentication screen supporting Sign In, 2-step Registration, Password Reset, and API server setup.
 */
@Composable
fun AuthScreen(
    state: LinguaUiState,
    viewModel: LinguaMobileViewModel
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var serverUrl by remember(state.serverUrl) { mutableStateOf(state.serverUrl) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var regRole by remember { mutableStateOf(Role.STUDENT) }
    var regCefr by remember { mutableStateOf(CefrLevel.B1) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LinguaColors.SurfaceBg)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("LO · Lingua Optima", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = LinguaColors.Indigo)
            Text("Academic English Platform · Android Kotlin Edition", fontSize = 13.sp, color = LinguaColors.SlateMuted)
        }

        PrimaryTabRow(selectedTabIndex = selectedTab) {
            listOf("Sign In", "Register", "Reset").forEachIndexed { idx, title ->
                Tab(selected = selectedTab == idx, onClick = { selectedTab = idx }, text = { Text(title) })
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionCard(Modifier.fillMaxWidth()) {
                when (selectedTab) {
                    0 -> {
                        OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                viewModel.updateServerUrl(serverUrl)
                                viewModel.signIn(email, password)
                            },
                            enabled = !state.loading,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Sign In")
                        }
                    }
                    1 -> {
                        OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Full Name") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Password (6+ chars)") },
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = regRole == Role.STUDENT, onClick = { regRole = Role.STUDENT }, label = { Text("Student") })
                            FilterChip(selected = regRole == Role.TEACHER, onClick = { regRole = Role.TEACHER }, label = { Text("Educator") })
                            OutlinedButton(onClick = { regCefr = regCefr.nextLevel }) { Text("CEFR: ${regCefr.name}") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("6-Digit Code") }, modifier = Modifier.weight(1f))
                            OutlinedButton(onClick = {
                                viewModel.updateServerUrl(serverUrl)
                                viewModel.sendVerificationCode(email)
                            }) { Text("Send Code") }
                        }
                        Button(
                            onClick = {
                                viewModel.updateServerUrl(serverUrl)
                                viewModel.register(fullName, email, password, code, regRole, regCefr)
                            },
                            enabled = !state.loading,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Create Account")
                        }
                    }
                    else -> {
                        OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Account Email") }, modifier = Modifier.fillMaxWidth())
                        OutlinedButton(onClick = {
                            viewModel.updateServerUrl(serverUrl)
                            viewModel.requestPasswordReset(email)
                        }) { Text("Send Reset Email") }
                        OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Reset Code") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("New Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                viewModel.updateServerUrl(serverUrl)
                                viewModel.confirmPasswordReset(email, code, password)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Confirm Reset Password")
                        }
                    }
                }
            }
        }

        item {
            SectionCard(Modifier.fillMaxWidth()) {
                Text("API Endpoint Configuration", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                OutlinedTextField(value = serverUrl, onValueChange = { serverUrl = it }, label = { Text("Backend URL") }, modifier = Modifier.fillMaxWidth())
            }
        }
        }
    }
}

/**
 * @brief Student mobile landing screen with KPI hero banner, cohort invitations, quick practice links, and exercises.
 */
@Composable
fun StudentHomeScreen(
    state: LinguaUiState,
    viewModel: LinguaMobileViewModel
) {
    val user = state.user
    val summary = state.studentSummary

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(LinguaColors.SurfaceBg)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = LinguaColors.SlateDark,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Hello, ${user?.bestDisplayName() ?: "Learner"}",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        CefrBadge(user?.cefrLevel)
                    }
                    val focus = summary?.focusGap
                    Text(
                        if (focus != null) "Focus Area: ${focus.grammarTopic} (${focus.totalAttempts} attempts)"
                        else "Personal CEFR pathway balanced & active.",
                        color = Color(0xFFCBD5E1),
                        fontSize = 13.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        KpiChip("Pending", "${summary?.pendingCount ?: 0}", Modifier.weight(1f))
                        KpiChip("Graded", "${summary?.gradedCount ?: 0}", Modifier.weight(1f))
                        KpiChip("Mastery", "${summary?.overallMasteryPercent ?: 0}%", Modifier.weight(1f))
                    }
                    if (summary?.levelUpReady == true) {
                        Button(
                            onClick = { viewModel.confirmLevelUp() },
                            colors = ButtonDefaults.buttonColors(containerColor = LinguaColors.Emerald)
                        ) {
                            Text("Confirm CEFR Level Promotion")
                        }
                    }
                }
            }
        }

        items(state.invitations) { inv ->
            SectionCard(Modifier.fillMaxWidth()) {
                Text("Cohort Invite: ${inv.groupName ?: "Study Group"}", fontWeight = FontWeight.Bold)
                Text("Invited by ${inv.teacherName ?: "Educator"}", fontSize = 12.sp, color = LinguaColors.SlateMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { inv.groupId?.let { viewModel.acceptInvitation(it) } }) { Text("Accept") }
                    OutlinedButton(onClick = { inv.groupId?.let { viewModel.declineInvitation(it) } }) { Text("Decline") }
                }
            }
        }

        item {
            SectionCard(Modifier.fillMaxWidth()) {
                Text("Learning Modalities", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(onClick = { viewModel.navigateTo(MobileRoute.TASK_GENERATOR) }, modifier = Modifier.weight(1f)) {
                        Text("AI Studio")
                    }
                    FilledTonalButton(onClick = { viewModel.navigateTo(MobileRoute.ESSAY_OCR) }, modifier = Modifier.weight(1f)) {
                        Text("Essay & OCR")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(onClick = { viewModel.navigateTo(MobileRoute.SPEAKING) }, modifier = Modifier.weight(1f)) {
                        Text("Speaking Lab")
                    }
                    FilledTonalButton(onClick = { viewModel.navigateTo(MobileRoute.ADAPTIVE_CAT) }, modifier = Modifier.weight(1f)) {
                        Text("Adaptive CAT")
                    }
                    FilledTonalButton(onClick = { viewModel.navigateTo(MobileRoute.PROGRESS) }, modifier = Modifier.weight(1f)) {
                        Text("Analytics")
                    }
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Assigned & Generated Tasks", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                TextButton(onClick = { viewModel.refreshDashboard() }) { Text("Sync") }
            }
        }

        items(state.tasks) { task ->
            SectionCard(Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(task.grammarTopic ?: TextMetricsHelper.truncate(task.content, 48), fontWeight = FontWeight.Bold)
                        Text(
                            "${task.type?.displayLabel ?: "Exercise"} · ${task.assignmentStatus ?: "SELF"} · ${task.assignedByName ?: "Self Practice"}",
                            fontSize = 12.sp,
                            color = LinguaColors.SlateMuted
                        )
                    }
                    CefrBadge(task.cefrLevel)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { task.id?.let { viewModel.openTask(it) } }) { Text("Open Solver") }
                    val subId = task.latestSubmissionId
                    if (subId != null) {
                        OutlinedButton(onClick = { viewModel.openSubmissionReview(subId) }) { Text("Review") }
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiChip(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF1E293B)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(label, fontSize = 11.sp, color = Color(0xFF94A3B8))
            Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}
