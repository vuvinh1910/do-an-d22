import React, { useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import { Plus, FolderKanban, PlayCircle, Trash2, Edit3, Link2, Unlink, GitBranch } from 'lucide-react';
import { suiteApi } from '../api/suiteApi';
import { testcaseApi } from '../api/testcaseApi';
import { explorerApi } from '../api/explorerApi';
import { TestCase, TestSuite } from '../types';
import { useToast } from '../context/ToastContext';
import { LoadingSpinner } from '../components/common/LoadingSpinner';
import { EmptyState } from '../components/common/EmptyState';
import { Modal } from '../components/common/Modal';
import { Badge } from '../components/common/Badge';
import { RunModal } from '../components/common/RunModal';
import { renderTestTypeBadge } from '../utils/formatters';

export const TestSuitesPage: React.FC = () => {
  const { id: projectId } = useParams<{ id: string }>();
  const { showToast } = useToast();

  const [suites, setSuites] = useState<TestSuite[]>([]);
  const [selectedSuite, setSelectedSuite] = useState<TestSuite | null>(null);
  const [suiteCases, setSuiteCases] = useState<TestCase[]>([]);
  const [allProjectCases, setAllProjectCases] = useState<TestCase[]>([]);

  const [loading, setLoading] = useState(true);
  const [casesLoading, setCasesLoading] = useState(false);

  // Suite modal
  const [isSuiteModalOpen, setIsSuiteModalOpen] = useState(false);
  const [editingSuite, setEditingSuite] = useState<TestSuite | null>(null);
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [saving, setSaving] = useState(false);

  // Add TestCase modal
  const [isAddCaseModalOpen, setIsAddCaseModalOpen] = useState(false);
  const [selectedCaseIdToAdd, setSelectedCaseIdToAdd] = useState('');

  // Run modal
  const [runModalSuiteId, setRunModalSuiteId] = useState<string | null>(null);

  // Chain steps modal
  const [isChainModalOpen, setIsChainModalOpen] = useState(false);
  const [chainSourceId, setChainSourceId] = useState('');
  const [chainTargetId, setChainTargetId] = useState('');
  const [chainVarName, setChainVarName] = useState('createdId');
  const [chainSourceType, setChainSourceType] = useState<'BODY' | 'HEADER'>('BODY');
  const [chainJsonPath, setChainJsonPath] = useState('$.id');
  const [chainHeaderName, setChainHeaderName] = useState('X-Session-Token');
  const [chainBindPointer, setChainBindPointer] = useState('/pathParams/id');
  const [chaining, setChaining] = useState(false);

  const loadSuites = async (selectId?: string) => {
    if (!projectId) return;
    setLoading(true);
    try {
      const [suiteList, projectCases] = await Promise.all([
        suiteApi.getSuites(projectId),
        testcaseApi.getTestCases(projectId),
      ]);
      setSuites(suiteList);
      setAllProjectCases(projectCases);
      const target = suiteList.find((s) => s.id === (selectId || selectedSuite?.id)) || suiteList[0] || null;
      setSelectedSuite(target);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to load test suites', 'error');
    } finally {
      setLoading(false);
    }
  };

  const loadSuiteCases = async (suiteId: string) => {
    setCasesLoading(true);
    try {
      const list = await suiteApi.getTestCasesInSuite(suiteId);
      setSuiteCases(list);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to load test cases in suite', 'error');
    } finally {
      setCasesLoading(false);
    }
  };

  useEffect(() => {
    loadSuites();
  }, [projectId]);

  useEffect(() => {
    if (selectedSuite) {
      loadSuiteCases(selectedSuite.id);
    } else {
      setSuiteCases([]);
    }
  }, [selectedSuite?.id]);

  const openCreateSuite = () => {
    setEditingSuite(null);
    setName('');
    setDescription('');
    setIsSuiteModalOpen(true);
  };

  const openEditSuite = (s: TestSuite) => {
    setEditingSuite(s);
    setName(s.name);
    setDescription(s.description || '');
    setIsSuiteModalOpen(true);
  };

  const handleSaveSuite = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!projectId) return;
    setSaving(true);
    try {
      let saved: TestSuite;
      if (editingSuite) {
        saved = await suiteApi.updateSuite(editingSuite.id, { name, description });
        showToast('Test suite updated', 'success');
      } else {
        saved = await suiteApi.createSuite(projectId, { name, description });
        showToast('Test suite created', 'success');
      }
      setIsSuiteModalOpen(false);
      await loadSuites(saved.id);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to save test suite', 'error');
    } finally {
      setSaving(false);
    }
  };

  const handleDeleteSuite = async (s: TestSuite) => {
    if (!window.confirm(`Delete test suite "${s.name}"?`)) return;
    try {
      await suiteApi.deleteSuite(s.id);
      showToast('Test suite deleted', 'success');
      await loadSuites();
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to delete suite', 'error');
    }
  };

  const availableCasesToAdd = allProjectCases.filter(
    (tc) => !suiteCases.some((sc) => sc.id === tc.id)
  );

  const openAddCaseModal = () => {
    setSelectedCaseIdToAdd(availableCasesToAdd[0]?.id || '');
    setIsAddCaseModalOpen(true);
  };

  const handleAddCase = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedSuite || !selectedCaseIdToAdd) return;
    try {
      await suiteApi.addTestCaseToSuite(selectedSuite.id, selectedCaseIdToAdd, suiteCases.length + 1);
      showToast('Test case added to suite', 'success');
      setIsAddCaseModalOpen(false);
      await loadSuiteCases(selectedSuite.id);
      await loadSuites(selectedSuite.id);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to add test case', 'error');
    }
  };

  const handleRemoveCase = async (testCaseId: string) => {
    if (!selectedSuite) return;
    try {
      await suiteApi.removeTestCaseFromSuite(selectedSuite.id, testCaseId);
      showToast('Test case removed from suite', 'success');
      await loadSuiteCases(selectedSuite.id);
      await loadSuites(selectedSuite.id);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to remove test case', 'error');
    }
  };

  const openChainModal = () => {
    if (suiteCases.length < 2) {
      showToast('Add at least two test cases to the suite before chaining', 'error');
      return;
    }
    setChainSourceId(suiteCases[0].id);
    setChainTargetId(suiteCases[1].id);
    setChainVarName('createdId');
    setChainSourceType('BODY');
    setChainJsonPath('$.id');
    setChainHeaderName('X-Session-Token');
    setChainBindPointer('/pathParams/id');
    setIsChainModalOpen(true);
  };

  const handleConfigureChain = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedSuite || !chainSourceId || !chainTargetId) return;
    if (chainSourceId === chainTargetId) {
      showToast('Source and target steps must be different test cases', 'error');
      return;
    }
    const varName = chainVarName.trim();
    const pointer = chainBindPointer.trim();
    if (!varName || !pointer.startsWith('/')) {
      showToast('Provide a variable name and a JSON Pointer starting with / (e.g. /pathParams/id)', 'error');
      return;
    }

    setChaining(true);
    try {
      await explorerApi.configureChain({
        suiteId: selectedSuite.id,
        firstOrderIndex: 1,
        steps: [
          {
            testCaseId: chainSourceId,
            extractions: [
              chainSourceType === 'BODY'
                ? { variableName: varName, source: 'BODY', jsonPath: chainJsonPath.trim() }
                : { variableName: varName, source: 'HEADER', headerName: chainHeaderName.trim() },
            ],
            bindings: {},
          },
          {
            testCaseId: chainTargetId,
            extractions: [],
            bindings: { [pointer]: varName },
          },
        ],
      });
      showToast('API test case chain configured successfully!', 'success');
      setIsChainModalOpen(false);
      await loadSuiteCases(selectedSuite.id);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to configure test case chain', 'error');
    } finally {
      setChaining(false);
    }
  };

  if (loading) return <LoadingSpinner message="Loading test suites..." />;

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '24px' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '12px' }}>
        <div>
          <h1 style={{ fontSize: '24px', fontWeight: 700 }}>Test Suites</h1>
          <p style={{ color: 'var(--text-muted)', fontSize: '14px', marginTop: '4px' }}>
            Group generated or custom test cases into Smoke, Regression, or Feature test suites.
          </p>
        </div>

        <button
          onClick={openCreateSuite}
          style={{
            display: 'flex',
            alignItems: 'center',
            gap: '8px',
            padding: '10px 16px',
            backgroundColor: 'var(--primary)',
            color: '#fff',
            borderRadius: 'var(--radius)',
            fontSize: '14px',
            fontWeight: 600,
          }}
        >
          <Plus size={18} />
          <span>Create Suite</span>
        </button>
      </div>

      {suites.length === 0 ? (
        <EmptyState
          icon={FolderKanban}
          title="No test suites yet"
          description="Create a test suite to organize test cases and execute them against an environment."
          actionText="+ Create Suite"
          onAction={openCreateSuite}
        />
      ) : (
        <div className="split-layout">
          {/* Suite List */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
            {suites.map((suite) => {
              const isSelected = selectedSuite?.id === suite.id;
              return (
                <div
                  key={suite.id}
                  onClick={() => setSelectedSuite(suite)}
                  style={{
                    backgroundColor: isSelected ? 'var(--bg-card-hover)' : 'var(--bg-card)',
                    border: `1px solid ${isSelected ? 'var(--primary)' : 'var(--border-color)'}`,
                    borderRadius: 'var(--radius-lg)',
                    padding: '16px',
                    cursor: 'pointer',
                    display: 'flex',
                    flexDirection: 'column',
                    gap: '10px',
                  }}
                >
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                    <span style={{ fontWeight: 600, fontSize: '15px' }}>{suite.name}</span>
                    <Badge variant="info">{suite.testCaseCount} cases</Badge>
                  </div>
                  {suite.description && (
                    <p style={{ fontSize: '12px', color: 'var(--text-muted)' }}>{suite.description}</p>
                  )}

                  <div
                    style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', paddingTop: '8px', borderTop: '1px solid var(--border-subtle)' }}
                    onClick={(e) => e.stopPropagation()}
                  >
                    <button
                      onClick={() => setRunModalSuiteId(suite.id)}
                      style={{
                        display: 'flex',
                        alignItems: 'center',
                        gap: '5px',
                        padding: '5px 10px',
                        backgroundColor: 'var(--success-bg)',
                        color: '#34d399',
                        borderRadius: '6px',
                        fontSize: '12px',
                        fontWeight: 600,
                      }}
                    >
                      <PlayCircle size={14} /> Run
                    </button>

                    <div style={{ display: 'flex', gap: '6px' }}>
                      <button
                        onClick={() => openEditSuite(suite)}
                        style={{ padding: '5px', backgroundColor: 'rgba(255,255,255,0.05)', color: 'var(--text-muted)', borderRadius: '6px' }}
                      >
                        <Edit3 size={14} />
                      </button>
                      <button
                        onClick={() => handleDeleteSuite(suite)}
                        style={{ padding: '5px', backgroundColor: 'rgba(239,68,68,0.1)', color: '#f87171', borderRadius: '6px' }}
                      >
                        <Trash2 size={14} />
                      </button>
                    </div>
                  </div>
                </div>
              );
            })}
          </div>

          {/* Selected Suite Test Cases */}
          <div
            style={{
              backgroundColor: 'var(--bg-card)',
              border: '1px solid var(--border-color)',
              borderRadius: 'var(--radius-lg)',
              overflow: 'hidden',
              minWidth: 0,
            }}
          >
            <div
              style={{
                padding: '16px 20px',
                borderBottom: '1px solid var(--border-color)',
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center',
                flexWrap: 'wrap',
                gap: '12px',
              }}
            >
              <div>
                <h3 style={{ fontSize: '16px', fontWeight: 600 }}>{selectedSuite?.name} — Test Cases</h3>
                <span style={{ fontSize: '12px', color: 'var(--text-dim)' }}>
                  Ordered sequentially for execution & chaining
                </span>
              </div>

              <div style={{ display: 'flex', gap: '10px', flexWrap: 'wrap' }}>
                {suiteCases.length >= 2 && (
                  <button
                    onClick={openChainModal}
                    style={{
                      display: 'flex',
                      alignItems: 'center',
                      gap: '6px',
                      padding: '7px 14px',
                      backgroundColor: 'rgba(99, 102, 241, 0.2)',
                      color: '#a5b4fc',
                      borderRadius: 'var(--radius)',
                      fontSize: '13px',
                      fontWeight: 600,
                    }}
                  >
                    <GitBranch size={15} /> Chain Steps
                  </button>
                )}
                <button
                  onClick={openAddCaseModal}
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    gap: '6px',
                    padding: '7px 14px',
                    backgroundColor: 'var(--primary)',
                    color: '#fff',
                    borderRadius: 'var(--radius)',
                    fontSize: '13px',
                    fontWeight: 600,
                  }}
                >
                  <Link2 size={15} /> Add Test Case
                </button>
                {selectedSuite && (
                  <button
                    onClick={() => setRunModalSuiteId(selectedSuite.id)}
                    style={{
                      display: 'flex',
                      alignItems: 'center',
                      gap: '6px',
                      padding: '7px 14px',
                      backgroundColor: 'var(--success)',
                      color: '#fff',
                      borderRadius: 'var(--radius)',
                      fontSize: '13px',
                      fontWeight: 600,
                    }}
                  >
                    <PlayCircle size={15} /> RUN TEST
                  </button>
                )}
              </div>
            </div>

            {casesLoading ? (
              <LoadingSpinner message="Loading suite test cases..." />
            ) : suiteCases.length === 0 ? (
              <div style={{ padding: '24px' }}>
                <EmptyState
                  icon={Link2}
                  title="Suite is empty"
                  description="Attach existing test cases from this project to execute them in this suite."
                  actionText="+ Add Test Case"
                  onAction={openAddCaseModal}
                />
              </div>
            ) : (
              <div className="table-scroll">
                <table>
                <thead>
                  <tr>
                    <th>#</th>
                    <th>Name</th>
                    <th>Type</th>
                    <th>Request</th>
                    <th style={{ textAlign: 'right' }}>Action</th>
                  </tr>
                </thead>
                <tbody>
                  {suiteCases.map((tc, idx) => (
                    <tr key={tc.id}>
                      <td style={{ color: 'var(--text-dim)' }}>{idx + 1}</td>
                      <td style={{ fontWeight: 500 }}>
                        <div>{tc.name}</div>
                        {tc.extractionRules && tc.extractionRules.length > 0 && (
                          <div style={{ fontSize: '11px', color: '#a5b4fc', marginTop: '3px' }}>
                            Extracts:{' '}
                            {tc.extractionRules
                              .map((r: any) => `{{${r.variableName}}}`)
                              .join(', ')}
                          </div>
                        )}
                      </td>
                      <td>{renderTestTypeBadge(tc.testType)}</td>
                      <td>
                        <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                          <Badge method={tc.requestTemplate?.method || 'GET'}>
                            {tc.requestTemplate?.method || 'GET'}
                          </Badge>
                          <code style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
                            {tc.requestTemplate?.path || '/'}
                          </code>
                        </div>
                      </td>
                      <td style={{ textAlign: 'right' }}>
                        <button
                          onClick={() => handleRemoveCase(tc.id)}
                          title="Remove from suite"
                          style={{
                            display: 'inline-flex',
                            alignItems: 'center',
                            gap: '4px',
                            padding: '5px 10px',
                            backgroundColor: 'rgba(239,68,68,0.1)',
                            color: '#f87171',
                            borderRadius: '6px',
                            fontSize: '12px',
                          }}
                        >
                          <Unlink size={13} /> Remove
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
                </table>
              </div>
            )}
          </div>
        </div>
      )}

      {/* Suite Modal */}
      <Modal
        isOpen={isSuiteModalOpen}
        onClose={() => setIsSuiteModalOpen(false)}
        title={editingSuite ? 'Edit Test Suite' : 'Create Test Suite'}
      >
        <form onSubmit={handleSaveSuite} style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          <div>
            <label style={{ display: 'block', fontSize: '13px', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '6px' }}>
              Suite Name *
            </label>
            <input
              type="text"
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="e.g., Smoke Test / Regression"
              required
            />
          </div>
          <div>
            <label style={{ display: 'block', fontSize: '13px', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '6px' }}>
              Description
            </label>
            <textarea
              rows={3}
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder="Suite purpose..."
            />
          </div>
          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '8px' }}>
            <button
              type="button"
              onClick={() => setIsSuiteModalOpen(false)}
              style={{ padding: '8px 16px', backgroundColor: 'transparent', color: 'var(--text-muted)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius)' }}
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={saving}
              style={{ padding: '8px 18px', backgroundColor: 'var(--primary)', color: '#fff', borderRadius: 'var(--radius)', fontWeight: 600 }}
            >
              {saving ? 'Saving...' : 'Save Suite'}
            </button>
          </div>
        </form>
      </Modal>

      {/* Add Test Case to Suite Modal */}
      <Modal
        isOpen={isAddCaseModalOpen}
        onClose={() => setIsAddCaseModalOpen(false)}
        title="Add Test Case to Suite"
      >
        <form onSubmit={handleAddCase} style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          {availableCasesToAdd.length === 0 ? (
            <p style={{ color: 'var(--text-muted)', fontSize: '14px' }}>
              All project test cases are already in this suite (or no test cases exist yet). Create or generate test cases in the Test Cases tab first.
            </p>
          ) : (
            <div>
              <label style={{ display: 'block', fontSize: '13px', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '6px' }}>
                Select Test Case
              </label>
              <select value={selectedCaseIdToAdd} onChange={(e) => setSelectedCaseIdToAdd(e.target.value)} required>
                {availableCasesToAdd.map((tc) => (
                  <option key={tc.id} value={tc.id}>
                    [{tc.testType}] {tc.name} ({tc.requestTemplate?.method} {tc.requestTemplate?.path})
                  </option>
                ))}
              </select>
            </div>
          )}

          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px' }}>
            <button
              type="button"
              onClick={() => setIsAddCaseModalOpen(false)}
              style={{ padding: '8px 16px', backgroundColor: 'transparent', color: 'var(--text-muted)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius)' }}
            >
              Close
            </button>
            {availableCasesToAdd.length > 0 && (
              <button
                type="submit"
                style={{ padding: '8px 18px', backgroundColor: 'var(--primary)', color: '#fff', borderRadius: 'var(--radius)', fontWeight: 600 }}
              >
                Add to Suite
              </button>
            )}
          </div>
        </form>
      </Modal>

      {/* Chain Steps Modal */}
      <Modal
        isOpen={isChainModalOpen}
        onClose={() => setIsChainModalOpen(false)}
        title="Configure API Chaining (Extract → Bind)"
        maxWidth="620px"
      >
        <form onSubmit={handleConfigureChain} style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
          <p style={{ fontSize: '13px', color: 'var(--text-muted)' }}>
            Extract a response value from Step 1 into a runtime variable and inject it into Step 2&apos;s request field.
          </p>

          <div>
            <label style={{ display: 'block', fontSize: '13px', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '6px' }}>
              Step 1 — Producer Test Case (Extracts Value) *
            </label>
            <select value={chainSourceId} onChange={(e) => setChainSourceId(e.target.value)} required>
              {suiteCases.map((tc) => (
                <option key={tc.id} value={tc.id}>
                  [{tc.testType}] {tc.name} ({tc.requestTemplate?.method} {tc.requestTemplate?.path})
                </option>
              ))}
            </select>
          </div>

          <div style={{ display: 'grid', gridTemplateColumns: '1fr 140px 1fr', gap: '10px' }}>
            <div>
              <label style={{ display: 'block', fontSize: '12px', color: 'var(--text-muted)', marginBottom: '4px' }}>
                Variable Name *
              </label>
              <input
                type="text"
                value={chainVarName}
                onChange={(e) => setChainVarName(e.target.value)}
                placeholder="createdUserId"
                required
              />
            </div>
            <div>
              <label style={{ display: 'block', fontSize: '12px', color: 'var(--text-muted)', marginBottom: '4px' }}>
                Source *
              </label>
              <select
                value={chainSourceType}
                onChange={(e) => setChainSourceType(e.target.value as 'BODY' | 'HEADER')}
              >
                <option value="BODY">BODY</option>
                <option value="HEADER">HEADER</option>
              </select>
            </div>
            <div>
              <label style={{ display: 'block', fontSize: '12px', color: 'var(--text-muted)', marginBottom: '4px' }}>
                {chainSourceType === 'BODY' ? 'Definite JSONPath *' : 'Response Header Name *'}
              </label>
              {chainSourceType === 'BODY' ? (
                <input
                  type="text"
                  value={chainJsonPath}
                  onChange={(e) => setChainJsonPath(e.target.value)}
                  placeholder="$.id"
                  required
                />
              ) : (
                <input
                  type="text"
                  value={chainHeaderName}
                  onChange={(e) => setChainHeaderName(e.target.value)}
                  placeholder="X-Session-Token"
                  required
                />
              )}
            </div>
          </div>

          <div>
            <label style={{ display: 'block', fontSize: '13px', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '6px' }}>
              Step 2 — Consumer Test Case (Uses Variable) *
            </label>
            <select value={chainTargetId} onChange={(e) => setChainTargetId(e.target.value)} required>
              {suiteCases.map((tc) => (
                <option key={tc.id} value={tc.id}>
                  [{tc.testType}] {tc.name} ({tc.requestTemplate?.method} {tc.requestTemplate?.path})
                </option>
              ))}
            </select>
          </div>

          <div>
            <label style={{ display: 'block', fontSize: '12px', color: 'var(--text-muted)', marginBottom: '4px' }}>
              Target Request Field (JSON Pointer) *
            </label>
            <input
              type="text"
              value={chainBindPointer}
              onChange={(e) => setChainBindPointer(e.target.value)}
              placeholder="/pathParams/id or /headers/Authorization or /body/userId"
              required
            />
          </div>

          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '8px' }}>
            <button
              type="button"
              onClick={() => setIsChainModalOpen(false)}
              style={{ padding: '8px 16px', backgroundColor: 'transparent', color: 'var(--text-muted)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius)' }}
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={chaining}
              style={{ padding: '8px 18px', backgroundColor: 'var(--primary)', color: '#fff', borderRadius: 'var(--radius)', fontWeight: 600 }}
            >
              {chaining ? 'Configuring...' : 'Save Chain'}
            </button>
          </div>
        </form>
      </Modal>

      {projectId && (
        <RunModal
          isOpen={!!runModalSuiteId}
          onClose={() => setRunModalSuiteId(null)}
          projectId={projectId}
          defaultSuiteId={runModalSuiteId || undefined}
        />
      )}
    </div>
  );
};
