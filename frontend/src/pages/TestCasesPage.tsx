import React, { useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import { FileCode2, Plus, Trash2, Search, Eye, GitBranch, Edit3 } from 'lucide-react';
import { testcaseApi } from '../api/testcaseApi';
import { explorerApi } from '../api/explorerApi';
import { ApiOperation, ApiSpec, TestCase } from '../types';
import { useToast } from '../context/ToastContext';
import { LoadingSpinner } from '../components/common/LoadingSpinner';
import { EmptyState } from '../components/common/EmptyState';
import { Modal } from '../components/common/Modal';
import { Badge } from '../components/common/Badge';
import { renderTestTypeBadge } from '../utils/formatters';

export const TestCasesPage: React.FC = () => {
  const { id: projectId } = useParams<{ id: string }>();
  const { showToast } = useToast();

  const [activeTab, setActiveTab] = useState<'cases' | 'explorer'>('cases');
  const [testCases, setTestCases] = useState<TestCase[]>([]);
  const [specs, setSpecs] = useState<ApiSpec[]>([]);
  const [operations, setOperations] = useState<ApiOperation[]>([]);

  const [loading, setLoading] = useState(true);
  const [search, setSearch] = useState('');
  const [typeFilter, setTypeFilter] = useState('ALL');

  const [selectedCase, setSelectedCase] = useState<TestCase | null>(null);
  const [selectedOp, setSelectedOp] = useState<ApiOperation | null>(null);

  // Create custom test case modal
  const [isCreateOpen, setIsCreateOpen] = useState(false);
  const [caseName, setCaseName] = useState('');
  const [testType, setTestType] = useState('VALID');
  const [method, setMethod] = useState('GET');
  const [path, setPath] = useState('/api/v1/users');
  const [bodyJson, setBodyJson] = useState('{}');
  const [expectedStatus, setExpectedStatus] = useState(200);
  const [saving, setSaving] = useState(false);

  // Edit test case modal
  const [editingCase, setEditingCase] = useState<TestCase | null>(null);
  const [editName, setEditName] = useState('');
  const [editType, setEditType] = useState('VALID');
  const [editActive, setEditActive] = useState(true);
  const [editReqJson, setEditReqJson] = useState('{}');
  const [editAssertJson, setEditAssertJson] = useState('[]');
  const [editExtractJson, setEditExtractJson] = useState('[]');
  const [updating, setUpdating] = useState(false);

  const loadData = async () => {
    if (!projectId) return;
    setLoading(true);
    try {
      const [cases, specList, opList] = await Promise.all([
        testcaseApi.getTestCases(projectId),
        explorerApi.getSpecsByProject(projectId),
        explorerApi.getOperationsByProject(projectId),
      ]);
      setTestCases(cases);
      setSpecs(specList);
      setOperations(opList);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to load test cases & OpenAPI specs', 'error');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadData();
  }, [projectId]);

  const handleCreateTestCase = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!projectId) return;

    let parsedBody: any = undefined;
    if (method !== 'GET' && method !== 'DELETE' && bodyJson.trim()) {
      try {
        parsedBody = JSON.parse(bodyJson);
      } catch {
        showToast('Request body must be valid JSON', 'error');
        return;
      }
    }

    setSaving(true);
    try {
      await testcaseApi.createTestCase(projectId, {
        name: caseName,
        testType,
        requestTemplate: {
          method,
          path,
          headers: { 'Content-Type': 'application/json' },
          pathParams: {},
          queryParams: {},
          ...(parsedBody !== undefined ? { body: parsedBody } : {}),
        },
        assertionRules: [
          {
            id: 'rule-status',
            type: 'STATUS_CODE',
            expected: Number(expectedStatus),
          },
        ],
        extractionRules: [],
      });
      showToast('Test case created', 'success');
      setIsCreateOpen(false);
      await loadData();
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to create test case', 'error');
    } finally {
      setSaving(false);
    }
  };

  const handleDelete = async (id: string) => {
    if (!window.confirm('Delete this test case?')) return;
    try {
      await testcaseApi.deleteTestCase(id);
      showToast('Test case deleted', 'success');
      setTestCases((prev) => prev.filter((tc) => tc.id !== id));
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to delete test case', 'error');
    }
  };

  const openEditModal = (tc: TestCase) => {
    setEditingCase(tc);
    setEditName(tc.name);
    setEditType(tc.testType);
    setEditActive(tc.isActive !== false);
    setEditReqJson(JSON.stringify(tc.requestTemplate || {}, null, 2));
    setEditAssertJson(JSON.stringify(tc.assertionRules || [], null, 2));
    setEditExtractJson(JSON.stringify(tc.extractionRules || [], null, 2));
  };

  const handleUpdateTestCase = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!editingCase) return;
    let parsedReq: any;
    let parsedAssert: any;
    let parsedExtract: any;
    try {
      parsedReq = JSON.parse(editReqJson);
      parsedAssert = JSON.parse(editAssertJson);
      parsedExtract = JSON.parse(editExtractJson || '[]');
    } catch {
      showToast('Request Template, Assertions, and Extractions must all be valid JSON', 'error');
      return;
    }

    setUpdating(true);
    try {
      await testcaseApi.updateTestCase(editingCase.id, {
        name: editName,
        testType: editType,
        isActive: editActive,
        requestTemplate: parsedReq,
        assertionRules: parsedAssert,
        extractionRules: parsedExtract,
      });
      showToast('Test case updated', 'success');
      setEditingCase(null);
      await loadData();
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to update test case', 'error');
    } finally {
      setUpdating(false);
    }
  };

  const filteredCases = testCases.filter((tc) => {
    const matchesSearch =
      tc.name.toLowerCase().includes(search.toLowerCase()) ||
      (tc.requestTemplate?.path || '').toLowerCase().includes(search.toLowerCase());
    const matchesType = typeFilter === 'ALL' || tc.testType.toUpperCase() === typeFilter;
    return matchesSearch && matchesType;
  });

  if (loading) return <LoadingSpinner message="Loading test cases and OpenAPI explorer..." />;

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '12px' }}>
        <div>
          <h1 style={{ fontSize: '24px', fontWeight: 700 }}>Test Cases & OpenAPI Explorer</h1>
          <p style={{ color: 'var(--text-muted)', fontSize: '14px', marginTop: '4px' }}>
            Inspect parsed OpenAPI endpoints and generated / custom test cases.
          </p>
        </div>

        <button
          onClick={() => setIsCreateOpen(true)}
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
          <span>New Test Case</span>
        </button>
      </div>

      {/* Tabs */}
      <div style={{ display: 'flex', gap: '8px', borderBottom: '1px solid var(--border-color)', paddingBottom: '10px' }}>
        <button
          onClick={() => setActiveTab('cases')}
          style={{
            display: 'flex',
            alignItems: 'center',
            gap: '6px',
            padding: '8px 16px',
            borderRadius: 'var(--radius)',
            backgroundColor: activeTab === 'cases' ? 'var(--primary)' : 'transparent',
            color: activeTab === 'cases' ? '#fff' : 'var(--text-muted)',
            fontWeight: 600,
            fontSize: '13px',
          }}
        >
          <FileCode2 size={16} />
          <span>Test Cases ({testCases.length})</span>
        </button>
        <button
          onClick={() => setActiveTab('explorer')}
          style={{
            display: 'flex',
            alignItems: 'center',
            gap: '6px',
            padding: '8px 16px',
            borderRadius: 'var(--radius)',
            backgroundColor: activeTab === 'explorer' ? 'var(--primary)' : 'transparent',
            color: activeTab === 'explorer' ? '#fff' : 'var(--text-muted)',
            fontWeight: 600,
            fontSize: '13px',
          }}
        >
          <GitBranch size={16} />
          <span>OpenAPI Explorer ({operations.length} endpoints)</span>
        </button>
      </div>

      {activeTab === 'cases' ? (
        <>
          <div style={{ display: 'flex', gap: '12px', flexWrap: 'wrap' }}>
            <div style={{ position: 'relative', flex: 1, minWidth: '240px', maxWidth: '380px' }}>
              <Search size={16} color="var(--text-dim)" style={{ position: 'absolute', left: '12px', top: '11px' }} />
              <input
                type="text"
                placeholder="Search test cases or path..."
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                style={{ paddingLeft: '36px' }}
              />
            </div>

            <select
              value={typeFilter}
              onChange={(e) => setTypeFilter(e.target.value)}
              style={{ width: '200px' }}
            >
              <option value="ALL">All Types</option>
              <option value="VALID">VALID</option>
              <option value="BOUNDARY">BOUNDARY</option>
              <option value="NEGATIVE">NEGATIVE</option>
              <option value="MISSING_REQUIRED">MISSING_REQUIRED</option>
              <option value="TYPE_ERROR">TYPE_ERROR</option>
              <option value="AUTH">AUTH</option>
            </select>
          </div>

          {filteredCases.length === 0 ? (
            <EmptyState
              icon={FileCode2}
              title="No test cases found"
              description="Import an OpenAPI spec via Test Generator or create a custom test case manually."
              actionText="+ New Test Case"
              onAction={() => setIsCreateOpen(true)}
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
                      <th>Name</th>
                      <th>Type</th>
                      <th>Status</th>
                      <th>Endpoint</th>
                      <th>Assertions</th>
                      <th style={{ textAlign: 'right' }}>Actions</th>
                    </tr>
                  </thead>
                  <tbody>
                    {filteredCases.map((tc) => (
                      <tr key={tc.id} style={{ opacity: tc.isActive === false ? 0.55 : 1 }}>
                        <td style={{ fontWeight: 500 }}>{tc.name}</td>
                        <td>{renderTestTypeBadge(tc.testType)}</td>
                        <td>
                          <Badge variant={tc.isActive === false ? 'neutral' : 'success'}>
                            {tc.isActive === false ? 'Disabled' : 'Active'}
                          </Badge>
                        </td>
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
                        <td style={{ color: 'var(--text-dim)', fontSize: '13px' }}>
                          {Array.isArray(tc.assertionRules) ? tc.assertionRules.length : 0} rules
                        </td>
                        <td style={{ textAlign: 'right' }}>
                          <div style={{ display: 'inline-flex', gap: '6px' }}>
                            <button
                              onClick={() => setSelectedCase(tc)}
                              title="Inspect Payload"
                              style={{ padding: '5px 8px', backgroundColor: 'rgba(255,255,255,0.06)', color: 'var(--text-muted)', borderRadius: '6px', display: 'inline-flex', alignItems: 'center', gap: '4px', fontSize: '12px' }}
                            >
                              <Eye size={14} /> View
                            </button>
                            <button
                              onClick={() => openEditModal(tc)}
                              title="Edit Test Case"
                              style={{ padding: '5px 8px', backgroundColor: 'rgba(59,130,246,0.14)', color: '#93c5fd', borderRadius: '6px', display: 'inline-flex', alignItems: 'center', gap: '4px', fontSize: '12px' }}
                            >
                              <Edit3 size={14} /> Edit
                            </button>
                            <button
                              onClick={() => handleDelete(tc.id)}
                              title="Delete"
                              style={{ padding: '5px', backgroundColor: 'rgba(239,68,68,0.1)', color: '#f87171', borderRadius: '6px' }}
                            >
                              <Trash2 size={14} />
                            </button>
                          </div>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          )}
        </>
      ) : (
        /* OpenAPI Explorer Tab */
        <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          {specs.length === 0 && operations.length === 0 ? (
            <EmptyState
              icon={GitBranch}
              title="No OpenAPI Specifications imported yet"
              description="Once an OpenAPI spec (JSON/YAML) is imported via the OpenAPI module, its parsed endpoints and schemas will appear here."
            />
          ) : (
            <div className="split-layout">
              <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
                <h4 style={{ fontSize: '13px', textTransform: 'uppercase', color: 'var(--text-dim)', letterSpacing: '0.05em' }}>
                  Imported Specifications ({specs.length})
                </h4>
                {specs.map((spec) => (
                  <div
                    key={spec.id}
                    style={{
                      backgroundColor: 'var(--bg-card)',
                      border: '1px solid var(--border-color)',
                      borderRadius: 'var(--radius)',
                      padding: '14px',
                    }}
                  >
                    <div style={{ fontWeight: 600, fontSize: '14px' }}>{spec.title}</div>
                    <div style={{ display: 'flex', gap: '8px', marginTop: '6px', fontSize: '12px', color: 'var(--text-muted)' }}>
                      <Badge variant="info">{spec.format}</Badge>
                      <span>v{spec.version || '1.0'}</span>
                      <span>• {spec.operationCount} ops</span>
                    </div>
                  </div>
                ))}
              </div>

              <div
                style={{
                  backgroundColor: 'var(--bg-card)',
                  border: '1px solid var(--border-color)',
                  borderRadius: 'var(--radius-lg)',
                  overflow: 'hidden',
                  minWidth: 0,
                }}
              >
                <div className="table-scroll">
                <table>
                  <thead>
                    <tr>
                      <th>Method</th>
                      <th>Path</th>
                      <th>Operation ID</th>
                      <th>Summary</th>
                      <th style={{ textAlign: 'right' }}>Schema</th>
                    </tr>
                  </thead>
                  <tbody>
                    {operations.map((op) => (
                      <tr key={op.id}>
                        <td><Badge method={op.method}>{op.method}</Badge></td>
                        <td><code>{op.path}</code></td>
                        <td style={{ color: 'var(--text-muted)', fontSize: '13px' }}>{op.operationId || '—'}</td>
                        <td style={{ color: 'var(--text-muted)', fontSize: '13px' }}>{op.summary || '—'}</td>
                        <td style={{ textAlign: 'right' }}>
                          <button
                            onClick={() => setSelectedOp(op)}
                            style={{ padding: '4px 10px', backgroundColor: 'rgba(255,255,255,0.06)', color: 'var(--text-muted)', borderRadius: '6px', fontSize: '12px' }}
                          >
                            Inspect
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
                </div>
              </div>
            </div>
          )}
        </div>
      )}

      {/* TestCase Detail Modal */}
      <Modal isOpen={!!selectedCase} onClose={() => setSelectedCase(null)} title={selectedCase?.name || 'Test Case'} maxWidth="720px">
        {selectedCase && (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
            <div style={{ display: 'flex', gap: '10px', alignItems: 'center' }}>
              {renderTestTypeBadge(selectedCase.testType)}
              <Badge method={selectedCase.requestTemplate?.method || 'GET'}>
                {selectedCase.requestTemplate?.method}
              </Badge>
              <code>{selectedCase.requestTemplate?.path}</code>
            </div>

            <div>
              <h4 style={{ fontSize: '13px', color: 'var(--text-muted)', marginBottom: '6px' }}>Request Template</h4>
              <pre>{JSON.stringify(selectedCase.requestTemplate, null, 2)}</pre>
            </div>

            <div>
              <h4 style={{ fontSize: '13px', color: 'var(--text-muted)', marginBottom: '6px' }}>Assertion Rules</h4>
              <pre>{JSON.stringify(selectedCase.assertionRules, null, 2)}</pre>
            </div>

            {selectedCase.extractionRules && selectedCase.extractionRules.length > 0 && (
              <div>
                <h4 style={{ fontSize: '13px', color: 'var(--text-muted)', marginBottom: '6px' }}>Extraction Rules (Chaining)</h4>
                <pre>{JSON.stringify(selectedCase.extractionRules, null, 2)}</pre>
              </div>
            )}
          </div>
        )}
      </Modal>

      {/* Operation Schema Modal */}
      <Modal isOpen={!!selectedOp} onClose={() => setSelectedOp(null)} title={`${selectedOp?.method} ${selectedOp?.path}`} maxWidth="720px">
        {selectedOp && (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
            <div>
              <h4 style={{ fontSize: '13px', color: 'var(--text-muted)', marginBottom: '6px' }}>Parameters</h4>
              <pre>{JSON.stringify(selectedOp.parameters || [], null, 2)}</pre>
            </div>
            <div>
              <h4 style={{ fontSize: '13px', color: 'var(--text-muted)', marginBottom: '6px' }}>Request Schema</h4>
              <pre>{JSON.stringify(selectedOp.requestSchema || {}, null, 2)}</pre>
            </div>
            <div>
              <h4 style={{ fontSize: '13px', color: 'var(--text-muted)', marginBottom: '6px' }}>Responses Schema</h4>
              <pre>{JSON.stringify(selectedOp.responsesSchema || {}, null, 2)}</pre>
            </div>
          </div>
        )}
      </Modal>

      {/* Edit Test Case Modal */}
      <Modal
        isOpen={!!editingCase}
        onClose={() => setEditingCase(null)}
        title="Edit Test Case"
        maxWidth="760px"
      >
        <form onSubmit={handleUpdateTestCase} style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
          <div style={{ display: 'grid', gridTemplateColumns: '1fr 180px', gap: '12px' }}>
            <div>
              <label style={{ display: 'block', fontSize: '12px', color: 'var(--text-muted)', marginBottom: '4px' }}>
                Name *
              </label>
              <input type="text" value={editName} onChange={(e) => setEditName(e.target.value)} required />
            </div>
            <div>
              <label style={{ display: 'block', fontSize: '12px', color: 'var(--text-muted)', marginBottom: '4px' }}>
                Test Type
              </label>
              <select value={editType} onChange={(e) => setEditType(e.target.value)}>
                <option value="VALID">VALID</option>
                <option value="BOUNDARY">BOUNDARY</option>
                <option value="NEGATIVE">NEGATIVE</option>
                <option value="MISSING_REQUIRED">MISSING_REQUIRED</option>
                <option value="TYPE_ERROR">TYPE_ERROR</option>
                <option value="AUTH">AUTH</option>
              </select>
            </div>
          </div>

          <label style={{ display: 'flex', alignItems: 'center', gap: '8px', fontSize: '13px', cursor: 'pointer' }}>
            <input
              type="checkbox"
              checked={editActive}
              onChange={(e) => setEditActive(e.target.checked)}
              style={{ width: 'auto' }}
            />
            <span>Active (include when executing Test Suites)</span>
          </label>

          <div>
            <label style={{ display: 'block', fontSize: '12px', color: 'var(--text-muted)', marginBottom: '4px' }}>
              Request Template (JSON)
            </label>
            <textarea
              rows={7}
              value={editReqJson}
              onChange={(e) => setEditReqJson(e.target.value)}
              style={{ fontFamily: 'monospace', fontSize: '12px' }}
              required
            />
          </div>

          <div>
            <label style={{ display: 'block', fontSize: '12px', color: 'var(--text-muted)', marginBottom: '4px' }}>
              Assertion Rules (JSON Array)
            </label>
            <textarea
              rows={6}
              value={editAssertJson}
              onChange={(e) => setEditAssertJson(e.target.value)}
              style={{ fontFamily: 'monospace', fontSize: '12px' }}
              required
            />
          </div>

          <div>
            <label style={{ display: 'block', fontSize: '12px', color: 'var(--text-muted)', marginBottom: '4px' }}>
              Extraction Rules (JSON Array)
            </label>
            <textarea
              rows={3}
              value={editExtractJson}
              onChange={(e) => setEditExtractJson(e.target.value)}
              style={{ fontFamily: 'monospace', fontSize: '12px' }}
            />
          </div>

          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '6px' }}>
            <button
              type="button"
              onClick={() => setEditingCase(null)}
              style={{ padding: '8px 16px', backgroundColor: 'transparent', color: 'var(--text-muted)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius)' }}
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={updating}
              style={{ padding: '8px 18px', backgroundColor: 'var(--primary)', color: '#fff', borderRadius: 'var(--radius)', fontWeight: 600 }}
            >
              {updating ? 'Saving...' : 'Save Changes'}
            </button>
          </div>
        </form>
      </Modal>

      {/* Create Custom Test Case Modal */}
      <Modal isOpen={isCreateOpen} onClose={() => setIsCreateOpen(false)} title="Create Test Case" maxWidth="600px">
        <form onSubmit={handleCreateTestCase} style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
          <div>
            <label style={{ display: 'block', fontSize: '13px', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '6px' }}>
              Test Case Name *
            </label>
            <input
              type="text"
              value={caseName}
              onChange={(e) => setCaseName(e.target.value)}
              placeholder="e.g., Create product with negative price returns 400"
              required
            />
          </div>

          <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr 1fr', gap: '10px' }}>
            <div>
              <label style={{ display: 'block', fontSize: '12px', color: 'var(--text-muted)', marginBottom: '4px' }}>Test Type</label>
              <select value={testType} onChange={(e) => setTestType(e.target.value)}>
                <option value="VALID">VALID</option>
                <option value="BOUNDARY">BOUNDARY</option>
                <option value="NEGATIVE">NEGATIVE</option>
                <option value="MISSING_REQUIRED">MISSING_REQUIRED</option>
                <option value="TYPE_ERROR">TYPE_ERROR</option>
                <option value="AUTH">AUTH</option>
              </select>
            </div>
            <div>
              <label style={{ display: 'block', fontSize: '12px', color: 'var(--text-muted)', marginBottom: '4px' }}>Method</label>
              <select value={method} onChange={(e) => setMethod(e.target.value)}>
                <option value="GET">GET</option>
                <option value="POST">POST</option>
                <option value="PUT">PUT</option>
                <option value="DELETE">DELETE</option>
                <option value="PATCH">PATCH</option>
              </select>
            </div>
            <div>
              <label style={{ display: 'block', fontSize: '12px', color: 'var(--text-muted)', marginBottom: '4px' }}>Expected Status</label>
              <input type="number" value={expectedStatus} onChange={(e) => setExpectedStatus(Number(e.target.value))} required />
            </div>
          </div>

          <div>
            <label style={{ display: 'block', fontSize: '13px', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '6px' }}>
              Endpoint Path *
            </label>
            <input type="text" value={path} onChange={(e) => setPath(e.target.value)} placeholder="/api/v1/users" required />
          </div>

          {method !== 'GET' && method !== 'DELETE' && (
            <div>
              <label style={{ display: 'block', fontSize: '13px', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '6px' }}>
                JSON Request Body
              </label>
              <textarea rows={4} value={bodyJson} onChange={(e) => setBodyJson(e.target.value)} style={{ fontFamily: 'monospace' }} />
            </div>
          )}

          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '8px' }}>
            <button
              type="button"
              onClick={() => setIsCreateOpen(false)}
              style={{ padding: '8px 16px', backgroundColor: 'transparent', color: 'var(--text-muted)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius)' }}
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={saving}
              style={{ padding: '8px 18px', backgroundColor: 'var(--primary)', color: '#fff', borderRadius: 'var(--radius)', fontWeight: 600 }}
            >
              {saving ? 'Creating...' : 'Create Test Case'}
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
};
