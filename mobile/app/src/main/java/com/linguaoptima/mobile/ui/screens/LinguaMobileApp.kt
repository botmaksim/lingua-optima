/**
 * @file LinguaMobileApp.kt
 * @brief Root Jetpack Compose Material 3 Scaffold connecting navigation chrome, alert badges, and screen routes.
 */
package com.linguaoptima.mobile.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.linguaoptima.client.model.enums.ClientEnums.Role
import com.linguaoptima.mobile.ui.LinguaMobileViewModel
import com.linguaoptima.mobile.ui.MobileRoute
import com.linguaoptima.mobile.ui.theme.CefrBadge
import com.linguaoptima.mobile.ui.theme.LinguaColors
import com.linguaoptima.mobile.ui.theme.LinguaTheme

/**
 * @brief Root Jetpack Compose UI graph hosting top bar, notifications/status banners, bottom tabs, and screen routes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinguaMobileApp(
    viewModel: LinguaMobileViewModel,
    onPickOcrImages: () -> Unit = {},
    onStartMic: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val authenticated = state.user != null && state.route != MobileRoute.AUTH

    LinguaTheme {
        Scaffold(
            topBar = {
                if (authenticated) {
                    TopAppBar(
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Lingua Optima", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                CefrBadge(state.user?.cefrLevel)
                            }
                        },
                        actions = {
                            val isTeacher = state.user?.role == Role.TEACHER || state.user?.role == Role.ADMIN
                            TextButton(onClick = { viewModel.toggleRole() }) {
                                Text(if (isTeacher) "Student" else "Educator", fontSize = 12.sp)
                            }
                            TextButton(onClick = { viewModel.navigateTo(MobileRoute.PROFILE_ALERTS) }) {
                                Text("Alerts (${state.unreadCount})", fontSize = 12.sp)
                            }
                        }
                    )
                }
            },
            bottomBar = {
                if (authenticated) {
                    val isEducator = state.user?.role == Role.TEACHER || state.user?.role == Role.ADMIN
                    NavigationBar {
                        if (isEducator) {
                            NavigationBarItem(
                                selected = state.route == MobileRoute.TEACHER_PORTAL,
                                onClick = { viewModel.navigateTo(MobileRoute.TEACHER_PORTAL) },
                                icon = { Icon(Icons.Default.Home, contentDescription = "Educator") },
                                label = { Text("Cohorts") }
                            )
                        } else {
                            NavigationBarItem(
                                selected = state.route == MobileRoute.STUDENT_HOME,
                                onClick = { viewModel.navigateTo(MobileRoute.STUDENT_HOME) },
                                icon = { Icon(Icons.Default.Home, contentDescription = "Home") },
                                label = { Text("Home") }
                            )
                        }
                        NavigationBarItem(
                            selected = state.route == MobileRoute.TASK_GENERATOR,
                            onClick = { viewModel.navigateTo(MobileRoute.TASK_GENERATOR) },
                            icon = { Icon(Icons.Default.AutoAwesome, contentDescription = "AI Studio") },
                            label = { Text("Studio") }
                        )
                        NavigationBarItem(
                            selected = state.route == MobileRoute.SPEAKING,
                            onClick = { viewModel.navigateTo(MobileRoute.SPEAKING) },
                            icon = { Icon(Icons.Default.Mic, contentDescription = "Speak") },
                            label = { Text("Speak") }
                        )
                        NavigationBarItem(
                            selected = state.route == MobileRoute.ADAPTIVE_CAT,
                            onClick = { viewModel.navigateTo(MobileRoute.ADAPTIVE_CAT) },
                            icon = { Icon(Icons.Default.Assessment, contentDescription = "Adaptive") },
                            label = { Text("CAT") }
                        )
                        NavigationBarItem(
                            selected = state.route == MobileRoute.PROFILE_ALERTS,
                            onClick = { viewModel.navigateTo(MobileRoute.PROFILE_ALERTS) },
                            icon = { Icon(Icons.Default.Person, contentDescription = "Profile") },
                            label = { Text("Profile") }
                        )
                    }
                }
            }
        ) { innerPadding ->
            Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                if (state.loading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                state.errorBanner?.let { err ->
                    Surface(color = LinguaColors.RoseSoft, modifier = Modifier.fillMaxWidth()) {
                        Text(err, color = LinguaColors.Rose, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
                    }
                }
                state.statusBanner?.let { msg ->
                    Surface(color = LinguaColors.IndigoSoft, modifier = Modifier.fillMaxWidth()) {
                        Text(msg, color = LinguaColors.Indigo, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
                    }
                }

                when (state.route) {
                    MobileRoute.AUTH -> AuthScreen(state, viewModel)
                    MobileRoute.STUDENT_HOME -> StudentHomeScreen(state, viewModel)
                    MobileRoute.TASK_GENERATOR -> TaskGeneratorScreen(state, viewModel)
                    MobileRoute.TASK_SOLVER -> TaskSolverScreen(state, viewModel)
                    MobileRoute.ESSAY_OCR -> EssayAndOcrScreen(state, viewModel, onPickOcrImages)
                    MobileRoute.SPEAKING -> SpeakingPracticeScreen(state, viewModel, onStartMic)
                    MobileRoute.ADAPTIVE_CAT -> AdaptiveCatScreen(state, viewModel)
                    MobileRoute.PROGRESS -> ProgressAndLeaderboardScreen(state, viewModel)
                    MobileRoute.REVIEW -> ReviewScreen(state, viewModel)
                    MobileRoute.TEACHER_PORTAL -> TeacherPortalScreen(state, viewModel)
                    MobileRoute.PROFILE_ALERTS -> ProfileAndAlertsScreen(state, viewModel)
                }
            }
        }
    }
}
