import React, { useEffect, useMemo, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { PlayCircle, RotateCcw, StopCircle, Eye, RefreshCw, Search, Trash2, CheckSquare, Square } from 'lucide-react';
import { testrunApi } from '../api/testrunApi';
import { TestRun } from '../types';
import { useToast } from '../context/ToastContext';
import { LoadingSpinner } from '../components/common/LoadingSpinner';
import { EmptyState } from '../components/common/EmptyState';
import { ProgressBar } from '../components/common/ProgressBar';
import { RunModal } from '../components/common/RunModal';
import { Pagination } from '../components/common/Pagination';
import { Badge } from '../components/common/Badge';
import { formatDateTime, formatDuration, renderStatusBadge } from '../utils/formatters';

export const TestRunsPage: React.FC = () => {
  const { id: projectId } = useParams<{ id: string }>();
  const navigate = useNavigate();
  const { showToast } = useToast();

  const [runs, setRuns] = useState<TestRun[]>([]);
  const [loading, setLoading] = useState(true);
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [search, setSearch] = useState('');
  const [page, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(15);
  const [isRunModalOpen, setIsRunModalOpen] = useState(false);
  const [selectedRunIds, setSelectedRunIds] = useState<string[]>([]);
  const [deleting, setDeleting] = useState(false);

  const loadRuns = async (silent = false) => {
    if (!projectId) return;
    if (!silent) setLoading(true);
    try {
      const data = await testrunApi.getTestRuns(projectId);
      setRuns(data);
    } catch (err: any) {
      if (!silent) {
        showToast(err.response?.data?.message || 'Không tải được lịch sử chạy kiểm thử', 'error');
      }
    } finally {
      if (!silent) setLoading(false);
    }
  };

  useEffect(() => {
    loadRuns();
  }, [projectId]);

  const hasActiveRun = useMemo(
    () => runs.some((r) => r.status === 'QUEUED' || r.status === 'RUNNING'),
    [runs]
  );

  // Auto-refresh every 3 seconds when any run is still executing
  useEffect(() => {
    if (!hasActiveRun) return;
    const timer = setInterval(() => {
      loadRuns(true);
    }, 3000);
    return () => clearInterval(timer);
  }, [hasActiveRun, projectId]);

  useEffect(() => {
    setPage(1);
  }, [statusFilter, search]);

  const handleRerun = async (runId: string) => {
    try {
      const newRun = await testrunApi.rerunTestRun(runId);
      showToast('Đã kích hoạt chạy lại kiểm thử!', 'success');
      navigate(`/projects/${projectId}/runs/${newRun.id}`);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Không thể chạy lại kiểm thử', 'error');
    }
  };

  const handleCancel = async (runId: string) => {
    try {
      await testrunApi.cancelTestRun(runId);
      showToast('Đã hủy lần chạy kiểm thử', 'info');
      await loadRuns(true);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Không thể hủy lần chạy', 'error');
    }
  };

  const handleDeleteRun = async (run: TestRun) => {
    if (!window.confirm(`Xóa lịch sử lần chạy "${run.suiteName}" (${run.status})?`)) return;
    try {
      await testrunApi.deleteTestRun(run.id);
      showToast('Đã xóa kết quả chạy test', 'success');
      setRuns((prev) => prev.filter((r) => r.id !== run.id));
      setSelectedRunIds((prev) => prev.filter((id) => id !== run.id));
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Không thể xóa lần chạy', 'error');
    }
  };

  const handleBulkDeleteRuns = async () => {
    if (selectedRunIds.length === 0) return;
    if (!window.confirm(`Xóa vĩnh viễn ${selectedRunIds.length} lần chạy đã chọn?`)) return;
    setDeleting(true);
    try {
      for (const id of selectedRunIds) {
        await testrunApi.deleteTestRun(id);
      }
      showToast(`Đã xóa ${selectedRunIds.length} lần chạy`, 'success');
      setSelectedRunIds([]);
      await loadRuns(true);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Xóa hàng loạt thất bại', 'error');
    } finally {
      setDeleting(false);
    }
  };

  const filteredRuns = useMemo(() => {
    const q = search.trim().toLowerCase();
    return runs.filter((r) => {
      if (statusFilter !== 'ALL' && r.status.toUpperCase() !== statusFilter) return false;
      if (!q) return true;
      return (
        (r.suiteName || '').toLowerCase().includes(q) ||
        (r.environmentName || '').toLowerCase().includes(q)
      );
    });
  }, [runs, statusFilter, search]);

  const paginatedRuns = useMemo(() => {
    const start = (page - 1) * pageSize;
    return filteredRuns.slice(start, start + pageSize);
  }, [filteredRuns, page, pageSize]);

  if (loading) return <LoadingSpinner message="Đang tải lịch sử chạy kiểm thử..." />;

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '12px' }}>
        <div>
          <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
            <h1 style={{ fontSize: '24px', fontWeight: 700 }}>Lịch sử chạy kiểm thử (Test Runs)</h1>
            {hasActiveRun && <Badge variant="info">Đang tự cập nhật</Badge>}
          </div>
          <p style={{ color: 'var(--text-muted)', fontSize: '14px', marginTop: '4px' }}>
            Theo dõi lịch sử chạy kiểm thử, tự động cập nhật tiến độ khi đang chạy, tìm kiếm và phân trang.
          </p>
        </div>

        <div style={{ display: 'flex', gap: '10px' }}>
          <button
            onClick={() => loadRuns()}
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
            <RefreshCw size={15} /> Làm mới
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
            <PlayCircle size={16} /> Chạy kiểm thử mới
          </button>
        </div>
      </div>

      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '12px' }}>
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

        <div style={{ position: 'relative', width: '260px' }}>
          <Search size={14} color="var(--text-dim)" style={{ position: 'absolute', left: '11px', top: '10px' }} />
          <input
            type="text"
            placeholder="Tìm theo Suite hoặc Environment..."
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            style={{ paddingLeft: '32px', fontSize: '13px', paddingTop: '6px', paddingBottom: '6px' }}
          />
        </div>
      </div>

      {selectedRunIds.length > 0 && (
        <div
          style={{
            padding: '10px 16px',
            borderRadius: 'var(--radius)',
            backgroundColor: 'rgba(239, 68, 68, 0.1)',
            border: '1px solid rgba(239, 68, 68, 0.35)',
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'center',
            flexWrap: 'wrap',
            gap: '10px',
          }}
        >
          <div style={{ display: 'flex', alignItems: 'center', gap: '10px', fontSize: '13px' }}>
            <strong>Đã chọn {selectedRunIds.length} lần chạy</strong>
            <button
              type="button"
              onClick={() => setSelectedRunIds([])}
              style={{ background: 'transparent', color: 'var(--text-muted)', fontSize: '12px', textDecoration: 'underline' }}
            >
              Bỏ chọn
            </button>
          </div>
          <button
            type="button"
            disabled={deleting}
            onClick={handleBulkDeleteRuns}
            style={{
              padding: '6px 12px',
              borderRadius: '6px',
              backgroundColor: 'rgba(239, 68, 68, 0.2)',
              color: '#fca5a5',
              fontSize: '12px',
              fontWeight: 600,
              display: 'inline-flex',
              alignItems: 'center',
              gap: '5px',
            }}
          >
            <Trash2 size={13} /> {deleting ? 'Đang xóa...' : `Xóa ${selectedRunIds.length} mục đã chọn`}
          </button>
        </div>
      )}

      {filteredRuns.length === 0 ? (
        <EmptyState
          icon={PlayCircle}
          title="Không có lần chạy nào khớp bộ lọc"
          description="Hãy khởi chạy một bộ kiểm thử (Test Suite) trên môi trường đích để xem tiến độ và kết quả."
          actionText="Chạy Test Suite"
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
          <div className="table-scroll">
            <table>
              <thead>
                <tr>
                  <th style={{ width: '36px' }}>
                    <button
                      type="button"
                      onClick={() => {
                        const pageIds = paginatedRuns.map((r) => r.id);
                        const allChecked = pageIds.length > 0 && pageIds.every((id) => selectedRunIds.includes(id));
                        if (allChecked) {
                          setSelectedRunIds((prev) => prev.filter((id) => !pageIds.includes(id)));
                        } else {
                          setSelectedRunIds((prev) => Array.from(new Set([...prev, ...pageIds])));
                        }
                      }}
                      style={{ background: 'transparent', display: 'flex', alignItems: 'center', color: 'var(--text-muted)' }}
                      title="Chọn tất cả trang này"
                    >
                      {paginatedRuns.length > 0 && paginatedRuns.every((r) => selectedRunIds.includes(r.id)) ? (
                        <CheckSquare size={15} color="var(--primary)" />
                      ) : (
                        <Square size={15} />
                      )}
                    </button>
                  </th>
                  <th>Bộ kiểm thử (Suite)</th>
                  <th>Môi trường</th>
                  <th>Trạng thái</th>
                  <th>Tiến độ</th>
                  <th>Tỷ lệ đạt</th>
                  <th>Thời lượng</th>
                  <th>Thời gian chạy</th>
                  <th style={{ textAlign: 'right' }}>Thao tác</th>
                </tr>
              </thead>
              <tbody>
                {paginatedRuns.map((run) => {
                  const isChecked = selectedRunIds.includes(run.id);
                  return (
                  <tr key={run.id} style={{ backgroundColor: isChecked ? 'rgba(239,68,68,0.06)' : undefined }}>
                    <td>
                      <button
                        type="button"
                        onClick={() =>
                          setSelectedRunIds((prev) =>
                            prev.includes(run.id) ? prev.filter((id) => id !== run.id) : [...prev, run.id]
                          )
                        }
                        style={{ background: 'transparent', display: 'flex', alignItems: 'center', color: isChecked ? 'var(--primary)' : 'var(--text-dim)' }}
                      >
                        {isChecked ? <CheckSquare size={15} /> : <Square size={15} />}
                      </button>
                    </td>
                    <td>
                      <Link to={`/projects/${projectId}/runs/${run.id}`} style={{ fontWeight: 600 }}>
                        {run.suiteName}
                      </Link>
                    </td>
                    <td style={{ color: 'var(--text-muted)' }}>{run.environmentName}</td>
                    <td>{renderStatusBadge(run.status)}</td>
                    <td style={{ minWidth: '140px' }}>
                      <div style={{ display: 'flex', flexDirection: 'column', gap: '4px' }}>
                        <ProgressBar passed={run.passedTests} failed={run.failedTests} total={run.totalTests} height={6} />
                        <span style={{ fontSize: '11px', color: 'var(--text-dim)' }}>
                          {run.passedTests} đạt / {run.failedTests} lỗi / {run.totalTests} tổng
                        </span>
                      </div>
                    </td>
                    <td style={{ fontWeight: 600 }}>{run.passRate.toFixed(1)}%</td>
                    <td style={{ color: 'var(--text-muted)', fontSize: '13px' }}>{formatDuration(run.durationMs)}</td>
                    <td style={{ color: 'var(--text-dim)', fontSize: '12px' }}>{formatDateTime(run.createdAt)}</td>
                    <td style={{ textAlign: 'right' }}>
                      <div style={{ display: 'inline-flex', gap: '5px' }}>
                        <button
                          onClick={() => navigate(`/projects/${projectId}/runs/${run.id}`)}
                          title="Xem chi tiết"
                          style={{ padding: '5px 8px', backgroundColor: 'rgba(255,255,255,0.06)', color: 'var(--text-main)', borderRadius: '6px', display: 'inline-flex', alignItems: 'center', gap: '4px', fontSize: '12px' }}
                        >
                          <Eye size={14} /> Chi tiết
                        </button>
                        <button
                          onClick={() => handleRerun(run.id)}
                          title="Chạy lại"
                          style={{ padding: '5px 8px', backgroundColor: 'var(--primary-light)', color: '#60a5fa', borderRadius: '6px', display: 'inline-flex', alignItems: 'center', gap: '4px', fontSize: '12px' }}
                        >
                          <RotateCcw size={13} /> Chạy lại
                        </button>
                        {(run.status === 'QUEUED' || run.status === 'RUNNING') && (
                          <button
                            onClick={() => handleCancel(run.id)}
                            title="Dừng chạy"
                            style={{ padding: '5px 8px', backgroundColor: 'rgba(239,68,68,0.1)', color: '#f87171', borderRadius: '6px', display: 'inline-flex', alignItems: 'center', gap: '4px', fontSize: '12px' }}
                          >
                            <StopCircle size={13} /> Hủy
                          </button>
                        )}
                        <button
                          onClick={() => handleDeleteRun(run)}
                          title="Xóa kết quả chạy test này"
                          style={{ padding: '5px 7px', backgroundColor: 'rgba(239,68,68,0.1)', color: '#f87171', borderRadius: '6px', display: 'inline-flex', alignItems: 'center' }}
                        >
                          <Trash2 size={13} />
                        </button>
                      </div>
                    </td>
                  </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
          <Pagination
            currentPage={page}
            totalItems={filteredRuns.length}
            pageSize={pageSize}
            onPageChange={setPage}
            onPageSizeChange={setPageSize}
          />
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
