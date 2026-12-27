import React, { useEffect, useState } from 'react';
import { Link, useOutletContext, useParams } from 'react-router-dom';
import {
  FileCode2,
  PlayCircle,
  CheckCircle2,
  XCircle,
  TrendingUp,
  Clock,
  ArrowRight,
  FileJson,
  Server,
  FolderKanban,
  Sparkles,
  RefreshCw,
} from 'lucide-react';
import { dashboardApi } from '../api/dashboardApi';
import { DashboardMetrics, Project } from '../types';
import { useToast } from '../context/ToastContext';
import { LoadingSpinner } from '../components/common/LoadingSpinner';
import { MetricCard } from '../components/common/MetricCard';
import { ProgressBar } from '../components/common/ProgressBar';
import { EmptyState } from '../components/common/EmptyState';
import { formatDateTime, formatDuration, renderStatusBadge } from '../utils/formatters';

interface ProjectOutletContext {
  project: Project | null;
  openRunModal: () => void;
}

export const DashboardPage: React.FC = () => {
  const { id: projectId } = useParams<{ id: string }>();
  const outletCtx = useOutletContext<ProjectOutletContext | null>();
  const [metrics, setMetrics] = useState<DashboardMetrics | null>(null);
  const [loading, setLoading] = useState(true);
  const { showToast } = useToast();

  const loadMetrics = () => {
    if (!projectId) return;
    setLoading(true);
    dashboardApi
      .getDashboardMetrics(projectId)
      .then(setMetrics)
      .catch((err) => showToast(err.response?.data?.message || 'Không tải được số liệu tổng quan', 'error'))
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    loadMetrics();
  }, [projectId]);

  if (loading) return <LoadingSpinner message="Đang tải thống kê dự án..." />;
  if (!metrics) return null;

  const totalExecuted = metrics.passedTests + metrics.failedTests;
  const typeEntries = Object.entries(metrics.testTypeDistribution || {});
  const project = outletCtx?.project;

  const workflowSteps = [
    {
      step: 1,
      title: 'Import OpenAPI Spec',
      desc: 'Nạp file YAML/JSON hoặc URL để tự sinh Test Case',
      done: metrics.totalTestCases > 0,
      to: `/projects/${projectId}/specs`,
      icon: FileJson,
    },
    {
      step: 2,
      title: 'Cấu hình Environment',
      desc: 'Thiết lập Base URL & biến bí mật {{auth_token}}',
      done: (project?.totalEnvironments ?? 0) > 0,
      to: `/projects/${projectId}/environments`,
      icon: Server,
    },
    {
      step: 3,
      title: 'Tổ chức Suite & Chain',
      desc: 'Gom nhóm Test Case & nối chuỗi truyền biến API',
      done: (project?.totalSuites ?? 0) > 0,
      to: `/projects/${projectId}/suites`,
      icon: FolderKanban,
    },
    {
      step: 4,
      title: 'Chạy Test & AI Phân tích',
      desc: 'Thực thi qua RabbitMQ Worker & xem AI giải thích lỗi',
      done: metrics.totalRuns > 0,
      to: `/projects/${projectId}/runs`,
      icon: Sparkles,
    },
  ];

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '22px' }}>
      {/* Header + Quick Actions */}
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', flexWrap: 'wrap', gap: '12px' }}>
        <div>
          <h1 style={{ fontSize: '24px', fontWeight: 700, color: 'var(--text-main)' }}>Tổng quan dự án</h1>
          <p style={{ color: 'var(--text-muted)', fontSize: '14px', marginTop: '4px' }}>
            Tổng quan độ phủ kiểm thử, tỷ lệ đạt và truy cập nhanh quy trình kiểm thử API tự động.
          </p>
        </div>

        <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
          <button
            onClick={loadMetrics}
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: '6px',
              padding: '8px 13px',
              backgroundColor: 'rgba(255,255,255,0.06)',
              color: 'var(--text-muted)',
              borderRadius: 'var(--radius)',
              fontSize: '13px',
              fontWeight: 600,
            }}
          >
            <RefreshCw size={14} /> Làm mới
          </button>
          <Link
            to={`/projects/${projectId}/specs`}
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: '6px',
              padding: '8px 13px',
              backgroundColor: 'rgba(59, 130, 246, 0.16)',
              color: '#93c5fd',
              borderRadius: 'var(--radius)',
              fontSize: '13px',
              fontWeight: 600,
              textDecoration: 'none',
            }}
          >
            <FileJson size={14} /> Nạp OpenAPI Spec
          </Link>
          <Link
            to={`/projects/${projectId}/ai-suggestions`}
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: '6px',
              padding: '8px 13px',
              backgroundColor: 'rgba(99, 102, 241, 0.2)',
              color: '#c7d2fe',
              borderRadius: 'var(--radius)',
              fontSize: '13px',
              fontWeight: 600,
              textDecoration: 'none',
            }}
          >
            <Sparkles size={14} /> Trợ lý AI
          </Link>
          {outletCtx?.openRunModal && (
            <button
              onClick={outletCtx.openRunModal}
              style={{
                display: 'inline-flex',
                alignItems: 'center',
                gap: '6px',
                padding: '8px 15px',
                backgroundColor: 'var(--success)',
                color: '#fff',
                borderRadius: 'var(--radius)',
                fontSize: '13px',
                fontWeight: 600,
              }}
            >
              <PlayCircle size={15} /> Chạy Test Suite
            </button>
          )}
        </div>
      </div>

      {/* Interactive 4-Step Quick Workflow Guide */}
      <div
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))',
          gap: '12px',
        }}
      >
        {workflowSteps.map((ws) => {
          const Icon = ws.icon;
          return (
            <Link
              key={ws.step}
              to={ws.to}
              className="hover-card"
              style={{
                backgroundColor: 'var(--bg-card)',
                border: `1px solid ${ws.done ? 'rgba(16, 185, 129, 0.35)' : 'var(--border-color)'}`,
                borderRadius: 'var(--radius-lg)',
                padding: '14px 16px',
                textDecoration: 'none',
                display: 'flex',
                alignItems: 'flex-start',
                gap: '12px',
              }}
            >
              <div
                style={{
                  width: '32px',
                  height: '32px',
                  borderRadius: '8px',
                  backgroundColor: ws.done ? 'rgba(16, 185, 129, 0.16)' : 'rgba(59, 130, 246, 0.14)',
                  color: ws.done ? '#34d399' : '#60a5fa',
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                  flexShrink: 0,
                  marginTop: '2px',
                }}
              >
                {ws.done ? <CheckCircle2 size={17} /> : <Icon size={16} />}
              </div>
              <div style={{ minWidth: 0 }}>
                <div style={{ fontSize: '11px', fontWeight: 700, color: ws.done ? '#34d399' : 'var(--text-dim)', textTransform: 'uppercase' }}>
                  Bước {ws.step} {ws.done ? '• Đã sẵn sàng' : ''}
                </div>
                <div style={{ fontSize: '14px', fontWeight: 600, color: 'var(--text-main)', marginTop: '2px' }}>
                  {ws.title}
                </div>
                <div style={{ fontSize: '12px', color: 'var(--text-muted)', marginTop: '3px', lineHeight: 1.4 }}>
                  {ws.desc}
                </div>
              </div>
            </Link>
          );
        })}
      </div>

      {/* Top KPI cards */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))', gap: '16px' }}>
        <MetricCard
          title="Tổng số Test Case"
          value={metrics.totalTestCases}
          icon={FileCode2}
          iconColor="var(--primary)"
          subtitle="Đã tạo trong dự án"
        />
        <MetricCard
          title="Tổng số lần chạy"
          value={metrics.totalRuns}
          icon={PlayCircle}
          iconColor="var(--info)"
          subtitle="Tất cả Test Run"
        />
        <MetricCard
          title="Ca kiểm thử Đạt"
          value={metrics.passedTests}
          icon={CheckCircle2}
          iconColor="var(--success)"
          subtitle="Khớp hết Assertion"
        />
        <MetricCard
          title="Ca kiểm thử Lỗi"
          value={metrics.failedTests}
          icon={XCircle}
          iconColor="var(--danger)"
          subtitle="Phát hiện lỗi / sai lệch"
        />
        <MetricCard
          title="Tỷ lệ Đạt chung"
          value={`${metrics.passRate.toFixed(1)}%`}
          icon={TrendingUp}
          iconColor={metrics.passRate >= 80 ? 'var(--success)' : 'var(--warning)'}
          subtitle={`${totalExecuted} lượt thực thi`}
        />
        <MetricCard
          title="Thời gian chạy TB"
          value={formatDuration(metrics.averageExecutionTime)}
          icon={Clock}
          iconColor="var(--warning)"
          subtitle="Các lần chạy hoàn tất"
        />
      </div>

      {/* Charts row */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(320px, 1fr))', gap: '20px' }}>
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
          <h3 style={{ fontSize: '16px', fontWeight: 600 }}>Tỷ lệ Đạt / Lỗi</h3>
          <ProgressBar passed={metrics.passedTests} failed={metrics.failedTests} total={totalExecuted} height={14} />
          <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: '13px', color: 'var(--text-muted)' }}>
            <span style={{ color: '#34d399', fontWeight: 600 }}>
              Đạt (Passed): {metrics.passedTests} ({totalExecuted > 0 ? ((metrics.passedTests / totalExecuted) * 100).toFixed(1) : 0}%)
            </span>
            <span style={{ color: '#f87171', fontWeight: 600 }}>
              Lỗi (Failed): {metrics.failedTests} ({totalExecuted > 0 ? ((metrics.failedTests / totalExecuted) * 100).toFixed(1) : 0}%)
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
          <h3 style={{ fontSize: '16px', fontWeight: 600 }}>Phân bố theo nhóm Test Type</h3>
          {typeEntries.length === 0 ? (
            <p style={{ color: 'var(--text-dim)', fontSize: '13px' }}>Chưa có dữ liệu chạy kiểm thử.</p>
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
          <h3 style={{ fontSize: '16px', fontWeight: 600 }}>Các lần chạy gần đây</h3>
          <Link
            to={`/projects/${projectId}/runs`}
            style={{ fontSize: '13px', display: 'flex', alignItems: 'center', gap: '4px', fontWeight: 600 }}
          >
            Xem tất cả <ArrowRight size={14} />
          </Link>
        </div>

        {metrics.recentRuns.length === 0 ? (
          <div style={{ padding: '24px' }}>
            <EmptyState
              icon={PlayCircle}
              title="Chưa có lần chạy nào"
              description="Hãy tạo Environment và Test Suite, sau đó bấm nút CHẠY KIỂM THỬ để chạy lần đầu tiên."
            />
          </div>
        ) : (
          <div className="table-scroll">
            <table>
              <thead>
                <tr>
                  <th>Bộ kiểm thử (Suite)</th>
                  <th>Môi trường</th>
                  <th>Trạng thái</th>
                  <th>Tổng</th>
                  <th>Đạt</th>
                  <th>Lỗi</th>
                  <th>Tỷ lệ đạt</th>
                  <th>Thời gian</th>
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
