import React, { useEffect, useState } from 'react';
import { useParams, useSearchParams } from 'react-router-dom';
import {
  FileBarChart2,
  Gauge,
  AlertTriangle,
  TrendingUp,
  Bug,
  CheckCircle2,
  Sparkles,
} from 'lucide-react';
import { reportApi } from '../api/reportApi';
import { aiApi } from '../api/aiApi';
import { AiRunAnalysis, ProjectReportSummary, TestRunDetailedReport } from '../types';
import { useToast } from '../context/ToastContext';
import { LoadingSpinner } from '../components/common/LoadingSpinner';
import { MetricCard } from '../components/common/MetricCard';
import { Badge } from '../components/common/Badge';
import { EmptyState } from '../components/common/EmptyState';
import { formatDuration, renderStatusBadge, renderTestTypeBadge } from '../utils/formatters';

export const ReportsPage: React.FC = () => {
  const { id: projectId } = useParams<{ id: string }>();
  const [searchParams, setSearchParams] = useSearchParams();
  const selectedRunId = searchParams.get('runId') || '';
  const { showToast } = useToast();

  const [projectReport, setProjectReport] = useState<ProjectReportSummary | null>(null);
  const [runReport, setRunReport] = useState<TestRunDetailedReport | null>(null);
  const [aiAnalysis, setAiAnalysis] = useState<AiRunAnalysis | null>(null);
  const [analyzingAi, setAnalyzingAi] = useState(false);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    if (!projectId) return;
    setLoading(true);
    reportApi
      .getProjectReport(projectId)
      .then((res) => {
        setProjectReport(res);
        if (!selectedRunId && res.recentRuns.length > 0) {
          setSearchParams({ runId: res.recentRuns[0].id });
        }
      })
      .catch((err) => showToast(err.response?.data?.message || 'Failed to load project reports', 'error'))
      .finally(() => setLoading(false));
  }, [projectId]);

  useEffect(() => {
    setAiAnalysis(null);
    if (!selectedRunId) {
      setRunReport(null);
      return;
    }
    reportApi
      .getTestRunReport(selectedRunId)
      .then(setRunReport)
      .catch((err) => showToast(err.response?.data?.message || 'Failed to load run report', 'error'));
  }, [selectedRunId]);

  const handleRunAiAnalysis = async () => {
    if (!selectedRunId) return;
    setAnalyzingAi(true);
    try {
      const result = await aiApi.analyzeTestRun(selectedRunId);
      setAiAnalysis(result);
      showToast('AI failure analysis completed', 'success');
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to run AI analysis', 'error');
    } finally {
      setAnalyzingAi(false);
    }
  };

  if (loading) return <LoadingSpinner message="Generating analytical reports..." />;
  if (!projectReport) return null;

  const activeErrorCategories = Object.entries(
    runReport?.errorCategoryDistribution || projectReport.errorCategoryDistribution || {}
  );
  const activeEndpoints = runReport?.endpointFailureStats || projectReport.endpointFailureStats || [];
  const p95 = runReport ? runReport.p95ResponseTimeMs : projectReport.p95ResponseTimeMs;
  const p99 = runReport ? runReport.p99ResponseTimeMs : projectReport.p99ResponseTimeMs;

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '24px' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '16px' }}>
        <div>
          <h1 style={{ fontSize: '24px', fontWeight: 700 }}>Analytics & Failure Reports</h1>
          <p style={{ color: 'var(--text-muted)', fontSize: '14px', marginTop: '4px' }}>
            Pass/Fail Rate, P95/P99 latency percentiles, failure classification, and buggiest endpoints.
          </p>
        </div>

        {projectReport.recentRuns.length > 0 && (
          <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
            <div style={{ minWidth: '280px' }}>
              <select
                value={selectedRunId}
                onChange={(e) => setSearchParams({ runId: e.target.value })}
              >
                {projectReport.recentRuns.map((r) => (
                  <option key={r.id} value={r.id}>
                    {r.suiteName} ({r.environmentName}) — {r.status}
                  </option>
                ))}
              </select>
            </div>
            {selectedRunId && (
              <button
                onClick={handleRunAiAnalysis}
                disabled={analyzingAi}
                style={{
                  display: 'inline-flex',
                  alignItems: 'center',
                  gap: '6px',
                  padding: '9px 14px',
                  backgroundColor: 'rgba(99, 102, 241, 0.2)',
                  color: '#a5b4fc',
                  borderRadius: 'var(--radius)',
                  fontSize: '13px',
                  fontWeight: 600,
                }}
              >
                <Sparkles size={15} />
                <span>{analyzingAi ? 'Analyzing...' : 'AI Root-Cause Analysis'}</span>
              </button>
            )}
          </div>
        )}
      </div>

      {/* KPI Metrics */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))', gap: '16px' }}>
        <MetricCard
          title={runReport ? 'Run Pass Rate' : 'Overall Pass Rate'}
          value={`${(runReport ? runReport.passRate : projectReport.overallPassRate).toFixed(1)}%`}
          icon={TrendingUp}
          iconColor="var(--success)"
          subtitle={runReport ? `${runReport.passed}/${runReport.total} passed` : `${projectReport.totalPassed} total passed`}
        />
        <MetricCard
          title="P95 Latency"
          value={`${p95} ms`}
          icon={Gauge}
          iconColor="var(--info)"
          subtitle="95th percentile response"
        />
        <MetricCard
          title="P99 Latency"
          value={`${p99} ms`}
          icon={Gauge}
          iconColor="var(--warning)"
          subtitle="99th percentile response"
        />
        <MetricCard
          title="Total Duration"
          value={formatDuration(runReport ? runReport.durationMs : projectReport.averageDurationMs)}
          icon={FileBarChart2}
          iconColor="var(--primary)"
          subtitle={runReport ? runReport.environmentName : `${projectReport.totalRuns} total runs`}
        />
      </div>

      {projectReport.recentRuns.length === 0 ? (
        <EmptyState
          icon={FileBarChart2}
          title="No execution data for reports"
          description="Run at least one test suite to generate latency percentiles and endpoint bug statistics."
        />
      ) : (
        <>
          {/* AI Failure Analysis Card */}
          {aiAnalysis && (
            <div
              className="card"
              style={{
                padding: '20px',
                borderColor: 'rgba(99, 102, 241, 0.45)',
                display: 'flex',
                flexDirection: 'column',
                gap: '14px',
              }}
            >
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '10px' }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                  <Sparkles size={18} color="#a5b4fc" />
                  <h3 style={{ fontSize: '16px', fontWeight: 600 }}>AI Root-Cause Analysis</h3>
                  <Badge
                    variant={
                      aiAnalysis.overallSeverity === 'HEALTHY'
                        ? 'success'
                        : aiAnalysis.overallSeverity === 'CRITICAL' || aiAnalysis.overallSeverity === 'HIGH'
                          ? 'danger'
                          : 'warning'
                    }
                  >
                    {aiAnalysis.overallSeverity}
                  </Badge>
                </div>
                <span style={{ fontSize: '12px', color: 'var(--text-dim)' }}>
                  Model: <code>{aiAnalysis.modelUsed}</code>
                </span>
              </div>

              <p style={{ fontSize: '14px', color: 'var(--text-main)', lineHeight: 1.6 }}>
                {aiAnalysis.summary}
              </p>

              {aiAnalysis.findings.length > 0 && (
                <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
                  {aiAnalysis.findings.map((f, idx) => (
                    <div
                      key={idx}
                      style={{
                        padding: '12px 14px',
                        borderRadius: 'var(--radius)',
                        backgroundColor: 'rgba(0,0,0,0.2)',
                        border: '1px solid var(--border-subtle)',
                        display: 'flex',
                        flexDirection: 'column',
                        gap: '6px',
                      }}
                    >
                      <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                        <Badge variant={f.severity === 'CRITICAL' || f.severity === 'HIGH' ? 'danger' : 'warning'}>
                          {f.severity}
                        </Badge>
                        <Badge variant="neutral">{f.issueType}</Badge>
                        <code style={{ fontSize: '12px' }}>{f.endpoint}</code>
                      </div>
                      <div style={{ fontSize: '13px', color: 'var(--text-muted)' }}>
                        <strong>Root Cause:</strong> {f.rootCause}
                      </div>
                      <div style={{ fontSize: '13px', color: '#34d399' }}>
                        <strong>Recommendation:</strong> {f.recommendation}
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          )}

          {/* Endpoint Failures + Error Categories */}
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(300px, 1fr))', gap: '20px' }}>
            {/* Buggiest Endpoints */}
            <div
              style={{
                backgroundColor: 'var(--bg-card)',
                border: '1px solid var(--border-color)',
                borderRadius: 'var(--radius-lg)',
                overflow: 'hidden',
              }}
            >
              <div style={{ padding: '16px 20px', borderBottom: '1px solid var(--border-color)', display: 'flex', alignItems: 'center', gap: '8px' }}>
                <Bug size={18} color="var(--danger)" />
                <h3 style={{ fontSize: '16px', fontWeight: 600 }}>Endpoint Failure Ranking</h3>
              </div>
              {activeEndpoints.length === 0 ? (
                <div style={{ padding: '20px', color: 'var(--text-dim)', fontSize: '13px' }}>No endpoint execution metrics yet.</div>
              ) : (
                <div className="table-scroll">
                  <table>
                  <thead>
                    <tr>
                      <th>Endpoint</th>
                      <th>Failed / Total</th>
                      <th>Failure Rate</th>
                    </tr>
                  </thead>
                  <tbody>
                    {activeEndpoints.map((ep) => (
                      <tr key={ep.endpoint}>
                        <td>
                          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                            <Badge method={ep.method}>{ep.method}</Badge>
                            <code style={{ fontSize: '12px' }}>{ep.path}</code>
                          </div>
                        </td>
                        <td>
                          <span style={{ color: ep.failedCount > 0 ? '#f87171' : '#34d399', fontWeight: 600 }}>
                            {ep.failedCount}
                          </span>{' '}
                          / {ep.totalExecutions}
                        </td>
                        <td>
                          <Badge variant={ep.failureRate > 0 ? 'danger' : 'success'}>
                            {ep.failureRate.toFixed(1)}%
                          </Badge>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                  </table>
                </div>
              )}
            </div>

            {/* Error Category Breakdown */}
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
              <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                <AlertTriangle size={18} color="var(--warning)" />
                <h3 style={{ fontSize: '16px', fontWeight: 600 }}>Failure Categorization</h3>
              </div>

              {activeErrorCategories.length === 0 ? (
                <div style={{ display: 'flex', alignItems: 'center', gap: '8px', color: '#34d399', fontSize: '14px' }}>
                  <CheckCircle2 size={18} />
                  <span>Zero failures detected!</span>
                </div>
              ) : (
                <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
                  {activeErrorCategories.map(([cat, count]) => {
                    const maxCount = Math.max(...activeErrorCategories.map(([, c]) => c), 1);
                    const pct = (count / maxCount) * 100;
                    return (
                      <div key={cat} style={{ display: 'flex', alignItems: 'center', gap: '12px' }}>
                        <span style={{ width: '160px', fontSize: '12px', fontWeight: 600, color: 'var(--text-muted)' }}>
                          {cat}
                        </span>
                        <div style={{ flex: 1, height: '8px', backgroundColor: 'rgba(100,116,139,0.2)', borderRadius: '999px', overflow: 'hidden' }}>
                          <div style={{ width: `${pct}%`, height: '100%', backgroundColor: 'var(--danger)' }} />
                        </div>
                        <span style={{ width: '36px', textAlign: 'right', fontSize: '13px', fontWeight: 600 }}>{count}</span>
                      </div>
                    );
                  })}
                </div>
              )}
            </div>
          </div>

          {/* Failed Test Cases List for selected Run */}
          {runReport && (
            <div
              style={{
                backgroundColor: 'var(--bg-card)',
                border: '1px solid var(--border-color)',
                borderRadius: 'var(--radius-lg)',
                overflow: 'hidden',
              }}
            >
              <div style={{ padding: '16px 20px', borderBottom: '1px solid var(--border-color)', display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <h3 style={{ fontSize: '16px', fontWeight: 600 }}>
                  Failed Test Cases ({runReport.failedTestCases.length})
                </h3>
                {renderStatusBadge(runReport.status)}
              </div>

              {runReport.failedTestCases.length === 0 ? (
                <div style={{ padding: '24px', color: '#34d399', fontSize: '14px', textAlign: 'center' }}>
                  All test cases in this run passed!
                </div>
              ) : (
                <div className="table-scroll">
                  <table>
                  <thead>
                    <tr>
                      <th>Test Case</th>
                      <th>Type</th>
                      <th>Expected / Actual HTTP</th>
                      <th>Latency</th>
                      <th>Failure Reason</th>
                    </tr>
                  </thead>
                  <tbody>
                    {runReport.failedTestCases.map((fc, idx) => (
                      <tr key={idx}>
                        <td style={{ fontWeight: 500 }}>{fc.name}</td>
                        <td>{renderTestTypeBadge(fc.testType)}</td>
                        <td>
                          <span style={{ color: 'var(--text-muted)' }}>Exp: {fc.expectedStatus ?? '—'}</span>
                          {' / '}
                          <span style={{ color: '#f87171', fontWeight: 600 }}>Act: {fc.httpStatus ?? 'ERR'}</span>
                        </td>
                        <td>{fc.responseTimeMs ?? 0} ms</td>
                        <td style={{ color: '#fca5a5', fontSize: '13px' }}>
                          {fc.assertionFailure || fc.errorMessage || 'Assertion mismatch'}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                  </table>
                </div>
              )}
            </div>
          )}
        </>
      )}
    </div>
  );
};
