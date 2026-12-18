/**
 * @file SubmissionDetailInspector.tsx
 * @brief Reusable full-detail submission viewer and editor for per-question student answers, raw OCR/essay text, highlights, comments, and scores.
 */

import React, { useEffect, useState } from 'react';
import {
  CheckCircle2,
  XCircle,
  Edit3,
  BookOpen,
  Bot,
  Lightbulb,
  Save,
  Mic,
  Volume2,
  AlertTriangle,
  ExternalLink,
  FileText,
} from 'lucide-react';
import { submissionApi } from '../../api/submissionApi';
import { SubmissionResult, SentenceCorrection, SubmissionItem } from '../../types/submission';
import { useNotificationStore } from '../../store/notificationStore';
import { AnnotatedTextReview } from '../common/AnnotatedTextReview';
import { speakText } from '../../utils/phonetics';

/**
 * @brief Formats earned points derived from percentage and assignment max points cleanly.
 * @param percentage Effective score percentage on 0-100 scale.
 * @param totalPoints Maximum assignment points (defaults to 100).
 * @return Formatted numeric points rounded to 1 decimal place.
 */
export function computeEarnedPoints(percentage: number | undefined, totalPoints: number | undefined): number {
  const maxPts = totalPoints && totalPoints > 0 ? totalPoints : 100;
  const pct = typeof percentage === 'number' && !Number.isNaN(percentage) ? percentage : 0;
  return Math.round(((pct / 100) * maxPts) * 10) / 10;
}

/**
 * @brief Props for SubmissionDetailInspector component.
 */
export interface SubmissionDetailInspectorProps {
  /** @brief Target student submission being inspected and edited. */
  submission: SubmissionResult;
  /** @brief Callback invoked after any save mutates the submission record. */
  onSubmissionUpdated: (updated: SubmissionResult) => void;
  /** @brief Optional callback opening the full Submissions Queue page for this item. */
  onOpenInSubmissionsPage?: (submission: SubmissionResult) => void;
  /** @brief Whether to show compact inline Points & Percentage override controls in the diagnostic banner. */
  showInlineScoreControls?: boolean;
}

/**
 * @brief Full-detail interactive submission inspector shared across SubmissionsReview and Cohort Gradebook.
 * @param props Component properties.
 * @return JSX submission inspection and editing workspace.
 */
export const SubmissionDetailInspector: React.FC<SubmissionDetailInspectorProps> = ({
  submission: sub,
  onSubmissionUpdated,
  onOpenInSubmissionsPage,
  showInlineScoreControls = true,
}) => {
  const { addToast } = useNotificationStore();

  const [editingFeedback, setEditingFeedback] = useState(false);
  const [feedbackDraft, setFeedbackDraft] = useState(sub.feedback || '');

  const [editingComment, setEditingComment] = useState(false);
  const [commentDraft, setCommentDraft] = useState(sub.teacherComment || '');
  const [isSavingInline, setIsSavingInline] = useState(false);

  const [editingRawText, setEditingRawText] = useState(false);
  const [rawTextDraft, setRawTextDraft] = useState(sub.originalText || '');

  const [correctionsDraft, setCorrectionsDraft] = useState<SentenceCorrection[] | null>(null);
  const [itemsDraft, setItemsDraft] = useState<SubmissionItem[] | null>(null);
  const [isSavingDiagnostics, setIsSavingDiagnostics] = useState(false);

  const [editingItemExplanation, setEditingItemExplanation] = useState<number | null>(null);
  const [itemExplanationDraft, setItemExplanationDraft] = useState('');

  const [editingItemAnswer, setEditingItemAnswer] = useState<number | null>(null);
  const [itemAnswerDraft, setItemAnswerDraft] = useState('');

  const maxPts = sub.totalPoints && sub.totalPoints > 0 ? sub.totalPoints : 100;
  const activePct = sub.overrideScore ?? sub.effectiveScore ?? sub.score ?? 0;
  const [pointsOverrideDraft, setPointsOverrideDraft] = useState<string>(String(computeEarnedPoints(activePct, maxPts)));
  const [pctOverrideDraft, setPctOverrideDraft] = useState<number>(Math.round(activePct * 10) / 10);

  useEffect(() => {
    setFeedbackDraft(sub.feedback || '');
    setCommentDraft(sub.teacherComment || '');
    setRawTextDraft(sub.originalText || '');
    setCorrectionsDraft(null);
    setItemsDraft(null);
    setEditingFeedback(false);
    setEditingComment(false);
    setEditingRawText(false);
    setEditingItemExplanation(null);
    setEditingItemAnswer(null);
    const pct = sub.overrideScore ?? sub.effectiveScore ?? sub.score ?? 0;
    const pts = sub.totalPoints && sub.totalPoints > 0 ? sub.totalPoints : 100;
    setPctOverrideDraft(Math.round(pct * 10) / 10);
    setPointsOverrideDraft(String(computeEarnedPoints(pct, pts)));
  }, [sub.id, sub.feedback, sub.teacherComment, sub.originalText, sub.overrideScore, sub.effectiveScore, sub.score, sub.totalPoints]);

  const getCorrections = (): SentenceCorrection[] => {
    if (correctionsDraft) return correctionsDraft;
    if (sub.corrections && sub.corrections.length > 0) return sub.corrections;
    if (sub.rubric?.corrections && Array.isArray(sub.rubric.corrections)) return sub.rubric.corrections;
    return [];
  };

  const getItems = (): SubmissionItem[] => {
    if (itemsDraft) return itemsDraft;
    if (sub.items && sub.items.length > 0) {
      return sub.items.map((it: any) => ({
        ...it,
        isCorrect: it.isCorrect ?? it.correct ?? false,
        isSkipped: it.isSkipped ?? it.skipped ?? false,
      }));
    }
    return [];
  };

  const syncScoreFromItems = (updatedItems: SubmissionItem[]) => {
    if (updatedItems.length === 0) return;
    const totalWeight = updatedItems.reduce((acc, it) => acc + (it.points || 10), 0);
    const earnedWeight = updatedItems.filter((it) => it.isCorrect).reduce((acc, it) => acc + (it.points || 10), 0);
    if (totalWeight > 0) {
      const nextPct = Math.round((earnedWeight / totalWeight) * 100);
      setPctOverrideDraft(nextPct);
      setPointsOverrideDraft(String(computeEarnedPoints(nextPct, maxPts)));
    }
  };

  const handleToggleItemCorrectness = (qNum: number) => {
    const updated = getItems().map((it) =>
      it.questionNumber === qNum ? { ...it, isCorrect: !it.isCorrect } : it
    );
    setItemsDraft(updated);
    syncScoreFromItems(updated);
  };

  const handleSaveItemExplanation = (qNum: number) => {
    const updated = getItems().map((it) =>
      it.questionNumber === qNum ? { ...it, explanation: itemExplanationDraft } : it
    );
    setItemsDraft(updated);
    setEditingItemExplanation(null);
  };

  const handleSaveItemAnswer = (qNum: number) => {
    const clean = itemAnswerDraft;
    const updated = getItems().map((it) => {
      if (it.questionNumber !== qNum) return it;
      const normalizedAns = clean.trim().toLowerCase();
      const normalizedCorrect = (it.correctAnswer || '').trim().toLowerCase();
      const autoCorrect = normalizedAns !== '' && normalizedAns === normalizedCorrect ? true : it.isCorrect;
      return {
        ...it,
        studentAnswer: clean,
        isSkipped: normalizedAns === '',
        isCorrect: autoCorrect,
      };
    });
    setItemsDraft(updated);
    syncScoreFromItems(updated);
    setEditingItemAnswer(null);
  };

  const handlePointsInputChange = (val: string) => {
    setPointsOverrideDraft(val);
    const numeric = Number(val);
    if (!Number.isNaN(numeric) && maxPts > 0) {
      const clampedPts = Math.max(0, Math.min(maxPts, numeric));
      setPctOverrideDraft(Math.round((clampedPts / maxPts) * 1000) / 10);
    }
  };

  const handlePctInputChange = (val: number) => {
    const clampedPct = Math.max(0, Math.min(100, val));
    setPctOverrideDraft(clampedPct);
    setPointsOverrideDraft(String(computeEarnedPoints(clampedPct, maxPts)));
  };

  const handleSaveDiagnostics = async () => {
    const corrs = getCorrections();
    const items = getItems();

    setIsSavingDiagnostics(true);
    try {
      const updated = await submissionApi.overrideScore(sub.id, {
        overrideScore: Number(pctOverrideDraft),
        teacherComment: commentDraft !== (sub.teacherComment || '') ? commentDraft : sub.teacherComment,
        feedback: feedbackDraft !== (sub.feedback || '') ? feedbackDraft : sub.feedback,
        originalText: rawTextDraft !== (sub.originalText || '') ? rawTextDraft : undefined,
        corrections: corrs,
        items: items.length > 0 ? items : undefined,
      });

      onSubmissionUpdated({
        ...sub,
        ...updated,
        originalText: rawTextDraft,
        corrections: corrs,
        items,
      });

      setEditingRawText(false);
      addToast({
        type: 'success',
        title: 'Diagnostic Overrides Saved',
        message: 'Answers, mistake highlights, comments, and points updated.',
      });
    } catch (err) {
      console.error('Failed to save diagnostic overrides:', err);
      addToast({
        type: 'error',
        title: 'Save Failed',
        message: 'Could not update submission details. Please try again.',
      });
    } finally {
      setIsSavingDiagnostics(false);
    }
  };

  const handleSaveInlineFeedback = async () => {
    setIsSavingInline(true);
    try {
      const updated = await submissionApi.overrideScore(sub.id, {
        overrideScore: sub.overrideScore ?? sub.score,
        teacherComment: sub.teacherComment,
        feedback: feedbackDraft,
      });
      onSubmissionUpdated({ ...sub, ...updated });
      setEditingFeedback(false);
      addToast({
        type: 'success',
        title: 'AI Comment Updated',
        message: 'AI diagnostic evaluation feedback has been updated.',
      });
    } catch (err) {
      console.error('Failed to update AI feedback:', err);
      addToast({
        type: 'error',
        title: 'Save Failed',
        message: 'Could not update AI diagnostic feedback.',
      });
    } finally {
      setIsSavingInline(false);
    }
  };

  const handleSaveInlineComment = async () => {
    setIsSavingInline(true);
    try {
      const updated = await submissionApi.overrideScore(sub.id, {
        overrideScore: sub.overrideScore ?? sub.score,
        teacherComment: commentDraft,
        feedback: sub.feedback,
      });
      onSubmissionUpdated({ ...sub, ...updated });
      setEditingComment(false);
      addToast({
        type: 'success',
        title: 'Teacher Advice Saved',
        message: 'Personalized student advice has been saved.',
      });
    } catch (err) {
      console.error('Failed to update teacher comment:', err);
      addToast({
        type: 'error',
        title: 'Save Failed',
        message: 'Could not update teacher advice.',
      });
    } finally {
      setIsSavingInline(false);
    }
  };

  const handleSaveRawTextOnly = async () => {
    setIsSavingInline(true);
    try {
      const corrs = getCorrections();
      const items = getItems();
      const updated = await submissionApi.overrideScore(sub.id, {
        overrideScore: sub.overrideScore ?? sub.score,
        teacherComment: sub.teacherComment,
        feedback: sub.feedback,
        originalText: rawTextDraft,
        corrections: corrs.length > 0 ? corrs : undefined,
        items: items.length > 0 ? items : undefined,
      });
      onSubmissionUpdated({ ...sub, ...updated, originalText: rawTextDraft });
      setEditingRawText(false);
      addToast({
        type: 'success',
        title: 'Student Text Updated',
        message: 'Updated student response text has been persisted.',
      });
    } catch (err) {
      console.error('Failed to update student text:', err);
      addToast({
        type: 'error',
        title: 'Save Failed',
        message: 'Could not update raw student text.',
      });
    } finally {
      setIsSavingInline(false);
    }
  };

  const currentItems = getItems();
  const currentCorrs = getCorrections();
  const earnedDisplay = computeEarnedPoints(sub.effectiveScore ?? sub.overrideScore ?? sub.score, maxPts);

  return (
    <div className="space-y-4 text-xs">
      {/* Quick Points Overview & Optional Submissions Page Link */}
      <div className="flex flex-wrap items-center justify-between gap-2 p-3 rounded-2xl bg-slate-50 border border-slate-200/80">
        <div className="flex flex-wrap items-center gap-2">
          <span className="text-[11px] font-bold text-slate-500 uppercase tracking-wider">Score:</span>
          <span className="px-2.5 py-1 rounded-xl bg-white border border-slate-200 font-mono font-black text-primary">
            {earnedDisplay} / {maxPts} pts ({Math.round((sub.effectiveScore ?? sub.score ?? 0) * 10) / 10}%)
          </span>
          {sub.overrideScore != null && (
            <span className="px-2 py-0.5 rounded-full bg-amber-100 text-amber-800 text-[10px] font-bold">
              Teacher Graded
            </span>
          )}
        </div>

        {onOpenInSubmissionsPage && (
          <button
            type="button"
            onClick={() => onOpenInSubmissionsPage(sub)}
            className="inline-flex items-center space-x-1 px-2.5 py-1 rounded-xl border border-indigo-200 bg-indigo-50 hover:bg-indigo-100 text-primary text-[11px] font-bold transition"
          >
            <ExternalLink className="w-3 h-3" />
            <span>Open in Submissions Queue</span>
          </button>
        )}
      </div>

      {/* Overdue Submission Notice */}
      {sub.isLate && (
        <div className="p-3.5 bg-rose-50 border border-rose-200/80 rounded-2xl flex items-center space-x-2.5 text-rose-800">
          <AlertTriangle className="w-4 h-4 text-rose-600 shrink-0" />
          <span className="leading-snug">
            <strong>Overdue Submission:</strong> This assignment was completed after the deadline and automatically assigned 0 points. You can adjust the score at any time using the <em>Override</em> controls below.
          </span>
        </div>
      )}

      {/* Assignment Task & Context Passage */}
      {sub.taskContent && (
        <div className="p-4 bg-indigo-50/40 rounded-2xl border border-indigo-100/70 space-y-1.5">
          <span className="text-[10px] font-bold text-indigo-700 uppercase tracking-wider flex items-center gap-1.5">
            <BookOpen className="w-3.5 h-3.5" />
            <span>Assignment Task & Context</span>
          </span>
          <p className="text-xs text-slate-800 whitespace-pre-wrap leading-relaxed font-sans">
            {sub.taskContent}
          </p>
        </div>
      )}

      {/* Question Breakdown and Answer Choices */}
      {currentItems.length > 0 && (
        <div className="space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h4 className="text-[11px] font-bold text-slate-500 uppercase tracking-wider flex items-center gap-1.5">
              <CheckCircle2 className="w-3.5 h-3.5 text-primary" />
              <span>Question Review · {currentItems.length} items</span>
            </h4>
            <span className="text-[10px] text-slate-400 font-medium">
              Toggle status, edit student answer, or refine explanation, then click Save Diagnostic Adjustments
            </span>
          </div>

          <div className="grid grid-cols-1 gap-2.5">
            {currentItems.map((item) => {
              const cleanStudent = (item.studentAnswer || '').replace(/[\u00A0\u202F\u200B]/g, ' ').trim().toLowerCase();
              const cleanCorrect = (item.correctAnswer || '').replace(/[\u00A0\u202F\u200B]/g, ' ').trim().toLowerCase();
              const isEffectivelyCorrect = Boolean(item.isCorrect);
              const isEditingExpl = editingItemExplanation === item.questionNumber;
              const isEditingAns = editingItemAnswer === item.questionNumber;

              return (
                <div
                  key={item.questionNumber}
                  className={`p-4 rounded-2xl border transition space-y-2.5 ${
                    isEffectivelyCorrect
                      ? 'bg-emerald-50/30 border-emerald-100/80'
                      : 'bg-rose-50/30 border-rose-100/80'
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <div className="flex items-center gap-2">
                      <span className="font-mono font-bold text-slate-700 text-xs">
                        Question {item.questionNumber}
                      </span>
                      {typeof item.points === 'number' && (
                        <span className="inline-flex items-center px-2 py-0.5 rounded-full text-[10px] font-bold bg-slate-100 text-slate-700 border border-slate-200">
                          {item.points} pts
                        </span>
                      )}
                    </div>

                    <button
                      type="button"
                      onClick={() => handleToggleItemCorrectness(item.questionNumber)}
                      className={`inline-flex items-center gap-1 text-[10px] font-bold px-2.5 py-1 rounded-full border transition cursor-pointer ${
                        isEffectivelyCorrect
                          ? 'bg-emerald-100 hover:bg-emerald-200 text-emerald-800 border-emerald-200'
                          : 'bg-rose-100 hover:bg-rose-200 text-rose-800 border-rose-200'
                      }`}
                      title="Click to toggle correctness"
                    >
                      {isEffectivelyCorrect ? (
                        <>
                          <CheckCircle2 className="w-3 h-3 text-emerald-600" />
                          <span>Correct · Click to Change</span>
                        </>
                      ) : (
                        <>
                          <XCircle className="w-3 h-3 text-rose-600" />
                          <span>Incorrect · Click to Accept</span>
                        </>
                      )}
                    </button>
                  </div>

                  <p className="text-xs font-semibold text-slate-800">{item.sentence}</p>

                  {item.options && item.options.length > 0 && (
                    <div className="space-y-1">
                      <span className="text-[10px] font-bold text-slate-400 uppercase tracking-wider">
                        Answer Options:
                      </span>
                      <div className="flex flex-wrap gap-1.5">
                        {item.options.map((opt, optIdx) => {
                          const optTrim = opt.replace(/[\u00A0\u202F\u200B]/g, ' ').trim().toLowerCase();
                          const isStudentChoice = optTrim === cleanStudent;
                          const isCorrectChoice = optTrim === cleanCorrect;

                          let badgeStyle = 'bg-white text-slate-600 border-slate-200';
                          if (isStudentChoice && isEffectivelyCorrect) {
                            badgeStyle = 'bg-emerald-100 text-emerald-900 border-emerald-300 font-bold';
                          } else if (isStudentChoice && !isEffectivelyCorrect) {
                            badgeStyle = 'bg-rose-100 text-rose-900 border-rose-300 font-bold';
                          } else if (isCorrectChoice) {
                            badgeStyle = 'bg-emerald-50 text-emerald-800 border-emerald-300 font-semibold';
                          }

                          return (
                            <div
                              key={optIdx}
                              className={`px-2.5 py-1 rounded-xl border text-xs flex items-center gap-1.5 ${badgeStyle}`}
                            >
                              <span>{opt}</span>
                              {isStudentChoice && (
                                <span className="text-[9px] px-1 py-0.2 rounded bg-black/10 font-bold">
                                  {isEffectivelyCorrect ? 'Student Pick: Correct' : 'Student Pick: Incorrect'}
                                </span>
                              )}
                              {!isStudentChoice && isCorrectChoice && (
                                <span className="text-[9px] px-1 py-0.2 rounded bg-emerald-200 text-emerald-900 font-bold">
                                  Correct
                                </span>
                              )}
                            </div>
                          );
                        })}
                      </div>
                    </div>
                  )}

                  {/* Student Answer (editable) vs Expected Answer */}
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-2 p-2.5 bg-white/80 rounded-xl border border-slate-100 text-xs">
                    <div className="space-y-1">
                      <div className="flex items-center justify-between gap-2">
                        <span className="text-[10px] font-bold text-slate-400 uppercase">Student Answer:</span>
                        {!isEditingAns ? (
                          <button
                            type="button"
                            onClick={() => {
                              setEditingItemAnswer(item.questionNumber);
                              setItemAnswerDraft(item.studentAnswer === 'No answer' ? '' : (item.studentAnswer || ''));
                            }}
                            className="text-[10px] font-bold text-primary hover:underline inline-flex items-center space-x-0.5"
                          >
                            <Edit3 className="w-2.5 h-2.5" />
                            <span>Edit Answer</span>
                          </button>
                        ) : (
                          <div className="flex items-center space-x-1.5">
                            <button
                              type="button"
                              onClick={() => setEditingItemAnswer(null)}
                              className="text-[10px] font-semibold text-slate-500 hover:text-slate-700"
                            >
                              Cancel
                            </button>
                            <button
                              type="button"
                              onClick={() => handleSaveItemAnswer(item.questionNumber)}
                              className="px-2 py-0.5 rounded bg-primary text-white text-[10px] font-bold"
                            >
                              Apply
                            </button>
                          </div>
                        )}
                      </div>

                      {isEditingAns ? (
                        <input
                          type="text"
                          value={itemAnswerDraft}
                          onChange={(e) => setItemAnswerDraft(e.target.value)}
                          placeholder="Edit recorded student answer..."
                          className="w-full px-2.5 py-1.5 rounded-lg border border-slate-300 bg-white text-xs font-mono text-slate-800 focus:outline-none focus:ring-1 focus:ring-primary"
                        />
                      ) : (
                        <p className={`font-mono font-bold mt-0.5 ${isEffectivelyCorrect ? 'text-emerald-700' : 'text-rose-600'}`}>
                          {item.studentAnswer || 'No answer'}
                        </p>
                      )}
                    </div>

                    <div>
                      <span className="text-[10px] font-bold text-slate-400 uppercase">Expected Answer:</span>
                      <p className="font-mono font-bold text-emerald-700 mt-0.5">
                        {item.correctAnswer}
                      </p>
                    </div>
                  </div>

                  {/* Explanation with inline edit */}
                  <div className="p-2.5 rounded-xl bg-slate-50 border border-slate-200/80 text-slate-600 text-xs leading-relaxed space-y-1.5">
                    <div className="flex items-center justify-between">
                      <span className="font-bold text-slate-700 text-[11px] uppercase tracking-wider">
                        Explanation:
                      </span>
                      {!isEditingExpl ? (
                        <button
                          type="button"
                          onClick={() => {
                            setEditingItemExplanation(item.questionNumber);
                            setItemExplanationDraft(item.explanation || '');
                          }}
                          className="text-[10px] font-bold text-primary hover:underline inline-flex items-center space-x-1"
                        >
                          <Edit3 className="w-3 h-3" />
                          <span>Edit Explanation</span>
                        </button>
                      ) : (
                        <div className="flex items-center space-x-2">
                          <button
                            type="button"
                            onClick={() => setEditingItemExplanation(null)}
                            className="text-[10px] font-semibold text-slate-500 hover:text-slate-700"
                          >
                            Cancel
                          </button>
                          <button
                            type="button"
                            onClick={() => handleSaveItemExplanation(item.questionNumber)}
                            className="px-2 py-0.5 rounded bg-primary text-white text-[10px] font-bold"
                          >
                            Update
                          </button>
                        </div>
                      )}
                    </div>

                    {isEditingExpl ? (
                      <textarea
                        rows={2}
                        value={itemExplanationDraft}
                        onChange={(e) => setItemExplanationDraft(e.target.value)}
                        className="w-full p-2 rounded-lg border border-slate-300 bg-white text-xs font-medium text-slate-800 focus:outline-none focus:ring-1 focus:ring-primary"
                      />
                    ) : (
                      <p>{item.explanation}</p>
                    )}

                    {item.grammarRule && (
                      <span className="inline-block text-[10px] font-bold text-primary px-1.5 py-0.2 rounded bg-indigo-50 border border-indigo-100">
                        Rule: {item.grammarRule}
                      </span>
                    )}
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      )}

      {/* Speaking & Pronunciation Practice Summary Card */}
      {sub.originalText?.includes('Pronunciation Accuracy:') && (() => {
        const wpmMatch = sub.originalText.match(/Speech Rate:\s*([^\n]+)/);
        const durMatch = sub.originalText.match(/Speaking Duration:\s*([^\n]+)/);
        return (
          <div className="p-4 rounded-2xl bg-indigo-950 text-white border border-indigo-500/30 space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="flex flex-wrap items-center gap-2">
                <div className="p-1.5 rounded-lg bg-indigo-500/20 text-indigo-400">
                  <Mic className="w-4 h-4" />
                </div>
                <span className="text-xs font-bold uppercase tracking-wider text-indigo-300">
                  Oral Speaking Submission Diagnostics
                </span>
                {wpmMatch && (
                  <span className="px-2 py-0.5 rounded-md bg-indigo-800/80 border border-indigo-600/40 text-[11px] font-mono text-indigo-200">
                    {wpmMatch[1]}
                  </span>
                )}
                {durMatch && (
                  <span className="px-2 py-0.5 rounded-md bg-slate-800 text-[11px] font-mono text-slate-300 border border-slate-700">
                    {durMatch[1]}
                  </span>
                )}
              </div>
              <button
                type="button"
                onClick={() => {
                  const transcriptMatch = sub.originalText.match(/Spoken Transcript:\s*([^\n]+)/);
                  speakText(transcriptMatch?.[1] || sub.originalText);
                }}
                className="inline-flex items-center space-x-1.5 px-3 py-1.5 rounded-xl bg-indigo-600 hover:bg-indigo-500 text-white text-xs font-bold transition shadow-sm"
              >
                <Volume2 className="w-3.5 h-3.5" />
                <span>Listen to Audio</span>
              </button>
            </div>
            <div className="p-3 rounded-xl bg-slate-900/80 border border-slate-800 text-xs text-slate-300 space-y-1">
              <span className="text-[10px] font-bold uppercase tracking-wider text-slate-400 block">
                Spoken Transcript:
              </span>
              <p className="font-mono text-indigo-200 whitespace-pre-wrap">{sub.originalText}</p>
            </div>
          </div>
        );
      })()}

      {/* Raw Student Response / OCR Text Inline Editor */}
      <div className="p-4 rounded-2xl bg-slate-50 border border-slate-200/80 space-y-2">
        <div className="flex items-center justify-between">
          <span className="font-bold text-slate-700 uppercase tracking-wider flex items-center gap-1.5 text-[11px]">
            <FileText className="w-3.5 h-3.5 text-slate-500" />
            <span>Full Student Text / Submitted Response</span>
          </span>

          {!editingRawText ? (
            <button
              type="button"
              onClick={() => {
                setEditingRawText(true);
                setRawTextDraft(sub.originalText || '');
              }}
              className="inline-flex items-center space-x-1 text-xs font-bold text-primary hover:text-primary-hover px-2 py-1 rounded-lg hover:bg-indigo-50 transition"
            >
              <Edit3 className="w-3 h-3" />
              <span>Edit Student Text</span>
            </button>
          ) : (
            <div className="flex items-center space-x-1.5">
              <button
                type="button"
                onClick={() => setEditingRawText(false)}
                className="px-2 py-0.5 text-xs text-slate-500 hover:text-slate-700 font-semibold"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={handleSaveRawTextOnly}
                disabled={isSavingInline}
                className="inline-flex items-center space-x-1 px-2.5 py-1 rounded-lg bg-primary text-white text-xs font-bold hover:bg-primary-hover transition disabled:opacity-50"
              >
                <Save className="w-3 h-3" />
                <span>Save Text</span>
              </button>
            </div>
          )}
        </div>

        {editingRawText ? (
          <textarea
            rows={4}
            value={rawTextDraft}
            onChange={(e) => setRawTextDraft(e.target.value)}
            placeholder="Edit full student essay or OCR text..."
            className="w-full p-3 rounded-xl border border-slate-300 bg-white text-xs font-mono text-slate-800 focus:outline-none focus:ring-2 focus:ring-primary/20 focus:border-primary transition"
          />
        ) : (
          <p className="text-xs text-slate-700 whitespace-pre-wrap leading-relaxed">
            {sub.originalText || 'No raw text recorded.'}
          </p>
        )}
      </div>

      {/* Interactive Student Text Error Annotation (Teacher Mode) */}
      {rawTextDraft && (
        <div className="pt-1">
          <AnnotatedTextReview
            text={rawTextDraft}
            corrections={currentCorrs}
            editable={true}
            onCorrectionsChange={(newCorrs) => setCorrectionsDraft(newCorrs)}
            title="Student Submission Text · Inline Error Highlighting & Teacher Editing"
          />
        </div>
      )}

      {/* Teacher Diagnostic Overrides & Points Bar */}
      <div className="p-4 rounded-2xl bg-indigo-50/70 border border-indigo-200 space-y-3">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div>
            <span className="text-xs font-bold text-indigo-950 block">
              Save Diagnostic Adjustments & Overrides
            </span>
            <span className="text-[11px] text-indigo-700">
              Persist modified student answers, error highlights, explanations, comments, and points ({pointsOverrideDraft} / {maxPts} pts · {pctOverrideDraft}%).
            </span>
          </div>
          <button
            type="button"
            onClick={handleSaveDiagnostics}
            disabled={isSavingDiagnostics}
            className="px-4 py-2 rounded-xl bg-primary hover:bg-primary-hover text-white text-xs font-bold transition shadow-sm disabled:opacity-50 flex items-center justify-center space-x-1.5 shrink-0"
          >
            <Save className="w-3.5 h-3.5" />
            <span>
              {isSavingDiagnostics ? 'Saving Overrides...' : 'Save Diagnostic Adjustments'}
            </span>
          </button>
        </div>

        {showInlineScoreControls && (
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 pt-2 border-t border-indigo-200/70">
            <div>
              <label className="block text-[10px] font-bold text-indigo-900 uppercase tracking-wider mb-1">
                Points Awarded (out of {maxPts})
              </label>
              <input
                type="number"
                step="0.5"
                min="0"
                max={maxPts}
                value={pointsOverrideDraft}
                onChange={(e) => handlePointsInputChange(e.target.value)}
                className="w-full px-3 py-1.5 rounded-xl border border-indigo-200 bg-white text-xs font-mono font-bold text-slate-800 focus:outline-none focus:ring-2 focus:ring-primary/20"
              />
            </div>

            <div>
              <label className="block text-[10px] font-bold text-indigo-900 uppercase tracking-wider mb-1">
                Grade Percentage (0 – 100%)
              </label>
              <input
                type="number"
                step="0.5"
                min="0"
                max="100"
                value={pctOverrideDraft}
                onChange={(e) => handlePctInputChange(Number(e.target.value))}
                className="w-full px-3 py-1.5 rounded-xl border border-indigo-200 bg-white text-xs font-mono font-bold text-slate-800 focus:outline-none focus:ring-2 focus:ring-primary/20"
              />
            </div>
          </div>
        )}
      </div>

      {/* AI Diagnostic Comment Section with Inline Edit */}
      <div className="p-4 rounded-2xl bg-indigo-50/50 border border-indigo-100/70 space-y-2">
        <div className="flex items-center justify-between">
          <span className="font-bold text-indigo-900 uppercase tracking-wider flex items-center gap-1.5 text-[11px]">
            <Bot className="w-3.5 h-3.5 text-primary" />
            <span>AI Evaluation & Diagnostic Comment</span>
          </span>

          {!editingFeedback ? (
            <button
              type="button"
              onClick={() => {
                setEditingFeedback(true);
                setFeedbackDraft(sub.feedback || '');
              }}
              className="inline-flex items-center space-x-1 text-xs font-bold text-primary hover:text-primary-hover px-2 py-1 rounded-lg hover:bg-indigo-100/60 transition"
            >
              <Edit3 className="w-3 h-3" />
              <span>Edit AI Comment</span>
            </button>
          ) : (
            <div className="flex items-center space-x-1.5">
              <button
                type="button"
                onClick={() => setEditingFeedback(false)}
                className="px-2 py-0.5 text-xs text-slate-500 hover:text-slate-700 font-semibold"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={handleSaveInlineFeedback}
                disabled={isSavingInline}
                className="inline-flex items-center space-x-1 px-2.5 py-1 rounded-lg bg-primary text-white text-xs font-bold hover:bg-primary-hover transition disabled:opacity-50"
              >
                <Save className="w-3 h-3" />
                <span>Save</span>
              </button>
            </div>
          )}
        </div>

        {editingFeedback ? (
          <textarea
            rows={3}
            value={feedbackDraft}
            onChange={(e) => setFeedbackDraft(e.target.value)}
            className="w-full p-3 rounded-xl border border-indigo-200 bg-white text-xs text-slate-800 focus:outline-none focus:ring-2 focus:ring-primary/20 focus:border-primary transition"
            placeholder="Edit AI evaluation feedback..."
          />
        ) : (
          <div className="text-slate-700 leading-relaxed whitespace-pre-wrap text-xs">
            {sub.feedback || 'No AI commentary recorded.'}
          </div>
        )}
      </div>

      {/* Teacher Advice / Comment for Student with Inline Edit */}
      <div className="p-4 rounded-2xl bg-amber-50/70 border border-amber-200/80 space-y-2">
        <div className="flex items-center justify-between">
          <span className="font-bold text-amber-900 uppercase tracking-wider flex items-center gap-1.5 text-[11px]">
            <Lightbulb className="w-3.5 h-3.5 text-amber-600" />
            <span>Teacher Advice & Guidance for Student</span>
          </span>

          {!editingComment ? (
            <button
              type="button"
              onClick={() => {
                setEditingComment(true);
                setCommentDraft(sub.teacherComment || '');
              }}
              className="inline-flex items-center space-x-1 text-xs font-bold text-amber-800 hover:text-amber-900 px-2 py-1 rounded-lg hover:bg-amber-100 transition"
            >
              <Edit3 className="w-3 h-3" />
              <span>Edit Advice</span>
            </button>
          ) : (
            <div className="flex items-center space-x-1.5">
              <button
                type="button"
                onClick={() => setEditingComment(false)}
                className="px-2 py-0.5 text-xs text-slate-500 hover:text-slate-700 font-semibold"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={handleSaveInlineComment}
                disabled={isSavingInline}
                className="inline-flex items-center space-x-1 px-2.5 py-1 rounded-lg bg-amber-600 text-white text-xs font-bold hover:bg-amber-700 transition disabled:opacity-50"
              >
                <Save className="w-3 h-3" />
                <span>Save</span>
              </button>
            </div>
          )}
        </div>

        {editingComment ? (
          <textarea
            rows={3}
            value={commentDraft}
            onChange={(e) => setCommentDraft(e.target.value)}
            className="w-full p-3 rounded-xl border border-amber-300 bg-white text-xs text-slate-800 focus:outline-none focus:ring-2 focus:ring-amber-500/20 focus:border-amber-500 transition"
            placeholder="Write personalized guidance or praise for the student..."
          />
        ) : sub.teacherComment ? (
          <div className="text-amber-950 leading-relaxed whitespace-pre-wrap text-xs italic bg-white/70 p-3 rounded-xl border border-amber-100">
            "{sub.teacherComment}"
          </div>
        ) : (
          <p className="text-xs text-amber-800/70 italic">
            No personalized advice added yet. Click "Edit Advice" above to give customized guidance.
          </p>
        )}
      </div>

      {/* AI Gap Analysis Summary if present */}
      {sub.aiAnalysis && (
        <div className="p-3.5 rounded-2xl bg-slate-50 border border-slate-200/70 space-y-2">
          <span className="text-[10px] font-bold text-slate-500 uppercase tracking-wider">
            AI Diagnostic Synthesis
          </span>
          {sub.aiAnalysis.summary && (
            <p className="text-xs text-slate-700">{sub.aiAnalysis.summary}</p>
          )}
          <div className="flex flex-wrap gap-4 pt-1">
            {sub.aiAnalysis.strengths && sub.aiAnalysis.strengths.length > 0 && (
              <div className="space-y-1">
                <span className="text-[10px] font-bold text-emerald-700 uppercase">Strengths:</span>
                <div className="flex flex-wrap gap-1">
                  {sub.aiAnalysis.strengths.map((str, i) => (
                    <span key={i} className="px-2 py-0.5 rounded-md bg-emerald-50 text-emerald-700 text-[10px] font-bold">
                      {str}
                    </span>
                  ))}
                </div>
              </div>
            )}
            {sub.aiAnalysis.weaknesses && sub.aiAnalysis.weaknesses.length > 0 && (
              <div className="space-y-1">
                <span className="text-[10px] font-bold text-rose-700 uppercase">Areas to Practice:</span>
                <div className="flex flex-wrap gap-1">
                  {sub.aiAnalysis.weaknesses.map((w, i) => (
                    <span key={i} className="px-2 py-0.5 rounded-md bg-rose-50 text-rose-700 text-[10px] font-bold">
                      {w}
                    </span>
                  ))}
                </div>
              </div>
            )}
          </div>
          {sub.aiAnalysis.recommendations && (
            <p className="text-[11px] text-slate-600 pt-1 border-t border-slate-200/60">
              <strong className="text-slate-700">Recommendations: </strong>
              {sub.aiAnalysis.recommendations}
            </p>
          )}
        </div>
      )}
    </div>
  );
};
