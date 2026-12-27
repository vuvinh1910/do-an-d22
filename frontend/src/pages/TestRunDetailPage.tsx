import React, { useEffect, useMemo, useState } from 'react';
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
  Sparkles,
  Search,
  Copy,
  Check,
  Terminal,
  Bot,
  Trash2,
} from 'lucide-react';
import { testrunApi } from '../api/testrunApi';
import { aiApi } from '../api/aiApi';
import {
  AiResultExplanation,
  AiRunAnalysis,
  TestResult,
  TestRun,
  TestRunResultsResponse,
} from '../types';
import { useToast } from '../context/ToastContext';
import { LoadingSpinner } from '../components/common/LoadingSpinner';
import { ProgressBar } from '../components/common/ProgressBar';
import { Modal } from '../components/common/Modal';
import { Badge } from '../components/common/Badge';
import { Pagination } from '../components/common/Pagination';
import { formatDateTime, formatDuration, renderStatusBadge, renderTestTypeBadge } from '../utils/formatters';
import { buildCurlCommand } from '../utils/chainUtils';

export const TestRunDetailPage: React.FC = () => {
  const { id: projectId, runId } = useParams<{ id: string; runId: string }>();
  const navigate = useNavigate();
  const { showToast } = useToast();

  const [run, setRun] = useState<TestRun | null>(null);
  const [resultsData, setResultsData] = useState<TestRunResultsResponse | null>(null);
  const [loading, setLoading] = useState(true);

  // Filter + search + pagination
  const [statusFilter, setStatusFilter] = useState<'ALL' | 'PASSED' | 'FAILED' | 'ERROR' | 'SKIPPED'>('ALL');
  const [search, setSearch] = useState('');
  const [page, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(15);

  // Whole-run AI analysis right on this page
  const [runAiAnalysis, setRunAiAnalysis] = useState<AiRunAnalysis | null>(null);
  const [analyzingRun, setAnalyzingRun] = useState(false);

  // Selected test result modal + per-case AI explanation
  const [selectedResult, setSelectedResult] = useState<TestResult | null>(null);
  const [aiExplanationsCache, setAiExplanationsCache] = useState<Record<string, AiResultExplanation>>({});
  const [explainingResultId, setExplainingResultId] = useState<string | null>(null);
  const [copiedKey, setCopiedKey] = useState<string | null>(null);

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
        showToast(err.response?.data?.message || 'Không tải được chi tiết lần chạy', 'error');
      }
    } finally {
      if (!silent) setLoading(false);
    }
  };

  useEffect(() => {
    setRunAiAnalysis(null);
    setAiExplanationsCache({});
    setPage(1);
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

  useEffect(() => {
    setPage(1);
  }, [statusFilter, search]);

  const handleRerun = async () => {
    if (!runId) return;
    try {
      const newRun = await testrunApi.rerunTestRun(runId);
      showToast('Đã kích hoạt chạy lại kiểm thử!', 'success');
      navigate(`/projects/${projectId}/runs/${newRun.id}`);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Không thể chạy lại', 'error');
    }
  };

  const handleCancel = async () => {
    if (!runId) return;
    try {
      await testrunApi.cancelTestRun(runId);
      showToast('Đã hủy lần chạy', 'info');
      await fetchDetails(true);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Không thể hủy lần chạy', 'error');
    }
  };

  const handleDeleteRun = async () => {
    if (!runId || !run) return;
    if (!window.confirm(`Xóa vĩnh viễn lần chạy "${run.suiteName}" và toàn bộ kết quả bên trong?`)) return;
    try {
      await testrunApi.deleteTestRun(runId);
      showToast('Đã xóa lần chạy test', 'success');
      navigate(`/projects/${projectId}/runs`);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Không thể xóa lần chạy', 'error');
    }
  };

  const handleAnalyzeRun = async () => {
    if (!runId) return;
    setAnalyzingRun(true);
    try {
      const analysis = await aiApi.analyzeTestRun(runId);
      setRunAiAnalysis(analysis);
      showToast('AI đã phân tích xong toàn bộ lần chạy!', 'success');
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Không chạy được AI phân tích', 'error');
    } finally {
      setAnalyzingRun(false);
    }
  };

  const handleExplainResult = async (result: TestResult, silent = false) => {
    if (aiExplanationsCache[result.id]) return;
    setExplainingResultId(result.id);
    try {
      const exp = await aiApi.explainTestResult(result.id);
      setAiExplanationsCache((prev) => ({ ...prev, [result.id]: exp }));
    } catch (err: any) {
      if (!silent) {
        showToast(err.response?.data?.message || 'Không thể chạy AI giải thích test case này', 'error');
      }
    } finally {
      setExplainingResultId(null);
    }
  };

  const openResultModal = (r: TestResult) => {
    setSelectedResult(r);
    // Automatically explain on open so users immediately understand the result!
    if (!aiExplanationsCache[r.id]) {
      handleExplainResult(r, true);
    }
  };

  const handleCopy = async (key: string, text: string, label: string) => {
    try {
      await navigator.clipboard.writeText(text);
      setCopiedKey(key);
      showToast(`Đã copy ${label}`, 'success');
      setTimeout(() => setCopiedKey(null), 1800);
    } catch {
      showToast('Trình duyệt chặn copy tự động', 'error');
    }
  };

  const allResults = resultsData?.results || [];

  const statusCounts = useMemo(() => {
    const c = { ALL: allResults.length, PASSED: 0, FAILED: 0, ERROR: 0, SKIPPED: 0 };
    allResults.forEach((r) => {
      const st = (r.status || '').toUpperCase();
      if (st === 'PASSED') c.PASSED++;
      else if (st === 'FAILED') c.FAILED++;
      else if (st === 'ERROR') c.ERROR++;
      else if (st === 'SKIPPED') c.SKIPPED++;
    });
    return c;
  }, [allResults]);

  const filteredResults = useMemo(() => {
    const q = search.trim().toLowerCase();
    return allResults.filter((r) => {
      if (statusFilter !== 'ALL' && (r.status || '').toUpperCase() !== statusFilter) return false;
      if (!q) return true;
      return (
        (r.testCaseName || '').toLowerCase().includes(q) ||
        (r.testType || '').toLowerCase().includes(q) ||
        (r.errorMessage || '').toLowerCase().includes(q) ||
        String(r.httpStatus || '').includes(q)
      );
    });
  }, [allResults, statusFilter, search]);

  const paginatedResults = useMemo(() => {
    const start = (page - 1) * pageSize;
    return filteredResults.slice(start, start + pageSize);
  }, [filteredResults, page, pageSize]);

  if (loading) return <LoadingSpinner message="Đang tải kết quả lần chạy..." />;
  if (!run || !resultsData) return null;

  const activeExplanation = selectedResult ? aiExplanationsCache[selectedResult.id] : null;

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
      {/* Header */}
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', flexWrap: 'wrap', gap: '16px' }}>
        <div>
          <Link
            to={`/projects/${projectId}/runs`}
            style={{ display: 'inline-flex', alignItems: 'center', gap: '6px', fontSize: '13px', color: 'var(--text-muted)', marginBottom: '8px' }}
          >
            <ArrowLeft size={14} /> Quay lại Lịch sử chạy
          </Link>
          <div style={{ display: 'flex', alignItems: 'center', gap: '12px', flexWrap: 'wrap' }}>
            <h1 style={{ fontSize: '24px', fontWeight: 700 }}>{run.suiteName}</h1>
            {renderStatusBadge(run.status)}
          </div>
          <p style={{ color: 'var(--text-muted)', fontSize: '13px', marginTop: '6px' }}>
            Môi trường: <strong>{run.environmentName}</strong> • Bắt đầu: {formatDateTime(run.startedAt || run.createdAt)} • Thời lượng: <strong>{formatDuration(run.durationMs)}</strong>
          </p>
        </div>

        <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
          <button
            onClick={handleAnalyzeRun}
            disabled={analyzingRun || run.status === 'QUEUED' || run.status === 'RUNNING'}
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: '6px',
              padding: '8px 14px',
              backgroundColor: 'rgba(99, 102, 241, 0.22)',
              color: '#c7d2fe',
              border: '1px solid rgba(99, 102, 241, 0.45)',
              borderRadius: 'var(--radius)',
              fontSize: '13px',
              fontWeight: 600,
              opacity: analyzingRun || run.status === 'QUEUED' || run.status === 'RUNNING' ? 0.55 : 1,
            }}
          >
            <Sparkles size={15} />
            {analyzingRun ? 'Đang phân tích...' : 'AI Phân tích lần chạy'}
          </button>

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
            <FileBarChart2 size={15} /> Báo cáo chi tiết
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
            <RotateCcw size={15} /> Chạy lại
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
              <StopCircle size={15} /> Hủy
            </button>
          )}

          <button
            onClick={handleDeleteRun}
            title="Xóa kết quả lần chạy này"
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: '6px',
              padding: '8px 12px',
              backgroundColor: 'rgba(239,68,68,0.12)',
              color: '#f87171',
              borderRadius: 'var(--radius)',
              fontSize: '13px',
              fontWeight: 600,
            }}
          >
            <Trash2 size={15} /> Xóa
          </button>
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
            <div style={{ fontSize: '12px', color: 'var(--text-dim)' }}>Tổng số Test</div>
            <div style={{ fontSize: '22px', fontWeight: 700 }}>{resultsData.total}</div>
          </div>
          <div>
            <div style={{ fontSize: '12px', color: 'var(--text-dim)' }}>Đạt (Passed)</div>
            <div style={{ fontSize: '22px', fontWeight: 700, color: '#34d399' }}>{resultsData.passed}</div>
          </div>
          <div>
            <div style={{ fontSize: '12px', color: 'var(--text-dim)' }}>Lỗi (Failed / Error)</div>
            <div style={{ fontSize: '22px', fontWeight: 700, color: '#f87171' }}>{resultsData.failed}</div>
          </div>
          <div>
            <div style={{ fontSize: '12px', color: 'var(--text-dim)' }}>Bỏ qua (Skipped)</div>
            <div style={{ fontSize: '22px', fontWeight: 700, color: 'var(--text-muted)' }}>{resultsData.skipped}</div>
          </div>
          <div>
            <div style={{ fontSize: '12px', color: 'var(--text-dim)' }}>Tỷ lệ Đạt</div>
            <div style={{ fontSize: '22px', fontWeight: 700 }}>{resultsData.passRate.toFixed(1)}%</div>
          </div>
        </div>

        <ProgressBar passed={resultsData.passed} failed={resultsData.failed} total={resultsData.total} height={12} />
      </div>

      {/* Inline AI Run Root-Cause Analysis Card */}
      {runAiAnalysis && (
        <div
          className="card"
          style={{
            padding: '18px 20px',
            borderColor: 'rgba(99, 102, 241, 0.5)',
            display: 'flex',
            flexDirection: 'column',
            gap: '12px',
          }}
        >
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '8px' }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
              <Bot size={18} color="#a5b4fc" />
              <h3 style={{ fontSize: '16px', fontWeight: 700 }}>AI Root-Cause Analysis (Tổng hợp toàn lần chạy)</h3>
              <Badge
                variant={
                  runAiAnalysis.overallSeverity === 'HEALTHY'
                    ? 'success'
                    : runAiAnalysis.overallSeverity === 'CRITICAL' || runAiAnalysis.overallSeverity === 'HIGH'
                      ? 'danger'
                      : 'warning'
                }
              >
                {runAiAnalysis.overallSeverity}
              </Badge>
            </div>
            <span style={{ fontSize: '12px', color: 'var(--text-dim)' }}>
              Model: <code>{runAiAnalysis.modelUsed}</code>
            </span>
          </div>

          <p style={{ fontSize: '14px', color: 'var(--text-main)', lineHeight: 1.6 }}>
            {runAiAnalysis.summary}
          </p>

          {runAiAnalysis.findings.length > 0 && (
            <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
              {runAiAnalysis.findings.map((f, idx) => (
                <div
                  key={idx}
                  style={{
                    padding: '10px 14px',
                    borderRadius: 'var(--radius)',
                    backgroundColor: 'rgba(0,0,0,0.22)',
                    border: '1px solid var(--border-subtle)',
                    display: 'flex',
                    flexDirection: 'column',
                    gap: '5px',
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
                    <strong>Nguyên nhân:</strong> {f.rootCause}
                  </div>
                  <div style={{ fontSize: '13px', color: '#34d399' }}>
                    <strong>Cách khắc phục:</strong> {f.recommendation}
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      {/* Results Table with Filter + Search + Pagination */}
      <div
        style={{
          backgroundColor: 'var(--bg-card)',
          border: '1px solid var(--border-color)',
          borderRadius: 'var(--radius-lg)',
          overflow: 'hidden',
        }}
      >
        <div style={{ padding: '16px 20px', borderBottom: '1px solid var(--border-color)', display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '12px' }}>
          <div>
            <h3 style={{ fontSize: '16px', fontWeight: 600 }}>Kết quả từng Ca kiểm thử</h3>
            <span style={{ fontSize: '12px', color: 'var(--text-dim)' }}>
              Bấm vào bất kỳ dòng nào để xem Request/Response Diff &amp; AI giải thích chi tiết dễ hiểu.
            </span>
          </div>

          <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap', alignItems: 'center' }}>
            <div style={{ position: 'relative', width: '240px' }}>
              <Search size={14} color="var(--text-dim)" style={{ position: 'absolute', left: '10px', top: '10px' }} />
              <input
                type="text"
                placeholder="Tìm test case, HTTP, lỗi..."
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                style={{ paddingLeft: '30px', fontSize: '13px', paddingTop: '6px', paddingBottom: '6px' }}
              />
            </div>
          </div>
        </div>

        {/* Status Quick Filter Pills */}
        {allResults.length > 0 && (
          <div style={{ padding: '10px 20px', borderBottom: '1px solid var(--border-subtle)', display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
            {(['ALL', 'PASSED', 'FAILED', 'ERROR', 'SKIPPED'] as const).map((st) => (
              <button
                key={st}
                onClick={() => setStatusFilter(st)}
                style={{
                  padding: '5px 11px',
                  borderRadius: '6px',
                  fontSize: '12px',
                  fontWeight: 600,
                  backgroundColor: statusFilter === st ? 'var(--primary)' : 'rgba(255,255,255,0.04)',
                  color: statusFilter === st ? '#fff' : 'var(--text-muted)',
                  border: `1px solid ${statusFilter === st ? 'var(--primary)' : 'var(--border-color)'}`,
                }}
              >
                {st} ({statusCounts[st]})
              </button>
            ))}
          </div>
        )}

        {allResults.length === 0 ? (
          <div style={{ padding: '32px', textAlign: 'center', color: 'var(--text-muted)' }}>
            {run.status === 'QUEUED' || run.status === 'RUNNING'
              ? 'Đang chờ Worker thực thi và gửi kết quả về...'
              : 'Chưa ghi nhận kết quả nào cho lần chạy này.'}
          </div>
        ) : filteredResults.length === 0 ? (
          <div style={{ padding: '28px', textAlign: 'center', color: 'var(--text-muted)' }}>
            Không có kết quả nào khớp bộ lọc.
          </div>
        ) : (
          <>
            <div className="table-scroll">
              <table>
                <thead>
                  <tr>
                    <th>Ca kiểm thử (Test Case)</th>
                    <th>Loại</th>
                    <th>Trạng thái</th>
                    <th>Mã HTTP</th>
                    <th>Độ trễ</th>
                    <th>Tóm tắt lỗi</th>
                    <th style={{ textAlign: 'right' }}>Chi tiết &amp; AI</th>
                  </tr>
                </thead>
                <tbody>
                  {paginatedResults.map((r) => (
                    <tr key={r.id} onClick={() => openResultModal(r)} style={{ cursor: 'pointer' }}>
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
                      <td style={{ color: '#f87171', fontSize: '12px', maxWidth: '185px', whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
                        {r.errorMessage || '—'}
                      </td>
                      <td style={{ textAlign: 'right' }}>
                        <button
                          onClick={(e) => {
                            e.stopPropagation();
                            openResultModal(r);
                          }}
                          style={{
                            padding: '5px 10px',
                            backgroundColor: 'rgba(99, 102, 241, 0.16)',
                            color: '#c7d2fe',
                            borderRadius: '6px',
                            fontSize: '12px',
                            fontWeight: 600,
                            display: 'inline-flex',
                            alignItems: 'center',
                            gap: '5px',
                          }}
                        >
                          <Sparkles size={12} /> <Eye size={13} /> Xem &amp; AI
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pagination
              currentPage={page}
              totalItems={filteredResults.length}
              pageSize={pageSize}
              onPageChange={setPage}
              onPageSizeChange={setPageSize}
            />
          </>
        )}
      </div>

      {/* Request/Response + Per-Case AI Explanation Modal */}
      <Modal
        isOpen={!!selectedResult}
        onClose={() => setSelectedResult(null)}
        title={selectedResult ? `${selectedResult.testCaseName} (${selectedResult.status})` : 'Result Details'}
        maxWidth="940px"
      >
        {selectedResult && (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '18px' }}>
            {/* Top summary & quick copy actions */}
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '10px' }}>
              <div style={{ display: 'flex', gap: '10px', alignItems: 'center', flexWrap: 'wrap' }}>
                {renderStatusBadge(selectedResult.status)}
                {renderTestTypeBadge(selectedResult.testType || 'UNKNOWN')}
                {selectedResult.httpStatus && <Badge variant="neutral">HTTP {selectedResult.httpStatus}</Badge>}
                <span style={{ fontSize: '13px', color: 'var(--text-muted)' }}>
                  Độ trễ: <strong>{selectedResult.responseTimeMs ?? 0} ms</strong>
                </span>
              </div>

              <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
                <button
                  type="button"
                  onClick={() => handleCopy('curl', buildCurlCommand(selectedResult.requestSent), 'lệnh cURL')}
                  style={{
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: '5px',
                    padding: '5px 10px',
                    borderRadius: '6px',
                    backgroundColor: 'rgba(255,255,255,0.06)',
                    color: 'var(--text-main)',
                    fontSize: '12px',
                    fontWeight: 600,
                  }}
                >
                  {copiedKey === 'curl' ? <Check size={13} color="#34d399" /> : <Terminal size={13} />}
                  Sao chép cURL
                </button>
              </div>
            </div>

            {/* AI Plain-Language Explanation Panel */}
            <div
              style={{
                padding: '14px 16px',
                borderRadius: 'var(--radius-lg)',
                backgroundColor: 'rgba(99, 102, 241, 0.09)',
                border: '1px solid rgba(99, 102, 241, 0.4)',
                display: 'flex',
                flexDirection: 'column',
                gap: '10px',
              }}
            >
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '8px' }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                  <Sparkles size={16} color="#a5b4fc" />
                  <span style={{ fontWeight: 700, fontSize: '14px', color: '#e0e7ff' }}>
                    AI Giải thích kết quả Test Case
                  </span>
                  {activeExplanation && (
                    <Badge
                      variant={
                        activeExplanation.severity === 'HEALTHY'
                          ? 'success'
                          : activeExplanation.severity === 'CRITICAL' || activeExplanation.severity === 'HIGH'
                            ? 'danger'
                            : 'warning'
                      }
                    >
                      {activeExplanation.issueType}
                    </Badge>
                  )}
                </div>
                {activeExplanation ? (
                  <span style={{ fontSize: '11px', color: 'var(--text-dim)' }}>
                    Model: <code>{activeExplanation.modelUsed}</code>
                  </span>
                ) : (
                  <button
                    type="button"
                    onClick={() => handleExplainResult(selectedResult)}
                    disabled={explainingResultId === selectedResult.id}
                    style={{
                      padding: '4px 10px',
                      borderRadius: '6px',
                      backgroundColor: 'var(--primary)',
                      color: '#fff',
                      fontSize: '12px',
                      fontWeight: 600,
                    }}
                  >
                    {explainingResultId === selectedResult.id ? 'Đang phân tích...' : 'Phân tích bằng AI'}
                  </button>
                )}
              </div>

              {explainingResultId === selectedResult.id && !activeExplanation ? (
                <div style={{ fontSize: '13px', color: 'var(--text-muted)' }}>
                  AI đang đọc Request, Response và Assertion để giải thích dễ hiểu...
                </div>
              ) : activeExplanation ? (
                <div style={{ display: 'flex', flexDirection: 'column', gap: '8px', fontSize: '13px', lineHeight: 1.55 }}>
                  <div style={{ color: 'var(--text-main)', fontWeight: 500 }}>
                    {activeExplanation.plainSummary}
                  </div>
                  <div style={{ color: 'var(--text-muted)' }}>
                    <strong style={{ color: '#cbd5e1' }}>Mục tiêu test:</strong> {activeExplanation.whatWasTested}
                  </div>
                  <div style={{ color: 'var(--text-muted)' }}>
                    <strong style={{ color: '#fca5a5' }}>Phân tích nguyên nhân:</strong> {activeExplanation.rootCause}
                  </div>
                  <div style={{ color: '#34d399' }}>
                    <strong>Gợi ý xử lý:</strong> {activeExplanation.recommendation}
                  </div>
                  {activeExplanation.assertionExplanations && activeExplanation.assertionExplanations.length > 0 && (
                    <div style={{ marginTop: '2px', paddingTop: '8px', borderTop: '1px solid rgba(99,102,241,0.22)' }}>
                      <div style={{ fontSize: '12px', fontWeight: 600, color: '#c7d2fe', marginBottom: '4px' }}>
                        Diễn giải từng tiêu chí chấm điểm:
                      </div>
                      <ul style={{ paddingLeft: '18px', margin: 0, display: 'flex', flexDirection: 'column', gap: '3px', color: 'var(--text-muted)', fontSize: '12px' }}>
                        {activeExplanation.assertionExplanations.map((line, i) => (
                          <li key={i}>{line}</li>
                        ))}
                      </ul>
                    </div>
                  )}
                </div>
              ) : null}
            </div>

            {selectedResult.errorMessage && (
              <div
                style={{
                  padding: '10px 14px',
                  backgroundColor: 'var(--danger-bg)',
                  border: '1px solid rgba(239, 68, 68, 0.35)',
                  borderRadius: 'var(--radius)',
                  color: '#fca5a5',
                  fontSize: '13px',
                }}
              >
                <strong>Lỗi gốc:</strong> {selectedResult.errorMessage}
              </div>
            )}

            {/* Assertion Breakdown */}
            <div>
              <h4 style={{ fontSize: '14px', fontWeight: 600, marginBottom: '8px' }}>Chi tiết chấm điểm (Assertion Details)</h4>
              {!selectedResult.assertionDetails || selectedResult.assertionDetails.length === 0 ? (
                <p style={{ fontSize: '13px', color: 'var(--text-dim)' }}>Không có tiêu chí chấm điểm nào được ghi nhận.</p>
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
                          Kỳ vọng: <code>{JSON.stringify(a.expected)}</code> | Thực tế:{' '}
                          <code>{JSON.stringify(a.actual)}</code>
                        </div>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>

            {/* Side-by-side Request vs Response with Copy */}
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(300px, 1fr))', gap: '16px' }}>
              <div style={{ minWidth: 0 }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '6px' }}>
                  <h4 style={{ fontSize: '13px', fontWeight: 600, color: 'var(--text-muted)' }}>Yêu cầu đã gửi (Request Sent)</h4>
                  <button
                    type="button"
                    onClick={() => handleCopy('req', JSON.stringify(selectedResult.requestSent || {}, null, 2), 'Request JSON')}
                    style={{ display: 'inline-flex', alignItems: 'center', gap: '4px', padding: '3px 8px', borderRadius: '5px', backgroundColor: 'rgba(255,255,255,0.06)', color: 'var(--text-muted)', fontSize: '11px' }}
                  >
                    {copiedKey === 'req' ? <Check size={12} color="#34d399" /> : <Copy size={12} />} Sao chép
                  </button>
                </div>
                <pre style={{ maxHeight: '280px' }}>
                  {JSON.stringify(selectedResult.requestSent || {}, null, 2)}
                </pre>
              </div>
              <div style={{ minWidth: 0 }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '6px' }}>
                  <h4 style={{ fontSize: '13px', fontWeight: 600, color: 'var(--text-muted)' }}>Phản hồi nhận về (Response Received)</h4>
                  <button
                    type="button"
                    onClick={() => handleCopy('res', JSON.stringify(selectedResult.responseReceived || {}, null, 2), 'Response JSON')}
                    style={{ display: 'inline-flex', alignItems: 'center', gap: '4px', padding: '3px 8px', borderRadius: '5px', backgroundColor: 'rgba(255,255,255,0.06)', color: 'var(--text-muted)', fontSize: '11px' }}
                  >
                    {copiedKey === 'res' ? <Check size={12} color="#34d399" /> : <Copy size={12} />} Sao chép
                  </button>
                </div>
                <pre style={{ maxHeight: '280px' }}>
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
