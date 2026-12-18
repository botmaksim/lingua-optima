/**
 * @file PracticeAndSolverScreens.kt
 * @brief Jetpack Compose screens for AI Generator, Card-Focus Solver, Essay/OCR, Speaking Phonetics, and Adaptive CAT.
 */
package com.linguaoptima.mobile.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.linguaoptima.client.logic.AiModelCatalog
import com.linguaoptima.client.logic.PhoneticAlignmentEngine
import com.linguaoptima.client.logic.TextMetricsHelper
import com.linguaoptima.client.model.enums.AIProvider
import com.linguaoptima.client.model.enums.CefrLevel
import com.linguaoptima.client.model.enums.ClientEnums.DifficultyLevel
import com.linguaoptima.client.model.enums.ClientEnums.TaskType
import com.linguaoptima.mobile.ui.LinguaMobileViewModel
import com.linguaoptima.mobile.ui.LinguaUiState
import com.linguaoptima.mobile.ui.theme.CefrBadge
import com.linguaoptima.mobile.ui.theme.LinguaColors
import com.linguaoptima.mobile.ui.theme.SectionCard

/**
 * @brief Custom AI exercise builder backed by shared AiModelCatalog and weakest-gap shortcuts.
 */
@Composable
fun TaskGeneratorScreen(state: LinguaUiState, viewModel: LinguaMobileViewModel) {
    var cefr by remember { mutableStateOf(state.user?.cefrLevel ?: CefrLevel.B1) }
    var taskType by remember { mutableStateOf(TaskType.MCQ) }
    var difficulty by remember { mutableStateOf(DifficultyLevel.MEDIUM) }
    var topic by remember { mutableStateOf("Mixed Conditionals") }
    var domain by remember { mutableStateOf("Academic") }
    var countText by remember { mutableStateOf("5") }
    var provider by remember { mutableStateOf(AIProvider.OPENROUTER) }
    var customRule by remember { mutableStateOf("") }
    var ecoMode by remember { mutableStateOf(true) }

    val models = remember(provider) { AiModelCatalog.curatedModels(provider) }
    var selectedModel by remember(provider) { mutableStateOf(models.firstOrNull()?.id ?: provider.defaultModel) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(LinguaColors.SurfaceBg).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(Modifier.fillMaxWidth()) {
                Text("AI Exercise Studio", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("Target CEFR tier", fontSize = 12.sp, color = LinguaColors.SlateMuted)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CefrLevel.entries.forEach { lvl ->
                        FilterChip(selected = cefr == lvl, onClick = { cefr = lvl }, label = { Text(lvl.name) })
                    }
                }
                Text("Exercise Format", fontSize = 12.sp, color = LinguaColors.SlateMuted)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TaskType.entries.forEach { t ->
                        FilterChip(selected = taskType == t, onClick = { taskType = t }, label = { Text(t.displayLabel) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DifficultyLevel.entries.forEach { d ->
                        FilterChip(selected = difficulty == d, onClick = { difficulty = d }, label = { Text(d.name) })
                    }
                }
                OutlinedTextField(value = topic, onValueChange = { topic = it }, label = { Text("Grammar / Reading Topic") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = domain, onValueChange = { domain = it }, label = { Text("Context Domain") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = countText, onValueChange = { countText = it }, label = { Text("Questions") }, modifier = Modifier.width(100.dp))
                }
                Text("AI Engine (${provider.displayName})", fontSize = 12.sp, color = LinguaColors.SlateMuted)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AIProvider.entries.forEach { p ->
                        FilterChip(selected = provider == p, onClick = { provider = p }, label = { Text(p.name) })
                    }
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    models.forEach { m ->
                        FilterChip(selected = selectedModel == m.id, onClick = { selectedModel = m.id }, label = { Text(m.label) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Eco Token-Saver Mode")
                    Switch(checked = ecoMode, onCheckedChange = { ecoMode = it })
                }
                OutlinedTextField(value = customRule, onValueChange = { customRule = it }, label = { Text("Optional Custom Rule / Prompt") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            val gapTopic = state.studentSummary?.focusGap?.grammarTopic ?: topic
                            viewModel.generateTask(taskType, cefr, difficulty, gapTopic, domain, countText.toIntOrNull() ?: 5, provider, selectedModel, ecoMode, customRule)
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Weakest Gap") }
                    Button(
                        onClick = {
                            viewModel.generateTask(taskType, cefr, difficulty, topic, domain, countText.toIntOrNull() ?: 5, provider, selectedModel, ecoMode, customRule)
                        },
                        enabled = !state.loading,
                        modifier = Modifier.weight(1f)
                    ) { Text("Generate") }
                }
            }
        }
    }
}

/**
 * @brief Card-focus interactive solver driven by TaskSolverEngine with teacher-lock protection.
 */
@Composable
fun TaskSolverScreen(state: LinguaUiState, viewModel: LinguaMobileViewModel) {
    val task = state.activeSolverTask
    var freeformText by remember(task?.id) { mutableStateOf("") }

    if (task == null) {
        Column(modifier = Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("No active exercise selected. Open one from Home or AI Studio.")
        }
        return
    }

    val questions = task.questions ?: emptyList()
    val idx = state.solverQuestionIndex.coerceIn(0, maxOf(0, questions.size - 1))
    val isTeacher = task.isTeacherTask == true

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(LinguaColors.SurfaceBg).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(task.grammarTopic ?: "Practice Exercise", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text(if (isTeacher) "Assigned Homework · Hints Locked" else "Self Practice Mode", fontSize = 12.sp, color = LinguaColors.SlateMuted)
                    }
                    CefrBadge(task.cefrLevel)
                }
                if (!isTeacher) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Instant Feedback Mode", fontSize = 13.sp)
                        Switch(checked = state.instantFeedback, onCheckedChange = { viewModel.toggleInstantFeedback(it) })
                    }
                }
            }
        }

        if (!task.content.isNullOrBlank()) {
            item {
                SectionCard(Modifier.fillMaxWidth()) {
                    Text("Context Passage", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = LinguaColors.SlateMuted)
                    Text(task.content.orEmpty(), fontSize = 14.sp)
                }
            }
        }

        item {
            SectionCard(Modifier.fillMaxWidth()) {
                if (questions.isEmpty()) {
                    Text("Write your response / transcript below:", fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = freeformText, onValueChange = { freeformText = it }, minLines = 5, modifier = Modifier.fillMaxWidth())
                } else {
                    val q = questions[idx]
                    val qId = q.id.orEmpty()
                    val currentAns = state.solverAnswers[qId].orEmpty()
                    val locked = state.instantFeedback && currentAns.isNotBlank() && !isTeacher

                    Text("Question ${idx + 1} of ${questions.size}", fontSize = 12.sp, color = LinguaColors.Indigo, fontWeight = FontWeight.Bold)
                    Text(q.questionText.orEmpty(), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)

                    val opts = q.options ?: emptyList()
                    if (opts.isNotEmpty()) {
                        opts.forEach { opt ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().clickable(enabled = !locked) { viewModel.selectSolverAnswer(qId, opt) }.padding(vertical = 4.dp)
                            ) {
                                RadioButton(selected = currentAns == opt, onClick = { if (!locked) viewModel.selectSolverAnswer(qId, opt) }, enabled = !locked)
                                Text(opt, fontSize = 14.sp)
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = currentAns,
                            onValueChange = { viewModel.selectSolverAnswer(qId, it) },
                            enabled = !locked,
                            label = { Text("Your Answer") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (currentAns.equals("false", ignoreCase = true)) {
                        OutlinedTextField(
                            value = state.solverTfCorrections[qId].orEmpty(),
                            onValueChange = { viewModel.updateSolverTfCorrection(qId, it) },
                            label = { Text("True/False Evidence / Justification") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (locked) {
                        val isRight = currentAns.equals(q.correctAnswer, ignoreCase = true)
                        Text(
                            if (isRight) "Correct! ${q.grammarRule ?: ""}" else "Expected: ${q.correctAnswer}",
                            color = if (isRight) LinguaColors.Emerald else LinguaColors.Rose,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { viewModel.previousSolverQuestion() }, enabled = idx > 0, modifier = Modifier.weight(1f)) { Text("Prev") }
                        OutlinedButton(onClick = { viewModel.nextSolverQuestion() }, enabled = idx < questions.size - 1, modifier = Modifier.weight(1f)) { Text("Next") }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (!isTeacher) {
                        OutlinedButton(onClick = { viewModel.explainCurrentSentence() }, modifier = Modifier.weight(1f)) { Text("Explain") }
                    }
                    Button(onClick = { viewModel.submitActiveSolver(freeformText) }, enabled = !state.loading, modifier = Modifier.weight(1f)) {
                        Text("Submit")
                    }
                }
            }
        }

        state.explainResult?.let { ex ->
            item {
                SectionCard(Modifier.fillMaxWidth()) {
                    Text("AI Sentence Breakdown", fontWeight = FontWeight.Bold, color = LinguaColors.Indigo)
                    Text("Meaning: ${ex.translation ?: "—"}")
                    Text("Grammar: ${ex.grammarBreakdown ?: "—"}")
                    Text(ex.explanation ?: "")
                }
            }
        }
    }
}

/**
 * @brief Academic essay editor, offline submission retry queue, and Zero-Retention OCR image uploader.
 */
@Composable
fun EssayAndOcrScreen(
    state: LinguaUiState,
    viewModel: LinguaMobileViewModel,
    onPickImages: () -> Unit
) {
    var topic by remember { mutableStateOf("Technology and Academic Integrity") }
    var essayText by remember(state.essayDraft) { mutableStateOf(state.essayDraft) }
    val words = TextMetricsHelper.countWords(essayText)

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(LinguaColors.SurfaceBg).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(Modifier.fillMaxWidth()) {
                Text("Essay Studio & Photo OCR", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                OutlinedTextField(value = topic, onValueChange = { topic = it }, label = { Text("Essay Prompt / Topic") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = essayText, onValueChange = { essayText = it }, minLines = 7, label = { Text("Compose Response ($words words)") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { viewModel.saveEssayDraft(essayText) }, modifier = Modifier.weight(1f)) { Text("Save Draft") }
                    Button(onClick = { viewModel.submitEssay(topic, essayText) }, enabled = !state.loading, modifier = Modifier.weight(1f)) { Text("Evaluate") }
                }
            }
        }

        item {
            SectionCard(Modifier.fillMaxWidth()) {
                Text("Zero-Retention Photo Grading", fontWeight = FontWeight.Bold)
                Text("Select handwritten or printed homework pages to transcribe and grade securely.", fontSize = 12.sp, color = LinguaColors.SlateMuted)
                Button(onClick = onPickImages, modifier = Modifier.fillMaxWidth()) { Text("Choose Homework Photos") }
            }
        }

        item {
            SectionCard(Modifier.fillMaxWidth()) {
                Text("Offline Retry Queue (${state.offlineQueueCount})", fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = { viewModel.retryQueuedSubmissions() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Sync Queued Submissions")
                }
            }
        }
    }
}

/**
 * @brief Speaking & pronunciation fluency lab backed by Android SpeechRecognizer and PhoneticAlignmentEngine.
 */
@Composable
fun SpeakingPracticeScreen(
    state: LinguaUiState,
    viewModel: LinguaMobileViewModel,
    onStartMic: () -> Unit
) {
    var reference by remember { mutableStateOf("Think carefully through every methodological hypothesis.") }
    var transcript by remember { mutableStateOf("") }
    var durationSec by remember { mutableStateOf("6") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(LinguaColors.SurfaceBg).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Pronunciation & Fluency Lab", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    TextButton(onClick = { viewModel.loadPronunciationPacks(state.user?.cefrLevel) }) { Text("Load Packs") }
                }
                if (state.pronunciationPacks.isNotEmpty()) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.pronunciationPacks.forEach { pack ->
                            FilterChip(
                                selected = false,
                                onClick = { reference = pack.tongueTwister ?: pack.drillWords.joinToString(" ") },
                                label = { Text(pack.title ?: "Drill") }
                            )
                        }
                    }
                }
                OutlinedTextField(value = reference, onValueChange = { reference = it }, label = { Text("Reference Passage") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = transcript, onValueChange = { transcript = it }, label = { Text("Spoken Transcript") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = durationSec, onValueChange = { durationSec = it }, label = { Text("Sec") }, modifier = Modifier.width(85.dp))
                    OutlinedButton(onClick = onStartMic, modifier = Modifier.weight(1f)) { Text("Mic Capture") }
                    OutlinedButton(onClick = { viewModel.evaluatePronunciation(reference, transcript, durationSec.toIntOrNull() ?: 6) }, modifier = Modifier.weight(1f)) {
                        Text("Analyze")
                    }
                }
                Button(onClick = { viewModel.submitSpeakingDrill(reference, transcript, durationSec.toIntOrNull() ?: 6) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Submit Speaking Attempt")
                }
            }
        }

        state.pronunciationReport?.let { rep ->
            item {
                SectionCard(Modifier.fillMaxWidth()) {
                    Text("Phonetic Alignment: ${rep.overallScore}% overall · ${rep.wpm} WPM", fontWeight = FontWeight.Bold, color = LinguaColors.Indigo)
                    Text("Accuracy: ${rep.accuracyScore}% · Completeness: ${rep.completenessScore}% · Pacing: ${rep.pacingScore}%", fontSize = 12.sp)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        rep.words.forEach { w ->
                            val color = when (w.status) {
                                PhoneticAlignmentEngine.WordStatus.CORRECT -> LinguaColors.Emerald
                                PhoneticAlignmentEngine.WordStatus.MISPRONOUNCED -> LinguaColors.Amber
                                else -> LinguaColors.Rose
                            }
                            Text(w.expected, color = color, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 4.dp))
                        }
                    }
                }
            }
        }
    }
}

/**
 * @brief Computerized Adaptive Testing (CAT) session runner adapting item difficulty dynamically.
 */
@Composable
fun AdaptiveCatScreen(state: LinguaUiState, viewModel: LinguaMobileViewModel) {
    var answer by remember(state.adaptiveQuestion?.id) { mutableStateOf("") }
    val ses = state.adaptiveSession
    val q = state.adaptiveQuestion

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(LinguaColors.SurfaceBg).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionCard(Modifier.fillMaxWidth()) {
                Text("Adaptive CAT Calibration", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(if (ses != null) "Active Tier ${ses.currentDifficulty} / 4 · Question #${ses.currentQuestionIndex + 1}" else "Press Start to resume or begin calibrated assessment.")
                Button(onClick = { viewModel.startOrResumeCat() }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (ses == null) "Start / Resume CAT" else "Refresh Current Question")
                }
            }
        }

        if (q != null) {
            item {
                SectionCard(Modifier.fillMaxWidth()) {
                    Text(q.questionText.orEmpty(), fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    OutlinedTextField(value = answer, onValueChange = { answer = it }, label = { Text("Your Answer") }, modifier = Modifier.fillMaxWidth())
                    Button(onClick = { viewModel.submitCatAnswer(answer) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Submit & Adapt Difficulty")
                    }
                }
            }
        }

        state.adaptiveFeedback?.let { fb ->
            item {
                SectionCard(Modifier.fillMaxWidth()) {
                    Text(if (fb.correct) "Correct! Tier -> ${fb.newDifficulty}" else "Expected: ${fb.correctAnswer}", fontWeight = FontWeight.Bold)
                    Text(fb.explanation.orEmpty(), fontSize = 13.sp)
                }
            }
        }
    }
}
