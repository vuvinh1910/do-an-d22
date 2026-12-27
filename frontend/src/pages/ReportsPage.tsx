import React, { useEffect, useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router-dom';
import {
  FileBarChart2,
  Gauge,
  AlertTriangle,
  TrendingUp,
  Bug,
  CheckCircle2,
  Sparkles,
  Download,
  ExternalLink,
} from 'lucide-react';
import { reportApi } from '../api/reportApi';
import { aiApi } from '../api/aiApi';
import { AiRunAnalysis, ProjectReportSummary, TestRunDetailedReport } from '../types';
import { useToast } from '../context/ToastContext';
import { LoadingSpinner } from '../components/common/LoadingSpinner';
import { MetricCard } from '../components/common/MetricCard';
import { Badge } from '../components/common/Badge';
import { EmptyState } from '../components/common/EmptyState';
import { Pagination } from '../components/common/Pagination';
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
  const [failedPage, setFailedPage] = useState(1);
  const [failedPageSize, setFailedPageSize] = useState(10);
  const [epPage, setEpPage] = useState(1);
  const epPageSize = 8;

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
      .catch((err) => showToast(err.response?.data?.message || 'Không tải được báo cáo dự án', 'error'))
      .finally(() => setLoading(false));
  }, [projectId]);

  useEffect(() => {
    setAiAnalysis(null);
    setFailedPage(1);
    setEpPage(1);
    if (!selectedRunId) {
      setRunReport(null);
      return;
    }
    reportApi
      .getTestRunReport(selectedRunId)
      .then(setRunReport)
      .catch((err) => showToast(err.response?.data?.message || 'Không tải được báo cáo lần chạy', 'error'));
  }, [selectedRunId]);

  const handleRunAiAnalysis = async () => {
    if (!selectedRunId) return;
    setAnalyzingAi(true);
    try {
      const result = await aiApi.analyzeTestRun(selectedRunId);
      setAiAnalysis(result);
      showToast('AI đã phân tích xong nguyên nhân lỗi', 'success');
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Không chạy được AI phân tích', 'error');
    } finally {
      setAnalyzingAi(false);
    }
  };

  const triggerDownload = (filename: string, content: string, mime: string) => {
    const blob = new Blob([content], { type: mime });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    URL.revokeObjectURL(url);
  };

  const handleExportJson = () => {
    if (!runReport) return;
    const payload = { report: runReport, aiAnalysis: aiAnalysis || undefined, exportedAt: new Date().toISOString() };
    triggerDownload(`test-run-report-${runReport.runId.slice(0, 8)}.json`, JSON.stringify(payload, null, 2), 'application/json');
    showToast('Đã xuất báo cáo JSON', 'success');
  };

  const handleExportHtml = () => {
    if (!runReport) return;
    const esc = (v: any) =>
      String(v ?? '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
    const failedRows = runReport.failedTestCases
      .map(
        (fc) => `<tr>
          <td>${esc(fc.name)}</td>
          <td>${esc(fc.testType)}</td>
          <td>${esc(fc.httpStatus ?? 'N/A')}</td>
          <td>${esc(fc.expectedStatus ?? 'N/A')}</td>
          <td>${esc(fc.responseTimeMs ?? 0)} ms</td>
          <td>${esc(fc.assertionFailure || fc.errorMessage || '—')}</td>
        </tr>`
      )
      .join('');
    const aiSection = aiAnalysis
      ? `<h2>AI Root-Cause Analysis (${esc(aiAnalysis.overallSeverity)} — ${esc(aiAnalysis.modelUsed)})</h2>
         <p>${esc(aiAnalysis.summary)}</p>
         <ul>${aiAnalysis.findings
           .map(
             (f) =>
               `<li><strong>[${esc(f.severity)}] ${esc(f.issueType)}</strong> (<code>${esc(f.endpoint)}</code>): ${esc(f.rootCause)} — <em>Recommendation:</em> ${esc(f.recommendation)}</li>`
           )
           .join('')}</ul>`
      : '';
    const html = `<!doctype html>
<html lang="en"><head><meta charset="utf-8"><title>Test Run Report — ${esc(runReport.suiteName)}</title>
<style>body{font-family:system-ui,sans-serif;max-width:1000px;margin:24px auto;padding:0 16px;color:#0f172a}
h1,h2{color:#1e293b}.grid{display:grid;grid-template-columns:repeat(4,1fr);gap:12px;margin:16px 0}
.card{border:1px solid #cbd5e1;border-radius:8px;padding:12px}.val{font-size:22px;font-weight:700}
table{width:100%;border-collapse:collapse;margin-top:12px}th,td{border:1px solid #cbd5e1;padding:8px;text-align:left;font-size:13px}th{background:#f1f5f9}</style></head>
<body>
<h1>OpenAPI Automated Test Report</h1>
<p><strong>Project:</strong> ${esc(runReport.projectName)} | <strong>Suite:</strong> ${esc(runReport.suiteName)} | <strong>Environment:</strong> ${esc(runReport.environmentName)} | <strong>Status:</strong> ${esc(runReport.status)}</p>
<div class="grid">
  <div class="card"><div>Pass Rate</div><div class="val">${runReport.passRate.toFixed(1)}%</div><div>${runReport.passed}/${runReport.total} passed</div></div>
  <div class="card"><div>Failed / Skipped</div><div class="val">${runReport.failed} / ${runReport.skipped}</div></div>
  <div class="card"><div>P95 / P99 Latency</div><div class="val">${runReport.p95ResponseTimeMs} / ${runReport.p99ResponseTimeMs} ms</div></div>
  <div class="card"><div>Duration</div><div class="val">${runReport.durationMs} ms</div></div>
</div>
${aiSection}
<h2>Failed Test Cases (${runReport.failedTestCases.length})</h2>
<table><thead><tr><th>Test Case</th><th>Type</th><th>HTTP</th><th>Expected</th><th>Latency</th><th>Failure Detail</th></tr></thead>
<tbody>${failedRows || '<tr><td colspan="6">Zero failures — all test cases passed!</td></tr>'}</tbody></table>
</body></html>`;
    triggerDownload(`test-run-report-${runReport.runId.slice(0, 8)}.html`, html, 'text/html');
    showToast('Đã xuất báo cáo HTML', 'success');
  };

  if (loading) return <LoadingSpinner message="Đang tổng hợp báo cáo thống kê..." />;
  if (!projectReport) return null;

  const activeErrorCategories = Object.entries(
    runReport?.errorCategoryDistribution || projectReport.errorCategoryDistribution || {}
  );
  const activeEndpoints = runReport?.endpointFailureStats || projectReport.endpointFailureStats || [];
  const paginatedEndpoints = activeEndpoints.slice((epPage - 1) * epPageSize, epPage * epPageSize);
  const failedList = runReport?.failedTestCases || [];
  const paginatedFailed = failedList.slice((failedPage - 1) * failedPageSize, failedPage * failedPageSize);
  const p95 = runReport ? runReport.p95ResponseTimeMs : projectReport.p95ResponseTimeMs;
  const p99 = runReport ? runReport.p99ResponseTimeMs : projectReport.p99ResponseTimeMs;

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '24px' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '16px' }}>
        <div>
          <h1 style={{ fontSize: '24px', fontWeight: 700 }}>Báo cáo & Thống kê lỗi</h1>
          <p style={{ color: 'var(--text-muted)', fontSize: '14px', marginTop: '4px' }}>
            Tỷ lệ Đạt/Lỗi, độ trễ P95/P99, phân loại nguyên nhân lỗi và bảng xếp hạng endpoint lỗi nhiều nhất.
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
              <>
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
                  <span>{analyzingAi ? 'Đang phân tích...' : 'AI Phân tích nguyên nhân lỗi'}</span>
                </button>
                {runReport && (
                  <>
                    <button
                      onClick={handleExportHtml}
                      style={{
                        display: 'inline-flex',
                        alignItems: 'center',
                        gap: '6px',
                        padding: '9px 12px',
                        backgroundColor: 'rgba(255,255,255,0.06)',
                        color: 'var(--text-main)',
                        borderRadius: 'var(--radius)',
                        fontSize: '13px',
                        fontWeight: 600,
                      }}
                    >
                      <Download size={14} /> HTML
                    </button>
                    <button
                      onClick={handleExportJson}
                      style={{
                        display: 'inline-flex',
                        alignItems: 'center',
                        gap: '6px',
                        padding: '9px 12px',
                        backgroundColor: 'rgba(255,255,255,0.06)',
                        color: 'var(--text-main)',
                        borderRadius: 'var(--radius)',
                        fontSize: '13px',
                        fontWeight: 600,
                      }}
                    >
                      <Download size={14} /> JSON
                    </button>
                  </>
                )}
              </>
            )}
          </div>
        )}
      </div>

      {/* KPI Metrics */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))', gap: '16px' }}>
        <MetricCard
          title={runReport ? 'Tỷ lệ Đạt lần chạy' : 'Tỷ lệ Đạt chung'}
          value={`${(runReport ? runReport.passRate : projectReport.overallPassRate).toFixed(1)}%`}
          icon={TrendingUp}
          iconColor="var(--success)"
          subtitle={runReport ? `${runReport.passed}/${runReport.total} đạt` : `${projectReport.totalPassed} ca đạt`}
        />
        <MetricCard
          title="Độ trễ P95"
          value={`${p95} ms`}
          icon={Gauge}
          iconColor="var(--info)"
          subtitle="95% request nhanh hơn mức này"
        />
        <MetricCard
          title="Độ trễ P99"
          value={`${p99} ms`}
          icon={Gauge}
          iconColor="var(--warning)"
          subtitle="99% request nhanh hơn mức này"
        />
        <MetricCard
          title="Tổng thời lượng"
          value={formatDuration(runReport ? runReport.durationMs : projectReport.averageDurationMs)}
          icon={FileBarChart2}
          iconColor="var(--primary)"
          subtitle={runReport ? runReport.environmentName : `${projectReport.totalRuns} lần chạy`}
        />
      </div>

      {projectReport.recentRuns.length === 0 ? (
        <EmptyState
          icon={FileBarChart2}
          title="Chưa có dữ liệu chạy để lập báo cáo"
          description="Hãy chạy ít nhất một Test Suite để hệ thống thống kê độ trễ P95/P99 và phân tích lỗi."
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
                  <h3 style={{ fontSize: '16px', fontWeight: 600 }}>AI Phân tích nguyên nhân gốc (Root-Cause)</h3>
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
                        <strong>Nguyên nhân:</strong> {f.rootCause}
                      </div>
                      <div style={{ fontSize: '13px', color: '#34d399' }}>
                        <strong>Đề xuất sửa:</strong> {f.recommendation}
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
                <h3 style={{ fontSize: '16px', fontWeight: 600 }}>Xếp hạng Endpoint hay lỗi</h3>
              </div>
              {activeEndpoints.length === 0 ? (
                <div style={{ padding: '20px', color: 'var(--text-dim)', fontSize: '13px' }}>Chưa có số liệu thực thi endpoint.</div>
              ) : (
                <>
                  <div className="table-scroll">
                    <table>
                    <thead>
                      <tr>
                        <th>Endpoint</th>
                        <th>Lỗi / Tổng</th>
                        <th>Tỷ lệ lỗi</th>
                      </tr>
                    </thead>
                    <tbody>
                      {paginatedEndpoints.map((ep) => (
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
                  <Pagination
                    currentPage={epPage}
                    totalItems={activeEndpoints.length}
                    pageSize={epPageSize}
                    onPageChange={setEpPage}
                    compact
                  />
                </>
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
                <h3 style={{ fontSize: '16px', fontWeight: 600 }}>Phân loại nhóm lỗi</h3>
              </div>

              {activeErrorCategories.length === 0 ? (
                <div style={{ display: 'flex', alignItems: 'center', gap: '8px', color: '#34d399', fontSize: '14px' }}>
                  <CheckCircle2 size={18} />
                  <span>Không phát hiện lỗi nào!</span>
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
              <div style={{ padding: '16px 20px', borderBottom: '1px solid var(--border-color)', display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '10px' }}>
                <h3 style={{ fontSize: '16px', fontWeight: 600 }}>
                  Danh sách Test Case bị lỗi ({runReport.failedTestCases.length})
                </h3>
                <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                  <Link
                    to={`/projects/${projectId}/runs/${runReport.runId}`}
                    style={{ display: 'inline-flex', alignItems: 'center', gap: '5px', fontSize: '12px', fontWeight: 600 }}
                  >
                    Mở chi tiết lần chạy &amp; AI Giải thích từng ca <ExternalLink size={13} />
                  </Link>
                  {renderStatusBadge(runReport.status)}
                </div>
              </div>

              {runReport.failedTestCases.length === 0 ? (
                <div style={{ padding: '24px', color: '#34d399', fontSize: '14px', textAlign: 'center' }}>
                  Tuyệt vời! Toàn bộ Test Case trong lần chạy này đều đạt.
                </div>
              ) : (
                <>
                  <div className="table-scroll">
                    <table>
                    <thead>
                      <tr>
                        <th>Test Case</th>
                        <th>Loại</th>
                        <th>HTTP Kỳ vọng / Thực tế</th>
                        <th>Độ trễ</th>
                        <th>Chi tiết lỗi</th>
                      </tr>
                    </thead>
                    <tbody>
                      {paginatedFailed.map((fc, idx) => (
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
                  <Pagination
                    currentPage={failedPage}
                    totalItems={failedList.length}
                    pageSize={failedPageSize}
                    onPageChange={setFailedPage}
                    onPageSizeChange={setFailedPageSize}
                  />
                </>
              )}
            </div>
          )}
        </>
      )}
    </div>
  );
};
