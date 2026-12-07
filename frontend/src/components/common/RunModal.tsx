import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { PlayCircle, Settings2 } from 'lucide-react';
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
          showToast(err.response?.data?.message || 'Failed to load environments or suites', 'error');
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
      showToast('Please select both a Test Suite and an Environment', 'error');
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

      showToast('Test execution initiated successfully!', 'success');
      onClose();
      navigate(`/projects/${projectId}/runs/${run.id}`);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to trigger test run', 'error');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <Modal isOpen={isOpen} onClose={onClose} title="Execute Test Suite">
      <form onSubmit={handleRun} style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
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
            {suites.length === 0 && <option value="">No suites available</option>}
            {suites.map((s) => (
              <option key={s.id} value={s.id}>
                {s.name} ({s.testCaseCount} test cases)
              </option>
            ))}
          </select>
        </div>

        <div>
          <label style={{ display: 'block', fontSize: '13px', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '6px' }}>
            Target Environment *
          </label>
          <select
            value={selectedEnvId}
            onChange={(e) => setSelectedEnvId(e.target.value)}
            disabled={loading || submitting}
            required
          >
            {environments.length === 0 && <option value="">No environments available</option>}
            {environments.map((env) => (
              <option key={env.id} value={env.id}>
                {env.name} ({env.baseUrl}) {env.isDefault ? '— [Default]' : ''}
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
            <span>{showAdvanced ? 'Hide Advanced Settings' : 'Show Advanced Settings'}</span>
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
                  Step Timeout (ms)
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
                  Max Retries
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

            <label style={{ display: 'flex', alignItems: 'center', gap: '8px', fontSize: '13px', color: 'var(--text-muted)', cursor: 'pointer' }}>
              <input
                type="checkbox"
                checked={stopOnFirstFailure}
                onChange={(e) => setStopOnFirstFailure(e.target.checked)}
                style={{ width: 'auto' }}
              />
              <span>Stop execution on first failure</span>
            </label>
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
            Cancel
          </button>
          <button
            type="submit"
            disabled={submitting || loading || !selectedSuiteId || !selectedEnvId}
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
            }}
          >
            <PlayCircle size={18} />
            <span>{submitting ? 'Dispatching Job...' : 'Run Test'}</span>
          </button>
        </div>
      </form>
    </Modal>
  );
};
