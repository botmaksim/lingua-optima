/**
 * @file AdaptiveSession.tsx
 * @brief Interactive Computerized Adaptive Testing (CAT) testing interface with dynamic difficulty calibration.
 */

import React, { useState, useEffect, useCallback } from 'react';
import { useParams, useNavigate } from 'react-router-dom';
import {
  CheckCircle2,
  XCircle,
  ArrowRight,
  Zap,
  Sparkles,
  FileText,
  AlertCircle,
  RotateCcw,
  LogOut,
  Flag,
} from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import { sessionApi } from '../../api/sessionApi';
import { taskApi } from '../../api/taskApi';
import { Task, CefrLevel } from '../../types/task';
import { CefrBadge } from '../common/CefrBadge';
import { SessionState, QuestionResponse, AnswerFeedback } from '../../types/session';
import { LoadingSpinner } from '../common/LoadingSpinner';

type CatTaskFormat = 'MCQ' | 'GAP_FILL' | 'OPEN_BRACKETS';

const CAT_LEVELS: CefrLevel[] = ['A1', 'A2', 'B1', 'B2', 'C1', 'C2'];
const CAT_FORMATS: { id: CatTaskFormat; label: string }[] = [
  { id: 'MCQ', label: 'Multiple Choice' },
  { id: 'GAP_FILL', label: 'Gap Fill' },
  { id: 'OPEN_BRACKETS', label: 'Open Brackets' },
];

/**
 * @brief Checks whether a task uses discrete questions compatible with step-by-step Adaptive CAT calibration.
 * @param task Candidate task entity.
 * @return True if task is question-based and submittable.
 */
const isCatCompatibleTask = (task: Task): boolean =>
  task.type !== 'ESSAY' && task.type !== 'SPEAKING' && task.canSubmit !== false;

/**
 * @brief Student adaptive testing session component.
 * @return React component element.
 */
export const AdaptiveSession: React.FC = () => {
  const { assignmentId } = useParams<{ assignmentId: string }>();
  const navigate = useNavigate();
  const { user } = useAuth();

  const [session, setSession] = useState<SessionState | null>(null);
  const [currentQuestion, setCurrentQuestion] = useState<QuestionResponse | null>(null);
  const [selectedAnswer, setSelectedAnswer] = useState<string>('');
  const [feedback, setFeedback] = useState<AnswerFeedback | null>(null);
  const [availableTasks, setAvailableTasks] = useState<Task[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [isGenerating, setIsGenerating] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const [diagnosticLevel, setDiagnosticLevel] = useState<CefrLevel>(user?.cefrLevel || 'B1');
  const [diagnosticTopic, setDiagnosticTopic] = useState<string>('Adaptive Grammar Placement');
  const [diagnosticType, setDiagnosticType] = useState<CatTaskFormat>('MCQ');

  useEffect(() => {
    if (user?.cefrLevel) {
      setDiagnosticLevel(user.cefrLevel);
    }
  }, [user?.cefrLevel]);

  const loadCompatibleTasks = useCallback(async () => {
    const tasks = await taskApi.getTasks().catch(() => [] as Task[]);
    setAvailableTasks(tasks.filter(isCatCompatibleTask));
  }, []);

  /**
   * @brief Starts a fresh Adaptive CAT session for the target task or assignment ID and fetches its first calibrated item.
   * @param targetId Assignment UUID or Task UUID.
   */
  const startCatForTarget = useCallback(
    async (targetId: string) => {
      setIsLoading(true);
      setError(null);
      setFeedback(null);
      setSelectedAnswer('');
      try {
        const started = await sessionApi.startSession(targetId);
        setSession(started);
        const q = await sessionApi.getNextQuestion(started.id);
        setCurrentQuestion(q);
      } catch (err: any) {
        setSession(null);
        setCurrentQuestion(null);
        setError(err?.response?.data?.message || err?.message || 'Unable to start Adaptive CAT session for this task.');
        await loadCompatibleTasks();
      } finally {
        setIsLoading(false);
      }
    },
    [loadCompatibleTasks]
  );

  useEffect(() => {
    let activeMount = true;
    const initSession = async () => {
      setIsLoading(true);
      setError(null);
      try {
        if (assignmentId) {
          const started = await sessionApi.startSession(assignmentId);
          if (!activeMount) return;
          setSession(started);
          const q = await sessionApi.getNextQuestion(started.id);
          if (!activeMount) return;
          setCurrentQuestion(q);
        } else {
          const active = await sessionApi.getActiveSession();
          if (!activeMount) return;
          if (active) {
            setSession(active);
            const q = await sessionApi.getNextQuestion(active.id);
            if (!activeMount) return;
            setCurrentQuestion(q);
          } else {
            await loadCompatibleTasks();
          }
        }
      } catch (err: any) {
        if (!activeMount) return;
        setSession(null);
        setCurrentQuestion(null);
        setError(err?.response?.data?.message || err?.message || 'Failed to initialize adaptive session.');
        await loadCompatibleTasks();
      } finally {
        if (activeMount) {
          setIsLoading(false);
        }
      }
    };
    initSession();
    return () => {
      activeMount = false;
    };
  }, [assignmentId, loadCompatibleTasks]);

  /**
   * @brief Generates a 10-question multi-tier (1-4) diagnostic bank and immediately launches Adaptive CAT.
   */
  const handleGenerateAndStartCat = async (e?: React.FormEvent) => {
    if (e) e.preventDefault();
    setIsGenerating(true);
    setError(null);
    try {
      const created = await taskApi.generateTask({
        cefrLevel: diagnosticLevel,
        grammarTopic: diagnosticTopic.trim() || 'Adaptive Grammar Placement',
        domain: 'Academic & General English',
        taskType: diagnosticType,
        difficulty: 'MEDIUM',
        numberOfQuestions: 10,
        ecoMode: true,
      });
      await startCatForTarget(created.assignmentId || created.id);
    } catch (err: any) {
      setError(
        err?.response?.data?.message ||
          err?.message ||
          'Failed to generate 10-question Adaptive CAT diagnostic. Check AI provider or BYOK key.'
      );
    } finally {
      setIsGenerating(false);
    }
  };

  /**
   * @brief Submits the active answer to evaluate correctness and adapt the difficulty level for the next item.
   */
  const handleSubmitAnswer = async () => {
    if (!session || !currentQuestion || !selectedAnswer.trim()) return;
    setIsSubmitting(true);
    setError(null);

    try {
      const fb = await sessionApi.submitAnswer(session.id, {
        questionId: currentQuestion.id,
        answer: selectedAnswer.trim(),
      });
      setFeedback(fb);
      setSession((prev) =>
        prev
          ? {
              ...prev,
              currentDifficulty: fb.newDifficulty,
              currentQuestionIndex: fb.currentQuestionIndex,
              totalQuestions: fb.totalQuestions ?? prev.totalQuestions,
            }
          : prev
      );
    } catch (err: any) {
      setError(err?.response?.data?.message || err?.message || 'Failed to submit adaptive answer.');
    } finally {
      setIsSubmitting(false);
    }
  };

  /**
   * @brief Advances to the next calibrated question or finalizes the session and navigates to the graded report.
   */
  const handleNextQuestion = async () => {
    if (!session) return;

    if (feedback?.completed) {
      setIsLoading(true);
      setError(null);
      try {
        const result = await sessionApi.completeSession(session.id);
        navigate(`/student/review/${result.id}`);
      } catch (err: any) {
        setError(err?.response?.data?.message || err?.message || 'Failed to complete adaptive session.');
        setIsLoading(false);
      }
      return;
    }

    setIsLoading(true);
    setError(null);
    setFeedback(null);
    setSelectedAnswer('');

    try {
      const q = await sessionApi.getNextQuestion(session.id);
      setCurrentQuestion(q);
    } catch (err: any) {
      setError(err?.response?.data?.message || err?.message || 'Failed to fetch next calibrated question.');
    } finally {
      setIsLoading(false);
    }
  };

  /**
   * @brief Finalizes an in-progress CAT session early and opens its weighted mastery report.
   */
  const handleCompleteEarly = async () => {
    if (!session || session.currentQuestionIndex <= 0) return;
    setIsLoading(true);
    setError(null);
    try {
      const result = await sessionApi.completeSession(session.id);
      navigate(`/student/review/${result.id}`);
    } catch (err: any) {
      setError(err?.response?.data?.message || err?.message || 'Failed to complete session.');
      setIsLoading(false);
    }
  };

  /**
   * @brief Abandons the current active session so the student can choose or generate another CAT test.
   */
  const handleAbandonSession = async () => {
    if (!session) return;
    setIsLoading(true);
    setError(null);
    try {
      await sessionApi.abandonSession(session.id);
      setSession(null);
      setCurrentQuestion(null);
      setFeedback(null);
      setSelectedAnswer('');
      if (assignmentId) {
        navigate('/student/session', { replace: true });
      }
      await loadCompatibleTasks();
    } catch (err: any) {
      setError(err?.response?.data?.message || err?.message || 'Failed to exit adaptive session.');
    } finally {
      setIsLoading(false);
    }
  };

  if (isLoading || isGenerating) {
    return (
      <LoadingSpinner
        size="lg"
        message={
          isGenerating
            ? 'Generating calibrated 10-question Adaptive CAT bank (Tiers 1–4)...'
            : 'Calibrating adaptive CAT question...'
        }
      />
    );
  }

  if (!session || !currentQuestion) {
    return (
      <div className="max-w-3xl mx-auto space-y-6 animate-in fade-in duration-200">
        <div className="bg-slate-900 rounded-3xl p-6 sm:p-8 text-white border border-slate-800 shadow-sm space-y-3">
          <div className="flex items-center space-x-2 text-xs font-bold uppercase tracking-wider text-slate-400">
            <Zap className="w-4 h-4 text-primary" />
            <span>Computerized Adaptive Testing (CAT)</span>
          </div>
          <h1 className="text-2xl sm:text-3xl font-black tracking-tight">
            Dynamic CEFR Diagnostic Testing
          </h1>
          <p className="text-slate-300 text-sm leading-relaxed max-w-xl">
            Unlike static card tests where questions are browsed freely, Adaptive CAT delivers one calibrated item at a time. Each answer immediately shifts upcoming difficulty between Tier 1 and Tier 4 and computes a difficulty-weighted mastery score.
          </p>
        </div>

        {error && (
          <div
            role="alert"
            className="p-4 rounded-2xl bg-rose-50 border border-rose-200 text-rose-900 text-xs sm:text-sm flex items-start space-x-3"
          >
            <AlertCircle className="w-5 h-5 text-rose-600 flex-shrink-0 mt-0.5" />
            <div className="flex-1 space-y-2">
              <p className="font-semibold">{error}</p>
              <div className="flex flex-wrap gap-2">
                <button
                  type="button"
                  onClick={() => handleGenerateAndStartCat()}
                  className="px-3 py-1.5 rounded-xl bg-rose-600 hover:bg-rose-700 text-white text-xs font-bold transition inline-flex items-center space-x-1"
                >
                  <RotateCcw className="w-3.5 h-3.5" />
                  <span>Retry Diagnostic</span>
                </button>
                <button
                  type="button"
                  onClick={() => navigate('/profile')}
                  className="px-3 py-1.5 rounded-xl bg-white hover:bg-slate-50 text-slate-700 border border-slate-300 text-xs font-semibold transition"
                >
                  Configure BYOK API Key
                </button>
              </div>
            </div>
          </div>
        )}

        <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
          <div className="bg-white rounded-2xl p-5 border border-slate-100 shadow-sm space-y-1">
            <div className="text-xs font-bold text-slate-400 uppercase tracking-wider">Sequential IRT</div>
            <div className="text-lg font-black text-slate-900">10 Questions</div>
            <p className="text-xs text-slate-500">One item at a time; next item depends on your accuracy.</p>
          </div>
          <div className="bg-white rounded-2xl p-5 border border-slate-100 shadow-sm space-y-1">
            <div className="text-xs font-bold text-slate-400 uppercase tracking-wider">Difficulty Scale</div>
            <div className="text-lg font-black text-slate-900">Tiers 1 – 4</div>
            <p className="text-xs text-slate-500">Real-time upward/downward calibration per answer.</p>
          </div>
          <div className="bg-white rounded-2xl p-5 border border-slate-100 shadow-sm space-y-1">
            <div className="text-xs font-bold text-slate-400 uppercase tracking-wider">Scoring</div>
            <div className="text-lg font-black text-slate-900">Tier-Weighted</div>
            <p className="text-xs text-slate-500">Harder items weigh up to 4x more in final mastery.</p>
          </div>
        </div>

        <form
          onSubmit={handleGenerateAndStartCat}
          className="bg-white rounded-3xl p-6 border border-slate-100 shadow-sm space-y-5"
        >
          <div className="flex items-center justify-between flex-wrap gap-2">
            <h2 className="text-base font-bold text-slate-900 flex items-center space-x-2">
              <Sparkles className="w-4 h-4 text-primary" />
              <span>Start Calibrated Adaptive CAT Diagnostic</span>
            </h2>
            <CefrBadge level={diagnosticLevel} size="sm" />
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div className="space-y-2">
              <label className="block text-xs font-bold text-slate-500 uppercase tracking-wider">
                CEFR Benchmark
              </label>
              <div className="grid grid-cols-6 gap-1.5">
                {CAT_LEVELS.map((lvl) => (
                  <button
                    key={lvl}
                    type="button"
                    aria-pressed={diagnosticLevel === lvl}
                    onClick={() => setDiagnosticLevel(lvl)}
                    className={`py-2 rounded-xl text-xs font-bold border transition ${
                      diagnosticLevel === lvl
                        ? 'border-primary bg-indigo-50 text-primary ring-2 ring-primary/20'
                        : 'border-slate-200 text-slate-600 hover:bg-slate-50'
                    }`}
                  >
                    {lvl}
                  </button>
                ))}
              </div>
            </div>

            <div className="space-y-2">
              <label className="block text-xs font-bold text-slate-500 uppercase tracking-wider">
                Question Format
              </label>
              <div className="grid grid-cols-3 gap-1.5">
                {CAT_FORMATS.map((fmt) => (
                  <button
                    key={fmt.id}
                    type="button"
                    aria-pressed={diagnosticType === fmt.id}
                    onClick={() => setDiagnosticType(fmt.id)}
                    className={`py-2 px-2 rounded-xl text-xs font-bold border transition truncate ${
                      diagnosticType === fmt.id
                        ? 'border-primary bg-indigo-50 text-primary ring-2 ring-primary/20'
                        : 'border-slate-200 text-slate-600 hover:bg-slate-50'
                    }`}
                  >
                    {fmt.label}
                  </button>
                ))}
              </div>
            </div>
          </div>

          <div className="space-y-1.5">
            <label htmlFor="cat-topic-input" className="block text-xs font-bold text-slate-500 uppercase tracking-wider">
              Grammar / Placement Focus
            </label>
            <input
              id="cat-topic-input"
              type="text"
              value={diagnosticTopic}
              onChange={(e) => setDiagnosticTopic(e.target.value)}
              placeholder="e.g. Mixed Conditionals, Tense Consistency, Adaptive Placement"
              className="w-full px-4 py-3 rounded-2xl border border-slate-200 text-sm focus:outline-none focus:ring-2 focus:ring-primary/20 focus:border-primary"
            />
          </div>

          <div className="flex flex-wrap items-center gap-3">
            <button
              type="submit"
              className="flex-1 sm:flex-initial py-3.5 px-6 rounded-2xl bg-primary hover:bg-primary-hover text-white font-bold text-sm shadow-sm transition flex items-center justify-center space-x-2"
            >
              <Zap className="w-4 h-4" />
              <span>Generate &amp; Start Adaptive CAT (10 Questions)</span>
            </button>
            <button
              type="button"
              onClick={() => navigate('/student')}
              className="py-3 px-5 rounded-2xl text-slate-500 hover:text-slate-800 text-sm font-semibold transition"
            >
              Return to Dashboard
            </button>
          </div>
        </form>

        {availableTasks.length > 0 && (
          <div className="bg-white rounded-3xl p-6 border border-slate-100 shadow-sm space-y-4">
            <div className="flex items-center justify-between flex-wrap gap-2">
              <h2 className="text-base font-bold text-slate-900 flex items-center space-x-2">
                <FileText className="w-4 h-4 text-primary" />
                <span>Launch Adaptive CAT on Existing Tasks</span>
              </h2>
              <span className="text-[11px] font-medium text-slate-400">
                Runs step-by-step IRT adaptation instead of card navigation
              </span>
            </div>
            <div className="space-y-3">
              {availableTasks.slice(0, 5).map((t) => (
                <div
                  key={t.id}
                  onClick={() => startCatForTarget(t.assignmentId || t.id)}
                  className="p-4 rounded-2xl border border-slate-100 hover:border-indigo-200 hover:shadow-sm transition cursor-pointer flex flex-col sm:flex-row sm:items-center justify-between gap-3 group"
                >
                  <div className="space-y-1">
                    <div className="flex items-center space-x-2">
                      <CefrBadge level={t.cefrLevel} size="sm" />
                      <span className="text-xs font-semibold px-2 py-0.5 rounded-md bg-slate-100 text-slate-700">
                        {t.type}
                      </span>
                      {t.assignedByName && (
                        <span className="text-[11px] font-semibold text-indigo-700 bg-indigo-50 px-2 py-0.5 rounded-md">
                          {t.assignedByName}
                        </span>
                      )}
                    </div>
                    <p className="text-sm font-bold text-slate-800 group-hover:text-primary transition">
                      {t.grammarTopic || 'General Practice'}
                    </p>
                  </div>
                  <div className="flex items-center space-x-2 self-end sm:self-center">
                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        navigate(`/student/task/${t.id}`);
                      }}
                      className="py-2 px-3 rounded-xl border border-slate-200 text-slate-600 hover:bg-slate-50 font-semibold text-xs transition"
                    >
                      Regular Cards
                    </button>
                    <button
                      type="button"
                      onClick={(e) => {
                        e.stopPropagation();
                        startCatForTarget(t.assignmentId || t.id);
                      }}
                      className="py-2 px-4 rounded-xl bg-indigo-50 text-primary font-bold text-xs group-hover:bg-primary group-hover:text-white transition inline-flex items-center space-x-1.5"
                    >
                      <Zap className="w-3.5 h-3.5" />
                      <span>Start Adaptive CAT</span>
                    </button>
                  </div>
                </div>
              ))}
            </div>
          </div>
        )}
      </div>
    );
  }

  const totalQuestions = Math.max(1, feedback?.totalQuestions || session.totalQuestions || 10);
  const currentIdx = feedback ? feedback.currentQuestionIndex : session.currentQuestionIndex;
  const activeStepDisplay = feedback ? Math.min(totalQuestions, currentIdx) : Math.min(totalQuestions, currentIdx + 1);
  const progressPercent = Math.min(100, Math.round((activeStepDisplay / totalQuestions) * 100));
  const activeDifficulty = feedback ? feedback.newDifficulty : currentQuestion.difficulty || session.currentDifficulty || 2;

  return (
    <div className="max-w-2xl mx-auto space-y-6">
      <div className="bg-white rounded-3xl p-6 border border-slate-100 shadow-sm space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center space-x-2">
            <Zap className="w-5 h-5 text-amber-500 fill-amber-500" />
            <div>
              <span className="text-sm font-bold text-slate-800 block">Adaptive CAT Session</span>
              <span className="text-[11px] text-slate-400">
                Sequential calibration — answer current item to adapt next tier
              </span>
            </div>
          </div>
          <div className="flex items-center space-x-2">
            <div className="flex items-center space-x-1.5 text-xs font-bold px-2.5 py-1 rounded-full bg-slate-100 text-slate-700">
              <span>Difficulty Tier:</span>
              <span className="text-primary font-mono text-sm">{activeDifficulty}/4</span>
            </div>
            {session.currentQuestionIndex > 0 && !feedback?.completed && (
              <button
                type="button"
                onClick={handleCompleteEarly}
                className="px-2.5 py-1 rounded-xl border border-emerald-200 bg-emerald-50 hover:bg-emerald-100 text-emerald-700 text-xs font-bold transition inline-flex items-center space-x-1"
                title="Grade answered items now"
              >
                <Flag className="w-3 h-3" />
                <span>Finish Early</span>
              </button>
            )}
            <button
              type="button"
              onClick={handleAbandonSession}
              className="px-2.5 py-1 rounded-xl border border-slate-200 hover:bg-slate-100 text-slate-600 text-xs font-semibold transition inline-flex items-center space-x-1"
              title="Exit adaptive session"
            >
              <LogOut className="w-3 h-3" />
              <span>Exit</span>
            </button>
          </div>
        </div>

        <div className="space-y-1.5">
          <div className="flex justify-between text-xs text-slate-500 font-medium">
            <span>
              Question {activeStepDisplay} of {totalQuestions}
            </span>
            <span>{progressPercent}% Complete</span>
          </div>
          <div
            role="progressbar"
            aria-label="Adaptive session progress"
            aria-valuemin={0}
            aria-valuemax={totalQuestions}
            aria-valuenow={activeStepDisplay}
            className="w-full bg-slate-100 rounded-full h-2 overflow-hidden"
          >
            <div
              className="bg-primary h-2 rounded-full transition-all duration-300"
              style={{ width: `${progressPercent}%` }}
            />
          </div>
        </div>
      </div>

      {error && (
        <div
          role="alert"
          className="p-4 rounded-2xl bg-rose-50 border border-rose-200 text-rose-900 text-xs sm:text-sm flex items-center space-x-2"
        >
          <AlertCircle className="w-4 h-4 text-rose-600 flex-shrink-0" />
          <span>{error}</span>
        </div>
      )}

      <div className="bg-white rounded-3xl p-6 sm:p-8 border border-slate-100 shadow-sm space-y-6">
        <div className="space-y-2">
          <span className="text-xs font-bold text-slate-400 uppercase tracking-wider">
            Rule: {currentQuestion.grammarRule || 'Grammar'} · Item Tier {currentQuestion.difficulty}/4
          </span>
          <h2 className="text-lg font-bold text-slate-900 leading-snug">
            {currentQuestion.questionText}
          </h2>
        </div>

        {Array.isArray(currentQuestion.options) && currentQuestion.options.length > 0 ? (
          <div className="space-y-3">
            {currentQuestion.options.map((opt, idx) => {
              const isSelected = selectedAnswer === opt;
              return (
                <button
                  type="button"
                  key={idx}
                  aria-pressed={isSelected}
                  disabled={!!feedback}
                  onClick={() => setSelectedAnswer(opt)}
                  className={`w-full text-left p-4 rounded-2xl border text-sm font-medium transition flex items-center justify-between ${
                    isSelected
                      ? 'border-primary bg-indigo-50/60 text-primary font-semibold'
                      : 'border-slate-200 hover:border-slate-300 text-slate-700'
                  } ${feedback ? 'cursor-default' : ''}`}
                >
                  <span>{opt}</span>
                  {isSelected && <CheckCircle2 className="w-4 h-4 text-primary flex-shrink-0" />}
                </button>
              );
            })}
          </div>
        ) : (
          <input
            type="text"
            disabled={!!feedback}
            placeholder="Type your answer..."
            value={selectedAnswer}
            onChange={(e) => setSelectedAnswer(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter' && !feedback && selectedAnswer.trim() && !isSubmitting) {
                e.preventDefault();
                handleSubmitAnswer();
              }
            }}
            className="w-full p-4 rounded-2xl border border-slate-200 text-sm focus:outline-none focus:ring-2 focus:ring-primary/20 focus:border-primary transition"
          />
        )}

        {feedback && (
          <div
            aria-live="polite"
            className={`p-5 rounded-2xl border flex items-start space-x-3 animate-in fade-in duration-200 ${
              feedback.correct
                ? 'bg-emerald-50/80 border-emerald-200 text-emerald-900'
                : 'bg-rose-50/80 border-rose-200 text-rose-900'
            }`}
          >
            {feedback.correct ? (
              <CheckCircle2 className="w-5 h-5 text-emerald-600 flex-shrink-0 mt-0.5" />
            ) : (
              <XCircle className="w-5 h-5 text-rose-600 flex-shrink-0 mt-0.5" />
            )}
            <div className="space-y-1">
              <p className="text-sm font-bold">
                {feedback.correct
                  ? `Spot on! Calibrating next item to Tier ${feedback.newDifficulty}/4.`
                  : `Incorrect. Next item calibrated to Tier ${feedback.newDifficulty}/4.`}
              </p>
              <p className="text-xs text-slate-700">{feedback.explanation}</p>
            </div>
          </div>
        )}

        {!feedback ? (
          <button
            type="button"
            onClick={handleSubmitAnswer}
            disabled={!selectedAnswer.trim() || isSubmitting}
            className="w-full py-4 rounded-2xl bg-primary hover:bg-primary-hover text-white font-bold transition shadow-md shadow-indigo-100 disabled:opacity-40"
          >
            {isSubmitting ? 'Checking...' : 'Submit Answer'}
          </button>
        ) : (
          <button
            type="button"
            onClick={handleNextQuestion}
            className="w-full py-4 rounded-2xl bg-slate-900 hover:bg-black text-white font-bold transition flex items-center justify-center space-x-2"
          >
            <span>{feedback.completed ? 'Complete Session & View Report' : 'Next Question'}</span>
            <ArrowRight className="w-4 h-4" />
          </button>
        )}
      </div>
    </div>
  );
};
