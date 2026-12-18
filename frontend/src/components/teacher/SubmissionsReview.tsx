/**
 * @file SubmissionsReview.tsx
 * @brief Educator submission grading, search, filtering, hide/archive toggles, pagination, detailed question breakdown, and feedback editing interface.
 */

import React, { useState, useEffect, useMemo, useRef } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import {
  CheckCircle,
  CheckCircle2,
  Edit3,
  ChevronDown,
  ChevronUp,
  X,
  User as UserIcon,
  Search,
  Eye,
  EyeOff,
  ChevronLeft,
  ChevronRight,
  Filter,
  RotateCcw,
  Users,
  AlertTriangle,
  ArrowLeft,
} from 'lucide-react';
import { submissionApi } from '../../api/submissionApi';
import { userApi } from '../../api/userApi';
import { groupApi } from '../../api/groupApi';
import { SubmissionResult } from '../../types/submission';
import { Group } from '../../types/group';
import { LoadingSpinner } from '../common/LoadingSpinner';
import { useNotificationStore } from '../../store/notificationStore';
import { formatDate } from '../../utils/formatDate';
import { SubmissionDetailInspector, computeEarnedPoints } from './SubmissionDetailInspector';

/**
 * @brief Educator component reviewing student homework, adjusting scores, inspecting question options, and editing comments.
 * @return React component element.
 */
export const SubmissionsReview: React.FC = () => {
  const [searchParams] = useSearchParams();
  const focusSubmissionId = searchParams.get('submissionId');
  const fromGroupId = searchParams.get('fromGroup');
  const { addToast } = useNotificationStore();
  const [submissions, setSubmissions] = useState<SubmissionResult[]>([]);
  const [groups, setGroups] = useState<Group[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [expandedId, setExpandedId] = useState<string | null>(focusSubmissionId);

  // Score override modal state
  const [editingSub, setEditingSub] = useState<SubmissionResult | null>(null);
  const [newScore, setNewScore] = useState<number>(85);
  const [teacherComment, setTeacherComment] = useState<string>('');
  const [aiFeedbackDraft, setAiFeedbackDraft] = useState<string>('');
  const [isSubmittingOverride, setIsSubmittingOverride] = useState(false);

  // Student renaming state
  const [renamingStudent, setRenamingStudent] = useState<{ id: string; name: string } | null>(null);
  const [renameInput, setRenameInput] = useState<string>('');
  const [isSavingName, setIsSavingName] = useState(false);

  // Tab & Hide / Archive state
  const [activeTab, setActiveTab] = useState<'active' | 'hidden'>('active');
  const [hiddenIds, setHiddenIds] = useState<Set<string>>(() => {
    try {
      const raw = localStorage.getItem('lingua_hidden_submission_ids');
      return raw ? new Set(JSON.parse(raw)) : new Set();
    } catch {
      return new Set();
    }
  });

  // Search & Filter state
  const [searchQuery, setSearchQuery] = useState('');
  const [groupFilter, setGroupFilter] = useState('ALL');
  const [statusFilter, setStatusFilter] = useState<'ALL' | 'AI_GRADED' | 'TEACHER_GRADED'>('ALL');
  const [lateFilter, setLateFilter] = useState<'ALL' | 'ON_TIME' | 'LATE'>('ALL');
  const [sortBy, setSortBy] = useState<'newest' | 'oldest' | 'highest_score' | 'lowest_score'>('newest');
  const [isFiltersExpanded, setIsFiltersExpanded] = useState<boolean>(false);

  // Pagination state
  const [currentPage, setCurrentPage] = useState(1);
  const [pageSize, setPageSize] = useState(10);

  const searchInputRef = useRef<HTMLInputElement>(null);

  // Global shortcuts: '/' to focus search, 'Esc' to clear search or close edit drawer
  useEffect(() => {
    const handleKeyDown = (e: KeyboardEvent) => {
      const activeEl = document.activeElement as HTMLElement | null;
      const activeTag = (activeEl?.tagName || '').toLowerCase();
      const isInput = activeTag === 'input' || activeTag === 'textarea' || !!activeEl?.isContentEditable;

      if (e.key === 'Escape') {
        if (editingSub) {
          e.preventDefault();
          setEditingSub(null);
          return;
        }
        if (searchQuery) {
          e.preventDefault();
          setSearchQuery('');
          return;
        }
      }

      if (e.key === '/' && !isInput) {
        e.preventDefault();
        searchInputRef.current?.focus();
        searchInputRef.current?.select();
      }
    };

    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [editingSub, searchQuery]);

  /**
   * @brief Loads educator submissions queue and teacher cohort groups simultaneously.
   */
  const loadData = async () => {
    try {
      const [subData, groupData] = await Promise.all([
        submissionApi.getTeacherSubmissions(),
        groupApi.getGroups().catch((err) => {
          console.warn('Failed to load educator cohort groups:', err);
          return [] as Group[];
        }),
      ]);
      let mergedSubs = subData;
      if (focusSubmissionId) {
        try {
          const focused = await submissionApi.getSubmissionById(focusSubmissionId);
          const idx = mergedSubs.findIndex((s) => s.id === focusSubmissionId);
          if (idx >= 0) {
            mergedSubs = mergedSubs.map((s) => (s.id === focusSubmissionId ? { ...s, ...focused } : s));
          } else if (focused) {
            mergedSubs = [focused, ...mergedSubs];
          }
          setExpandedId(focusSubmissionId);
        } catch (err) {
          console.warn('Could not preload deep-linked submission:', err);
        }
      }
      setSubmissions(mergedSubs);
      setGroups(groupData);
    } catch (err) {
      console.error('Failed to load educator submissions queue:', err);
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    loadData();
  }, [focusSubmissionId]);

  /**
   * @brief Lookup mapping each student ID to their enrolled cohort group names.
   */
  const studentGroupsMap = useMemo(() => {
    const map: Record<string, string[]> = {};
    groups.forEach((g) => {
      g.students?.forEach((s) => {
        if (!map[s.id]) {
          map[s.id] = [];
        }
        if (!map[s.id].includes(g.name)) {
          map[s.id].push(g.name);
        }
      });
    });
    return map;
  }, [groups]);

  /**
   * @brief Toggles expansion of a submission row and fetches enriched details if needed.
   * @param sub Target submission record.
   */
  const handleToggleExpand = async (sub: SubmissionResult) => {
    if (expandedId === sub.id) {
      setExpandedId(null);
      return;
    }

    setExpandedId(sub.id);

    // If items are not loaded yet, fetch single enriched submission
    if (!sub.items || sub.items.length === 0) {
      try {
        const enriched = await submissionApi.getSubmissionById(sub.id);
        setSubmissions((prev) =>
          prev.map((s) => (s.id === sub.id ? { ...s, ...enriched } : s))
        );
      } catch (err) {
        console.warn('Could not fetch enriched submission details:', err);
      }
    }
  };

  /**
   * @brief Toggles hidden/archived state for a given submission ID with localStorage persistence.
   * @param id Submission unique identifier.
   */
  const handleToggleHide = (id: string) => {
    setHiddenIds((prev) => {
      const next = new Set(prev);
      if (next.has(id)) {
        next.delete(id);
      } else {
        next.add(id);
      }
      try {
        localStorage.setItem('lingua_hidden_submission_ids', JSON.stringify([...next]));
      } catch (err) {
        console.warn('Failed to persist hidden submissions:', err);
      }
      return next;
    });
  };

  /**
   * @brief Restores all hidden submissions back to the active queue.
   */
  const handleUnhideAll = () => {
    setHiddenIds(new Set());
    try {
      localStorage.removeItem('lingua_hidden_submission_ids');
    } catch (err) {
      console.warn('Failed to clear hidden submissions:', err);
    }
    addToast({
      type: 'info',
      title: 'Submissions Restored',
      message: 'All hidden submissions have been restored to the active queue.',
    });
  };

  /**
   * @brief Opens rename modal for an enrolled student account.
   * @param studentId Student user ID.
   * @param currentName Existing student display name.
   */
  const handleOpenRename = (studentId: string, currentName: string) => {
    setRenamingStudent({ id: studentId, name: currentName });
    setRenameInput(currentName);
  };

  /**
   * @brief Saves updated student name across submissions and class roster.
   */
  const handleSaveRename = async () => {
    if (!renamingStudent || !renameInput.trim()) return;
    setIsSavingName(true);
    try {
      const updatedName = renameInput.trim();
      await userApi.updateStudentName(renamingStudent.id, updatedName);
      setSubmissions((prev) =>
        prev.map((s) => (s.studentId === renamingStudent.id ? { ...s, studentName: updatedName } : s))
      );
      addToast({
        type: 'success',
        title: 'Student Renamed',
        message: `Student account name updated to "${updatedName}".`,
      });
      setRenamingStudent(null);
    } catch (err: any) {
      console.error('Failed to rename student:', err);
      addToast({
        type: 'error',
        title: 'Rename Failed',
        message: err.response?.data?.message || 'Could not update student name.',
      });
    } finally {
      setIsSavingName(false);
    }
  };

  /**
   * @brief Opens score, feedback, and teacher comment override modal for a submission.
   * @param sub Target submission object.
   */
  const handleOpenOverride = (sub: SubmissionResult) => {
    setEditingSub(sub);
    setNewScore(sub.overrideScore ?? sub.score);
    setTeacherComment(
      sub.teacherComment && sub.teacherComment !== 'AI grade approved by teacher.'
        ? sub.teacherComment
        : sub.teacherComment || ''
    );
    setAiFeedbackDraft(sub.feedback || '');
  };

  const handleInspectorUpdated = (updated: SubmissionResult) => {
    setSubmissions((prev) => prev.map((s) => (s.id === updated.id ? updated : s)));
  };

  /**
   * @brief Saves overridden score, AI feedback, and educator comments from modal.
   */
  const handleSaveOverride = async () => {
    if (!editingSub) return;
    setIsSubmittingOverride(true);
    try {
      const updated = await submissionApi.overrideScore(editingSub.id, {
        overrideScore: Number(newScore),
        teacherComment,
        feedback: aiFeedbackDraft,
        corrections: editingSub.corrections && editingSub.corrections.length > 0 ? editingSub.corrections : undefined,
        items: editingSub.items && editingSub.items.length > 0 ? editingSub.items : undefined,
      });

      setSubmissions((prev) =>
        prev.map((s) => (s.id === editingSub.id ? { ...s, ...updated } : s))
      );

      setEditingSub(null);
      addToast({
        type: 'success',
        title: 'Grade & Feedback Updated',
        message: 'Student score, AI comment, and teacher advice have been saved.',
      });
    } catch (err) {
      console.error('Failed to save score override:', err);
      addToast({
        type: 'error',
        title: 'Update Failed',
        message: 'Could not save the grade override. Please try again.',
      });
    } finally {
      setIsSubmittingOverride(false);
    }
  };

  /**
   * @brief Approves AI generated grade without manual numerical adjustments.
   * @param sub Target submission object.
   */
  const handleApproveAiGrade = async (sub: SubmissionResult) => {
    try {
      const updated = await submissionApi.overrideScore(sub.id, {
        overrideScore: sub.overrideScore ?? sub.score,
        teacherComment: sub.teacherComment || 'AI grade approved by teacher.',
        feedback: sub.feedback,
      });
      addToast({
        type: 'success',
        title: 'Grade Approved',
        message: 'AI evaluation score confirmed for this submission.',
      });
      setSubmissions((prev) =>
        prev.map((s) => (s.id === sub.id ? { ...s, ...updated } : s))
      );
    } catch (err) {
      console.error('Failed to approve AI grade:', err);
      addToast({
        type: 'error',
        title: 'Approval Failed',
        message: 'Could not approve the AI grade. Please try again.',
      });
    }
  };

  // Counts for tabs
  const activeCount = useMemo(() => submissions.filter((s) => !hiddenIds.has(s.id)).length, [submissions, hiddenIds]);
  const hiddenCount = useMemo(() => submissions.filter((s) => hiddenIds.has(s.id)).length, [submissions, hiddenIds]);

  // Filtered and sorted submissions list
  const filteredSubmissions = useMemo(() => {
    return submissions
      .filter((sub) => {
        const isHidden = hiddenIds.has(sub.id);
        if (activeTab === 'active' && isHidden) return false;
        if (activeTab === 'hidden' && !isHidden) return false;

        // Group filter
        if (groupFilter !== 'ALL') {
          const cohorts = studentGroupsMap[sub.studentId] || [];
          if (!cohorts.includes(groupFilter)) return false;
        }

        // Status filter
        if (statusFilter === 'AI_GRADED' && sub.overrideScore != null) return false;
        if (statusFilter === 'TEACHER_GRADED' && sub.overrideScore == null) return false;

        // Overdue / Late submission filter
        if (lateFilter === 'LATE' && !sub.isLate) return false;
        if (lateFilter === 'ON_TIME' && sub.isLate) return false;

        // Search query
        if (searchQuery.trim()) {
          const q = searchQuery.toLowerCase().trim();
          const studentName = (sub.studentName || '').toLowerCase();
          const studentEmail = (sub.studentEmail || '').toLowerCase();
          const cohorts = (studentGroupsMap[sub.studentId] || []).join(' ').toLowerCase();
          const topic = (sub.grammarTopic || '').toLowerCase();
          const originalText = (sub.originalText || '').toLowerCase();
          const type = (sub.submissionType || '').toLowerCase();

          const matches =
            studentName.includes(q) ||
            studentEmail.includes(q) ||
            cohorts.includes(q) ||
            topic.includes(q) ||
            originalText.includes(q) ||
            type.includes(q);

          if (!matches) return false;
        }

        return true;
      })
      .sort((a, b) => {
        const scoreA = a.overrideScore ?? a.score;
        const scoreB = b.overrideScore ?? b.score;

        if (sortBy === 'newest') {
          return new Date(b.submittedAt).getTime() - new Date(a.submittedAt).getTime();
        }
        if (sortBy === 'oldest') {
          return new Date(a.submittedAt).getTime() - new Date(b.submittedAt).getTime();
        }
        if (sortBy === 'highest_score') {
          return scoreB - scoreA;
        }
        if (sortBy === 'lowest_score') {
          return scoreA - scoreB;
        }
        return 0;
      });
  }, [submissions, hiddenIds, activeTab, groupFilter, statusFilter, lateFilter, searchQuery, studentGroupsMap, sortBy]);

  // Auto-jump to the page containing deep-linked submissionId
  useEffect(() => {
    if (!focusSubmissionId || filteredSubmissions.length === 0) return;
    const idx = filteredSubmissions.findIndex((s) => s.id === focusSubmissionId);
    if (idx >= 0) {
      const targetPage = Math.floor(idx / pageSize) + 1;
      if (targetPage !== currentPage) {
        setCurrentPage(targetPage);
      }
      setExpandedId(focusSubmissionId);
    }
  }, [focusSubmissionId, filteredSubmissions, pageSize]);

  // Reset page when filters change
  useEffect(() => {
    setCurrentPage(1);
  }, [searchQuery, groupFilter, statusFilter, lateFilter, sortBy, activeTab, pageSize]);

  // Pagination calculation
  const totalPages = Math.max(1, Math.ceil(filteredSubmissions.length / pageSize));
  const paginatedSubmissions = useMemo(() => {
    const start = (currentPage - 1) * pageSize;
    return filteredSubmissions.slice(start, start + pageSize);
  }, [filteredSubmissions, currentPage, pageSize]);

  const activeFilterCount =
    (searchQuery.trim() !== '' ? 1 : 0) +
    (groupFilter !== 'ALL' ? 1 : 0) +
    (statusFilter !== 'ALL' ? 1 : 0) +
    (lateFilter !== 'ALL' ? 1 : 0) +
    (sortBy !== 'newest' ? 1 : 0);

  const hasActiveFilters = activeFilterCount > 0;

  const resetFilters = () => {
    setSearchQuery('');
    setGroupFilter('ALL');
    setStatusFilter('ALL');
    setLateFilter('ALL');
    setSortBy('newest');
  };

  if (isLoading) {
    return <LoadingSpinner size="lg" message="Loading submissions awaiting review..." />;
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div className="space-y-1">
          {fromGroupId && (
            <Link
              to={`/teacher/groups?groupId=${fromGroupId}&tab=gradebook`}
              className="inline-flex items-center space-x-1.5 text-xs font-bold text-primary hover:underline"
            >
              <ArrowLeft className="w-3.5 h-3.5" />
              <span>Back to Cohort Gradebook</span>
            </Link>
          )}
          <h1 className="text-2xl font-black text-slate-900 tracking-tight">Submissions Review</h1>
          <p className="text-sm text-slate-500 mt-1">
            Inspect student answers and options, edit AI evaluations, provide personalized guidance, and override grades.
          </p>
        </div>

        {/* Segmented View Tabs: Active vs Hidden */}
        <div className="flex items-center space-x-1.5 p-1 bg-slate-100 rounded-2xl shrink-0 self-start sm:self-center">
          <button
            type="button"
            onClick={() => setActiveTab('active')}
            className={`flex items-center space-x-1.5 px-3.5 py-1.5 rounded-xl text-xs font-bold transition ${
              activeTab === 'active'
                ? 'bg-white text-slate-900 shadow-sm'
                : 'text-slate-500 hover:text-slate-800'
            }`}
          >
            <span>Active</span>
            <span className={`px-1.5 py-0.2 rounded-full text-[10px] ${
              activeTab === 'active' ? 'bg-indigo-50 text-primary' : 'bg-slate-200/60 text-slate-600'
            }`}>
              {activeCount}
            </span>
          </button>

          <button
            type="button"
            onClick={() => setActiveTab('hidden')}
            className={`flex items-center space-x-1.5 px-3.5 py-1.5 rounded-xl text-xs font-bold transition ${
              activeTab === 'hidden'
                ? 'bg-white text-slate-900 shadow-sm'
                : 'text-slate-500 hover:text-slate-800'
            }`}
          >
            <EyeOff className="w-3.5 h-3.5" />
            <span>Hidden</span>
            <span className={`px-1.5 py-0.2 rounded-full text-[10px] ${
              activeTab === 'hidden' ? 'bg-amber-100 text-amber-800' : 'bg-slate-200/60 text-slate-600'
            }`}>
              {hiddenCount}
            </span>
          </button>
        </div>
      </div>

      {/* Search & Filter Toolbar */}
      <div className="bg-white rounded-3xl p-4 sm:p-5 border border-slate-100 shadow-sm space-y-3">
        {/* Top Single Row Toolbar */}
        <div className="flex flex-col sm:flex-row items-stretch sm:items-center gap-3">
          {/* Search Input */}
          <div className="relative flex-1">
            <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
            <input
              ref={searchInputRef}
              type="text"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Search student, cohort, topic... (/)"
              className="w-full pl-9 pr-10 py-2 rounded-xl bg-slate-50 border border-slate-200 text-xs text-slate-800 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-primary/20 focus:border-primary transition"
            />
            {searchQuery ? (
              <button
                type="button"
                onClick={() => setSearchQuery('')}
                className="absolute right-2.5 top-1/2 -translate-y-1/2 p-0.5 text-slate-400 hover:text-slate-600 rounded"
                title="Clear (Esc)"
              >
                <X className="w-3.5 h-3.5" />
              </button>
            ) : (
              <span className="absolute right-2.5 top-1/2 -translate-y-1/2 kbd-shortcut hidden md:inline-block pointer-events-none">
                <kbd className="kbd-shortcut px-1.5 py-0.5 rounded bg-slate-200/70 border border-slate-300/70 text-[10px] font-mono font-bold text-slate-500">
                  /
                </kbd>
              </span>
            )}
          </div>

          <div className="flex items-center space-x-2 shrink-0">
            {/* Filters Toggle Button */}
            <button
              type="button"
              onClick={() => setIsFiltersExpanded((prev) => !prev)}
              className={`px-3 py-2 rounded-xl text-xs font-bold transition flex items-center space-x-1.5 border cursor-pointer ${
                isFiltersExpanded || hasActiveFilters
                  ? 'bg-indigo-50 border-primary text-primary shadow-xs'
                  : 'bg-slate-50 border-slate-200 text-slate-700 hover:bg-slate-100'
              }`}
            >
              <Filter className="w-3.5 h-3.5" />
              <span>Filters</span>
              {activeFilterCount > 0 && (
                <span className="w-4 h-4 rounded-full bg-primary text-white text-[10px] font-black flex items-center justify-center">
                  {activeFilterCount}
                </span>
              )}
              <ChevronDown
                className={`w-3.5 h-3.5 transition-transform duration-200 ${
                  isFiltersExpanded ? 'rotate-180' : ''
                }`}
              />
            </button>

            {/* Sort Selector */}
            <select
              value={sortBy}
              onChange={(e) => setSortBy(e.target.value as any)}
              className="px-3 py-2 rounded-xl bg-slate-50 border border-slate-200 text-xs font-semibold text-slate-700 focus:outline-none focus:ring-2 focus:ring-primary/20 focus:border-primary transition"
            >
              <option value="newest">Newest First</option>
              <option value="oldest">Oldest First</option>
              <option value="highest_score">Highest Score</option>
              <option value="lowest_score">Lowest Score</option>
            </select>
          </div>
        </div>

        {/* Expandable Advanced Filters Panel */}
        {isFiltersExpanded && (
          <div className="pt-3 border-t border-slate-100 animate-in fade-in slide-in-from-top-2 duration-150">
            <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
              {/* Group Filter */}
              <div>
                <label className="block text-[11px] font-bold text-slate-500 uppercase tracking-wider mb-1">
                  Cohort Group
                </label>
                <select
                  value={groupFilter}
                  onChange={(e) => setGroupFilter(e.target.value)}
                  className="w-full px-3 py-2 rounded-xl bg-slate-50 border border-slate-200 text-xs font-semibold text-slate-700 focus:outline-none focus:ring-2 focus:ring-primary/20 focus:border-primary transition"
                >
                  <option value="ALL">All Cohorts / Groups</option>
                  {groups.map((g) => (
                    <option key={g.id} value={g.name}>
                      {g.name} ({g.studentCount})
                    </option>
                  ))}
                </select>
              </div>

              {/* Status Filter */}
              <div>
                <label className="block text-[11px] font-bold text-slate-500 uppercase tracking-wider mb-1">
                  Grading Status
                </label>
                <select
                  value={statusFilter}
                  onChange={(e) => setStatusFilter(e.target.value as any)}
                  className="w-full px-3 py-2 rounded-xl bg-slate-50 border border-slate-200 text-xs font-semibold text-slate-700 focus:outline-none focus:ring-2 focus:ring-primary/20 focus:border-primary transition"
                >
                  <option value="ALL">All Grading Statuses</option>
                  <option value="AI_GRADED">Auto-graded · Pending Review</option>
                  <option value="TEACHER_GRADED">Teacher Graded · Reviewed</option>
                </select>
              </div>

              {/* Overdue / Late Submission Filter */}
              <div>
                <label className="block text-[11px] font-bold text-slate-500 uppercase tracking-wider mb-1">
                  Submission Deadline
                </label>
                <select
                  value={lateFilter}
                  onChange={(e) => setLateFilter(e.target.value as any)}
                  className="w-full px-3 py-2 rounded-xl bg-slate-50 border border-slate-200 text-xs font-semibold text-slate-700 focus:outline-none focus:ring-2 focus:ring-primary/20 focus:border-primary transition"
                >
                  <option value="ALL">All Submissions</option>
                  <option value="ON_TIME">On-time Submissions Only</option>
                  <option value="LATE">Overdue / Late Submissions (0 pts)</option>
                </select>
              </div>
            </div>
          </div>
        )}

        {/* Filter bar footer info & actions */}
        <div className="flex flex-wrap items-center justify-between gap-2 pt-2 border-t border-slate-100 text-xs text-slate-500">
          <div className="flex items-center gap-3">
            <span>
              Showing <span className="font-bold text-slate-800">{filteredSubmissions.length}</span> {activeTab === 'active' ? 'active' : 'hidden'} submission{filteredSubmissions.length === 1 ? '' : 's'}
            </span>

            {hasActiveFilters && (
              <button
                type="button"
                onClick={resetFilters}
                className="inline-flex items-center space-x-1 text-primary hover:text-primary-hover font-bold transition"
              >
                <RotateCcw className="w-3 h-3" />
                <span>Reset Filters</span>
              </button>
            )}
          </div>

          <div className="flex items-center gap-2">
            {activeTab === 'hidden' && hiddenCount > 0 && (
              <button
                type="button"
                onClick={handleUnhideAll}
                className="inline-flex items-center space-x-1.5 px-3 py-1 rounded-xl bg-amber-50 hover:bg-amber-100 text-amber-800 text-xs font-bold transition"
              >
                <Eye className="w-3.5 h-3.5" />
                <span>Restore All Hidden</span>
              </button>
            )}

            <div className="flex items-center space-x-1.5 text-xs text-slate-500">
              <span>Per page:</span>
              <select
                value={pageSize}
                onChange={(e) => setPageSize(Number(e.target.value))}
                className="px-2 py-0.5 rounded-lg bg-slate-100 border border-slate-200 text-xs font-bold text-slate-700 focus:outline-none"
              >
                <option value={5}>5</option>
                <option value={10}>10</option>
                <option value={20}>20</option>
                <option value={50}>50</option>
              </select>
            </div>
          </div>
        </div>
      </div>

      {/* Submissions List Container */}
      <div className="bg-white rounded-3xl border border-slate-100 shadow-sm overflow-hidden">
        {filteredSubmissions.length === 0 ? (
          <div className="p-12 text-center text-slate-400 text-sm space-y-2">
            {activeTab === 'hidden' ? (
              <>
                <EyeOff className="w-8 h-8 mx-auto text-slate-300 mb-2" />
                <p className="font-semibold text-slate-600">No hidden submissions.</p>
                <p className="text-xs text-slate-400">Use the "Hide" button on any active submission to clear it from your main view.</p>
              </>
            ) : hasActiveFilters ? (
              <>
                <Filter className="w-8 h-8 mx-auto text-slate-300 mb-2" />
                <p className="font-semibold text-slate-600">No submissions match your search or filter criteria.</p>
                <button
                  type="button"
                  onClick={resetFilters}
                  className="mt-2 px-3 py-1.5 rounded-xl bg-indigo-50 text-primary text-xs font-bold hover:bg-indigo-100 transition"
                >
                  Clear Filters
                </button>
              </>
            ) : (
              <p>No student submissions to review.</p>
            )}
          </div>
        ) : (
          <div className="divide-y divide-slate-100">
            {paginatedSubmissions.map((sub) => {
              const isExpanded = expandedId === sub.id;
              const effectiveScore = sub.overrideScore ?? sub.score;
              const isHidden = hiddenIds.has(sub.id);
              const studentCohorts = studentGroupsMap[sub.studentId] || [];

              return (
                <div key={sub.id} className="p-5 hover:bg-slate-50/50 transition space-y-3">
                  <div className="flex flex-col sm:flex-row items-start sm:items-center justify-between gap-3">
                    <div className="space-y-1.5">
                      <div className="flex flex-wrap items-center gap-2">
                        {/* Student Identity and Rename Action */}
                        <div className="inline-flex items-center space-x-1.5 text-xs font-bold text-slate-800 bg-slate-100 px-2.5 py-1 rounded-lg">
                          <UserIcon className="w-3.5 h-3.5 text-primary" />
                          <span>{sub.studentName || 'Student'}</span>
                          {sub.studentEmail && (
                            <span className="text-[11px] font-normal text-slate-500">
                              ({sub.studentEmail})
                            </span>
                          )}
                          {sub.studentId && (
                            <button
                              type="button"
                              onClick={() => handleOpenRename(sub.studentId, sub.studentName || '')}
                              className="ml-1 p-0.5 text-slate-400 hover:text-primary transition"
                              title="Rename student account for reports and review"
                            >
                              <Edit3 className="w-3 h-3" />
                            </button>
                          )}
                        </div>

                        {/* Cohort Badges */}
                        {studentCohorts.map((cohortName) => (
                          <span
                            key={cohortName}
                            className="inline-flex items-center space-x-1 text-[10px] font-bold px-2 py-0.5 rounded-md bg-purple-50 text-purple-700 border border-purple-200/60"
                          >
                            <Users className="w-3 h-3 text-purple-500" />
                            <span>{cohortName}</span>
                          </span>
                        ))}

                        <span className="text-[10px] font-bold px-2 py-0.5 rounded-md bg-indigo-50 text-primary">
                          {sub.submissionType}
                        </span>

                        {sub.grammarTopic && (
                          <span className="text-[10px] font-semibold px-2 py-0.5 rounded-md bg-slate-100 text-slate-600">
                            {sub.grammarTopic}
                          </span>
                        )}

                        <span className="text-xs text-slate-400">
                          {formatDate(sub.submittedAt)}
                        </span>

                        {sub.isLate && (
                          <span
                            className="text-[10px] font-bold px-2 py-0.5 rounded-md bg-rose-50 text-rose-700 border border-rose-200/80 inline-flex items-center space-x-1"
                            title="Submitted after assignment deadline · automatically assigned 0 points"
                          >
                            <AlertTriangle className="w-3 h-3 text-rose-600" />
                            <span>LATE · 0 PTS</span>
                          </span>
                        )}

                        {sub.overrideScore != null ? (
                          <span className="text-[10px] font-bold px-2 py-0.5 rounded-md bg-emerald-50 text-emerald-700">
                            Teacher Graded
                          </span>
                        ) : (
                          <span className="text-[10px] font-bold px-2 py-0.5 rounded-md bg-amber-50 text-amber-700">
                            AI Graded
                          </span>
                        )}
                      </div>

                      <p className="text-sm font-bold text-slate-800 line-clamp-1">
                        {sub.originalText}
                      </p>
                    </div>

                    <div className="flex items-center space-x-3 self-end sm:self-center">
                      <div className="text-right">
                        <div
                          className={`text-lg font-black font-mono ${
                            sub.isLate && sub.overrideScore == null
                              ? 'text-rose-600'
                              : 'text-primary'
                          }`}
                        >
                          {computeEarnedPoints(effectiveScore, sub.totalPoints)} / {sub.totalPoints ?? 100}
                        </div>
                        <span className="text-[10px] text-slate-400 font-bold uppercase">
                          pts · {Math.round(effectiveScore)}%
                        </span>
                      </div>

                      <div className="flex items-center space-x-2">
                        <button
                          type="button"
                          onClick={() => handleOpenOverride(sub)}
                          className="flex items-center space-x-1 py-1.5 px-3 rounded-xl bg-slate-100 hover:bg-slate-200 text-slate-700 text-xs font-semibold transition"
                        >
                          <Edit3 className="w-3.5 h-3.5" />
                          <span>Override</span>
                        </button>

                        {sub.overrideScore == null ? (
                          <button
                            type="button"
                            onClick={() => handleApproveAiGrade(sub)}
                            className="flex items-center space-x-1 py-1.5 px-3 rounded-xl bg-emerald-50 hover:bg-emerald-100 text-emerald-700 text-xs font-semibold transition"
                          >
                            <CheckCircle className="w-3.5 h-3.5" />
                            <span>Approve</span>
                          </button>
                        ) : (
                          <span
                            className="inline-flex items-center space-x-1 py-1.5 px-2.5 rounded-xl bg-emerald-50 text-emerald-700 text-xs font-semibold border border-emerald-200/60"
                            title="Grade approved by teacher"
                          >
                            <CheckCircle2 className="w-3.5 h-3.5 text-emerald-600" />
                            <span>Approved</span>
                          </span>
                        )}

                        {/* Hide / Unhide Action */}
                        <button
                          type="button"
                          onClick={() => handleToggleHide(sub.id)}
                          className={`flex items-center space-x-1 py-1.5 px-2.5 rounded-xl text-xs font-semibold transition ${
                            isHidden
                              ? 'bg-amber-50 text-amber-700 hover:bg-amber-100'
                              : 'text-slate-400 hover:text-slate-700 hover:bg-slate-100'
                          }`}
                          title={isHidden ? 'Restore to active queue' : 'Hide from active queue'}
                        >
                          {isHidden ? <Eye className="w-3.5 h-3.5" /> : <EyeOff className="w-3.5 h-3.5" />}
                          <span className="hidden md:inline">{isHidden ? 'Unhide' : 'Hide'}</span>
                        </button>

                        <button
                          type="button"
                          onClick={() => handleToggleExpand(sub)}
                          className="p-1.5 rounded-xl hover:bg-slate-100 text-slate-400 transition"
                          title={isExpanded ? 'Collapse breakdown' : 'Detailed breakdown'}
                        >
                          {isExpanded ? <ChevronUp className="w-4 h-4" /> : <ChevronDown className="w-4 h-4" />}
                        </button>
                      </div>
                    </div>
                  </div>

                  {/* Detailed Expanded Breakdown */}
                  {isExpanded && (
                    <div className="pt-4 border-t border-slate-100 animate-in fade-in duration-150">
                      <SubmissionDetailInspector
                        submission={sub}
                        onSubmissionUpdated={handleInspectorUpdated}
                      />
                    </div>
                  )}
                </div>
              );
            })}
          </div>
        )}

        {/* Pagination Controls */}
        {filteredSubmissions.length > pageSize && (
          <div className="px-5 py-4 border-t border-slate-100 flex items-center justify-between text-xs text-slate-500 bg-slate-50/40">
            <div>
              Showing <span className="font-bold text-slate-800">{(currentPage - 1) * pageSize + 1}</span> to{' '}
              <span className="font-bold text-slate-800">
                {Math.min(currentPage * pageSize, filteredSubmissions.length)}
              </span>{' '}
              of <span className="font-bold text-slate-800">{filteredSubmissions.length}</span>
            </div>

            <div className="flex items-center space-x-1.5">
              <button
                type="button"
                onClick={() => setCurrentPage((p) => Math.max(1, p - 1))}
                disabled={currentPage === 1}
                className="p-1.5 rounded-lg border border-slate-200 bg-white text-slate-600 hover:bg-slate-100 transition disabled:opacity-40 disabled:hover:bg-white"
                title="Previous page"
              >
                <ChevronLeft className="w-4 h-4" />
              </button>

              <span className="px-2.5 py-1 font-bold text-slate-700">
                Page {currentPage} of {totalPages}
              </span>

              <button
                type="button"
                onClick={() => setCurrentPage((p) => Math.min(totalPages, p + 1))}
                disabled={currentPage === totalPages}
                className="p-1.5 rounded-lg border border-slate-200 bg-white text-slate-600 hover:bg-slate-100 transition disabled:opacity-40 disabled:hover:bg-white"
                title="Next page"
              >
                <ChevronRight className="w-4 h-4" />
              </button>
            </div>
          </div>
        )}
      </div>

      {/* Grade, AI Feedback, and Teacher Comment Override Modal */}
      {editingSub && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 backdrop-blur-md p-4 animate-in fade-in duration-150"
          onClick={() => setEditingSub(null)}
          role="dialog"
          aria-modal="true"
          aria-labelledby="override-modal-title"
        >
          <div
            className="relative overflow-hidden bg-white/95 backdrop-blur-xl rounded-3xl max-w-lg w-full p-6 sm:p-8 shadow-2xl shadow-slate-950/25 border border-slate-200/80 ring-1 ring-slate-900/5 space-y-4 animate-in zoom-in-95 duration-150"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="absolute inset-x-0 top-0 h-1 bg-primary" />

            <button
              type="button"
              onClick={() => setEditingSub(null)}
              className="absolute top-4 right-4 p-1.5 rounded-xl text-slate-400 hover:text-slate-700 hover:bg-slate-100/80 transition"
              aria-label="Close"
            >
              <X className="w-4 h-4" />
            </button>

            <div className="flex items-center gap-3">
              <div className="w-11 h-11 rounded-2xl bg-indigo-50 text-primary flex items-center justify-center ring-4 ring-indigo-500/10 border border-indigo-200/60 shrink-0">
                <Edit3 className="w-5 h-5" />
              </div>
              <div className="min-w-0 pr-6">
                <span className="inline-block text-[10px] font-black uppercase tracking-wider px-2 py-0.5 rounded-full bg-indigo-50 text-indigo-700 border border-indigo-200/60 mb-0.5">
                  Teacher Assessment
                </span>
                <h3 id="override-modal-title" className="text-lg font-black text-slate-900 tracking-tight leading-snug">
                  Override Grade & Feedback
                </h3>
              </div>
            </div>

            <div className="bg-slate-50/90 rounded-2xl p-3 border border-slate-200/70 flex items-center justify-between text-xs">
              <span className="text-slate-600 truncate max-w-[240px]">
                {editingSub.grammarTopic || 'Grammar Practice'}
              </span>
              <span className="font-mono font-bold text-slate-500">
                Original: <span className="text-primary font-black">{computeEarnedPoints(editingSub.score, editingSub.totalPoints)} / {editingSub.totalPoints ?? 100} pts ({Math.round(editingSub.score)}%)</span>
              </span>
            </div>

            <div>
              <label className="block text-xs font-bold text-slate-500 uppercase mb-1.5 tracking-wider">
                New Score Percentage (0 - 100%) · {computeEarnedPoints(newScore, editingSub.totalPoints)} / {editingSub.totalPoints ?? 100} pts
              </label>
              <input
                type="number"
                min="0"
                max={100}
                value={newScore}
                onChange={(e) => setNewScore(Number(e.target.value))}
                className="w-full px-4 py-2.5 rounded-xl border border-slate-200/90 bg-white text-sm font-mono font-bold focus:outline-none focus:ring-2 focus:ring-primary/20 focus:border-primary transition"
              />
            </div>

            <div>
              <label className="block text-xs font-bold text-slate-500 uppercase mb-1.5 tracking-wider">
                AI Diagnostic Evaluation Comment
              </label>
              <textarea
                rows={3}
                value={aiFeedbackDraft}
                onChange={(e) => setAiFeedbackDraft(e.target.value)}
                placeholder="Edit or refine the AI's diagnostic comment..."
                className="w-full p-3 rounded-xl border border-slate-200/90 bg-white text-xs text-slate-700 focus:outline-none focus:ring-2 focus:ring-primary/20 focus:border-primary transition"
              />
            </div>

            <div>
              <label className="block text-xs font-bold text-slate-500 uppercase mb-1.5 tracking-wider">
                Teacher Advice & Commentary for Student
              </label>
              <textarea
                rows={3}
                value={teacherComment}
                onChange={(e) => setTeacherComment(e.target.value)}
                placeholder="Write specific advice and suggestions to guide the student's progress..."
                className="w-full p-3 rounded-xl border border-slate-200/90 bg-white text-xs text-slate-700 focus:outline-none focus:ring-2 focus:ring-primary/20 focus:border-primary transition"
              />
            </div>

            <div className="flex items-center justify-end gap-2.5 pt-2 border-t border-slate-100">
              <button
                type="button"
                onClick={() => setEditingSub(null)}
                className="px-4 py-2.5 rounded-xl text-xs sm:text-sm font-semibold text-slate-600 hover:bg-slate-100 transition"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={handleSaveOverride}
                disabled={isSubmittingOverride}
                className="px-5 py-2.5 rounded-xl text-xs sm:text-sm font-bold bg-primary hover:bg-primary-hover text-white transition shadow-xs disabled:opacity-50"
              >
                {isSubmittingOverride ? 'Saving...' : 'Apply Changes'}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Student Account Rename Modal */}
      {renamingStudent && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-900/40 backdrop-blur-sm animate-in fade-in duration-150">
          <div className="bg-white rounded-3xl max-w-md w-full p-6 shadow-2xl space-y-4 border border-slate-100">
            <div className="flex items-center justify-between pb-3 border-b border-slate-100">
              <h3 className="text-base font-bold text-slate-900 flex items-center gap-2">
                <UserIcon className="w-4 h-4 text-primary" />
                <span>Rename Student Account</span>
              </h3>
              <button
                type="button"
                onClick={() => setRenamingStudent(null)}
                className="p-1 rounded-xl text-slate-400 hover:bg-slate-100 transition"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <p className="text-xs text-slate-500 leading-relaxed">
              Set a recognizable display name for this student. This name will appear across your group rosters, submissions queue, and printed PDF/CSV reports.
            </p>

            <div>
              <label className="block text-xs font-bold text-slate-500 uppercase tracking-wider mb-1.5">
                Student Full Name / Alias
              </label>
              <input
                type="text"
                value={renameInput}
                onChange={(e) => setRenameInput(e.target.value)}
                placeholder="e.g. John Doe / Jane Smith"
                className="w-full px-3.5 py-2.5 rounded-xl border border-slate-200 text-sm font-semibold text-slate-800 focus:outline-none focus:ring-2 focus:ring-primary/20 focus:border-primary transition"
                autoFocus
              />
            </div>

            <div className="flex items-center justify-end space-x-2 pt-2 border-t border-slate-100">
              <button
                type="button"
                onClick={() => setRenamingStudent(null)}
                className="px-4 py-2.5 rounded-xl text-xs font-semibold text-slate-600 hover:bg-slate-100 transition"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={handleSaveRename}
                disabled={isSavingName || !renameInput.trim()}
                className="px-5 py-2.5 rounded-xl bg-primary hover:bg-primary-hover text-white text-xs font-bold transition shadow-md shadow-indigo-100 disabled:opacity-50"
              >
                {isSavingName ? 'Saving...' : 'Save Name'}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
