import React, { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import {
  FileCode2,
  PlayCircle,
  CheckCircle2,
  XCircle,
  TrendingUp,
  Clock,
  ArrowRight,
} from 'lucide-react';
import { dashboardApi } from '../api/dashboardApi';
import { DashboardMetrics } from '../types';
import { useToast } from '../context/ToastContext';
import { LoadingSpinner } from '../components/common/LoadingSpinner';
import { MetricCard } from '../components/common/MetricCard';
import { ProgressBar } from '../components/common/ProgressBar';
import { EmptyState } from '../components/common/EmptyState';
import { formatDateTime, formatDuration, renderStatusBadge } from '../utils/formatters';

export const DashboardPage: React.FC = () => {
  const { id: projectId } = useParams<{ id: string }>();
  const [metrics, setMetrics] = useState<DashboardMetrics | null>(null);
  const [loading, setLoading] = useState(true);
  const { showToast } = useToast();

  useEffect(() => {
    if (!projectId) return;
    setLoading(true);
    dashboardApi
      .getDashboardMetrics(projectId)
      .then(setMetrics)
      .catch((err) => showToast(err.response?.data?.message || 'Failed to load dashboard metrics', 'error'))
      .finally(() => setLoading(false));
  }, [projectId]);

  if (loading) return <LoadingSpinner message="Loading dashboard analytics..." />;
  if (!metrics) return null;

  const totalExecuted = metrics.passedTests + metrics.failedTests;
  const typeEntries = Object.entries(metrics.testTypeDistribution || {});

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '24px' }}>
      <div>
        <h1 style={{ fontSize: '24px', fontWeight: 700, color: 'var(--text-main)' }}>Project Dashboard</h1>
        <p style={{ color: 'var(--text-muted)', fontSize: '14px', marginTop: '4px' }}>
          Real-time execution statistics and test coverage summary
        </p>
      </div>

      {/* Top KPI cards */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))', gap: '16px' }}>
        <MetricCard
          title="Total Test Cases"
          value={metrics.totalTestCases}
          icon={FileCode2}
          iconColor="var(--primary)"
          subtitle="Registered in project"
        />
        <MetricCard
          title="Total Test Runs"
          value={metrics.totalRuns}
          icon={PlayCircle}
          iconColor="var(--info)"
          subtitle="All execution jobs"
        />
        <MetricCard
          title="Passed Tests"
          value={metrics.passedTests}
          icon={CheckCircle2}
          iconColor="var(--success)"
          subtitle="Assertions matched"
        />
        <MetricCard
          title="Failed Tests"
          value={metrics.failedTests}
          icon={XCircle}
          iconColor="var(--danger)"
          subtitle="Defects or errors"
        />
        <MetricCard
          title="Overall Pass Rate"
          value={`${metrics.passRate.toFixed(1)}%`}
          icon={TrendingUp}
          iconColor={metrics.passRate >= 80 ? 'var(--success)' : 'var(--warning)'}
          subtitle={`${totalExecuted} total assertions`}
        />
        <MetricCard
          title="Avg Execution Time"
          value={formatDuration(metrics.averageExecutionTime)}
          icon={Clock}
          iconColor="var(--warning)"
          subtitle="Completed runs"
        />
      </div>

      {/* Charts row */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(360px, 1fr))', gap: '20px' }}>
        {/* Pass/Fail distribution */}
        <div
          style={{
            backgroundColor: 'var(--bg-card)',
            border: '1px solid var(--border-color)',
            borderRadius: 'var(--radius-lg)',
            padding: '20px',
            display: 'flex',
            flexDirection: 'column',
            gap: '16px',
          }}
        >
          <h3 style={{ fontSize: '16px', fontWeight: 600 }}>Pass / Fail Distribution</h3>
          <ProgressBar passed={metrics.passedTests} failed={metrics.failedTests} total={totalExecuted} height={14} />
          <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: '13px', color: 'var(--text-muted)' }}>
            <span style={{ color: '#34d399', fontWeight: 600 }}>
              Passed: {metrics.passedTests} ({totalExecuted > 0 ? ((metrics.passedTests / totalExecuted) * 100).toFixed(1) : 0}%)
            </span>
            <span style={{ color: '#f87171', fontWeight: 600 }}>
              Failed: {metrics.failedTests} ({totalExecuted > 0 ? ((metrics.failedTests / totalExecuted) * 100).toFixed(1) : 0}%)
            </span>
          </div>
        </div>

        {/* Test Type distribution */}
        <div
          style={{
            backgroundColor: 'var(--bg-card)',
            border: '1px solid var(--border-color)',
            borderRadius: 'var(--radius-lg)',
            padding: '20px',
            display: 'flex',
            flexDirection: 'column',
            gap: '14px',
          }}
        >
          <h3 style={{ fontSize: '16px', fontWeight: 600 }}>Test Type Distribution</h3>
          {typeEntries.length === 0 ? (
            <p style={{ color: 'var(--text-dim)', fontSize: '13px' }}>No executed test results yet.</p>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
              {typeEntries.map(([type, count]) => {
                const maxCount = Math.max(...typeEntries.map(([, c]) => c), 1);
                const pct = (count / maxCount) * 100;
                return (
                  <div key={type} style={{ display: 'flex', alignItems: 'center', gap: '12px' }}>
                    <span style={{ width: '130px', fontSize: '12px', fontWeight: 600, color: 'var(--text-muted)' }}>
                      {type}
                    </span>
                    <div style={{ flex: 1, height: '8px', backgroundColor: 'rgba(100,116,139,0.2)', borderRadius: '999px', overflow: 'hidden' }}>
                      <div style={{ width: `${pct}%`, height: '100%', backgroundColor: 'var(--primary)' }} />
                    </div>
                    <span style={{ width: '40px', textAlign: 'right', fontSize: '13px', fontWeight: 600 }}>{count}</span>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      </div>

      {/* Recent Runs */}
      <div
        style={{
          backgroundColor: 'var(--bg-card)',
          border: '1px solid var(--border-color)',
          borderRadius: 'var(--radius-lg)',
          overflow: 'hidden',
        }}
      >
        <div
          style={{
            padding: '16px 20px',
            borderBottom: '1px solid var(--border-color)',
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'center',
          }}
        >
          <h3 style={{ fontSize: '16px', fontWeight: 600 }}>Recent Test Runs</h3>
          <Link
            to={`/projects/${projectId}/runs`}
            style={{ fontSize: '13px', display: 'flex', alignItems: 'center', gap: '4px', fontWeight: 600 }}
          >
            View All Runs <ArrowRight size={14} />
          </Link>
        </div>

        {metrics.recentRuns.length === 0 ? (
          <div style={{ padding: '24px' }}>
            <EmptyState
              icon={PlayCircle}
              title="No test runs yet"
              description="Create an environment and test suite, then click RUN TEST to execute your first test run."
            />
          </div>
        ) : (
          <div style={{ overflowX: 'auto' }}>
            <table>
              <thead>
                <tr>
                  <th>Suite</th>
                  <th>Environment</th>
                  <th>Status</th>
                  <th>Total</th>
                  <th>Passed</th>
                  <th>Failed</th>
                  <th>Pass Rate</th>
                  <th>Created At</th>
                </tr>
              </thead>
              <tbody>
                {metrics.recentRuns.map((run) => (
                  <tr key={run.id}>
                    <td>
                      <Link to={`/projects/${projectId}/runs/${run.id}`} style={{ fontWeight: 600 }}>
                        {run.suiteName}
                      </Link>
                    </td>
                    <td style={{ color: 'var(--text-muted)' }}>{run.environmentName}</td>
                    <td>{renderStatusBadge(run.status)}</td>
                    <td>{run.total}</td>
                    <td style={{ color: '#34d399', fontWeight: 600 }}>{run.passed}</td>
                    <td style={{ color: run.failed > 0 ? '#f87171' : 'var(--text-muted)', fontWeight: 600 }}>
                      {run.failed}
                    </td>
                    <td>{run.passRate.toFixed(1)}%</td>
                    <td style={{ color: 'var(--text-dim)', fontSize: '12px' }}>{formatDateTime(run.createdAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
};
