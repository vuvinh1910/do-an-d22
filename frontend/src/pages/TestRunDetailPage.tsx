import React, { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import {
  ArrowLeft,
  RotateCcw,
  StopCircle,
  CheckCircle2,
  XCircle,
  Clock,
  FileBarChart2,
  Eye,
} from 'lucide-react';
import { testrunApi } from '../api/testrunApi';
import { TestResult, TestRun, TestRunResultsResponse } from '../types';
import { useToast } from '../context/ToastContext';
import { LoadingSpinner } from '../components/common/LoadingSpinner';
import { ProgressBar } from '../components/common/ProgressBar';
import { Modal } from '../components/common/Modal';
import { Badge } from '../components/common/Badge';
import { formatDateTime, formatDuration, renderStatusBadge, renderTestTypeBadge } from '../utils/formatters';

export const TestRunDetailPage: React.FC = () => {
  const { id: projectId, runId } = useParams<{ id: string; runId: string }>();
  const navigate = useNavigate();
  const { showToast } = useToast();

  const [run, setRun] = useState<TestRun | null>(null);
  const [resultsData, setResultsData] = useState<TestRunResultsResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [selectedResult, setSelectedResult] = useState<TestResult | null>(null);

  const fetchDetails = async (silent = false) => {
    if (!runId) return;
    if (!silent) setLoading(true);
    try {
      const [runRes, resultsRes] = await Promise.all([
        testrunApi.getTestRunById(runId),
        testrunApi.getTestRunResults(runId),
      ]);
      setRun(runRes);
      setResultsData(resultsRes);
    } catch (err: any) {
      if (!silent) {
        showToast(err.response?.data?.message || 'Failed to load test run details', 'error');
      }
    } finally {
      if (!silent) setLoading(false);
    }
  };

  useEffect(() => {
    fetchDetails();
  }, [runId]);

  // Poll every 2 seconds while run is QUEUED or RUNNING
  useEffect(() => {
    if (!run || (run.status !== 'QUEUED' && run.status !== 'RUNNING')) {
      return;
    }
    const timer = setInterval(() => {
      fetchDetails(true);
    }, 2000);
    return () => clearInterval(timer);
  }, [run?.status, runId]);

  const handleRerun = async () => {
    if (!runId) return;
    try {
      const newRun = await testrunApi.rerunTestRun(runId);
      showToast('Re-triggered test run!', 'success');
      navigate(`/projects/${projectId}/runs/${newRun.id}`);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to rerun', 'error');
    }
  };

  const handleCancel = async () => {
    if (!runId) return;
    try {
      await testrunApi.cancelTestRun(runId);
      showToast('Test run cancelled', 'info');
      await fetchDetails(true);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to cancel', 'error');
    }
  };

  if (loading) return <LoadingSpinner message="Loading test run results..." />;
  if (!run || !resultsData) return null;

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '24px' }}>
      {/* Header */}
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', flexWrap: 'wrap', gap: '16px' }}>
        <div>
          <Link
            to={`/projects/${projectId}/runs`}
            style={{ display: 'inline-flex', alignItems: 'center', gap: '6px', fontSize: '13px', color: 'var(--text-muted)', marginBottom: '8px' }}
          >
            <ArrowLeft size={14} /> Back to Test Runs
          </Link>
          <div style={{ display: 'flex', alignItems: 'center', gap: '12px' }}>
            <h1 style={{ fontSize: '24px', fontWeight: 700 }}>{run.suiteName}</h1>
            {renderStatusBadge(run.status)}
          </div>
          <p style={{ color: 'var(--text-muted)', fontSize: '13px', marginTop: '6px' }}>
            Environment: <strong>{run.environmentName}</strong> • Started: {formatDateTime(run.startedAt || run.createdAt)} • Duration: <strong>{formatDuration(run.durationMs)}</strong>
          </p>
        </div>

        <div style={{ display: 'flex', gap: '10px' }}>
          <Link
            to={`/projects/${projectId}/reports?runId=${run.id}`}
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: '6px',
              padding: '8px 14px',
              backgroundColor: 'rgba(255,255,255,0.06)',
              color: 'var(--text-main)',
              borderRadius: 'var(--radius)',
              fontSize: '13px',
              fontWeight: 600,
              textDecoration: 'none',
            }}
          >
            <FileBarChart2 size={15} /> Detailed Report
          </Link>

          <button
            onClick={handleRerun}
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: '6px',
              padding: '8px 14px',
              backgroundColor: 'var(--primary)',
              color: '#fff',
              borderRadius: 'var(--radius)',
              fontSize: '13px',
              fontWeight: 600,
            }}
          >
            <RotateCcw size={15} /> Rerun
          </button>

          {(run.status === 'QUEUED' || run.status === 'RUNNING') && (
            <button
              onClick={handleCancel}
              style={{
                display: 'inline-flex',
                alignItems: 'center',
                gap: '6px',
                padding: '8px 14px',
                backgroundColor: 'rgba(239,68,68,0.15)',
                color: '#f87171',
                borderRadius: 'var(--radius)',
                fontSize: '13px',
                fontWeight: 600,
              }}
            >
              <StopCircle size={15} /> Cancel
            </button>
          )}
        </div>
      </div>

      {/* Progress Summary Card */}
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
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(140px, 1fr))', gap: '16px' }}>
          <div>
            <div style={{ fontSize: '12px', color: 'var(--text-dim)' }}>Total Tests</div>
            <div style={{ fontSize: '22px', fontWeight: 700 }}>{resultsData.total}</div>
          </div>
          <div>
            <div style={{ fontSize: '12px', color: 'var(--text-dim)' }}>Passed</div>
            <div style={{ fontSize: '22px', fontWeight: 700, color: '#34d399' }}>{resultsData.passed}</div>
          </div>
          <div>
            <div style={{ fontSize: '12px', color: 'var(--text-dim)' }}>Failed / Error</div>
            <div style={{ fontSize: '22px', fontWeight: 700, color: '#f87171' }}>{resultsData.failed}</div>
          </div>
          <div>
            <div style={{ fontSize: '12px', color: 'var(--text-dim)' }}>Skipped</div>
            <div style={{ fontSize: '22px', fontWeight: 700, color: 'var(--text-muted)' }}>{resultsData.skipped}</div>
          </div>
          <div>
            <div style={{ fontSize: '12px', color: 'var(--text-dim)' }}>Pass Rate</div>
            <div style={{ fontSize: '22px', fontWeight: 700 }}>{resultsData.passRate.toFixed(1)}%</div>
          </div>
        </div>

        <ProgressBar passed={resultsData.passed} failed={resultsData.failed} total={resultsData.total} height={12} />
      </div>

      {/* Results Table */}
      <div
        style={{
          backgroundColor: 'var(--bg-card)',
          border: '1px solid var(--border-color)',
          borderRadius: 'var(--radius-lg)',
          overflow: 'hidden',
        }}
      >
        <div style={{ padding: '16px 20px', borderBottom: '1px solid var(--border-color)' }}>
          <h3 style={{ fontSize: '16px', fontWeight: 600 }}>Test Case Execution Results (Click any row for Request/Response Diff)</h3>
        </div>

        {resultsData.results.length === 0 ? (
          <div style={{ padding: '32px', textAlign: 'center', color: 'var(--text-muted)' }}>
            {run.status === 'QUEUED' || run.status === 'RUNNING'
              ? 'Waiting for worker to execute and report test results...'
              : 'No test results recorded for this run.'}
          </div>
        ) : (
          <div className="table-scroll">
            <table>
            <thead>
              <tr>
                <th>Test Case</th>
                <th>Type</th>
                <th>Status</th>
                <th>HTTP Status</th>
                <th>Latency</th>
                <th>Error Summary</th>
                <th style={{ textAlign: 'right' }}>Inspect</th>
              </tr>
            </thead>
            <tbody>
              {resultsData.results.map((r) => (
                <tr key={r.id} onClick={() => setSelectedResult(r)} style={{ cursor: 'pointer' }}>
                  <td style={{ fontWeight: 500 }}>{r.testCaseName}</td>
                  <td>{renderTestTypeBadge(r.testType || 'UNKNOWN')}</td>
                  <td>{renderStatusBadge(r.status)}</td>
                  <td>
                    {r.httpStatus ? (
                      <Badge variant={r.httpStatus >= 500 ? 'danger' : r.httpStatus >= 400 ? 'warning' : 'success'}>
                        HTTP {r.httpStatus}
                      </Badge>
                    ) : (
                      '—'
                    )}
                  </td>
                  <td style={{ color: 'var(--text-muted)' }}>
                    <span style={{ display: 'inline-flex', alignItems: 'center', gap: '4px' }}>
                      <Clock size={13} /> {r.responseTimeMs ?? 0} ms
                    </span>
                  </td>
                  <td style={{ color: '#f87171', fontSize: '12px', maxWidth: '320px', whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
                    {r.errorMessage || '—'}
                  </td>
                  <td style={{ textAlign: 'right' }}>
                    <button
                      onClick={(e) => {
                        e.stopPropagation();
                        setSelectedResult(r);
                      }}
                      style={{
                        padding: '4px 10px',
                        backgroundColor: 'rgba(255,255,255,0.06)',
                        color: 'var(--text-main)',
                        borderRadius: '6px',
                        fontSize: '12px',
                        display: 'inline-flex',
                        alignItems: 'center',
                        gap: '4px',
                      }}
                    >
                      <Eye size={13} /> Diff
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
            </table>
          </div>
        )}
      </div>

      {/* Request/Response & Assertion Detail Modal */}
      <Modal
        isOpen={!!selectedResult}
        onClose={() => setSelectedResult(null)}
        title={selectedResult ? `${selectedResult.testCaseName} (${selectedResult.status})` : 'Result Details'}
        maxWidth="900px"
      >
        {selectedResult && (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
            <div style={{ display: 'flex', gap: '12px', alignItems: 'center', flexWrap: 'wrap' }}>
              {renderStatusBadge(selectedResult.status)}
              {selectedResult.httpStatus && <Badge variant="neutral">HTTP {selectedResult.httpStatus}</Badge>}
              <span style={{ fontSize: '13px', color: 'var(--text-muted)' }}>
                Latency: <strong>{selectedResult.responseTimeMs ?? 0} ms</strong>
              </span>
            </div>

            {selectedResult.errorMessage && (
              <div
                style={{
                  padding: '12px 16px',
                  backgroundColor: 'var(--danger-bg)',
                  border: '1px solid rgba(239, 68, 68, 0.35)',
                  borderRadius: 'var(--radius)',
                  color: '#fca5a5',
                  fontSize: '13px',
                }}
              >
                <strong>Error:</strong> {selectedResult.errorMessage}
              </div>
            )}

            {/* Assertion Breakdown */}
            <div>
              <h4 style={{ fontSize: '14px', fontWeight: 600, marginBottom: '10px' }}>Assertion Results</h4>
              {!selectedResult.assertionDetails || selectedResult.assertionDetails.length === 0 ? (
                <p style={{ fontSize: '13px', color: 'var(--text-dim)' }}>No assertion details recorded.</p>
              ) : (
                <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
                  {selectedResult.assertionDetails.map((a, idx) => (
                    <div
                      key={idx}
                      style={{
                        padding: '10px 14px',
                        borderRadius: 'var(--radius)',
                        border: `1px solid ${a.passed ? 'rgba(16,185,129,0.3)' : 'rgba(239,68,68,0.35)'}`,
                        backgroundColor: a.passed ? 'rgba(16,185,129,0.06)' : 'rgba(239,68,68,0.08)',
                        display: 'flex',
                        alignItems: 'flex-start',
                        gap: '10px',
                      }}
                    >
                      {a.passed ? (
                        <CheckCircle2 size={16} color="var(--success)" style={{ marginTop: '2px', flexShrink: 0 }} />
                      ) : (
                        <XCircle size={16} color="var(--danger)" style={{ marginTop: '2px', flexShrink: 0 }} />
                      )}
                      <div style={{ flex: 1, fontSize: '13px' }}>
                        <div style={{ fontWeight: 600 }}>
                          {a.type || 'ASSERTION'} — {a.message || (a.passed ? 'Passed' : 'Failed')}
                        </div>
                        <div style={{ fontSize: '12px', color: 'var(--text-muted)', marginTop: '4px' }}>
                          Expected: <code>{JSON.stringify(a.expected)}</code> | Actual:{' '}
                          <code>{JSON.stringify(a.actual)}</code>
                        </div>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>

            {/* Side-by-side Request vs Response */}
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(300px, 1fr))', gap: '16px' }}>
              <div style={{ minWidth: 0 }}>
                <h4 style={{ fontSize: '13px', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '6px' }}>
                  Request Sent
                </h4>
                <pre style={{ maxHeight: '300px' }}>
                  {JSON.stringify(selectedResult.requestSent || {}, null, 2)}
                </pre>
              </div>
              <div style={{ minWidth: 0 }}>
                <h4 style={{ fontSize: '13px', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '6px' }}>
                  Response Received
                </h4>
                <pre style={{ maxHeight: '300px' }}>
                  {JSON.stringify(selectedResult.responseReceived || {}, null, 2)}
                </pre>
              </div>
            </div>
          </div>
        )}
      </Modal>
    </div>
  );
};
