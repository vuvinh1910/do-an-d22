import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { PlayCircle, Settings2, AlertTriangle } from 'lucide-react';
import { Modal } from './Modal';
import { environmentApi } from '../../api/environmentApi';
import { suiteApi } from '../../api/suiteApi';
import { testrunApi } from '../../api/testrunApi';
import { Environment, TestSuite } from '../../types';
import { useToast } from '../../context/ToastContext';

interface RunModalProps {
  isOpen: boolean;
  onClose: () => void;
  projectId: string;
  defaultSuiteId?: string;
  defaultEnvironmentId?: string;
}

export const RunModal: React.FC<RunModalProps> = ({
  isOpen,
  onClose,
  projectId,
  defaultSuiteId,
  defaultEnvironmentId,
}) => {
  const navigate = useNavigate();
  const { showToast } = useToast();

  const [environments, setEnvironments] = useState<Environment[]>([]);
  const [suites, setSuites] = useState<TestSuite[]>([]);
  const [selectedEnvId, setSelectedEnvId] = useState<string>('');
  const [selectedSuiteId, setSelectedSuiteId] = useState<string>('');
  const [timeoutMs, setTimeoutMs] = useState<number>(10000);
  const [maxRetries, setMaxRetries] = useState<number>(0);
  const [stopOnFirstFailure, setStopOnFirstFailure] = useState<boolean>(false);
  const [showAdvanced, setShowAdvanced] = useState<boolean>(false);
  const [loading, setLoading] = useState<boolean>(false);
  const [submitting, setSubmitting] = useState<boolean>(false);

  useEffect(() => {
    if (isOpen && projectId) {
      const loadData = async () => {
        setLoading(true);
        try {
          const [envs, sts] = await Promise.all([
            environmentApi.getEnvironments(projectId),
            suiteApi.getSuites(projectId),
          ]);
          setEnvironments(envs);
          setSuites(sts);

          if (defaultEnvironmentId) {
            setSelectedEnvId(defaultEnvironmentId);
          } else {
            const defaultEnv = envs.find((e) => e.isDefault) || envs[0];
            if (defaultEnv) setSelectedEnvId(defaultEnv.id);
          }

          if (defaultSuiteId) {
            setSelectedSuiteId(defaultSuiteId);
          } else if (sts.length > 0) {
            setSelectedSuiteId(sts[0].id);
          }
        } catch (err: any) {
          showToast(err.response?.data?.message || 'Không tải được danh sách môi trường hoặc bộ kiểm thử', 'error');
        } finally {
          setLoading(false);
        }
      };

      loadData();
    }
  }, [isOpen, projectId, defaultEnvironmentId, defaultSuiteId, showToast]);

  const handleRun = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedSuiteId || !selectedEnvId) {
      showToast('Vui lòng chọn cả Test Suite và Environment', 'error');
      return;
    }

    setSubmitting(true);
    try {
      const run = await testrunApi.createTestRun({
        projectId,
        suiteId: selectedSuiteId,
        environmentId: selectedEnvId,
        timeoutMs,
        maxRetries,
        concurrency: 1,
        stopOnFirstFailure,
      });

      showToast('Đã gửi lệnh chạy kiểm thử thành công!', 'success');
      onClose();
      navigate(`/projects/${projectId}/runs/${run.id}`);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Không thể khởi chạy kiểm thử', 'error');
    } finally {
      setSubmitting(false);
    }
  };

  const selectedSuiteObj = suites.find((s) => s.id === selectedSuiteId) || null;
  const isEmptySuite = selectedSuiteObj !== null && selectedSuiteObj.testCaseCount === 0;

  return (
    <Modal isOpen={isOpen} onClose={onClose} title="Chạy bộ kiểm thử (Test Suite)">
      <form onSubmit={handleRun} style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
        {!loading && (suites.length === 0 || environments.length === 0) && (
          <div style={{ padding: '10px 12px', borderRadius: 'var(--radius)', backgroundColor: 'rgba(245,158,11,0.12)', border: '1px solid rgba(245,158,11,0.35)', color: '#fde68a', fontSize: '12px', display: 'flex', gap: '8px', alignItems: 'flex-start' }}>
            <AlertTriangle size={15} style={{ flexShrink: 0, marginTop: '2px' }} />
            <span>
              {environments.length === 0
                ? 'Chưa có Environment nào. Hãy vào mục Environments tạo Base URL trước khi chạy.'
                : 'Chưa có Test Suite nào. Hãy tạo Suite hoặc sinh Test Case từ API Specs trước.'}
            </span>
          </div>
        )}

        <div>
          <label style={{ display: 'block', fontSize: '13px', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '6px' }}>
            Test Suite *
          </label>
          <select
            value={selectedSuiteId}
            onChange={(e) => setSelectedSuiteId(e.target.value)}
            disabled={loading || submitting}
            required
          >
            {suites.length === 0 && <option value="">Chưa có Test Suite nào</option>}
            {suites.map((s) => (
              <option key={s.id} value={s.id}>
                {s.name} ({s.testCaseCount} test cases)
              </option>
            ))}
          </select>
          {isEmptySuite && (
            <div style={{ marginTop: '6px', fontSize: '12px', color: '#fbbf24', display: 'flex', alignItems: 'center', gap: '6px' }}>
              <AlertTriangle size={13} /> Suite này hiện có 0 Test Case — hãy thêm Test Case vào Suite trước khi chạy.
            </div>
          )}
        </div>

        <div>
          <label style={{ display: 'block', fontSize: '13px', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '6px' }}>
            Môi trường chạy (Environment) *
          </label>
          <select
            value={selectedEnvId}
            onChange={(e) => setSelectedEnvId(e.target.value)}
            disabled={loading || submitting}
            required
          >
            {environments.length === 0 && <option value="">Chưa có Environment nào</option>}
            {environments.map((env) => (
              <option key={env.id} value={env.id}>
                {env.name} ({env.baseUrl}) {env.isDefault ? '— [Mặc định]' : ''}
              </option>
            ))}
          </select>
        </div>

        <div>
          <button
            type="button"
            onClick={() => setShowAdvanced(!showAdvanced)}
            style={{
              background: 'transparent',
              color: 'var(--text-dim)',
              fontSize: '13px',
              display: 'flex',
              alignItems: 'center',
              gap: '6px',
              padding: 0,
            }}
          >
            <Settings2 size={15} />
            <span>{showAdvanced ? 'Ẩn cấu hình nâng cao' : 'Hiện cấu hình nâng cao'}</span>
          </button>
        </div>

        {showAdvanced && (
          <div
            style={{
              padding: '14px',
              backgroundColor: 'rgba(0,0,0,0.2)',
              borderRadius: 'var(--radius)',
              border: '1px solid var(--border-subtle)',
              display: 'flex',
              flexDirection: 'column',
              gap: '12px',
            }}
          >
            <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '12px' }}>
              <div>
                <label style={{ display: 'block', fontSize: '12px', color: 'var(--text-muted)', marginBottom: '4px' }}>
                  Timeout mỗi bước (ms)
                </label>
                <input
                  type="number"
                  value={timeoutMs}
                  onChange={(e) => setTimeoutMs(Number(e.target.value))}
                  min={1000}
                  max={60000}
                />
              </div>
              <div>
                <label style={{ display: 'block', fontSize: '12px', color: 'var(--text-muted)', marginBottom: '4px' }}>
                  Số lần thử lại (Max Retries)
                </label>
                <input
                  type="number"
                  value={maxRetries}
                  onChange={(e) => setMaxRetries(Number(e.target.value))}
                  min={0}
                  max={5}
                />
              </div>
            </div>

            <label style={{ display: 'flex', alignItems: 'flex-start', gap: '8px', fontSize: '13px', color: 'var(--text-muted)', cursor: 'pointer' }}>
              <input
                type="checkbox"
                checked={stopOnFirstFailure}
                onChange={(e) => setStopOnFirstFailure(e.target.checked)}
                style={{ width: 'auto', marginTop: '3px' }}
              />
              <span>
                <strong>Stop on first failure</strong> — Dừng ngay khi gặp bước lỗi (nên bật khi chạy chuỗi API Chaining).
              </span>
            </label>
            <div style={{ fontSize: '11px', color: 'var(--text-dim)' }}>
              * Max Retries chỉ áp dụng cho lỗi mạng trên phương thức lũy đẳng (GET/PUT/DELETE/HEAD/OPTIONS), không bao giờ retry POST để tránh tạo trùng dữ liệu.
            </div>
          </div>
        )}

        <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '12px' }}>
          <button
            type="button"
            onClick={onClose}
            disabled={submitting}
            style={{
              padding: '8px 16px',
              backgroundColor: 'transparent',
              color: 'var(--text-muted)',
              border: '1px solid var(--border-color)',
              borderRadius: 'var(--radius)',
              fontSize: '14px',
            }}
          >
            Hủy
          </button>
          <button
            type="submit"
            disabled={submitting || loading || !selectedSuiteId || !selectedEnvId || isEmptySuite}
            style={{
              padding: '8px 18px',
              backgroundColor: 'var(--success)',
              color: '#fff',
              borderRadius: 'var(--radius)',
              fontSize: '14px',
              fontWeight: 600,
              display: 'flex',
              alignItems: 'center',
              gap: '6px',
              opacity: submitting || loading || !selectedSuiteId || !selectedEnvId || isEmptySuite ? 0.5 : 1,
            }}
          >
            <PlayCircle size={18} />
            <span>{submitting ? 'Đang gửi lệnh...' : 'Chạy kiểm thử'}</span>
          </button>
        </div>
      </form>
    </Modal>
  );
};
