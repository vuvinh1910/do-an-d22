import React, { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { PlayCircle, RotateCcw, StopCircle, Eye, RefreshCw } from 'lucide-react';
import { testrunApi } from '../api/testrunApi';
import { TestRun } from '../types';
import { useToast } from '../context/ToastContext';
import { LoadingSpinner } from '../components/common/LoadingSpinner';
import { EmptyState } from '../components/common/EmptyState';
import { ProgressBar } from '../components/common/ProgressBar';
import { RunModal } from '../components/common/RunModal';
import { formatDateTime, formatDuration, renderStatusBadge } from '../utils/formatters';

export const TestRunsPage: React.FC = () => {
  const { id: projectId } = useParams<{ id: string }>();
  const navigate = useNavigate();
  const { showToast } = useToast();

  const [runs, setRuns] = useState<TestRun[]>([]);
  const [loading, setLoading] = useState(true);
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [isRunModalOpen, setIsRunModalOpen] = useState(false);

  const loadRuns = async () => {
    if (!projectId) return;
    setLoading(true);
    try {
      const data = await testrunApi.getTestRuns(projectId);
      setRuns(data);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to load test runs', 'error');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadRuns();
  }, [projectId]);

  const handleRerun = async (runId: string) => {
    try {
      const newRun = await testrunApi.rerunTestRun(runId);
      showToast('Test run re-triggered!', 'success');
      navigate(`/projects/${projectId}/runs/${newRun.id}`);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to rerun test', 'error');
    }
  };

  const handleCancel = async (runId: string) => {
    try {
      await testrunApi.cancelTestRun(runId);
      showToast('Test run cancelled', 'info');
      await loadRuns();
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to cancel run', 'error');
    }
  };

  const filteredRuns = runs.filter(
    (r) => statusFilter === 'ALL' || r.status.toUpperCase() === statusFilter
  );

  if (loading) return <LoadingSpinner message="Loading execution history..." />;

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '12px' }}>
        <div>
          <h1 style={{ fontSize: '24px', fontWeight: 700 }}>Test Runs History</h1>
          <p style={{ color: 'var(--text-muted)', fontSize: '14px', marginTop: '4px' }}>
            Monitor active executions, re-run suites, and inspect historical results.
          </p>
        </div>

        <div style={{ display: 'flex', gap: '10px' }}>
          <button
            onClick={loadRuns}
            style={{
              display: 'flex',
              alignItems: 'center',
              gap: '6px',
              padding: '9px 14px',
              backgroundColor: 'rgba(255,255,255,0.06)',
              color: 'var(--text-muted)',
              borderRadius: 'var(--radius)',
              fontSize: '13px',
            }}
          >
            <RefreshCw size={15} /> Refresh
          </button>
          <button
            onClick={() => setIsRunModalOpen(true)}
            style={{
              display: 'flex',
              alignItems: 'center',
              gap: '6px',
              padding: '9px 16px',
              backgroundColor: 'var(--success)',
              color: '#fff',
              borderRadius: 'var(--radius)',
              fontSize: '13px',
              fontWeight: 600,
            }}
          >
            <PlayCircle size={16} /> New Test Run
          </button>
        </div>
      </div>

      <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
        {['ALL', 'QUEUED', 'RUNNING', 'COMPLETED', 'FAILED', 'CANCELLED'].map((st) => (
          <button
            key={st}
            onClick={() => setStatusFilter(st)}
            style={{
              padding: '6px 12px',
              borderRadius: '6px',
              fontSize: '12px',
              fontWeight: 600,
              backgroundColor: statusFilter === st ? 'var(--primary)' : 'var(--bg-card)',
              color: statusFilter === st ? '#fff' : 'var(--text-muted)',
              border: '1px solid var(--border-color)',
            }}
          >
            {st}
          </button>
        ))}
      </div>

      {filteredRuns.length === 0 ? (
        <EmptyState
          icon={PlayCircle}
          title="No test runs match filter"
          description="Trigger a test run against an environment to view execution status and results."
          actionText="Run Test Suite"
          onAction={() => setIsRunModalOpen(true)}
        />
      ) : (
        <div
          style={{
            backgroundColor: 'var(--bg-card)',
            border: '1px solid var(--border-color)',
            borderRadius: 'var(--radius-lg)',
            overflow: 'hidden',
          }}
        >
          <table>
            <thead>
              <tr>
                <th>Suite</th>
                <th>Environment</th>
                <th>Status</th>
                <th>Progress</th>
                <th>Pass Rate</th>
                <th>Duration</th>
                <th>Created At</th>
                <th style={{ textAlign: 'right' }}>Actions</th>
              </tr>
            </thead>
            <tbody>
              {filteredRuns.map((run) => (
                <tr key={run.id}>
                  <td>
                    <Link to={`/projects/${projectId}/runs/${run.id}`} style={{ fontWeight: 600 }}>
                      {run.suiteName}
                    </Link>
                  </td>
                  <td style={{ color: 'var(--text-muted)' }}>{run.environmentName}</td>
                  <td>{renderStatusBadge(run.status)}</td>
                  <td style={{ minWidth: '150px' }}>
                    <div style={{ display: 'flex', flexDirection: 'column', gap: '4px' }}>
                      <ProgressBar passed={run.passedTests} failed={run.failedTests} total={run.totalTests} height={6} />
                      <span style={{ fontSize: '11px', color: 'var(--text-dim)' }}>
                        {run.passedTests} pass / {run.failedTests} fail / {run.totalTests} total
                      </span>
                    </div>
                  </td>
                  <td style={{ fontWeight: 600 }}>{run.passRate.toFixed(1)}%</td>
                  <td style={{ color: 'var(--text-muted)', fontSize: '13px' }}>{formatDuration(run.durationMs)}</td>
                  <td style={{ color: 'var(--text-dim)', fontSize: '12px' }}>{formatDateTime(run.createdAt)}</td>
                  <td style={{ textAlign: 'right' }}>
                    <div style={{ display: 'inline-flex', gap: '6px' }}>
                      <button
                        onClick={() => navigate(`/projects/${projectId}/runs/${run.id}`)}
                        title="View Details"
                        style={{ padding: '5px 8px', backgroundColor: 'rgba(255,255,255,0.06)', color: 'var(--text-main)', borderRadius: '6px', display: 'inline-flex', alignItems: 'center', gap: '4px', fontSize: '12px' }}
                      >
                        <Eye size={14} /> Details
                      </button>
                      <button
                        onClick={() => handleRerun(run.id)}
                        title="Re-run"
                        style={{ padding: '5px 8px', backgroundColor: 'var(--primary-light)', color: '#60a5fa', borderRadius: '6px', display: 'inline-flex', alignItems: 'center', gap: '4px', fontSize: '12px' }}
                      >
                        <RotateCcw size={13} /> Rerun
                      </button>
                      {(run.status === 'QUEUED' || run.status === 'RUNNING') && (
                        <button
                          onClick={() => handleCancel(run.id)}
                          title="Cancel"
                          style={{ padding: '5px 8px', backgroundColor: 'rgba(239,68,68,0.1)', color: '#f87171', borderRadius: '6px', display: 'inline-flex', alignItems: 'center', gap: '4px', fontSize: '12px' }}
                        >
                          <StopCircle size={13} /> Cancel
                        </button>
                      )}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {projectId && (
        <RunModal
          isOpen={isRunModalOpen}
          onClose={() => setIsRunModalOpen(false)}
          projectId={projectId}
        />
      )}
    </div>
  );
};
