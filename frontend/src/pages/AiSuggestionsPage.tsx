import React, { useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import { Sparkles, CheckCircle2, XCircle, Eye, Bot } from 'lucide-react';
import { aiApi } from '../api/aiApi';
import { explorerApi } from '../api/explorerApi';
import { suiteApi } from '../api/suiteApi';
import { AiSuggestion, ApiOperation, TestSuite } from '../types';
import { useToast } from '../context/ToastContext';
import { LoadingSpinner } from '../components/common/LoadingSpinner';
import { EmptyState } from '../components/common/EmptyState';
import { Badge } from '../components/common/Badge';
import { Modal } from '../components/common/Modal';
import { formatDateTime, renderTestTypeBadge } from '../utils/formatters';

export const AiSuggestionsPage: React.FC = () => {
  const { id: projectId } = useParams<{ id: string }>();
  const { showToast } = useToast();

  const [suggestions, setSuggestions] = useState<AiSuggestion[]>([]);
  const [operations, setOperations] = useState<ApiOperation[]>([]);
  const [suites, setSuites] = useState<TestSuite[]>([]);
  const [loading, setLoading] = useState(true);

  const [selectedOpId, setSelectedOpId] = useState('');
  const [promptContext, setPromptContext] = useState('');
  const [generating, setGenerating] = useState(false);

  const [statusFilter, setStatusFilter] = useState<'ALL' | 'PENDING' | 'APPROVED' | 'REJECTED'>('ALL');
  const [approveSuiteId, setApproveSuiteId] = useState('');
  const [inspectItem, setInspectItem] = useState<AiSuggestion | null>(null);
  const [processingId, setProcessingId] = useState<string | null>(null);

  const loadData = async () => {
    if (!projectId) return;
    setLoading(true);
    try {
      const [suggList, opsList, suiteList] = await Promise.all([
        aiApi.getSuggestionsByProject(projectId),
        explorerApi.getOperationsByProject(projectId),
        suiteApi.getSuites(projectId),
      ]);
      setSuggestions(suggList);
      setOperations(opsList);
      setSuites(suiteList);
      if (opsList.length > 0 && !selectedOpId) {
        setSelectedOpId(opsList[0].id);
      }
      if (suiteList.length > 0 && !approveSuiteId) {
        setApproveSuiteId(suiteList[0].id);
      }
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to load AI suggestions', 'error');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadData();
  }, [projectId]);

  const handleGenerate = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedOpId) {
      showToast('Import an OpenAPI spec first to select an API operation', 'error');
      return;
    }
    setGenerating(true);
    try {
      const created = await aiApi.generateSuggestions(selectedOpId, {
        promptContext: promptContext.trim() || undefined,
        maxSuggestions: 4,
      });
      showToast(`AI proposed ${created.length} new test cases for review!`, 'success');
      setPromptContext('');
      await loadData();
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to generate AI suggestions', 'error');
    } finally {
      setGenerating(false);
    }
  };

  const handleApprove = async (item: AiSuggestion) => {
    setProcessingId(item.id);
    try {
      await aiApi.approveSuggestion(item.id, approveSuiteId || undefined);
      showToast('Approved! Test case added to project' + (approveSuiteId ? ' & selected suite.' : '.'), 'success');
      await loadData();
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to approve suggestion', 'error');
    } finally {
      setProcessingId(null);
    }
  };

  const handleReject = async (item: AiSuggestion) => {
    setProcessingId(item.id);
    try {
      await aiApi.rejectSuggestion(item.id);
      showToast('Suggestion rejected', 'info');
      await loadData();
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to reject suggestion', 'error');
    } finally {
      setProcessingId(null);
    }
  };

  if (loading) return <LoadingSpinner message="Loading AI Assistant & suggestions..." />;

  const filtered = suggestions.filter((s) => statusFilter === 'ALL' || s.status === statusFilter);
  const pendingCount = suggestions.filter((s) => s.status === 'PENDING').length;

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '24px' }}>
      <div>
        <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
          <Bot size={24} color="var(--primary)" />
          <h1 style={{ fontSize: '24px', fontWeight: 700 }}>AI Test Case Assistant</h1>
          {pendingCount > 0 && <Badge variant="warning">{pendingCount} Pending Review</Badge>}
        </div>
        <p style={{ color: 'var(--text-muted)', fontSize: '14px', marginTop: '4px' }}>
          Generate intelligent edge-case, security, and SLA test case proposals from OpenAPI operations. Only human-approved suggestions are added to Test Cases.
        </p>
      </div>

      {/* Generator Panel */}
      <div className="card" style={{ padding: '20px' }}>
        <form onSubmit={handleGenerate} style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: '12px', alignItems: 'flex-end' }}>
            <div style={{ flex: '1 1 280px', minWidth: 0 }}>
              <label style={{ display: 'block', fontSize: '12px', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '6px' }}>
                Target OpenAPI Operation *
              </label>
              <select
                value={selectedOpId}
                onChange={(e) => setSelectedOpId(e.target.value)}
                disabled={operations.length === 0 || generating}
                required
              >
                {operations.length === 0 && <option value="">No operations — import an OpenAPI spec first</option>}
                {operations.map((op) => (
                  <option key={op.id} value={op.id}>
                    {op.method} {op.path} {op.summary ? `— ${op.summary}` : ''}
                  </option>
                ))}
              </select>
            </div>

            <div style={{ flex: '1 1 260px', minWidth: 0 }}>
              <label style={{ display: 'block', fontSize: '12px', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '6px' }}>
                Additional Testing Focus (Optional Prompt Context)
              </label>
              <input
                type="text"
                value={promptContext}
                onChange={(e) => setPromptContext(e.target.value)}
                placeholder="e.g., Focus on negative prices, SQL injection, and auth bypass"
                disabled={generating}
              />
            </div>

            <button
              type="submit"
              disabled={generating || operations.length === 0}
              style={{
                display: 'inline-flex',
                alignItems: 'center',
                gap: '8px',
                padding: '9px 18px',
                backgroundColor: 'var(--primary)',
                color: '#fff',
                borderRadius: 'var(--radius)',
                fontSize: '14px',
                fontWeight: 600,
                height: '38px',
                flexShrink: 0,
                opacity: generating || operations.length === 0 ? 0.6 : 1,
              }}
            >
              <Sparkles size={16} />
              <span>{generating ? 'Analyzing...' : 'Generate AI Suggestions'}</span>
            </button>
          </div>
        </form>
      </div>

      {/* Filter & Target Suite Bar */}
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '12px' }}>
        <div style={{ display: 'flex', gap: '8px' }}>
          {(['ALL', 'PENDING', 'APPROVED', 'REJECTED'] as const).map((st) => (
            <button
              key={st}
              onClick={() => setStatusFilter(st)}
              style={{
                padding: '6px 14px',
                borderRadius: 'var(--radius)',
                fontSize: '13px',
                fontWeight: 600,
                backgroundColor: statusFilter === st ? 'var(--primary)' : 'rgba(255,255,255,0.05)',
                color: statusFilter === st ? '#fff' : 'var(--text-muted)',
              }}
            >
              {st}
            </button>
          ))}
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
          <span style={{ fontSize: '12px', color: 'var(--text-muted)', whiteSpace: 'nowrap' }}>
            On Approve, add to Suite:
          </span>
          <select
            value={approveSuiteId}
            onChange={(e) => setApproveSuiteId(e.target.value)}
            style={{ width: '240px' }}
          >
            <option value="">Project Test Cases Only (No Suite)</option>
            {suites.map((s) => (
              <option key={s.id} value={s.id}>
                {s.name} ({s.testCaseCount} cases)
              </option>
            ))}
          </select>
        </div>
      </div>

      {/* Suggestions List */}
      {filtered.length === 0 ? (
        <EmptyState
          icon={Sparkles}
          title="No AI suggestions yet"
          description="Choose an imported OpenAPI endpoint above and click 'Generate AI Suggestions' to propose high-value edge cases and security probes."
        />
      ) : (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
          {filtered.map((item) => (
            <div
              key={item.id}
              className="card"
              style={{
                padding: '18px 20px',
                display: 'flex',
                flexDirection: 'column',
                gap: '10px',
              }}
            >
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: '12px', flexWrap: 'wrap' }}>
                <div style={{ display: 'flex', flexDirection: 'column', gap: '6px' }}>
                  <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                    {renderTestTypeBadge(item.suggestedCase?.testType || 'NEGATIVE')}
                    <span style={{ fontWeight: 600, fontSize: '15px' }}>{item.suggestedCase?.name}</span>
                    <Badge
                      variant={
                        item.status === 'APPROVED'
                          ? 'success'
                          : item.status === 'REJECTED'
                            ? 'danger'
                            : 'warning'
                      }
                    >
                      {item.status}
                    </Badge>
                  </div>
                  <div style={{ fontSize: '12px', color: 'var(--text-muted)', display: 'flex', gap: '12px', flexWrap: 'wrap' }}>
                    <span>
                      Endpoint:{' '}
                      <code>
                        {item.operationMethod} {item.operationPath}
                      </code>
                    </span>
                    <span>
                      Model: <code>{item.modelName}</code>
                    </span>
                    <span>Created: {formatDateTime(item.createdAt)}</span>
                  </div>
                </div>

                <div style={{ display: 'flex', gap: '8px' }}>
                  <button
                    onClick={() => setInspectItem(item)}
                    style={{
                      display: 'inline-flex',
                      alignItems: 'center',
                      gap: '5px',
                      padding: '6px 12px',
                      backgroundColor: 'rgba(255,255,255,0.06)',
                      color: 'var(--text-main)',
                      borderRadius: '6px',
                      fontSize: '12px',
                    }}
                  >
                    <Eye size={14} /> Inspect JSON
                  </button>

                  {item.status === 'PENDING' && (
                    <>
                      <button
                        onClick={() => handleApprove(item)}
                        disabled={processingId === item.id}
                        style={{
                          display: 'inline-flex',
                          alignItems: 'center',
                          gap: '5px',
                          padding: '6px 12px',
                          backgroundColor: 'var(--success)',
                          color: '#fff',
                          borderRadius: '6px',
                          fontSize: '12px',
                          fontWeight: 600,
                        }}
                      >
                        <CheckCircle2 size={14} /> Approve
                      </button>
                      <button
                        onClick={() => handleReject(item)}
                        disabled={processingId === item.id}
                        style={{
                          display: 'inline-flex',
                          alignItems: 'center',
                          gap: '5px',
                          padding: '6px 12px',
                          backgroundColor: 'rgba(239,68,68,0.15)',
                          color: '#f87171',
                          borderRadius: '6px',
                          fontSize: '12px',
                          fontWeight: 600,
                        }}
                      >
                        <XCircle size={14} /> Reject
                      </button>
                    </>
                  )}
                </div>
              </div>

              {item.rationale && (
                <p style={{ fontSize: '13px', color: 'var(--text-muted)', lineHeight: 1.5 }}>
                  <strong>AI Rationale:</strong> {item.rationale}
                </p>
              )}
            </div>
          ))}
        </div>
      )}

      {/* Inspect Modal */}
      <Modal
        isOpen={!!inspectItem}
        onClose={() => setInspectItem(null)}
        title={inspectItem ? inspectItem.suggestedCase.name : 'AI Suggestion Payload'}
        maxWidth="780px"
      >
        {inspectItem && (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
            <div>
              <h4 style={{ fontSize: '13px', color: 'var(--text-muted)', marginBottom: '6px' }}>Request Template</h4>
              <pre style={{ maxHeight: '240px' }}>
                {JSON.stringify(inspectItem.suggestedCase.requestTemplate, null, 2)}
              </pre>
            </div>
            <div>
              <h4 style={{ fontSize: '13px', color: 'var(--text-muted)', marginBottom: '6px' }}>Assertion Rules</h4>
              <pre style={{ maxHeight: '220px' }}>
                {JSON.stringify(inspectItem.suggestedCase.assertionRules, null, 2)}
              </pre>
            </div>
          </div>
        )}
      </Modal>
    </div>
  );
};
