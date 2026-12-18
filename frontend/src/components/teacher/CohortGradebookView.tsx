/**
 * @file CohortGradebookView.tsx
 * @brief Interactive educator cohort gradebook matrix displaying student points out of total possible points per assignment with 1-click drill-down.
 */

import React, { useMemo } from 'react';
import {
  Award,
  Search,
  X,
  CheckCircle2,
  AlertTriangle,
  Clock,
  ExternalLink,
  BookOpen,
} from 'lucide-react';
import { Group } from '../../types/group';
import { GroupReportResponse, HomeworkReport, StudentHomeworkResult } from '../../types/export';
import { LoadingSpinner } from '../common/LoadingSpinner';
import { CefrBadge } from '../common/CefrBadge';

/**
 * @brief Formats numeric points concisely without trailing `.0`.
 * @param pts Earned or maximum point total.
 * @return Formatted string (e.g. `"8.5"` or `"10"`).
 */
export function formatPointsValue(pts: number | undefined | null): string {
  if (typeof pts !== 'number' || Number.isNaN(pts)) return '—';
  return Number.isInteger(pts) ? String(pts) : pts.toFixed(1);
}

/**
 * @brief Props for CohortGradebookView matrix component.
 */
export interface CohortGradebookViewProps {
  /** @brief Selected cohort group metadata. */
  group: Group;
  /** @brief Structured cohort report containing student summaries and homework matrix. */
  report: GroupReportResponse | null;
  /** @brief Whether cohort gradebook report is currently loading. */
  isLoading: boolean;
  /** @brief Search query filtering students by name or email. */
  search: string;
  /** @brief Search input change callback. */
  onSearchChange: (val: string) => void;
  /** @brief Selected task filter ('ALL' or taskId). */
  taskFilter: string;
  /** @brief Task filter change callback. */
  onTaskFilterChange: (taskId: string) => void;
  /** @brief Result cell status filter. */
  statusFilter: 'ALL' | 'GRADED_ONLY' | 'PENDING' | 'OVERDUE';
  /** @brief Status filter change callback. */
  onStatusFilterChange: (val: 'ALL' | 'GRADED_ONLY' | 'PENDING' | 'OVERDUE') => void;
  /** @brief Callback invoked when educator clicks a submitted student cell to open full answer review & editing. */
  onInspectResult: (hw: HomeworkReport, res: StudentHomeworkResult) => void;
}

/**
 * @brief Renders an interactive student-by-assignment gradebook showing points earned out of total points with instant drill-down.
 * @param props Component properties.
 * @return JSX cohort gradebook workspace.
 */
export const CohortGradebookView: React.FC<CohortGradebookViewProps> = ({
  group,
  report,
  isLoading,
  search,
  onSearchChange,
  taskFilter,
  onTaskFilterChange,
  statusFilter,
  onStatusFilterChange,
  onInspectResult,
}) => {
  const allHomeworks = report?.homeworkReports || [];
  const allSummaries = report?.studentSummaries || [];

  const visibleHomeworks = useMemo(() => {
    if (taskFilter === 'ALL') return allHomeworks;
    return allHomeworks.filter((hw) => hw.taskId === taskFilter);
  }, [allHomeworks, taskFilter]);

  const studentRows = useMemo(() => {
    const q = search.toLowerCase().trim();
    const baseStudents =
      allSummaries.length > 0
        ? allSummaries.map((s) => ({
            studentId: s.studentId,
            studentName: s.studentName,
            email: s.email,
            cefrLevel: s.cefrLevel,
            completedTasks: s.completedTasks,
            totalTasks: s.totalTasks,
            averageScore: s.averageScore,
          }))
        : (group.students || []).map((s) => ({
            studentId: s.id,
            studentName: s.fullName,
            email: s.email,
            cefrLevel: s.cefrLevel,
            completedTasks: 0,
            totalTasks: allHomeworks.length,
            averageScore: undefined,
          }));

    return baseStudents.filter((st) => {
      if (q && !st.studentName.toLowerCase().includes(q) && !st.email.toLowerCase().includes(q)) {
        return false;
      }
      if (statusFilter === 'ALL') return true;
      return visibleHomeworks.some((hw) => {
        const res = hw.studentResults.find((r) => r.studentId === st.studentId);
        if (!res) return false;
        if (statusFilter === 'GRADED_ONLY') return Boolean(res.submissionId || res.score != null);
        if (statusFilter === 'OVERDUE') return res.status === 'OVERDUE' || Boolean(res.isLate);
        if (statusFilter === 'PENDING') return res.status === 'PENDING';
        return true;
      });
    });
  }, [allSummaries, group.students, allHomeworks.length, visibleHomeworks, search, statusFilter]);

  if (isLoading && !report) {
    return <LoadingSpinner size="sm" message="Loading cohort gradebook & scores..." />;
  }

  return (
    <div className="space-y-4">
      {/* KPI Header Strip */}
      <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 text-xs">
        <div className="p-3 rounded-2xl bg-slate-50 border border-slate-100">
          <span className="text-[10px] font-bold text-slate-400 uppercase block">Students</span>
          <span className="text-base font-black text-slate-900">
            {report?.activeStudentCount ?? group.studentCount}
          </span>
        </div>
        <div className="p-3 rounded-2xl bg-slate-50 border border-slate-100">
          <span className="text-[10px] font-bold text-slate-400 uppercase block">Assignments</span>
          <span className="text-base font-black text-slate-900">
            {allHomeworks.length}
          </span>
        </div>
        <div className="p-3 rounded-2xl bg-slate-50 border border-slate-100">
          <span className="text-[10px] font-bold text-slate-400 uppercase block">Submissions</span>
          <span className="text-base font-black text-slate-900">
            {report?.totalSubmissionsCount ?? 0}
          </span>
        </div>
        <div className="p-3 rounded-2xl bg-indigo-50/70 border border-indigo-100">
          <span className="text-[10px] font-bold text-indigo-700 uppercase block">Group Avg</span>
          <span className="text-base font-black text-primary">
            {report?.groupAverageScore != null ? `${Math.round(report.groupAverageScore * 10) / 10}%` : '—'}
          </span>
        </div>
      </div>

      {/* Filters Toolbar */}
      <div className="p-3 bg-slate-50/80 rounded-2xl border border-slate-100 grid grid-cols-1 sm:grid-cols-3 gap-2.5">
        <div className="relative">
          <Search className="w-3.5 h-3.5 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none" />
          <input
            type="text"
            value={search}
            onChange={(e) => onSearchChange(e.target.value)}
            placeholder="Filter gradebook by student..."
            className="w-full pl-8 pr-7 py-1.5 rounded-xl bg-white border border-slate-200 text-xs text-slate-800 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-primary/20 focus:border-primary transition"
          />
          {search && (
            <button
              type="button"
              onClick={() => onSearchChange('')}
              className="absolute right-2 top-1/2 -translate-y-1/2 p-0.5 text-slate-400 hover:text-slate-600"
              aria-label="Clear gradebook search"
            >
              <X className="w-3 h-3" />
            </button>
          )}
        </div>

        <select
          value={taskFilter}
          onChange={(e) => onTaskFilterChange(e.target.value)}
          className="px-2.5 py-1.5 rounded-xl bg-white border border-slate-200 text-xs font-semibold text-slate-700 focus:outline-none focus:ring-2 focus:ring-primary/20 focus:border-primary transition"
          aria-label="Filter by assignment"
        >
          <option value="ALL">All Assignments ({allHomeworks.length})</option>
          {allHomeworks.map((hw) => (
            <option key={hw.taskId} value={hw.taskId}>
              {hw.grammarTopic || hw.taskType} ({hw.totalPoints} pts)
            </option>
          ))}
        </select>

        <select
          value={statusFilter}
          onChange={(e) => onStatusFilterChange(e.target.value as any)}
          className="px-2.5 py-1.5 rounded-xl bg-white border border-slate-200 text-xs font-semibold text-slate-700 focus:outline-none focus:ring-2 focus:ring-primary/20 focus:border-primary transition"
          aria-label="Filter by completion status"
        >
          <option value="ALL">All Statuses</option>
          <option value="GRADED_ONLY">Submitted / Graded Only</option>
          <option value="PENDING">Pending Only</option>
          <option value="OVERDUE">Overdue Only</option>
        </select>
      </div>

      {/* Matrix Table or Empty State */}
      {allHomeworks.length === 0 ? (
        <div className="p-10 text-center text-slate-400 text-xs space-y-2 bg-slate-50/50 rounded-2xl border border-dashed border-slate-200">
          <BookOpen className="w-7 h-7 mx-auto text-slate-300" />
          <p className="font-semibold text-slate-600 text-sm">No graded assignments in this cohort yet</p>
          <p>Assign a task to this cohort and student points out of total points will appear here automatically.</p>
        </div>
      ) : studentRows.length === 0 ? (
        <div className="p-8 text-center text-slate-400 text-xs bg-slate-50/50 rounded-2xl border border-slate-100">
          No students match the selected gradebook filters.
        </div>
      ) : (
        <div className="overflow-x-auto rounded-2xl border border-slate-200/80 shadow-xs">
          <table className="w-full border-collapse text-left text-xs">
            <thead>
              <tr className="bg-slate-50 border-b border-slate-200">
                <th className="sticky left-0 z-10 bg-slate-50 p-3 font-bold text-slate-700 min-w-[200px] border-r border-slate-200">
                  Student · Cumulative Pts
                </th>
                {visibleHomeworks.map((hw) => (
                  <th key={hw.taskId} className="p-3 min-w-[165px] align-top border-r border-slate-100 last:border-r-0">
                    <div className="space-y-1">
                      <div className="flex items-center gap-1.5 flex-wrap">
                        <CefrBadge level={hw.cefrLevel} size="sm" />
                        <span className="text-[10px] font-bold px-1.5 py-0.5 rounded bg-white border border-slate-200 text-slate-600">
                          {hw.taskType}
                        </span>
                      </div>
                      <div className="font-bold text-slate-900 line-clamp-2 leading-snug">
                        {hw.grammarTopic || 'Assignment'}
                      </div>
                      <div className="inline-flex items-center space-x-1 text-[10px] font-mono font-bold text-primary bg-indigo-50 px-2 py-0.5 rounded-md">
                        <Award className="w-3 h-3" />
                        <span>Max: {hw.totalPoints} pts</span>
                      </div>
                    </div>
                  </th>
                ))}
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 bg-white">
              {studentRows.map((st) => {
                let sumEarned = 0;
                let sumMax = 0;
                visibleHomeworks.forEach((hw) => {
                  const res = hw.studentResults.find((r) => r.studentId === st.studentId);
                  if (res && res.score != null) {
                    sumEarned += res.score;
                    sumMax += res.totalPoints || hw.totalPoints || 100;
                  }
                });

                return (
                  <tr key={st.studentId} className="hover:bg-slate-50/60 transition">
                    <td className="sticky left-0 z-10 bg-white p-3 border-r border-slate-200 align-top">
                      <div className="font-bold text-slate-900">{st.studentName}</div>
                      <div className="text-[11px] text-slate-400 truncate max-w-[180px]">{st.email}</div>
                      <div className="mt-1.5 flex flex-wrap items-center gap-1.5">
                        {sumMax > 0 ? (
                          <span className="px-2 py-0.5 rounded-md bg-indigo-50 text-primary font-mono font-bold text-[10px]">
                            {formatPointsValue(sumEarned)} / {sumMax} pts
                          </span>
                        ) : (
                          <span className="text-[10px] text-slate-400">No grades</span>
                        )}
                        <span className="text-[10px] text-slate-500 font-semibold">
                          {st.completedTasks}/{st.totalTasks} done
                        </span>
                      </div>
                    </td>

                    {visibleHomeworks.map((hw) => {
                      const res = hw.studentResults.find((r) => r.studentId === st.studentId);
                      if (!res || res.status === 'NOT_ASSIGNED') {
                        return (
                          <td key={hw.taskId} className="p-2.5 text-center border-r border-slate-100 last:border-r-0 text-slate-300">
                            —
                          </td>
                        );
                      }

                      const hasSub = Boolean(res.submissionId);
                      const maxPts = res.totalPoints || hw.totalPoints || 100;

                      if (res.score != null || hasSub) {
                        const pct = Math.round(res.percentage ?? 0);
                        const isReviewed = res.overrideScore != null || res.status === 'GRADED';
                        const isGood = pct >= 70;
                        return (
                          <td key={hw.taskId} className="p-2 border-r border-slate-100 last:border-r-0 align-top">
                            <button
                              type="button"
                              onClick={() => onInspectResult(hw, res)}
                              disabled={!hasSub}
                              className={`w-full text-left p-2.5 rounded-xl border transition group ${
                                res.isLate && res.overrideScore == null
                                  ? 'bg-rose-50/70 hover:bg-rose-100/70 border-rose-200 text-rose-900'
                                  : isGood
                                  ? 'bg-emerald-50/60 hover:bg-emerald-100/70 border-emerald-200/80 text-emerald-950'
                                  : 'bg-amber-50/70 hover:bg-amber-100/70 border-amber-200/80 text-amber-950'
                              } disabled:opacity-60 disabled:cursor-default`}
                              title={hasSub ? 'Click to inspect full submission, answers, and comments' : 'Submission record unavailable'}
                            >
                              <div className="flex items-center justify-between gap-1">
                                <span className="font-mono font-black text-xs">
                                  {formatPointsValue(res.score)} / {maxPts} pts
                                </span>
                                {hasSub && (
                                  <ExternalLink className="w-3 h-3 opacity-60 group-hover:opacity-100 text-primary shrink-0" />
                                )}
                              </div>
                              <div className="mt-1 flex items-center justify-between text-[10px]">
                                <span className="font-bold">{pct}%</span>
                                <span className="inline-flex items-center gap-0.5 font-semibold opacity-80">
                                  {res.isLate && res.overrideScore == null ? (
                                    <>
                                      <AlertTriangle className="w-2.5 h-2.5 text-rose-600" />
                                      <span>Late</span>
                                    </>
                                  ) : isReviewed ? (
                                    <>
                                      <CheckCircle2 className="w-2.5 h-2.5 text-emerald-600" />
                                      <span>Reviewed</span>
                                    </>
                                  ) : (
                                    <span>AI Graded</span>
                                  )}
                                </span>
                              </div>
                            </button>
                          </td>
                        );
                      }

                      const isOverdue = res.status === 'OVERDUE';
                      return (
                        <td key={hw.taskId} className="p-2 border-r border-slate-100 last:border-r-0 align-middle">
                          <div
                            className={`px-2.5 py-2 rounded-xl border text-[10px] font-bold flex items-center justify-center gap-1 ${
                              isOverdue
                                ? 'bg-rose-50 text-rose-700 border-rose-200'
                                : 'bg-slate-50 text-slate-500 border-slate-200'
                            }`}
                          >
                            {isOverdue ? (
                              <>
                                <AlertTriangle className="w-3 h-3 text-rose-500" />
                                <span>Overdue</span>
                              </>
                            ) : (
                              <>
                                <Clock className="w-3 h-3 text-slate-400" />
                                <span>Pending</span>
                              </>
                            )}
                          </div>
                        </td>
                      );
                    })}
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
};
